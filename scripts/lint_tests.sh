#!/usr/bin/env bash
# Static check of the test sources. Called by all three pipelines (.github/workflows/ci.yml,
# .gitlab-ci.yml, Jenkinsfile) and runnable by hand, so the rule is written once (docs/CI.md).
#
# Usage: scripts/lint_tests.sh [dir]       (default: ./kaspresso)
# Exit:  0 clean, 1 at least one rule broken, 2 wrong usage.
#
# The rules:
#   1. No waiting on time. The suite waits for conditions with Kaspresso (flakySafely, continuously,
#      self-retrying Kakao checks). A sleep is either too short (flaky) or too long (slow), and it hides
#      what the test is actually waiting for.
#   2. No raw Espresso onView. A view belongs in kaspresso/screens as a Page Object and is used through
#      Kakao, so the id and the matcher have one home.
#
# Both rules are checked in one run: a red pipeline shows every violation, not only the first one.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
DIR="${1:-$ROOT/kaspresso}"
[[ -d "$DIR" ]] || { echo "lint_tests: not a directory: $DIR" >&2; exit 2; }

failed=0

# GitHub Actions turns a "::error::" line into an annotation on the job; GitLab and Jenkins print it as text.
report() {
    if [[ -n "${GITHUB_ACTIONS:-}" ]]; then
        echo "::error::$1"
    else
        echo "ERROR: $1" >&2
    fi
    failed=1
}

# check <extended regex> <message>
check() {
    if grep -rnE "$1" "$DIR"; then
        report "$2"
    fi
}

check '(Thread|SystemClock)\.sleep|TimeUnit\.[A-Z]+\.sleep' \
    'sleep in tests: wait for a condition with flakySafely or continuously'

check '\bonView\(' \
    'raw onView: describe the view in kaspresso/screens and use it through Kakao'

if (( failed )); then
    echo "lint_tests: failed, the matches are listed above" >&2
    exit 1
fi

echo "lint_tests: no sleeps and no raw onView in $DIR"
