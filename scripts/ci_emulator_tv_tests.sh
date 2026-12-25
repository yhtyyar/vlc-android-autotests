#!/usr/bin/env bash
# Runs the Android TV part of the Kaspresso suite on an already booted TV emulator and collects artifacts.
# Called by .github/workflows/emulator-tv.yml; also works locally against one connected TV device or emulator
# after scripts/apply.sh.
#
# Usage: scripts/ci_emulator_tv_tests.sh
# Output: ./ci-artifacts-tv (JUnit XML, Gradle HTML report, logcat, screenshots pulled from the device).
# Exit code: the result of the suite; 1 as well when the tests are green but the app crashed or stopped responding,
# or when no test ran.
#
# Why a second script and not a flag on ci_emulator_tests.sh: the phone run and the TV run share almost
# nothing but the Gradle task. The TV run installs on a leanback image, filters a different package and is short
# enough not to need the hang snapshots.
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
UP="$ROOT/upstream"
OUT="$ROOT/ci-artifacts-tv"
PKG="org.videolan.vlc.kaspresso.tests.tv"
APP="org.videolan.vlc.debug"
RESULTS="$UP/application/app/build/outputs/androidTest-results/connected"
REPORTS="$UP/application/app/build/reports/androidTests/connected"
ARG="-Pandroid.testInstrumentationRunnerArguments"
LIMIT="${TV_SUITE_TIMEOUT:-35m}"

rm -rf "$OUT"
mkdir -p "$OUT"

# The TV launcher is busy right after boot and can put an "isn't responding" dialog over everything
# (run 50818316404 of the phone suite lost 21 of 26 tests to one). The ANR still lands in logcat.
adb shell settings put global hide_error_dialogs 1 || true

adb logcat -c || true
adb logcat -v threadtime > "$OUT/logcat.txt" 2>&1 &
LOGCAT_PID=$!

# Record which image this was. A leanback image is what makes the run meaningful; the suite also runs on a
# phone image, and then the report should say so rather than claim an Android TV run.
{
    echo "leanback feature: $(adb shell pm list features | grep -c 'software.leanback')"
    echo "product: $(adb shell getprop ro.product.name | tr -d '\r')"
    echo "api level: $(adb shell getprop ro.build.version.sdk | tr -d '\r')"
} > "$OUT/device.txt" 2>&1

gradle -p "$UP" :application:app:installDebug --console=plain -q
adb shell appops set --uid "$APP" MANAGE_EXTERNAL_STORAGE allow || true

# Kaspresso records every test into /sdcard/Documents. Without this marker the medialibrary indexes those videos,
# and they fill the Video row in front of the fixture (run 51677632631: "7 videos", no sample_video card).
adb shell mkdir -p /sdcard/Documents
adb shell touch /sdcard/Documents/.nomedia

echo "::group::Android TV suite"
mkdir -p "$OUT/tv"
date +%s > "$OUT/tv/started"
timeout --kill-after=30s "$LIMIT" gradle -p "$UP" :application:app:connectedDebugAndroidTest \
    --console=plain -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true "$ARG.package=$PKG"
RC=$?
date +%s > "$OUT/tv/finished"
echo "::endgroup::"
if [[ $RC -eq 124 || $RC -eq 137 ]]; then
    echo "::error::the Android TV suite was killed after $LIMIT (hang)"
    adb shell am force-stop "$APP" || true
fi

mkdir -p "$OUT/tv"
[[ -d "$RESULTS" ]] && cp -r "$RESULTS" "$OUT/tv/junit"
[[ -d "$REPORTS" ]] && cp -r "$REPORTS" "$OUT/tv/html"
echo "$RC" > "$OUT/tv/exit-code"

"$ROOT/scripts/pull_device_artifacts.sh" "$OUT"

kill "$LOGCAT_PID" 2>/dev/null || true
# The same rule as the phone run: a green suite with a crash or an ANR of the app, or with no test at all, is red.
python3 "$ROOT/scripts/run_report.py" "$OUT" --fail-on crash,anr,empty | tee -a "${GITHUB_STEP_SUMMARY:-/dev/null}"
REPORT_RC=${PIPESTATUS[0]}
[[ $RC -ne 0 ]] && exit "$RC"
exit "$REPORT_RC"
