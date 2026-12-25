#!/usr/bin/env bash
# Runs the Kaspresso suite on an already booted emulator and collects artifacts.
# Called by .github/workflows/emulator.yml inside reactivecircus/android-emulator-runner;
# also works locally against one connected device after scripts/apply.sh.
#
# Usage: scripts/ci_emulator_tests.sh
# Input: SUITE=regression (default, every phone test) or smoke (tests annotated with @Smoke),
#        or perf (tests annotated with @Perf: what VLC costs, plus five cold starts; docs/REPORT.md),
#        or upstream (the Espresso tests of VLC itself, the baseline of docs/MIGRATION.md),
#        ADB_SERVER=true to run the tests that are driven from the host as well (a phone call, losing the network): starts
#        Kaspresso's adbserver-desktop.jar and a live stream (scripts/live_stream.py). Without it they are skipped.
#        TEST_CLASS=<class>[,<class>...] to run only these classes, fully qualified, instead of the suite filter.
# Output: ./ci-artifacts (JUnit XML, Gradle HTML report, logcat, Kaspresso screenshots / video / view dumps from the
#         device, the run report of scripts/run_report.py in report/).
# Exit code: the result of the suite; 1 as well when the tests are green but the app crashed or stopped responding,
# or when no test ran. With MUTANT set (docs/MUTATION.md) the app under test has deliberately broken controls, so the
# player tests are expected to fail, the run is red by design and logcat does not change the exit code.
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
UP="$ROOT/upstream"
OUT="$ROOT/ci-artifacts"
PKG="org.videolan.vlc.kaspresso"
APP="org.videolan.vlc.debug"
RESULTS="$UP/application/app/build/outputs/androidTest-results/connected"
REPORTS="$UP/application/app/build/reports/androidTests/connected"
ARG="-Pandroid.testInstrumentationRunnerArguments"
SUITE="${SUITE:-regression}"
TEST_CLASS="${TEST_CLASS:-}"
SMOKE="$PKG.suites.Smoke"
PERF="$PKG.suites.Perf"
MEDIA="$UP/application/app/src/androidTest/assets/media"
STREAM_PORT=8089
ADB_SERVER_URL="https://raw.githubusercontent.com/KasperskyLab/Kaspresso/1.6.1/artifacts/adbserver-desktop.jar"
ADB_SERVER_SHA256=3a83b92e87b476f52aae10a5ff485654866146a0ba4c5c670f42c6f35ade620d

# The TV tests live in a subpackage and would run on the phone too; they have their own script.
FILTER=("$ARG.package=$PKG" "$ARG.notPackage=$PKG.tests.tv")
case "$SUITE" in
    regression)
        LIMIT=45m
        # One emulator needs over an hour for all of it, so CI runs the parts next to each other (emulator.yml).
        # "core" is everything that is not named here: a new package of tests cannot be left out of the regression.
        case "${PART:-all}" in
            all) LIMIT=120m ;;
            core) FILTER=("$ARG.package=$PKG" "$ARG.notPackage=$PKG.tests.tv,$PKG.tests.browser,$PKG.tests.playlists,$PKG.tests.settings") ;;
            browser) FILTER=("$ARG.package=$PKG.tests.browser") ;;
            lists-and-settings) FILTER=("$ARG.package=$PKG.tests.playlists,$PKG.tests.settings") ;;
            *)
                echo "::error::unknown PART '$PART' of the regression" >&2
                exit 2
                ;;
        esac
        FILTER+=("$ARG.notAnnotation=$PERF")
        [[ "${PART:-all}" == all ]] || SUITE="regression, part $PART"
        ;;
    smoke)
        LIMIT=20m
        FILTER+=("$ARG.annotation=$SMOKE")
        ;;
    perf)
        LIMIT=40m
        FILTER+=("$ARG.annotation=$PERF")
        ;;
    upstream)
        LIMIT=60m
        FILTER=("$ARG.package=org.videolan.vlc.gui")
        ;;
    *)
        echo "::error::unknown SUITE '$SUITE': use smoke, regression, perf or upstream" >&2
        exit 2
        ;;
esac
if [[ -n "$TEST_CLASS" ]]; then
    if [[ ! "$TEST_CLASS" =~ ^[A-Za-z0-9_.#,]+$ ]]; then
        echo "::error::TEST_CLASS must be a comma list of class names (or class#method), got '$TEST_CLASS'" >&2
        exit 2
    fi
    FILTER=("$ARG.class=$TEST_CLASS")
    SUITE="classes: $TEST_CLASS"
else
    # The runner drops an annotation filter it cannot load and runs everything, so check both here.
    for name in Smoke Perf; do
        grep -rqs "annotation class $name" "$ROOT/kaspresso" && continue
        echo "::error::there is no 'annotation class $name' in kaspresso/, the suites are selected by it" >&2
        exit 2
    done
fi

rm -rf "$OUT"
mkdir -p "$OUT"

# A system "isn't responding" dialog (the launcher, busy right after boot) covered the screen for the whole
# run 50818316404: 21 of 26 tests failed before touching VLC. The framework hides such dialogs with this flag;
# the ANR itself still lands in logcat.
adb shell settings put global hide_error_dialogs 1 || true

# What the report says the run was.
{
    echo "suite: $SUITE"
    echo "api level: $(adb shell getprop ro.build.version.sdk | tr -d '\r')"
    echo "product: $(adb shell getprop ro.product.name | tr -d '\r')"
} > "$OUT/device.txt" 2>&1

# Host side of the tests that need one. The jar is part of the Kaspresso release the tests are built with; it can run any
# adb command, so it is checked against a known hash and only started on request.
HOST_PIDS=()
if [[ "${ADB_SERVER:-}" == true ]]; then
    JAR="$ROOT/.ci/adbserver-desktop.jar"
    mkdir -p "$ROOT/.ci"
    if curl -sfL --retry 3 -o "$JAR" "$ADB_SERVER_URL" && echo "$ADB_SERVER_SHA256  $JAR" | sha256sum -c --quiet -; then
        java -jar "$JAR" > "$OUT/adb-server.txt" 2>&1 &
        HOST_PIDS+=($!)
        python3 "$ROOT/scripts/live_stream.py" "$MEDIA/sample_audio.mp3" --port "$STREAM_PORT" > "$OUT/live-stream.txt" 2>&1 &
        HOST_PIDS+=($!)
        FILTER+=("$ARG.adbServer=true" "$ARG.streamUrl=http://10.0.2.2:$STREAM_PORT/live.mp3")
    else
        echo "::error::ADB_SERVER=true, but adbserver-desktop.jar was not downloaded or has another hash" >&2
        exit 2
    fi
fi

adb logcat -c || true
adb logcat -v threadtime > "$OUT/logcat.txt" 2>&1 &
LOGCAT_PID=$!

# Hang evidence: every 2 min while a suite runs, record what the app process is doing (per-thread CPU,
# the top activity). Cheap, read-only. The in-app MainLooperWatchdog logs the main looper queue and
# thread stacks to logcat (tag MainLooperWatchdog) once a test runs longer than 90 s.
snapshot_loop() {
    local dir=$1 i=0 pid
    while sleep 120; do
        i=$((i + 1))
        pid=$(timeout 20 adb shell pidof "$APP" | tr -d '\r')
        {
            echo "== snapshot $i, $(date -u +%T), app pid: ${pid:-none} =="
            # Two iterations 1 s apart: the first one is an average since the thread started, the second
            # is the current load; keep the tail of the output.
            [[ -n "$pid" ]] && timeout 20 adb shell top -b -H -n 2 -d 1 -p "$pid" | tail -30
            timeout 20 adb shell dumpsys activity top | head -40
        } > "$dir/snapshot-$i.txt" 2>&1
    done
}

# run_suite <name> <time limit> <gradle args...>
run_suite() {
    local name=$1 limit=$2
    shift 2
    echo "::group::$name"
    rm -rf "$RESULTS" "$REPORTS"
    mkdir -p "$OUT/$name"
    snapshot_loop "$OUT/$name" &
    local snap_pid=$!
    date +%s > "$OUT/$name/started"
    timeout --kill-after=30s "$limit" gradle -p "$UP" :application:app:connectedDebugAndroidTest \
        --console=plain -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true "$@"
    local rc=$?
    date +%s > "$OUT/$name/finished"
    pkill -P "$snap_pid" 2>/dev/null || true
    kill "$snap_pid" 2>/dev/null || true
    echo "::endgroup::"
    if [[ $rc -eq 124 || $rc -eq 137 ]]; then
        echo "::error::$name: killed after $limit (hang)"
        adb shell am force-stop "$APP" || true
    fi
    mkdir -p "$OUT/$name"
    [[ -d "$RESULTS" ]] && cp -r "$RESULTS" "$OUT/$name/junit"
    [[ -d "$REPORTS" ]] && cp -r "$REPORTS" "$OUT/$name/html"
    echo "$rc" > "$OUT/$name/exit-code"
    return $rc
}

# Install first and give VLC "all files access" (what its onboarding asks for on Android 11+), so the
# app process starts with it. KaspressoUITest grants it again; this makes CI independent of when
# the running process picks up the app-op change.
gradle -p "$UP" :application:app:installDebug --console=plain -q
adb shell appops set --uid "$APP" MANAGE_EXTERNAL_STORAGE allow || true

# Kaspresso records every test into /sdcard/Documents. VLC scans the storage while the tests run, so without this
# marker its library keeps indexing the suite's own videos.
adb shell mkdir -p /sdcard/Documents
adb shell touch /sdcard/Documents/.nomedia

run_suite main "$LIMIT" "${FILTER[@]}"
MAIN_RC=$?

# Cold starts are measured from outside: the tests live in the process that has to be started. -S stops the app first,
# -W waits until the first screen is drawn and prints the time. The pause lets the previous start finish its work.
if [[ "$SUITE" == perf ]]; then
    for _ in 1 2 3 4 5; do
        timeout 60 adb shell am start -S -W -n "$APP/org.videolan.vlc.StartActivity" | tr -d '\r'
        sleep 10
    done > "$OUT/cold-start.txt" 2>&1
fi

# Allure results (screenshots, view dumps and the logcat of every test are attached to them) and the videos.
"$ROOT/scripts/pull_device_artifacts.sh" "$OUT"

kill "$LOGCAT_PID" "${HOST_PIDS[@]}" 2>/dev/null || true
grep -a "MainLooperWatchdog" "$OUT/logcat.txt" > "$OUT/main-looper-watchdog.txt" 2>/dev/null || true
[[ -s "$OUT/main-looper-watchdog.txt" ]] || rm -f "$OUT/main-looper-watchdog.txt"
# A green suite can hide a crash or an ANR of the app, so they fail the run. Not in a mutation run, which is red anyway.
FAIL_ON=crash,anr,empty
[[ -n "${MUTANT:-}" ]] && FAIL_ON=
python3 "$ROOT/scripts/run_report.py" "$OUT" --fail-on "$FAIL_ON" | tee -a "${GITHUB_STEP_SUMMARY:-/dev/null}"
REPORT_RC=${PIPESTATUS[0]}
if [[ -n "${MUTANT:-}" ]]; then
    echo -e "\n**Mutation run (\`$MUTANT\`):** the app was built with broken controls, failures of the tests that use them are expected (docs/MUTATION.md)." >> "${GITHUB_STEP_SUMMARY:-/dev/null}"
fi
[[ $MAIN_RC -ne 0 ]] && exit "$MAIN_RC"
exit "$REPORT_RC"
