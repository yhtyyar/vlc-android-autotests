#!/usr/bin/env python3
"""Turns the artifacts of one test run into a report: results, time, resources per test, events in logcat.

Usage: run_report.py <ci-artifacts dir> [--fail-on crash,anr,empty] [--compare run-report.json] [--threshold 20]

Reads   <dir>/<suite>/junit/**/*.xml, <dir>/<suite>/{exit-code,started,finished}, <dir>/logcat.txt, <dir>/device.txt,
        <dir>/cold-start.txt (the perf suite)
Writes  <dir>/report/run-report.md and run-report.json; the Markdown also goes to stdout.
Exit    0, or 1 when something named in --fail-on happened. --compare only warns.
What each number means and what it does not prove: docs/REPORT.md.
"""
import argparse
import datetime
import json
import os
import pathlib
import re
import statistics
import sys
import xml.etree.ElementTree as ET

APP = "org.videolan.vlc.debug"
ROOT = pathlib.Path(__file__).resolve().parent.parent
DASH = "—"
MAX_EVENT_ROWS = 40

LINE = re.compile(r"^(\d\d-\d\d \d\d:\d\d:\d\d\.\d+)\s+(\d+)\s+(\d+)\s+([VDIWEF])\s+(.*?)\s*:(?: (.*))?$")
TEST_MARK = re.compile(r"^(started|finished|assumption failed): (\w+)(?:\[[^\]]*\])?\(([\w.$]+)\)")
EXCEPTION = re.compile(r"^((?:[a-z]\w*\.)+[\w$]*(?:Exception|Error|Throwable|Violation|Leaked))\b:?\s*(.*)$")
FRAME = re.compile(r"^\s*at ([\w.$<>]+)\(")
APP_PROCESS = re.compile(re.escape(APP) + r"(?::\w+)?$")
GC = re.compile(r"GC freed .*?(\d+)(B|KB|MB|GB)/(\d+)(B|KB|MB|GB), paused .*? total ([\d.]+)(us|ms|s)\b")
# The test framework logs its own retries with stack traces; a failure that matters is in JUnit already.
TEST_TAGS = {"KASPRESSO", "MainLooperWatchdog", "AllureLifecycle", "TestRunner", "TestMetrics", "PerfSample"}
UNITS_KB = {"B": 1 / 1024, "KB": 1, "MB": 1024, "GB": 1024 * 1024}
CATEGORIES = [
    ("crash", "Java crash (FATAL EXCEPTION)"),
    ("native", "Native crash"),
    ("anr", "ANR"),
    ("exception", "Exception with a stack (E/W)"),
    ("strictmode", "StrictMode violation"),
    ("leak", "Leaked window / service connection / receiver"),
    ("libvlc", "libvlc error line"),
]


def test_ids(sources):
    """Maps Class.method to the TC id written in its @Description."""
    ids = {}
    for path in sorted(sources.rglob("*.kt")) if sources.is_dir() else []:
        text = path.read_text(encoding="utf-8", errors="replace")
        classes = [(m.start(), m.group(1)) for m in re.finditer(r"^(?:\w+ )*class (\w+)", text, re.M)]
        for m in re.finditer(r"@Description\s*\(", text):
            fun = re.compile(r"^\s*(?:\w+ )*fun\s+`?([^`(]+)`?\s*\(", re.M).search(text, m.end())
            owners = [name for pos, name in classes if pos < m.start()]
            if not fun or not owners:
                continue
            tc = re.search(r"TC-\d+(?:\.\d+)?", text[m.end():fun.start()])
            if tc:
                ids[f"{owners[-1]}.{fun.group(1)}"] = tc.group(0)
    return ids


def read_junit(out):
    """Returns (test rows, device name from the XML, suite directory names, wall seconds of the suite steps)."""
    rows, device, suites, wall = [], None, [], None
    for suite_dir in sorted(p for p in out.iterdir() if p.is_dir()):
        if not ((suite_dir / "junit").is_dir() or (suite_dir / "exit-code").is_file()):
            continue
        suites.append(suite_dir.name)
        marks = [suite_dir / "started", suite_dir / "finished"]
        if all(m.is_file() for m in marks):
            wall = (wall or 0) + int(marks[1].read_text().strip()) - int(marks[0].read_text().strip())
        code = (suite_dir / "exit-code").read_text().strip() if (suite_dir / "exit-code").is_file() else "?"
        cases = []
        for xml in sorted((suite_dir / "junit").rglob("*.xml")):
            root = ET.parse(xml).getroot()
            for prop in root.iter("property"):
                if prop.get("name") == "device":
                    device = prop.get("value")
            cases.extend(root.iter("testcase"))
        if not cases:
            note = "killed by time limit" if code in ("124", "137") else f"no test results, exit code {code}"
            rows.append({"test": suite_dir.name, "seconds": None, "result": "no result", "note": note})
        for case in cases:
            failure = case.find("failure")
            if failure is None:
                failure = case.find("error")
            skipped = case.find("skipped")
            if failure is not None:
                result, note = "failed", failure.get("message") or failure.text or ""
            elif skipped is not None:
                result, note = "skipped", skipped.get("message") or skipped.text or ""
            else:
                result, note = "passed", ""
            note = note.strip().splitlines()[0][:160] if note.strip() else ""
            cls = case.get("classname", "").rsplit(".", 1)[-1]
            rows.append({"test": f"{cls}.{case.get('name')}", "seconds": float(case.get("time") or 0),
                         "result": result, "note": note})
    return rows, device, suites, wall


def parse_time(stamp):
    return datetime.datetime.strptime("2000-" + stamp, "%Y-%m-%d %H:%M:%S.%f")


def read_logcat(path):
    """One pass over `logcat -v threadtime`. Returns a dict with everything the report takes from it."""
    lines = []
    with open(path, encoding="utf-8", errors="replace") as f:
        for raw in f:
            m = LINE.match(raw.rstrip("\r\n"))
            if m:
                stamp, pid, tid, level, tag, msg = m.groups()
                lines.append((stamp, int(pid), int(tid), level, tag, msg or ""))

    app_pids = set()
    for _, pid, _, _, tag, msg in lines:
        start = re.match(r"Start proc (\d+):([\w.:]+)/", msg) if tag == "ActivityManager" else None
        if start and APP_PROCESS.match(start.group(2)):
            app_pids.add(int(start.group(1)))
        elif tag == "TestRunner" and msg.startswith("started: "):
            app_pids.add(pid)  # instrumentation runs inside the app process

    log = {"app_pids": sorted(app_pids), "events": [], "metrics": {}, "perf": [], "skips": {}, "run_seconds": None,
           "skipped_frames": [], "davey_ms": [], "gc": []}
    blocks = []           # multi-line records: header line followed by its stack
    open_blocks = {}      # (pid, tid, tag) -> block
    current, run_start, assumption = None, None, None
    native_seen = set()

    def add(category, signature, detail, app, test):
        log["events"].append({"category": category, "signature": signature, "detail": detail[:300],
                              "app": app, "test": test})

    for stamp, pid, tid, level, tag, msg in lines:
        is_app = pid in app_pids
        key = (pid, tid, tag)
        block = open_blocks.get(key)
        if block is not None:
            text = msg.strip()
            fatal = tag == "AndroidRuntime"
            if FRAME.match(msg) or text.startswith(("Caused by:", "Suppressed:", "... ")) or (fatal and text):
                block["lines"].append(msg)
                continue
            del open_blocks[key]

        if tag == "TestRunner":
            mark = TEST_MARK.match(msg)
            if msg.startswith("run started:"):
                run_start = parse_time(stamp)
            elif msg.startswith("run finished:") and run_start:
                seconds = (parse_time(stamp) - run_start).total_seconds()
                if seconds < 0:  # New Year's Eve: logcat prints no year
                    seconds += 366 * 86400
                log["run_seconds"] = (log["run_seconds"] or 0) + seconds
                run_start = None
            elif mark:
                name = f"{mark.group(3).rsplit('.', 1)[-1]}.{mark.group(2)}"
                if mark.group(1) == "started":
                    current = name
                elif mark.group(1) == "finished":
                    current = None
                else:
                    assumption = name
            elif assumption:
                reason = EXCEPTION.match(msg)
                if reason:
                    log["skips"][assumption] = reason.group(2)[:160]
                    assumption = None
            continue
        if tag == "TestMetrics":
            try:
                data = json.loads(msg[msg.index("{"):])
                log["metrics"][data["test"]] = data
            except (ValueError, KeyError, TypeError):
                print(f"run_report: unreadable TestMetrics line: {msg[:120]}", file=sys.stderr)
            continue
        if tag == "PerfSample":
            try:
                log["perf"].append(json.loads(msg))
            except ValueError:
                print(f"run_report: unreadable PerfSample line: {msg[:120]}", file=sys.stderr)
            continue
        if tag in TEST_TAGS:
            continue

        if tag == "AndroidRuntime" and msg.startswith("FATAL EXCEPTION"):
            block = {"kind": "crash", "pid": pid, "test": current, "lines": [msg]}
        elif tag == "libc" and msg.startswith("Fatal signal") or tag == "DEBUG" and ">>> " in msg:
            if tag == "DEBUG":
                found = re.search(r"pid: (\d+).*>>> (.+?) <<<", msg)
                crashed, name = (int(found.group(1)), found.group(2)) if found else (pid, "?")
                app = bool(APP_PROCESS.match(name)) or crashed in app_pids
                text = f"tombstone of {name}"
            else:
                found = re.search(r", pid (\d+) \((.*)\)", msg)
                crashed, name = (int(found.group(1)), found.group(2)) if found else (pid, "?")
                app = crashed in app_pids or APP.endswith(name)
                text = re.sub(r",? (fault addr|in tid).*", "", msg)
            if crashed not in native_seen:  # one crash is logged by libc and again by the tombstone
                native_seen.add(crashed)
                add("native", text, msg, app, current)
            continue
        elif tag == "ActivityManager" and msg.startswith("ANR in "):
            name = msg.split()[2]
            add("anr", f"ANR in {name}", msg, bool(APP_PROCESS.match(name)), current)
            continue
        elif tag == "StrictMode" and "policy violation" in msg:
            block = {"kind": "strictmode", "pid": pid, "test": current, "lines": [msg]}
        elif level in "WEF" and EXCEPTION.match(msg):
            block = {"kind": "exception", "pid": pid, "test": current, "lines": [msg]}
        else:
            block = None
        if block is not None:
            blocks.append(block)
            open_blocks[key] = block
            continue

        if not is_app:
            continue
        if tag == "Choreographer":
            found = re.match(r"Skipped (\d+) frames", msg)
            if found:
                log["skipped_frames"].append(int(found.group(1)))
        elif tag == "OpenGLRenderer" and msg.startswith("Davey!"):
            found = re.search(r"duration=(\d+)ms", msg)
            if found:
                log["davey_ms"].append(int(found.group(1)))
        elif tag in ("VLC", "VLC-std") and level in "EF" and msg.strip():
            text = re.sub(r"^\[[^\]]*\] ", "", msg.strip())
            add("libvlc", re.sub(r"0x[0-9a-f]+|\d+", "N", text), text, True, current)
        else:
            found = GC.search(msg)
            if found:
                used, used_unit, total, total_unit, pause, pause_unit = found.groups()
                log["gc"].append({"used_kb": int(used) * UNITS_KB[used_unit],
                                  "heap_kb": int(total) * UNITS_KB[total_unit],
                                  "total_ms": float(pause) * {"us": 0.001, "ms": 1, "s": 1000}[pause_unit]})

    for block in blocks:
        add_block(block, app_pids, add)
    return log


def add_block(block, app_pids, add):
    """Classifies a header line with its stack and records it as an event."""
    head, body = block["lines"][0], block["lines"][1:]
    frames = [m.group(1) for m in map(FRAME.match, body) if m]
    ours = [f for f in frames if f.startswith("org.videolan.") and not f.startswith("org.videolan.vlc.kaspresso.")]
    top = (ours or frames or ["?"])[0]
    app = block["pid"] in app_pids
    if block["kind"] == "crash":
        process = next((m.group(1) for m in (re.match(r"Process: ([\w.:]+)", s) for s in body) if m), "?")
        error = next((m for m in map(EXCEPTION.match, body) if m), None)
        name = error.group(1) if error else "unknown exception"
        add("crash", f"{name} at {top} in {process}", error.group(0) if error else head,
            bool(APP_PROCESS.match(process)), block["test"])
    elif block["kind"] == "strictmode":
        name = head.rsplit(" ", 1)[-1].rsplit(".", 1)[-1]
        add("strictmode", f"{name} at {top}", head, app, block["test"])
    else:
        name = EXCEPTION.match(head).group(1)
        if name.endswith("Leaked"):
            add("leak", f"{name} at {top}", head, app, block["test"])
        elif frames:  # an exception name without a stack is just a log message
            add("exception", f"{name} at {top}", head, app, block["test"])


def group_events(events, allowlist):
    groups = {}
    for e in events:
        key = (e["category"], e["signature"], e["app"])
        g = groups.setdefault(key, {"category": e["category"], "signature": e["signature"], "app": e["app"],
                                    "count": 0, "tests": [], "example": e["detail"], "known": None})
        g["count"] += 1
        test = e["test"] or "outside tests"
        if test not in g["tests"]:
            g["tests"].append(test)
    for g in groups.values():
        text = f"{g['category']}: {g['signature']} | {g['example']}"
        g["known"] = next((a["reason"] for a in allowlist if re.search(a["pattern"], text)), None)
    order = [c for c, _ in CATEGORIES]
    return sorted(groups.values(), key=lambda g: (order.index(g["category"]), g["known"] is not None, -g["count"]))


def read_device(out, junit_device):
    info = {}
    if (out / "device.txt").is_file():
        for line in (out / "device.txt").read_text(encoding="utf-8", errors="replace").splitlines():
            key, sep, value = line.partition(":")
            if sep and value.strip():
                info[key.strip()] = value.strip()
    if junit_device:
        info.setdefault("device", junit_device)
    return info


def read_cold_starts(path):
    """The output of several `am start -S -W`: one dict per start, only the fields the report shows."""
    if not path.is_file():
        return []
    starts = []
    for name, value in re.findall(r"^\s*(Status|LaunchState|Activity|TotalTime): (.+?)\s*$",
                                  path.read_text(encoding="utf-8", errors="replace"), re.M):
        if name == "Status":
            starts.append({})
        if starts:
            starts[-1][name] = int(value) if name == "TotalTime" else value
    return starts


def build(out, sources, allowlist):
    rows, junit_device, suites, suite_wall = read_junit(out)
    logcat = out / "logcat.txt"
    log = read_logcat(logcat) if logcat.is_file() and logcat.stat().st_size else None
    if log and any(r["result"] == "no result" for r in rows):
        # Gradle writes the XML at the end, so a killed run has none; the tests that did finish are in the logcat.
        rows += [{"test": name, "seconds": round(m.get("wall_ms", 0) / 1000, 1), "result": m.get("result", "no result"),
                  "note": "from the logcat"} for name, m in log["metrics"].items()]
    ids = test_ids(sources)
    for r in rows:
        r["id"] = ids.get(r["test"], DASH)
        if log:
            r["metrics"] = log["metrics"].get(r["test"])
            if r["result"] == "skipped" and not r["note"]:
                r["note"] = log["skips"].get(r["test"], "")
    totals = {k: sum(r["result"] == k for r in rows) for k in ("passed", "failed", "skipped")}
    tests_s = sum(r["seconds"] or 0 for r in rows)
    run_s = log["run_seconds"] if log else None
    device = read_device(out, junit_device)
    return {
        "suite": device.pop("suite", None) or os.environ.get("SUITE") or ", ".join(suites) or DASH,
        "device": device,
        "totals": totals,
        "time": {"tests_s": round(tests_s, 1), "instrumentation_s": run_s and round(run_s, 1), "suite_s": suite_wall},
        "tests": rows,
        "logcat": log is not None,
        "app_pids": log["app_pids"] if log else [],
        "events": group_events(log["events"], allowlist) if log else [],
        "skipped_frames": log["skipped_frames"] if log else [],
        "davey_ms": log["davey_ms"] if log else [],
        "gc": log["gc"] if log else [],
        "metrics_order": list(log["metrics"]) if log else [],
        "perf": log["perf"] if log else [],
        "cold_starts": read_cold_starts(out / "cold-start.txt"),
    }


def compare(report, baseline, threshold):
    """Warnings for tests that got slower or bigger than in the baseline report."""
    old = {t["test"]: t for t in baseline.get("tests", [])}
    warnings = []
    for t in report["tests"]:
        before = old.get(t["test"])
        if not before or t["result"] != "passed" or before.get("result") != "passed":
            continue
        pairs = [("time, s", before.get("seconds"), t.get("seconds")),
                 ("PSS after, KB", (before.get("metrics") or {}).get("pss_after_kb"),
                  (t.get("metrics") or {}).get("pss_after_kb"))]
        for what, a, b in pairs:
            if a and b and (b - a) / a * 100 > threshold:
                warnings.append(f"{t['test']}: {what} {a:g} -> {b:g} (+{(b - a) / a * 100:.0f}%)")
    return warnings


def cell(value):
    return str(value).replace("|", "\\|").replace("\n", " ")


def table(head, rows):
    out = ["| " + " | ".join(head) + " |", "|" + "---|" * len(head)]
    out += ["| " + " | ".join(cell(c) for c in row) + " |" for row in rows]
    return out


def seconds(value):
    if value is None:
        return DASH
    return f"{value:.0f} s" if value < 120 else f"{value:.0f} s ({value / 60:.1f} min)"


def num(value, fmt="{:.0f}"):
    return DASH if value is None else fmt.format(value)


def mb(kb):
    return num(None if kb is None else kb / 1024, "{:.1f}")


def resources(report):
    rows = [t for t in report["tests"] if t.get("metrics")]
    if not rows:
        return ["No `TestMetrics` lines in logcat, so there are no per-test resource numbers."]
    body = []
    for t in rows:
        m = t["metrics"]
        cpu, wall = m.get("cpu_ms"), m.get("wall_ms")
        before, after = m.get("pss_before_kb"), m.get("pss_after_kb")
        janky, frames = m.get("janky_frames"), m.get("frames")
        body.append([
            t["test"], num(cpu / wall * 100 if cpu is not None and wall else None, "{:.0f}%"),
            f"{mb(before)} / {mb(after)} / {mb(None if None in (before, after) else after - before)}",
            f"{mb(m.get('java_heap_kb'))} / {mb(m.get('native_heap_kb'))}",
            num(m.get("threads")), num(m.get("fds")), num(m.get("gc_count")), num(m.get("gc_time_ms")),
            num(frames), num(janky / frames * 100 if janky is not None and frames else None, "{:.0f}%"),
            f"{num(m.get('frame_p50_ms'))} / {num(m.get('frame_p90_ms'))} / {num(m.get('frame_p99_ms'))}",
        ])
    out = table(["Test", "CPU", "PSS before / after / delta, MB", "Java / native heap, MB", "Threads", "FDs",
                 "GCs", "GC ms", "Frames", "Slow", "Frame p50 / p90 / p99, ms"], body)
    out += ["", "CPU is process CPU time over wall time (above 100% means more than one core). The emulator draws "
            "in software, so CPU and frame numbers are not those of a phone.", ""]

    by_name = {t["test"]: t["metrics"] for t in rows}
    ordered = [by_name[n] for n in report["metrics_order"] if n in by_name]
    growth = []
    for label, key, convert in (("PSS after the test, MB", "pss_after_kb", mb), ("Threads", "threads", num),
                                ("File descriptors", "fds", num)):
        values = [m[key] for m in ordered if m.get(key) is not None]
        if len(values) > 1:
            growth.append([label, convert(values[0]), convert(values[-1]), convert(values[-1] - values[0])])
    if growth:
        out += ["**From the first test to the last**", ""]
        out += table(["", "First", "Last", "Growth"], growth)
        out += ["", "A rough leak signal, not proof: this is one run, and all tests share one process, so caches "
                "that fill once look the same as a leak."]
    return out


def spread(values, fmt="{:.0f}"):
    """Median and range: one number says nothing about how much it moves."""
    if not values:
        return DASH
    return f"{fmt.format(statistics.median(values))} ({fmt.format(min(values))}–{fmt.format(max(values))})"


def perf_section(report):
    out = []
    starts = report["cold_starts"]
    if starts:
        cold = [s for s in starts if s.get("Status") == "ok" and s.get("LaunchState") == "COLD" and "TotalTime" in s]
        out += [f"**Cold start**, median (min–max) of {len(cold)}: {spread([s['TotalTime'] for s in cold])} ms, "
                f"until the first frame of {', '.join(sorted({s.get('Activity', DASH) for s in cold})) or DASH}.", ""]
        if len(cold) < len(starts):
            out += [f"{len(starts) - len(cold)} of {len(starts)} starts were not cold or failed and are left out.", ""]
    states = {}
    for sample in report["perf"]:
        if "state" in sample:
            states.setdefault(sample["state"], []).append(sample)
    if states:
        out += table(["State", "Windows", "CPU, %", "PSS, MB", "Java heap, MB", "Native heap, MB", "Frames per second"], [
            [state, f"{len(s)} × {statistics.median(w['wall_ms'] for w in s) / 1000:.0f} s",
             spread([w["cpu_ms"] / w["wall_ms"] * 100 for w in s]),
             *(spread([w[key] / 1024 for w in s]) for key in ("pss_kb", "java_heap_kb", "native_heap_kb")),
             spread([w["frames"] / w["wall_ms"] * 1000 for w in s], "{:.1f}")] for state, s in states.items()])
        out += ["", "Median (min–max) over the windows. CPU: 100% is one core; the test code runs in the same process."]
    for s in report["perf"]:
        if "cycle_of" in s:
            out += ["", f"**{s['cycle_of']}**, {len(s['pss_kb'])} times: {s['growth_kb'] / 1024:+.2f} MB of PSS each time", ""]
            out += table(["After round", *map(str, range(1, len(s["pss_kb"]) + 1))], [
                [label, *(mb(v) for v in s[key])] for label, key in
                (("PSS, MB", "pss_kb"), ("Java heap, MB", "java_heap_kb"), ("Native heap, MB", "native_heap_kb"))])
    if out:
        out += ["", "An emulator that draws in software: compare these numbers with each other and with other runs of it, not "
                "with a phone."]
    return out


def events_section(report):
    if not report["logcat"]:
        return ["No logcat, so crashes, ANRs and errors were **not checked**."]
    out = []
    if not report["app_pids"]:
        out += ["**Warning:** the app process was not found in logcat; nothing below can be called the app's.", ""]
    else:
        out += [f"App process ids seen: {', '.join(map(str, report['app_pids']))}.", ""]
    groups = report["events"]
    out += table(["Category", "App: new", "App: known", "Other processes"], [
        [title,
         sum(g["count"] for g in groups if g["category"] == c and g["app"] and not g["known"]),
         sum(g["count"] for g in groups if g["category"] == c and g["app"] and g["known"]),
         sum(g["count"] for g in groups if g["category"] == c and not g["app"])]
        for c, title in CATEGORIES])

    frames, davey, gc = report["skipped_frames"], report["davey_ms"], report["gc"]
    out += [""]
    out += [f"- Main thread: Choreographer skipped frames, reports: {len(frames)}"
            + (f", worst {max(frames)} frames" if frames else "") + "; frames drawn over 700 ms (`Davey!`): "
            + str(len(davey)) + (f", worst {max(davey)} ms" if davey else "") + "."]
    if gc:
        out += [f"- GC (the collections ART chose to log): {len(gc)}, {sum(g['total_ms'] for g in gc) / 1000:.1f} s "
                f"in total; Java heap in use after GC: first {mb(gc[0]['used_kb'])} MB, "
                f"last {mb(gc[-1]['used_kb'])} MB, peak {mb(max(g['used_kb'] for g in gc))} MB."]
    else:
        out += ["- GC: no lines from the app process."]

    new = [g for g in groups if g["app"] and not g["known"]]
    known = [g for g in groups if g["app"] and g["known"]]
    severe = [g for g in groups if not g["app"] and g["category"] in ("crash", "native", "anr")]
    for title, items, extra in (("New in the app process", new, "example"), ("Known (scripts/log_allowlist.json)",
                                known, "known"), ("Crashes and ANRs of other processes", severe, "example")):
        if not items:
            continue
        out += ["", f"**{title}**", ""]
        out += table(["Category", "What", "Times", "During", "Why it is known" if extra == "known" else "Example"], [
            [g["category"], g["signature"][:160], g["count"],
             ", ".join(g["tests"][:2]) + (f" +{len(g['tests']) - 2}" if len(g["tests"]) > 2 else ""),
             g[extra][:160]] for g in items[:MAX_EVENT_ROWS]])
        if len(items) > MAX_EVENT_ROWS:
            out += ["", f"{len(items) - MAX_EVENT_ROWS} more in run-report.json."]
    return out


def markdown(report, mutant):
    rows, totals, time = report["tests"], report["totals"], report["time"]
    out = []
    if mutant:
        # The mutant breaks controls on purpose: a passing player test is a survivor (docs/MUTATION.md).
        survivors = [r["test"] for r in rows if r["result"] == "passed"]
        out += [f"### Mutation run: {mutant} — expected red, survivors listed below", "",
                f"survivors (passed with broken controls): **{len(survivors)}**", ""]
        out += [f"- {name}" for name in survivors] + [""]
    out += ["### Kaspresso suite on emulator", "",
            f"passed **{totals['passed']}**, failed **{totals['failed']}**, skipped **{totals['skipped']}**", ""]
    device = ", ".join(v if k == "device" else f"{k}: {v}" for k, v in report["device"].items()) or DASH
    out += [f"- Suite: `{report['suite']}`", f"- Device: {device}", f"- Sum of test times: {seconds(time['tests_s'])}"]
    for label, key in (("Instrumentation run (logcat, `run started` to `run finished`)", "instrumentation_s"),
                       ("Suite step (Gradle task: up-to-date checks, install, run)", "suite_s")):
        wall = time[key]
        over = "" if wall is None else f", of it outside the tests {seconds(max(wall - time['tests_s'], 0))}"
        out += [f"- {label}: {seconds(wall)}{over}"]

    out += ["", "#### Tests", ""]
    out += table(["ID", "Test", "Time", "Result", "Reason"],
                 [[r["id"], r["test"], seconds(r["seconds"]), r["result"], r["note"] or ""] for r in rows])

    out += ["", "#### Five slowest", ""]
    body = []
    for r in sorted((r for r in rows if r["seconds"] is not None), key=lambda r: -r["seconds"])[:5]:
        m = r.get("metrics") or {}
        setup, wall = m.get("setup_ms"), m.get("wall_ms")
        share = f"{setup / 1000:.0f} s ({setup / wall * 100:.0f}%)" if setup is not None and wall else DASH
        steps = seconds((wall - setup) / 1000) if setup is not None and wall else DASH
        body.append([r["id"], r["test"], seconds(r["seconds"]), share, steps])
    out += table(["ID", "Test", "Time", "Setup", "Steps"], body)

    perf = perf_section(report)
    if perf:
        out += ["", "#### What the app costs", ""] + perf
    out += ["", "#### Resources per test", ""] + resources(report)
    out += ["", "#### Logcat", ""] + events_section(report)
    if "warnings" in report:
        out += ["", "#### Compared with the baseline", ""]
        out += [f"- warning: {w}" for w in report["warnings"]] or ["Nothing above the threshold."]
    return "\n".join(out) + "\n"


def failures(report, fail_on):
    """The reasons to exit 1."""
    reasons = []
    kinds = {"crash": ("crash", "native"), "anr": ("anr",)}
    wanted = [k for name in fail_on if name in kinds for k in kinds[name]]
    if wanted and not (report["logcat"] and report["app_pids"]):
        reasons.append("cannot check for crashes and ANRs: no logcat of the app process")
    reasons += [f"{g['count']}x {g['signature']}" for g in report["events"] if g["app"] and g["category"] in wanted]
    if "empty" in fail_on and not any(r["result"] in ("passed", "failed") for r in report["tests"]):
        reasons.append("no test ran")
    return reasons


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("out", type=pathlib.Path, help="the ci-artifacts directory")
    parser.add_argument("--fail-on", default="", help="comma list of crash, anr, empty")
    parser.add_argument("--compare", type=pathlib.Path, help="run-report.json of an earlier run")
    parser.add_argument("--threshold", type=float, default=20, help="percent of growth that gets a warning")
    parser.add_argument("--sources", type=pathlib.Path, default=ROOT / "kaspresso", help="test sources with TC ids")
    parser.add_argument("--allowlist", type=pathlib.Path, default=ROOT / "scripts" / "log_allowlist.json")
    args = parser.parse_args(argv)
    fail_on = [s.strip() for s in args.fail_on.split(",") if s.strip()]
    if set(fail_on) - {"crash", "anr", "empty"}:
        parser.error(f"--fail-on knows crash, anr, empty; got {args.fail_on}")
    if not args.out.is_dir():
        parser.error(f"not a directory: {args.out}")
    for stream in (sys.stdout, sys.stderr):  # a Windows console is not UTF-8 by default
        if hasattr(stream, "reconfigure"):
            stream.reconfigure(encoding="utf-8", errors="replace")

    allowlist = json.loads(args.allowlist.read_text(encoding="utf-8"))
    report = build(args.out, args.sources, allowlist)
    if args.compare:
        try:
            baseline = json.loads(args.compare.read_text(encoding="utf-8"))
            report["warnings"] = compare(report, baseline, args.threshold)
        except (OSError, ValueError) as error:
            report["warnings"] = [f"the baseline could not be read: {error}"]
    text = markdown(report, os.environ.get("MUTANT", "").strip())
    target = args.out / "report"
    target.mkdir(exist_ok=True)
    with open(target / "run-report.md", "w", encoding="utf-8", newline="\n") as f:
        f.write(text)
    with open(target / "run-report.json", "w", encoding="utf-8", newline="\n") as f:
        json.dump(report, f, ensure_ascii=False, indent=1)
        f.write("\n")
    sys.stdout.write(text)

    reasons = failures(report, fail_on)
    for reason in reasons:
        print(f"::error::run_report: {reason}" if os.environ.get("GITHUB_ACTIONS") else f"run_report: {reason}",
              file=sys.stderr)
    return 1 if reasons else 0


if __name__ == "__main__":
    sys.exit(main())
