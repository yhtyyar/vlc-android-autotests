#!/usr/bin/env bash
# Creates a headless AVD, boots it and waits until it is actually usable, then turns the animations off.
#
# GitHub Actions gets this from reactivecircus/android-emulator-runner. GitLab CI and Jenkins have no such
# action, so both call this script before scripts/ci_emulator_tests.sh (docs/CI.md).
#
# Usage: scripts/boot_emulator.sh            boot and wait
#        scripts/boot_emulator.sh --stop     shut the emulator down (safe when none is running)
#
# Env:
#   API_LEVEL         API level of the system image        (default 30, the level the suite is verified on)
#   AVD_NAME          name of the AVD                      (default ci-api$API_LEVEL)
#   EMULATOR_OPTIONS  extra emulator flags                 (default: headless, swiftshader, no cameras)
#   BOOT_TIMEOUT      seconds to wait for the boot         (default 600)
#   EMULATOR_LOG      where the emulator's own output goes (default ./emulator.log)
#
# Needs: $ANDROID_SDK_ROOT with the commandline tools on PATH (scripts/ci_setup_android.sh installs them)
#        and a writable /dev/kvm. Without KVM an x86_64 image runs in software emulation: the suite does
#        not fail, it runs into its time limit half an hour later, so the check below is a hard error.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
API_LEVEL="${API_LEVEL:-30}"
AVD_NAME="${AVD_NAME:-ci-api$API_LEVEL}"
# The same options the GitHub workflow passes, so a failure looks the same on all three.
EMULATOR_OPTIONS="${EMULATOR_OPTIONS:--no-window -gpu swiftshader_indirect -no-boot-anim -camera-back none -camera-front none}"
BOOT_TIMEOUT="${BOOT_TIMEOUT:-600}"
EMULATOR_LOG="${EMULATOR_LOG:-$ROOT/emulator.log}"
# Google APIs x86_64: the suite needs the Play-less Google APIs image (it uses appops and the launcher).
SYSTEM_IMAGE="system-images;android-$API_LEVEL;google_apis;x86_64"

[[ -n "$SDK" ]] || { echo "boot_emulator: set ANDROID_SDK_ROOT" >&2; exit 2; }
export ANDROID_SDK_ROOT="$SDK" ANDROID_HOME="$SDK"
export PATH="$SDK/cmdline-tools/latest/bin:$SDK/platform-tools:$SDK/emulator:$PATH"

if [[ "${1:-}" == "--stop" ]]; then
    adb devices | awk '/^emulator-/{print $1}' | while read -r serial; do
        echo "boot_emulator: stopping $serial"
        adb -s "$serial" emu kill || true
    done
    adb kill-server >/dev/null 2>&1 || true
    exit 0
fi

[[ -w /dev/kvm ]] || {
    echo "boot_emulator: /dev/kvm is missing or not writable." >&2
    echo "  The job needs hardware virtualisation: a bare-metal runner, or a VM with nested virtualisation," >&2
    echo "  and a container started with access to /dev/kvm (privileged, or devices = [\"/dev/kvm\"])." >&2
    exit 1
}

echo "boot_emulator: API $API_LEVEL, AVD $AVD_NAME"
yes | sdkmanager --licenses >/dev/null 2>&1 || true
sdkmanager --install "platform-tools" "emulator" "$SYSTEM_IMAGE" >/dev/null

if ! avdmanager list avd -c | grep -qx "$AVD_NAME"; then
    echo "boot_emulator: creating the AVD"
    echo no | avdmanager create avd -n "$AVD_NAME" -k "$SYSTEM_IMAGE" -d pixel_5 >/dev/null
fi

# The defaults of a fresh AVD are too small for VLC plus a screen recording per test.
CONFIG="${ANDROID_AVD_HOME:-$HOME/.android/avd}/$AVD_NAME.avd/config.ini"
if [[ -f "$CONFIG" ]]; then
    set_prop() {
        if grep -q "^$1=" "$CONFIG"; then
            sed -i "s|^$1=.*|$1=$2|" "$CONFIG"
        else
            echo "$1=$2" >> "$CONFIG"
        fi
    }
    set_prop hw.ramSize 3072
    set_prop disk.dataPartition.size 4096M
fi

adb start-server >/dev/null
# -no-snapshot-save: the suite installs the app and pushes media, nothing worth keeping for the next run.
# shellcheck disable=SC2086
nohup emulator -avd "$AVD_NAME" -no-snapshot-save $EMULATOR_OPTIONS > "$EMULATOR_LOG" 2>&1 &
EMULATOR_PID=$!
echo "boot_emulator: emulator pid $EMULATOR_PID, log $EMULATOR_LOG"

deadline=$((SECONDS + BOOT_TIMEOUT))
fail() {
    echo "boot_emulator: $1 (waited $((SECONDS)) s), last lines of $EMULATOR_LOG:" >&2
    tail -20 "$EMULATOR_LOG" >&2 || true
    kill "$EMULATOR_PID" 2>/dev/null || true
    exit 1
}

while ! adb shell true >/dev/null 2>&1; do
    kill -0 "$EMULATOR_PID" 2>/dev/null || fail "the emulator process died"
    (( SECONDS < deadline )) || fail "no adb connection"
    sleep 5
done

# sys.boot_completed alone is too early: the launcher is still starting and its windows steal the focus.
# bootanim=stopped is the signal the platform itself waits for.
while :; do
    booted="$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')"
    bootanim="$(adb shell getprop init.svc.bootanim 2>/dev/null | tr -d '\r')"
    [[ "$booted" == "1" && "$bootanim" == "stopped" ]] && break
    kill -0 "$EMULATOR_PID" 2>/dev/null || fail "the emulator process died during boot"
    (( SECONDS < deadline )) || fail "boot did not finish"
    sleep 5
done

adb shell input keyevent 82 >/dev/null 2>&1 || true   # dismiss the lock screen
adb shell wm dismiss-keyguard >/dev/null 2>&1 || true

# Animations have to be off for Espresso: with them on, the idling resource never reports idle.
for scale in window_animation_scale transition_animation_scale animator_duration_scale; do
    adb shell settings put global "$scale" 0.0 || true
done

echo "boot_emulator: ready after $((SECONDS)) s"
adb devices
