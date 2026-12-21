#!/usr/bin/env python3
"""Prints a Markdown summary of the JUnit XML files written by scripts/ci_emulator_tests.sh.

Usage: junit_summary.py <ci-artifacts dir>
"""
import os
import pathlib
import sys
import xml.etree.ElementTree as ET

TC = {
    "AppLaunchTest": "TC-001", "NavigationTest": "TC-002", "VideoPlaybackTest": "TC-003",
    "AudioPlaybackTest": "TC-004", "SearchTest": "TC-005", "MoreMenuTest": "TC-006",
    "SettingsTest": "TC-007", "FileBrowserTest": "TC-008", "NetworkStreamTest": "TC-009",
    "AwaitSelfTest": "helper",
}


def main(out: pathlib.Path) -> None:
    rows, totals = [], {"passed": 0, "failed": 0, "skipped": 0}
    for suite_dir in sorted(p for p in out.iterdir() if p.is_dir() and p.name != "device"):
        xmls = sorted((suite_dir / "junit").rglob("*.xml")) if (suite_dir / "junit").is_dir() else []
        code = (suite_dir / "exit-code").read_text().strip() if (suite_dir / "exit-code").exists() else "?"
        if not xmls:
            note = "killed by time limit" if code in ("124", "137") else f"no JUnit XML, exit code {code}"
            rows.append(("—", suite_dir.name, "—", "no result", note))
            continue
        for xml in xmls:
            for case in ET.parse(xml).getroot().iter("testcase"):
                cls = case.get("classname", "").rsplit(".", 1)[-1]
                el = case.find("failure")
                if el is None:
                    el = case.find("error")
                if el is not None:
                    msg = (el.get("message") or el.text or "").strip()
                    status, note = "failed", msg.splitlines()[0][:120] if msg else ""
                elif case.find("skipped") is not None:
                    status, note = "skipped", (case.find("skipped").get("message") or "")[:120]
                else:
                    status, note = "passed", ""
                totals[status] += 1
                rows.append((TC.get(cls, "—"), f"{cls}.{case.get('name')}", f"{float(case.get('time', 0)):.0f} s", status, note))

    mutant = os.environ.get("MUTANT", "").strip()
    if mutant:
        # The mutant breaks controls on purpose: a passing player test is a survivor (docs/MUTATION.md).
        print(f"### Mutation run: {mutant} — expected red, survivors listed below\n")
        survivors = [r[1] for r in rows if r[3] == "passed"]
        print(f"survivors (passed with broken controls): **{len(survivors)}**\n")
        for name in survivors:
            print(f"- {name}")
        print()
    print("### Kaspresso suite on emulator\n")
    print(f"passed **{totals['passed']}**, failed **{totals['failed']}**, skipped **{totals['skipped']}**\n")
    print("| ID | Test | Time | Result | Note |\n|---|---|---|---|---|")
    for r in rows:
        print("| " + " | ".join(str(c).replace("|", "\\|") for c in r) + " |")


if __name__ == "__main__":
    main(pathlib.Path(sys.argv[1]))
