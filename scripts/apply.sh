#!/usr/bin/env bash
# Overlays this repo's tests onto a pinned upstream VLC for Android checkout.
#
# Usage: scripts/apply.sh [dest-dir]     (default: ./upstream)
# Safe to re-run: the clone and the patch are only done once, tests and media are refreshed.
#
# MUTANT=<name> additionally applies patches/mutants/<name>.patch: the app under test gets deliberately broken
# controls, to prove the tests can fail (docs/MUTATION.md). Never set it for a normal run.
set -euo pipefail

# Pinned upstream commit (github.com/videolan/vlc-android mirror of code.videolan.org).
# The tests were written on this revision: it still uses Groovy build files, which the patch targets.
UPSTREAM_URL="${UPSTREAM_URL:-https://github.com/videolan/vlc-android.git}"
UPSTREAM_SHA="cfee6d308b77007d1278e41fc2fc0a09665e6d8a"
# libvlcjni is needed only so Gradle can configure the multi-project build (no native build for compilation).
LIBVLCJNI_URL="https://code.videolan.org/videolan/libvlcjni.git"
LIBVLCJNI_SHA="08cbcce16a2f2cf9ca64f253cc8688d8b55a97da"

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
DEST="${1:-$ROOT/upstream}"
TEST_DIR="application/app/src/androidTest/java/org/videolan/vlc/kaspresso"
ASSET_DIR="application/app/src/androidTest/assets/media"

if [[ ! -d "$DEST/.git" ]]; then
    mkdir -p "$DEST"
    git -C "$DEST" init -q
    git -C "$DEST" remote add origin "$UPSTREAM_URL"
    git -C "$DEST" fetch -q --depth 1 origin "$UPSTREAM_SHA"
    git -C "$DEST" checkout -q FETCH_HEAD
fi

if [[ ! -d "$DEST/libvlcjni" ]]; then
    git clone -q --single-branch --branch libvlcjni-3.x "$LIBVLCJNI_URL" "$DEST/libvlcjni"
    git -C "$DEST/libvlcjni" reset -q --hard "$LIBVLCJNI_SHA"
fi

if git -C "$DEST" apply --reverse --check "$ROOT/patches/build.gradle.patch" 2>/dev/null; then
    echo "build.gradle patch already applied"
else
    git -C "$DEST" apply "$ROOT/patches/build.gradle.patch"
fi

MUTANT="${MUTANT:-}"
if [[ -n "$MUTANT" ]]; then
    [[ "$MUTANT" =~ ^[a-z0-9-]+$ && -f "$ROOT/patches/mutants/$MUTANT.patch" ]] || { echo "unknown mutant: $MUTANT" >&2; exit 1; }
    if git -C "$DEST" apply --reverse --check "$ROOT/patches/mutants/$MUTANT.patch" 2>/dev/null; then
        echo "mutant $MUTANT already applied"
    else
        git -C "$DEST" apply "$ROOT/patches/mutants/$MUTANT.patch"
        echo "MUTANT $MUTANT applied: the app under test is deliberately broken"
    fi
fi

rm -rf "${DEST:?}/$TEST_DIR"
mkdir -p "$DEST/$TEST_DIR"
cp -r "$ROOT/kaspresso/." "$DEST/$TEST_DIR/"

"$ROOT/scripts/gen_media.sh" "$DEST/$ASSET_DIR"

echo "Applied to $DEST (upstream $UPSTREAM_SHA)"
