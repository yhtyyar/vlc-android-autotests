#!/usr/bin/env bash
# Generates the synthetic media fixtures used by the playback tests.
# Everything is produced locally with ffmpeg, so the repo ships no third-party media.
#
# Usage: scripts/gen_media.sh <output-dir>
set -euo pipefail

OUT="${1:?usage: gen_media.sh <output-dir>}"
command -v ffmpeg >/dev/null || { echo "ffmpeg is required (apt install ffmpeg)" >&2; exit 1; }
mkdir -p "$OUT"

FF=(ffmpeg -hide_banner -loglevel error -y)

# 300 s test-pattern video with a 440 Hz tone. It has to outlast the whole
# VideoPlaybackTest scenario, otherwise VLC closes the player mid-test.
"${FF[@]}" -f lavfi -i "testsrc=size=640x360:rate=15:duration=300" \
           -f lavfi -i "sine=frequency=440:duration=300" \
           -c:v libx264 -preset veryfast -crf 28 -pix_fmt yuv420p \
           -c:a aac -b:a 64k -shortest "$OUT/sample_video.mp4"

# Three distinct audio tracks: "next track" needs somewhere to go, and VLC offers shuffle only for a queue
# of more than two tracks.
# Names matter: the tests look the files up by name in the library.
# 600 s each: a test must never see the natural end of a track. With 60 s tracks and audio tests that take about
# 130 s on the CI emulator, VLC moved to the next track on its own and a broken Next button passed
# (mutation run 50779118646 caught this false pass).
"${FF[@]}" -f lavfi -i "sine=frequency=440:duration=600" -c:a libmp3lame -b:a 64k "$OUT/sample_audio.mp3"
"${FF[@]}" -f lavfi -i "sine=frequency=660:duration=600" -c:a libmp3lame -b:a 64k "$OUT/sample_audio_2.mp3"
"${FF[@]}" -f lavfi -i "sine=frequency=880:duration=600" -c:a libmp3lame -b:a 64k "$OUT/sample_audio_3.mp3"

ls -l "$OUT"
