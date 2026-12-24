#!/usr/bin/env bash
# Turns a plain JDK 17 container into a machine that can build and run this suite: OS packages, the
# Android commandline tools, Gradle. Re-running it is cheap: every step is skipped when it is already done,
# so a CI cache of the install directory makes the whole script a no-op.
#
# GitHub Actions does not call this: actions/setup-java, android-actions/setup-android and
# gradle/actions/setup-gradle do the same work there. .gitlab-ci.yml calls it on every job, and a Jenkins
# node that is not provisioned with an SDK can call it too (docs/CI.md).
#
# Usage: scripts/ci_setup_android.sh [--with-emulator]
#   --with-emulator   also install the shared libraries the emulator binary needs (only the emulator job).
#
# Env:
#   ANDROID_SDK_ROOT       where the SDK goes            (default /opt/android-sdk)
#   GRADLE_HOME            where Gradle goes             (default /opt/gradle)
#   GRADLE_VERSION         Gradle to install             (default 9.3.1, the version upstream builds with)
#   GRADLE_DISTRIBUTION_SHA256  expected checksum of the Gradle zip; when unset the script falls back to
#                          the checksum Gradle publishes next to the zip, which only catches a broken download
#   CMDLINE_TOOLS_BUILD    build number of the commandline tools zip (see developer.android.com/studio)
#
# The caller puts these on PATH afterwards (they are fixed, so the pipeline file can do it in one line):
#   $GRADLE_HOME/bin  $ANDROID_SDK_ROOT/cmdline-tools/latest/bin  $ANDROID_SDK_ROOT/platform-tools  $ANDROID_SDK_ROOT/emulator
set -euo pipefail

ANDROID_SDK_ROOT="${ANDROID_SDK_ROOT:-/opt/android-sdk}"
GRADLE_HOME="${GRADLE_HOME:-/opt/gradle}"
GRADLE_VERSION="${GRADLE_VERSION:-9.3.1}"
CMDLINE_TOOLS_BUILD="${CMDLINE_TOOLS_BUILD:-11076708}"
WITH_EMULATOR=0
[[ "${1:-}" == "--with-emulator" ]] && WITH_EMULATOR=1

SUDO=""
[[ "$(id -u)" -eq 0 ]] || SUDO="sudo"

log() { echo "[setup] $*"; }

# ── OS packages ───────────────────────────────────────────────────────────────────────────────────
# ffmpeg: scripts/gen_media.sh generates the fixtures. python3: scripts/junit_summary.py.
# procps: scripts/ci_emulator_tests.sh stops its snapshot loop with pkill.
BASE_PKGS=(ca-certificates curl unzip git ffmpeg python3 procps)
# The emulator binary links against X, GL and audio libraries even with -no-window. Package names differ
# between Debian releases (libasound2 / libasound2t64), so these are installed one by one and a missing
# one is a warning, not a failed job.
EMULATOR_PKGS=(libpulse0 libasound2 libasound2t64 libnss3 libxcursor1 libxi6 libxtst6 libgl1 libglu1-mesa libxcb-cursor0)

if command -v apt-get >/dev/null; then
    missing=()
    for pkg in "${BASE_PKGS[@]}"; do
        dpkg -s "$pkg" >/dev/null 2>&1 || missing+=("$pkg")
    done
    if (( ${#missing[@]} )); then
        log "apt-get install ${missing[*]}"
        $SUDO apt-get update -qq
        $SUDO DEBIAN_FRONTEND=noninteractive apt-get install -y -qq --no-install-recommends "${missing[@]}"
    fi
    if (( WITH_EMULATOR )); then
        for pkg in "${EMULATOR_PKGS[@]}"; do
            dpkg -s "$pkg" >/dev/null 2>&1 && continue
            $SUDO DEBIAN_FRONTEND=noninteractive apt-get install -y -qq --no-install-recommends "$pkg" \
                || log "warning: no package $pkg in this image, skipped"
        done
    fi
else
    log "no apt-get here: ffmpeg, python3, git, unzip and curl have to be in the image already"
fi

command -v java >/dev/null || { echo "[setup] no java: use a JDK 17 image or install one on the node" >&2; exit 1; }

# ── Android commandline tools ─────────────────────────────────────────────────────────────────────
SDKMANAGER="$ANDROID_SDK_ROOT/cmdline-tools/latest/bin/sdkmanager"
if [[ ! -x "$SDKMANAGER" ]]; then
    log "installing the Android commandline tools ($CMDLINE_TOOLS_BUILD) into $ANDROID_SDK_ROOT"
    tmp="$(mktemp -d)"
    curl -fsSL --retry 3 --retry-delay 5 \
        "https://dl.google.com/android/repository/commandlinetools-linux-${CMDLINE_TOOLS_BUILD}_latest.zip" \
        -o "$tmp/cmdline-tools.zip"
    unzip -q "$tmp/cmdline-tools.zip" -d "$tmp"
    # The zip unpacks as cmdline-tools/, while sdkmanager insists on living in cmdline-tools/<channel>/.
    $SUDO mkdir -p "$ANDROID_SDK_ROOT/cmdline-tools"
    $SUDO rm -rf "$ANDROID_SDK_ROOT/cmdline-tools/latest"
    $SUDO mv "$tmp/cmdline-tools" "$ANDROID_SDK_ROOT/cmdline-tools/latest"
    rm -rf "$tmp"
fi

export ANDROID_SDK_ROOT ANDROID_HOME="$ANDROID_SDK_ROOT"
if [[ ! -x "$ANDROID_SDK_ROOT/platform-tools/adb" ]]; then
    log "sdkmanager: platform-tools"
    yes | "$SDKMANAGER" --licenses >/dev/null 2>&1 || true
    "$SDKMANAGER" --install "platform-tools" >/dev/null
fi
# The Android Gradle plugin downloads the compileSdk platform and the build tools itself, but only with the
# licences accepted in this SDK directory.
yes | "$SDKMANAGER" --licenses >/dev/null 2>&1 || true

# ── Gradle ────────────────────────────────────────────────────────────────────────────────────────
# Upstream VLC for Android ships no Gradle wrapper, so the version is pinned here instead.
if [[ ! -x "$GRADLE_HOME/bin/gradle" ]] || ! "$GRADLE_HOME/bin/gradle" --version 2>/dev/null | grep -q "Gradle $GRADLE_VERSION\b"; then
    log "installing Gradle $GRADLE_VERSION into $GRADLE_HOME"
    tmp="$(mktemp -d)"
    base="https://services.gradle.org/distributions/gradle-${GRADLE_VERSION}-bin.zip"
    curl -fsSL --retry 3 --retry-delay 5 "$base" -o "$tmp/gradle.zip"
    expected="${GRADLE_DISTRIBUTION_SHA256:-}"
    if [[ -z "$expected" ]]; then
        expected="$(curl -fsSL --retry 3 "$base.sha256" | tr -d '[:space:]')"
        log "no GRADLE_DISTRIBUTION_SHA256 given, comparing with the checksum published next to the zip"
        log "(that catches a broken download, not a compromised server: pin the checksum for that)"
    fi
    actual="$(sha256sum "$tmp/gradle.zip" | cut -d' ' -f1)"
    [[ "$actual" == "$expected" ]] || { echo "[setup] Gradle zip checksum mismatch: $actual != $expected" >&2; exit 1; }
    unzip -q "$tmp/gradle.zip" -d "$tmp"
    $SUDO rm -rf "$GRADLE_HOME"
    $SUDO mkdir -p "$(dirname "$GRADLE_HOME")"
    $SUDO mv "$tmp/gradle-${GRADLE_VERSION}" "$GRADLE_HOME"
    rm -rf "$tmp"
fi

log "ready: $("$GRADLE_HOME/bin/gradle" --version | awk '/^Gradle /{print $0; exit}'), SDK in $ANDROID_SDK_ROOT"
