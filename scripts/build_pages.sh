#!/usr/bin/env bash
# Builds the site of the published Allure reports: one folder per suite, each with the history of its earlier runs.
# Called by the publish-report jobs of emulator.yml (phone) and emulator-tv.yml (tv), only for a full run of main.
#
# Usage: scripts/build_pages.sh <suite: phone|tv> <dir with the downloaded artifacts> <dir with the published site> <output dir>
# Reads  every allure-results folder below the artifacts (the phone regression runs in several parts) and
#        <site>/<suite>/history, which gives the new report its trend. The site may be missing on the first run.
# Writes <output>: the published site with <suite>/ replaced by the new report and index.html from docs/pages.
# Exit   1 when the artifacts hold no Allure result: an empty report must not replace a real one.
set -euo pipefail

SUITE="${1:?usage: build_pages.sh <phone|tv> <artifacts dir> <site dir> <output dir>}"
ARTIFACTS="${2:?artifacts dir}"
SITE="${3:?site dir}"
OUT="${4:?output dir}"
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ALLURE_CLI="${ALLURE_CLI:-allure-commandline@2.46.2}"

case "$SUITE" in
    phone | tv) ;;
    *)
        echo "::error::unknown suite '$SUITE': use phone or tv" >&2
        exit 2
        ;;
esac

RESULTS="$(mktemp -d)"
trap 'rm -rf "$RESULTS"' EXIT
while IFS= read -r -d '' dir; do
    cp -r "$dir"/. "$RESULTS"/
done < <(find "$ARTIFACTS" -type d -name allure-results -print0)
if ! compgen -G "$RESULTS/*-result.json" >/dev/null; then
    echo "::error::no Allure results below $ARTIFACTS, the published report stays as it is" >&2
    exit 1
fi

[[ -d "$SITE/$SUITE/history" ]] && cp -r "$SITE/$SUITE/history" "$RESULTS/history"
if [[ -n "${GITHUB_RUN_ID:-}" ]]; then
    RUN_URL="${GITHUB_SERVER_URL}/${GITHUB_REPOSITORY}/actions/runs/${GITHUB_RUN_ID}"
    cat > "$RESULTS/executor.json" <<JSON
{"name": "GitHub Actions", "type": "github", "buildName": "run ${GITHUB_RUN_NUMBER:-} of ${GITHUB_WORKFLOW:-}",
 "buildOrder": ${GITHUB_RUN_NUMBER:-0}, "buildUrl": "${RUN_URL}", "reportUrl": "${RUN_URL}"}
JSON
fi

rm -rf "$OUT"
mkdir -p "$OUT"
if [[ -d "$SITE" ]]; then
    (cd "$SITE" && find . -mindepth 1 -maxdepth 1 ! -name .git ! -name "$SUITE" -exec cp -r {} "$OUT"/ \;)
fi
${ALLURE_RUNNER:-npx --yes "$ALLURE_CLI"} generate "$RESULTS" --clean -o "$OUT/$SUITE"
cp "$ROOT/docs/pages/index.html" "$OUT/index.html"
touch "$OUT/.nojekyll"
echo "Report of the $SUITE suite: $OUT/$SUITE/index.html ($(find "$RESULTS" -name '*-result.json' | wc -l) results)"
