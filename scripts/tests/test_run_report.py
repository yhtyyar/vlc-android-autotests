"""Unit tests of scripts/run_report.py. Run: python3 -m unittest discover -s scripts/tests"""
import contextlib
import io
import json
import os
import pathlib
import sys
import tempfile
import unittest
from unittest import mock

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent.parent))
import run_report  # noqa: E402

APP = 100
OTHER = 200
CLS = "org.videolan.vlc.kaspresso.tests.PlayerTest"

JUNIT = f"""<?xml version='1.0' encoding='UTF-8'?>
<testsuites><testsuite>
  <properties><property name="device" value="emulator-5554 - 11"/></properties>
  <testcase name="plays" classname="{CLS}" time="30.5"/>
  <testcase name="pauses" classname="{CLS}" time="10"><failure>java.lang.AssertionError: still playing
at x</failure></testcase>
  <testcase name="rotates" classname="{CLS}" time="0"><skipped/></testcase>
</testsuite></testsuites>
"""

SOURCE = '''class PlayerTest : KaspressoUITest() {
    @Test
    @Description(
        "TC-003.1: plays (canPlay() is true)"
    )
    fun plays() = run {}

    @Test
    @Description("TC-003.2: pauses")
    fun pauses() = run {}
}
'''


def line(message, tag, level="I", pid=APP, tid=None, at="10:00:00.000"):
    return f"12-24 {at}  {pid:>5}  {tid or pid:>5} {level} {tag}: {message}"


def trace(header, tag, *frames, level="E", pid=APP):
    return [line(header, tag, level, pid)] + [line(f"\tat {f}(File.java:1)", tag, level, pid) for f in frames]


def test_run(*events, metrics=()):
    """A logcat with the app process started and one test around the given lines."""
    return [
        line(f"Start proc {APP}:{run_report.APP}/u0a1 for added application", "ActivityManager", pid=1),
        line("run started: 3 tests", "TestRunner", at="10:00:00.000"),
        line(f"started: plays({CLS})", "TestRunner"),
        *events,
        *[line(json.dumps(m), "TestMetrics") for m in metrics],
        line(f"finished: plays({CLS})", "TestRunner"),
        line(f"assumption failed: rotates({CLS})", "TestRunner", "E"),
        line("org.junit.AssumptionViolatedException: no ADB server", "TestRunner", "E"),
        line("run finished: 3 tests, 1 failed, 1 ignored", "TestRunner", at="10:01:00.000"),
    ]


class Case(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.dir = pathlib.Path(tmp.name)
        self.out = self.dir / "ci-artifacts"
        junit = self.out / "main" / "junit"
        junit.mkdir(parents=True)
        (junit / "TEST-a.xml").write_text(JUNIT, encoding="utf-8")
        (self.out / "main" / "exit-code").write_text("1\n")
        (self.dir / "src").mkdir()
        (self.dir / "src" / "PlayerTest.kt").write_text(SOURCE, encoding="utf-8")
        (self.dir / "allow.json").write_text("[]")

    def run_main(self, log=None, *args, mutant=""):
        if log is not None:
            (self.out / "logcat.txt").write_text("\n".join(log) + "\n", encoding="utf-8")
        stdout, stderr = io.StringIO(), io.StringIO()
        with contextlib.redirect_stdout(stdout), contextlib.redirect_stderr(stderr), \
                mock.patch.dict(os.environ, {"MUTANT": mutant}):
            code = run_report.main([str(self.out), "--sources", str(self.dir / "src"),
                                    "--allowlist", str(self.dir / "allow.json"), *args])
        report = json.loads((self.out / "report" / "run-report.json").read_text(encoding="utf-8"))
        return code, report, stdout.getvalue(), stderr.getvalue()

    def only_event(self, report, category, app=True):
        self.assertEqual([(e["category"], e["app"]) for e in report["events"]], [(category, app)], report["events"])
        return report["events"][0]


class Results(Case):
    def test_totals_ids_reasons_and_time(self):
        (self.out / "main" / "started").write_text("1000\n")
        (self.out / "main" / "finished").write_text("1100\n")
        code, report, text, _ = self.run_main(test_run())
        self.assertEqual(code, 0)
        self.assertEqual(report["totals"], {"passed": 1, "failed": 1, "skipped": 1})
        rows = {r["test"]: r for r in report["tests"]}
        self.assertEqual(rows["PlayerTest.plays"]["id"], "TC-003.1")
        self.assertEqual(rows["PlayerTest.rotates"]["id"], "—")
        self.assertEqual(rows["PlayerTest.pauses"]["note"], "java.lang.AssertionError: still playing")
        self.assertEqual(rows["PlayerTest.rotates"]["note"], "no ADB server")
        self.assertEqual(report["time"], {"tests_s": 40.5, "instrumentation_s": 60.0, "suite_s": 100})
        self.assertIn("outside the tests 60 s", text)
        self.assertTrue((self.out / "report" / "run-report.md").read_text(encoding="utf-8").startswith("###"))

    def test_clean_log_is_silent_and_missing_metrics_do_not_break_the_report(self):
        code, report, text, _ = self.run_main(test_run(line("all good", "VLC", "D")), "--fail-on", "crash,anr")
        self.assertEqual((code, report["events"]), (0, []))
        self.assertIn("No `TestMetrics` lines", text)

    def test_metrics(self):
        first = {"test": "PlayerTest.plays", "wall_ms": 20000, "setup_ms": 5000, "cpu_ms": 10000,
                 "pss_before_kb": 102400, "pss_after_kb": 204800, "threads": 80, "fds": 300,
                 "frames": 200, "janky_frames": 50}
        second = {"test": "PlayerTest.pauses", "pss_after_kb": 307200, "threads": 90}
        _, _, text, _ = self.run_main(test_run(metrics=[first, second]))
        self.assertIn("| PlayerTest.plays | 50% | 100.0 / 200.0 / 100.0 | — / — | 80 | 300 | — | — | 200 | 25% |", text)
        self.assertIn("| PSS after the test, MB | 200.0 | 300.0 | 100.0 |", text)
        self.assertIn("| Threads | 80 | 90 | 10 |", text)
        self.assertIn("5 s (25%)", text)

    def test_perf_samples_and_cold_starts(self):
        def window(cpu_ms, pss_kb):
            return line(json.dumps({"state": "video plays", "wall_ms": 60000, "cpu_ms": cpu_ms, "pss_kb": pss_kb,
                                    "java_heap_kb": 10240, "native_heap_kb": 20480, "frames": 30}), "PerfSample")
        cycles = {"cycle_of": "open and close a video", "pss_kb": [102400, 104448], "java_heap_kb": [1024, 1024],
                  "native_heap_kb": [2048, 2048], "growth_kb": 2048.0}
        start = "Stopping: x\nStarting: Intent {{ }}\nStatus: ok\nLaunchState: {}\nActivity: a/.MainActivity\nTotalTime: {}\nWaitTime: 9\nComplete\n"
        (self.out / "cold-start.txt").write_text(
            start.format("COLD", 900) + start.format("COLD", 700) + start.format("WARM", 100) + start.format("COLD", 800))
        text = self.run_main(test_run(window(6000, 204800), window(12000, 409600), window(9000, 307200),
                                      line(json.dumps(cycles), "PerfSample"), line("{broken", "PerfSample")))[2]
        self.assertIn("median (min–max) of 3: 800 (700–900) ms, until the first frame of a/.MainActivity", text)
        self.assertIn("1 of 4 starts were not cold", text)
        self.assertIn("| video plays | 3 × 60 s | 15 (10–20) | 300 (200–400) | 10 (10–10) | 20 (20–20) | 0.5 (0.5–0.5) |", text)
        self.assertIn("2 times: +2.00 MB of PSS each time", text)
        self.assertIn("| PSS, MB | 100.0 | 102.0 |", text)

    def test_no_perf_section_in_an_ordinary_run(self):
        self.assertNotIn("What the app costs", self.run_main(test_run())[2])

    def test_mutant_lists_survivors(self):
        _, _, text, _ = self.run_main(test_run(), mutant="noop-controls")
        self.assertTrue(text.startswith("### Mutation run: noop-controls — expected red"), text[:80])
        self.assertIn("survivors (passed with broken controls): **1**\n\n- PlayerTest.plays", text)

    def test_no_results(self):
        (self.out / "main" / "junit" / "TEST-a.xml").unlink()
        (self.out / "main" / "exit-code").write_text("124\n")
        code, report, text, _ = self.run_main(test_run(), "--fail-on", "empty")
        self.assertEqual(code, 1)
        self.assertIn("killed by time limit", text)

    def test_killed_run_reports_the_tests_that_finished(self):
        (self.out / "main" / "junit" / "TEST-a.xml").unlink()
        (self.out / "main" / "exit-code").write_text("124\n")
        metrics = [{"test": "PlayerTest.plays", "result": "passed", "wall_ms": 30500},
                   {"test": "PlayerTest.pauses", "result": "failed", "wall_ms": 10000}]
        code, report, text, _ = self.run_main(test_run(metrics=metrics), "--fail-on", "empty")
        self.assertEqual(code, 0)  # the script fails the job by the exit code of the suite
        self.assertEqual(report["totals"], {"passed": 1, "failed": 1, "skipped": 0})
        self.assertIn("killed by time limit", text)
        self.assertIn("| TC-003.1 | PlayerTest.plays | 30 s | passed | from the logcat |", text)


class Events(Case):
    def test_java_crash(self):
        log = test_run(line("FATAL EXCEPTION: main", "AndroidRuntime", "E"),
                       line(f"Process: {run_report.APP}, PID: {APP}", "AndroidRuntime", "E"),
                       *trace("java.lang.IllegalStateException: boom", "AndroidRuntime",
                              "android.os.Handler.handleCallback", "org.videolan.vlc.Player.play"))
        code, report, _, stderr = self.run_main(log, "--fail-on", "crash")
        event = self.only_event(report, "crash")
        self.assertEqual(code, 1)
        self.assertIn("IllegalStateException at org.videolan.vlc.Player.play", event["signature"])
        self.assertEqual(event["tests"], ["PlayerTest.plays"])
        self.assertIn("IllegalStateException", stderr)

    def test_crash_of_another_process_does_not_fail(self):
        log = test_run(line("FATAL EXCEPTION: main", "AndroidRuntime", "E", OTHER),
                       line(f"Process: com.android.phone, PID: {OTHER}", "AndroidRuntime", "E", OTHER),
                       line("java.lang.RuntimeException: x", "AndroidRuntime", "E", OTHER))
        code, report, _, _ = self.run_main(log, "--fail-on", "crash,anr")
        self.only_event(report, "crash", app=False)
        self.assertEqual(code, 0)

    def test_native_crash_counted_once(self):
        log = test_run(
            line(f"Fatal signal 11 (SIGSEGV), code 1, fault addr 0x0 in tid 101 (vlc), pid {APP} (olan.vlc.debug)",
                 "libc", "F", tid=101),
            line(f"pid: {APP}, tid: 101, name: vlc  >>> {run_report.APP} <<<", "DEBUG", "F", OTHER))
        code, report, _, _ = self.run_main(log, "--fail-on", "crash")
        self.assertEqual(self.only_event(report, "native")["count"], 1)
        self.assertEqual(code, 1)

    def test_anr(self):
        log = test_run(line(f"ANR in {run_report.APP} (org.videolan.vlc/.gui.MainActivity)", "ActivityManager", "E", 1))
        code, report, _, _ = self.run_main(log, "--fail-on", "anr")
        self.only_event(report, "anr")
        self.assertEqual(code, 1)

    def test_fail_on_without_a_logcat_fails(self):
        code, _, text, stderr = self.run_main(None, "--fail-on", "crash")
        self.assertEqual(code, 1)
        self.assertIn("cannot check", stderr)
        self.assertIn("**not checked**", text)

    def test_exceptions_are_grouped_by_class_and_videolan_frame(self):
        one = trace("java.lang.AssertionError: not released (1)", "System", "java.lang.Thread.run",
                    "org.videolan.libvlc.VLCObject.finalize", level="W")
        two = trace("java.lang.AssertionError: not released (2)", "System",
                    "org.videolan.libvlc.VLCObject.finalize", level="W")
        _, report, _, _ = self.run_main(test_run(*one, *two))
        event = self.only_event(report, "exception")
        self.assertEqual((event["count"], event["signature"]),
                         (2, "java.lang.AssertionError at org.videolan.libvlc.VLCObject.finalize"))

    def test_framework_retries_and_messages_without_a_stack_are_ignored(self):
        log = test_run(*trace("java.lang.AssertionError: retry", "KASPRESSO", "org.videolan.vlc.Player.play"),
                       line("java.io.IOException: no stack here", "Tag", "W"))
        self.assertEqual(self.run_main(log)[1]["events"], [])

    def test_strictmode(self):
        log = test_run(*trace("StrictMode policy violation: android.os.strictmode.DiskReadViolation", "StrictMode",
                              "org.videolan.vlc.Settings.read", level="D"))
        event = self.only_event(self.run_main(log)[1], "strictmode")
        self.assertEqual(event["signature"], "DiskReadViolation at org.videolan.vlc.Settings.read")

    def test_leaks(self):
        window = trace("android.view.WindowLeaked: Activity org.videolan.vlc.gui.MainActivity has leaked window",
                       "WindowManager", "org.videolan.vlc.gui.MainActivity.onCreate")
        service = trace("android.app.ServiceConnectionLeaked: Service s has leaked ServiceConnection a@55d0b9a",
                        "ActivityThread", "android.app.LoadedApk.forgetServiceDispatcher")
        _, report, _, _ = self.run_main(test_run(*window, *service))
        self.assertEqual([e["category"] for e in report["events"]], ["leak", "leak"])

    def test_libvlc_errors_and_allowlist(self):
        (self.dir / "allow.json").write_text(json.dumps([{"pattern": "VIDEO_TS", "reason": "DVD probe"}]))
        log = test_run(line("[0000/1] libvlc demux: failed to read VIDEO_TS.IFO", "VLC     ", "E"),
                       line("[0000/2] libvlc decoder: broken at 15", "VLC     ", "E"),
                       line("[0000/3] libvlc decoder: broken at 16", "VLC     ", "E"),
                       line("just a warning", "VLC", "W"))
        _, report, _, _ = self.run_main(log)
        self.assertEqual([(e["signature"], e["count"], e["known"]) for e in report["events"]],
                         [("libvlc decoder: broken at N", 2, None),
                          ("libvlc demux: failed to read VIDEO_TS.IFO", 1, "DVD probe")])

    def test_frames_and_gc(self):
        log = test_run(
            line("Skipped 43 frames!  The application may be doing too much work.", "Choreographer"),
            line("Skipped 99 frames!  Another process.", "Choreographer", pid=OTHER),
            line("Davey! duration=840ms; Flags=0", "OpenGLRenderer"),
            line("Background concurrent copying GC freed 10(1KB) AllocSpace objects, 0(0B) LOS objects, 49% free, "
                 "9020KB/17MB, paused 27us total 124.251ms", "olan.vlc.debug"),
            line("NativeAlloc concurrent copying GC freed 1(1KB) AllocSpace objects, 0(0B) LOS objects, 36% free, "
                 "41MB/65MB, paused 14us total 1.5s", "olan.vlc.debug"))
        _, report, text, _ = self.run_main(log)
        self.assertEqual((report["skipped_frames"], report["davey_ms"]), ([43], [840]))
        self.assertEqual([g["used_kb"] for g in report["gc"]], [9020, 41 * 1024])
        self.assertIn("1.6 s in total", text)


class Compare(Case):
    def test_only_warns(self):
        _, report, _, _ = self.run_main(test_run(metrics=[{"test": "PlayerTest.plays", "pss_after_kb": 200000}]))
        report["tests"][0]["seconds"] = 20
        report["tests"][0]["metrics"]["pss_after_kb"] = 190000
        baseline = self.dir / "baseline.json"
        baseline.write_text(json.dumps(report), encoding="utf-8")
        code, report, text, _ = self.run_main(None, "--compare", str(baseline))
        self.assertEqual(code, 0)
        self.assertEqual(len(report["warnings"]), 1)  # +52% time; +5% PSS is under the threshold
        self.assertIn("warning: PlayerTest.plays: time, s 20 -> 30.5", text)

    def test_unreadable_baseline(self):
        code, report, _, _ = self.run_main(test_run(), "--compare", str(self.dir / "none.json"))
        self.assertEqual(code, 0)
        self.assertIn("could not be read", report["warnings"][0])


class Sources(unittest.TestCase):
    def test_every_phone_and_tv_test_of_the_repository_has_an_id(self):
        sources = run_report.ROOT / "kaspresso"
        tests = sum(len([l for l in p.read_text(encoding="utf-8").splitlines() if l.strip() == "@Test"])
                    for p in sources.rglob("*.kt"))
        self.assertGreater(tests, 0)
        self.assertEqual(len(run_report.test_ids(sources)), tests)


if __name__ == "__main__":
    unittest.main()
