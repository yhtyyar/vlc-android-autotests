#!/usr/bin/env bash
# Runs the Kaspresso suite on an already booted emulator and collects artifacts.
# Called by .github/workflows/emulator.yml inside reactivecircus/android-emulator-runner;
# also works locally against one connected device after scripts/apply.sh.
#
# Usage: scripts/ci_emulator_tests.sh
# Output: ./ci-artifacts (JUnit XML, Gradle HTML report, logcat, Kaspresso screenshots / video / view dumps from the device).
# Exit code: the result of the suite. With MUTANT set (docs/MUTATION.md) the app under test has deliberately broken
# controls, so the player tests are expected to fail and the run is red by design.
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
UP="$ROOT/upstream"
OUT="$ROOT/ci-artifacts"
PKG="org.videolan.vlc.kaspresso"
APP="org.videolan.vlc.debug"
RESULTS="$UP/application/app/build/outputs/androidTest-results/connected"
REPORTS="$UP/application/app/build/reports/androidTests/connected"
ARG="-Pandroid.testInstrumentationRunnerArguments"

rm -rf "$OUT"
mkdir -p "$OUT"

# A system "isn't responding" dialog (the launcher, busy right after boot) covered the screen for the whole
# run 50818316404: 21 of 26 tests failed before touching VLC. The framework hides such dialogs with this flag;
# the ANR itself still lands in logcat.
adb shell settings put global hide_error_dialogs 1 || true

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
    timeout --kill-after=30s "$limit" gradle -p "$UP" :application:app:connectedDebugAndroidTest \
        --console=plain -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true "$@"
    local rc=$?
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

run_suite main 45m "$ARG.package=$PKG"
MAIN_RC=$?

# Kaspresso screenshots, view dumps, logcat and video per test. Their location depends on the Kaspresso version
# and API level, so pull every known place; missing ones are not an error.
mkdir -p "$OUT/device"
adb pull /sdcard/Documents "$OUT/device/Documents" >/dev/null 2>&1 || true
adb pull /sdcard/googletest "$OUT/device/googletest" >/dev/null 2>&1 || true

kill "$LOGCAT_PID" 2>/dev/null || true
grep -a "MainLooperWatchdog" "$OUT/logcat.txt" > "$OUT/main-looper-watchdog.txt" 2>/dev/null || true
[[ -s "$OUT/main-looper-watchdog.txt" ]] || rm -f "$OUT/main-looper-watchdog.txt"
python3 "$ROOT/scripts/junit_summary.py" "$OUT" | tee -a "${GITHUB_STEP_SUMMARY:-/dev/null}"
if [[ -n "${MUTANT:-}" ]]; then
    echo -e "\n**Mutation run (\`$MUTANT\`):** the app was built with broken controls, failures of the tests that use them are expected (docs/MUTATION.md)." >> "${GITHUB_STEP_SUMMARY:-/dev/null}"
fi
exit "$MAIN_RC"
