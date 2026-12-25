#!/usr/bin/env python3
"""Builds the list of test cases from the test sources, so the documents cannot fall behind the code.

Usage: test_catalog.py            print the catalog
       test_catalog.py --write    rewrite docs/TEST_CASES.md and the block between the catalog markers in README.md
       test_catalog.py --check    exit 1 when either of them differs from the sources, or when a test is not described

Reads  kaspresso/tests/**/*.kt: every @Test with its @Description ("TC-xxx: what is checked"), @Severity and @Smoke,
       and the @Feature of its class. Tests under tests/tv are the Android TV suite.
A test without a TC id, a TC id used twice or a test without a severity is an error in every mode.
"""
import argparse
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
SOURCES = ROOT / "kaspresso" / "tests"
CATALOG = ROOT / "docs" / "TEST_CASES.md"
README = ROOT / "README.md"
START, END = "<!-- catalog:start -->", "<!-- catalog:end -->"
PRIORITY = {"BLOCKER": "Blocker", "CRITICAL": "Critical", "NORMAL": "Normal", "MINOR": "Minor", "TRIVIAL": "Trivial"}

CLASS = re.compile(r"^(?:\w+ )*class (\w+)", re.M)
FEATURE = re.compile(r'@Feature\(\s*"((?:[^"\\]|\\.)*)"\s*\)')
TEST = re.compile(r"@Test\b")
FUN = re.compile(r"^\s*(?:\w+ )*fun\s+`?([^`(]+)`?\s*\(", re.M)
STRING = re.compile(r'"((?:[^"\\]|\\.)*)"')
TC = re.compile(r"^(TC-(\d+)(?:\.(\d+))?)\s*:\s*(.*)$", re.S)


def unescape(literal):
    return re.sub(r"\\(.)", r"\1", literal)


def description(annotations):
    """The text of @Description(...), string literals joined: the annotation may be split over lines with +."""
    start = annotations.find("@Description")
    if start < 0:
        return ""
    depth, end = 0, len(annotations)
    for i in range(annotations.index("(", start), len(annotations)):
        depth += {"(": 1, ")": -1}.get(annotations[i], 0) if not _in_string(annotations, start, i) else 0
        if depth == 0:
            end = i
            break
    return "".join(unescape(s) for s in STRING.findall(annotations[start:end]))


def _in_string(text, start, pos):
    return len(re.findall(r'(?<!\\)"', text[start:pos])) % 2 == 1


def read_tests(sources=SOURCES):
    """Returns (tests, errors). A test is a dict: id, order, test, feature, priority, text, tv, smoke."""
    tests, errors = [], []
    for path in sorted(sources.rglob("*.kt")):
        text = path.read_text(encoding="utf-8")
        name = path.relative_to(sources).as_posix()
        classes = [(m.start(), m.group(1)) for m in CLASS.finditer(text)]
        features = [(m.start(), unescape(m.group(1))) for m in FEATURE.finditer(text)]
        for mark in TEST.finditer(text):
            fun = FUN.search(text, mark.end())
            owners = [c for pos, c in classes if pos < mark.start()]
            if not fun or not owners:
                errors.append(f"{name}: @Test at offset {mark.start()} has no function or class")
                continue
            # The annotations of a function are one block without empty lines, in any order.
            before = text.rfind("\n\n", 0, mark.start())
            annotations = text[max(before, 0):fun.start()]
            test = f"{owners[-1]}.{fun.group(1)}"
            tc = TC.match(description(annotations))
            severity = re.search(r"SeverityLevel\.(\w+)", annotations)
            if not tc:
                errors.append(f"{name}: {test} has no @Description that starts with a TC id")
                continue
            if not severity:
                errors.append(f"{name}: {test} has no @Severity")
                continue
            class_start = [pos for pos, c in classes if pos < mark.start()][-1]
            of_class = text[text.rfind("\n\n", 0, class_start) + 1:class_start]
            tests.append({
                "id": tc.group(1),
                "order": (int(tc.group(2)), int(tc.group(3) or 0)),
                "test": test,
                "feature": ([f for pos, f in features if pos < mark.start()] or ["Other"])[-1],
                "priority": PRIORITY.get(severity.group(1), severity.group(1).capitalize()),
                "text": " ".join(tc.group(4).split()),
                "tv": name.startswith("tv/"),
                "smoke": "@Smoke" in of_class + annotations,
                "perf": "@Perf" in of_class + annotations,
            })
    seen = {}
    for t in tests:
        if t["id"] in seen:
            errors.append(f"{t['id']} is used twice: {seen[t['id']]} and {t['test']}")
        seen[t["id"]] = t["test"]
    return sorted(tests, key=lambda t: t["order"]), errors


def cell(text):
    return text.replace("|", "\\|")


def totals(tests):
    """One sentence for both documents. The perf suite is not a part of the regression, so it is named apart."""
    tv, perf, smoke = (sum(t[key] for t in tests) for key in ("tv", "perf", "smoke"))
    phone = len(tests) - tv - perf
    text = f"**{len(tests)} tests**: {phone} for the phone, {tv} for Android TV"
    return text + (f", {perf} that measure resources" if perf else "") + f". {smoke} of them are the smoke set."


def features(tests):
    """Features in the order of their first test case, each with its tests."""
    grouped = {}
    for t in tests:
        grouped.setdefault(t["feature"], []).append(t)
    return grouped


def id_range(group):
    majors = sorted({t["order"][0] for t in group})
    return ", ".join(f"TC-{m:03d}" for m in majors)


def render_catalog(tests):
    out = [
        "# Test cases",
        "",
        "Generated by `scripts/test_catalog.py --write` from the annotations of the tests; CI fails when this file",
        "differs from the sources. Do not edit it by hand.",
        "",
        totals(tests),
        "",
    ]
    by_priority = {}
    for t in tests:
        by_priority[t["priority"]] = by_priority.get(t["priority"], 0) + 1
    out += ["| Priority | Tests |", "|---|---|"]
    out += [f"| {p} | {by_priority[p]} |" for p in PRIORITY.values() if p in by_priority]
    for feature, group in features(tests).items():
        out += ["", f"## {feature}", "", "| ID | Test | Priority | Smoke | What is checked |", "|---|---|---|---|---|"]
        out += [f"| {t['id']} | `{t['test']}` | {t['priority']} | {'yes' if t['smoke'] else ''} | {cell(t['text'])} |"
                for t in group]
    return "\n".join(out) + "\n"


def render_readme_block(tests):
    out = [
        START,
        totals(tests),
        "Every test with its id, priority and what it checks: [`docs/TEST_CASES.md`](docs/TEST_CASES.md).",
        "",
        "| Area | Tests | Test cases |",
        "|---|---|---|",
    ]
    out += [f"| {feature} | {len(group)} | {id_range(group)} |" for feature, group in features(tests).items()]
    return "\n".join(out + [END])


def replace_block(readme, block):
    """Returns the README with the block between the markers replaced, or None when there are no markers."""
    start, end = readme.find(START), readme.find(END)
    if start < 0 or end < start:
        return None
    return readme[:start] + block + readme[end + len(END):]


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--write", action="store_true")
    mode.add_argument("--check", action="store_true")
    args = parser.parse_args(argv)

    tests, errors = read_tests()
    for error in errors:
        print(f"test_catalog: {error}", file=sys.stderr)
    if errors:
        return 1
    catalog, block = render_catalog(tests), render_readme_block(tests)
    if not (args.write or args.check):
        sys.stdout.write(catalog)
        return 0
    readme = README.read_text(encoding="utf-8")
    new_readme = replace_block(readme, block)
    if new_readme is None:
        print(f"test_catalog: README.md has no {START} ... {END} block", file=sys.stderr)
        return 1
    if args.write:
        CATALOG.write_text(catalog, encoding="utf-8")
        README.write_text(new_readme, encoding="utf-8")
        print(f"test_catalog: wrote {len(tests)} tests to {CATALOG.relative_to(ROOT)} and README.md")
        return 0
    if args.check:
        stale = [str(p.relative_to(ROOT)) for p, want in ((CATALOG, catalog), (README, new_readme))
                 if not p.is_file() or p.read_text(encoding="utf-8") != want]
        if stale:
            print(f"test_catalog: {', '.join(stale)} differ from the tests; run scripts/test_catalog.py --write",
                  file=sys.stderr)
            return 1
        print(f"test_catalog: {len(tests)} tests, the documents match the sources")
    return 0


if __name__ == "__main__":
    sys.exit(main())
