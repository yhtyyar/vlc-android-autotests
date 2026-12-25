#!/usr/bin/env bash
# Copies what the tests left on the device and builds the Allure report from it.
# Called by ci_emulator_tests.sh and ci_emulator_tv_tests.sh after the suite.
#
# Usage: scripts/pull_device_artifacts.sh <output dir>
# Output: <dir>/device/Documents (allure-results, video) and <dir>/allure-report/index.html, one self-contained file.
# Never fails the run: a missing artifact is a warning, the verdict belongs to the suite.
set -uo pipefail

OUT="${1:?usage: pull_device_artifacts.sh <output dir>}"
APP="org.videolan.vlc.debug"
ALLURE_CLI="allure-commandline@2.46.2"

mkdir -p "$OUT/device"
adb pull /sdcard/Documents "$OUT/device/Documents" >/dev/null 2>&1 || true
RESULTS="$OUT/device/Documents/allure-results"

# Kaspresso keeps the results inside the app and copies them out when the run is over. After a crash or a hang there is
# no such moment, and that is the run whose report is needed most.
if ! compgen -G "$RESULTS/*-result.json" >/dev/null; then
    mkdir -p "$RESULTS"
    adb exec-out run-as "$APP" tar -c -C files/allure-results . 2>/dev/null | tar -x -C "$RESULTS" 2>/dev/null || true
fi

if ! compgen -G "$RESULTS/*-result.json" >/dev/null; then
    echo "::warning::no Allure results on the device"
elif ! command -v npx >/dev/null; then
    echo "Allure results: $RESULTS (no npx here, the report is not built)"
else
    npx --yes "$ALLURE_CLI" generate "$RESULTS" --clean --single-file -o "$OUT/allure-report" >/dev/null ||
        echo "::warning::the Allure report was not built"
fi
exit 0
