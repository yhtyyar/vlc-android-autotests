#!/usr/bin/env python3
"""Compares docs/MIGRATION.md with the Espresso tests of VLC it is about and with the Kaspresso tests it points to.

Usage: migration_check.py <upstream folder of org/videolan/vlc/gui under androidTest>

Fails when an upstream @Test has no row or two, when a row names a test that is not there, when a row that claims to be
covered names no test case or one that does not exist, when a row without a test gives no reason, and when the numbers in
the text differ from the rows. So moving to another revision of VLC shows which tests are new there.
"""
import collections
import pathlib
import re
import sys

import test_catalog

DOCUMENT = test_catalog.ROOT / "docs" / "MIGRATION.md"
COVERED, NOT_COVERED = ("ported", "merged"), ("not ported", "deferred")
BASELINE = ("passed", "failed", "not run")

ROW = re.compile(r"^\| `(\w+\.\w+)` \|(.*)\|\s*$", re.M)
TOTALS = re.compile(r"\*\*(\d+) tests\*\*: (\d+) ported, (\d+) merged, (\d+) not ported, (\d+) deferred")
COMMENT = re.compile(r"/\*.*?\*/|//[^\n]*", re.S)


def upstream_tests(folder):
    """Class.method of every @Test, in the order of the files. A test that is commented out does not run and is left out."""
    tests = []
    for path in sorted(pathlib.Path(folder).rglob("*.kt")):
        text = COMMENT.sub("", path.read_text(encoding="utf-8"))
        classes = [(m.start(), m.group(1)) for m in test_catalog.CLASS.finditer(text)]
        for mark in test_catalog.TEST.finditer(text):
            fun = test_catalog.FUN.search(text, mark.end())
            owner = [name for pos, name in classes if pos < mark.start()]
            if fun and owner:
                tests.append(f"{owner[-1]}.{fun.group(1)}")
    return tests


def check(document, upstream, test_cases):
    """Returns the list of what is wrong."""
    errors, statuses = [], collections.Counter()
    rows = [(m.group(1), [c.strip() for c in m.group(2).split("|")]) for m in ROW.finditer(document)]
    names = collections.Counter(name for name, _ in rows)
    errors += [f"{name}: no row" for name in upstream if name not in names]
    errors += [f"{name}: {n} rows" for name, n in names.items() if n > 1]
    errors += [f"{name}: there is no such test in upstream" for name in names if name not in set(upstream)]
    for name, cells in rows:
        if len(cells) != 4:
            errors.append(f"{name}: {len(cells) + 1} columns instead of 5")
            continue
        baseline, status, ours, note = cells
        statuses[status] += 1
        if baseline not in BASELINE:
            errors.append(f"{name}: unknown baseline '{baseline}'")
        if status not in COVERED + NOT_COVERED:
            errors.append(f"{name}: unknown status '{status}'")
        ids = [i.strip() for i in ours.split(",") if i.strip()]
        errors += [f"{name}: there is no test case {i}" for i in ids if i not in test_cases]
        if status in COVERED and not ids:
            errors.append(f"{name}: {status}, but no test case is named")
        if status in NOT_COVERED and ids:
            errors.append(f"{name}: {status}, but {ours} is named")
        if not note:
            errors.append(f"{name}: the last column is empty")
    want = (len(rows), *(statuses[s] for s in COVERED + NOT_COVERED))
    totals = TOTALS.search(document)
    if not totals or tuple(map(int, totals.groups())) != want:
        errors.append("the totals should be: **%d tests**: %d ported, %d merged, %d not ported, %d deferred" % want)
    return errors


def main(argv):
    if len(argv) != 1:
        print(__doc__, file=sys.stderr)
        return 2
    upstream = upstream_tests(argv[0])
    if not upstream:
        print(f"migration_check: no @Test under {argv[0]}", file=sys.stderr)
        return 1
    tests, _ = test_catalog.read_tests()
    errors = check(DOCUMENT.read_text(encoding="utf-8"), upstream, {t["id"] for t in tests})
    for error in errors:
        print(f"migration_check: {error}", file=sys.stderr)
    if not errors:
        print(f"migration_check: {len(upstream)} upstream tests, each has one row")
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
