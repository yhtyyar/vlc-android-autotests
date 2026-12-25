"""Unit tests of scripts/build_pages.sh with a stub in place of Allure. Run: python3 -m unittest discover -s scripts/tests"""
import os
import pathlib
import shutil
import stat
import subprocess
import tempfile
import unittest

SCRIPT = pathlib.Path(__file__).resolve().parent.parent / "build_pages.sh"
BASH = shutil.which("bash")
# Stands for `allure generate <results> --clean -o <out>`: lists what it was given, so the test sees the input.
STUB = """#!/usr/bin/env bash
results="$2"; out="$5"
mkdir -p "$out/history"
ls "$results" | sort > "$out/input.txt"
[[ -d "$results/history" ]] && cp "$results/history/"* "$out/history/"
echo '<html>report</html>' > "$out/index.html"
"""


@unittest.skipUnless(BASH, "needs bash")
class BuildPages(unittest.TestCase):
    def setUp(self):
        self.root = pathlib.Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, self.root)
        stub = self.root / "allure"
        stub.write_text(STUB, encoding="utf-8")
        stub.chmod(stub.stat().st_mode | stat.S_IEXEC)
        self.env = dict(os.environ, ALLURE_RUNNER=str(stub))
        self.env.pop("GITHUB_RUN_ID", None)

    def result(self, part, name):
        folder = self.root / "artifacts" / part / "device" / "Documents" / "allure-results"
        folder.mkdir(parents=True, exist_ok=True)
        (folder / name).write_text("{}", encoding="utf-8")

    def run_script(self, suite="phone"):
        return subprocess.run(
            [BASH, SCRIPT.as_posix(), suite, str(self.root / "artifacts"), str(self.root / "site"), str(self.root / "public")],
            capture_output=True, text=True, env=self.env)

    def test_the_results_of_every_part_go_into_one_report(self):
        self.result("emulator-test-results-core", "a-result.json")
        self.result("emulator-test-results-browser", "b-result.json")
        done = self.run_script()
        self.assertEqual(0, done.returncode, done.stderr)
        public = self.root / "public"
        self.assertEqual(["a-result.json", "b-result.json"], (public / "phone" / "input.txt").read_text().split())
        self.assertTrue((public / "index.html").is_file())
        self.assertTrue((public / ".nojekyll").is_file())

    def test_the_other_suite_stays_and_the_history_is_carried_over(self):
        site = self.root / "site"
        (site / "tv").mkdir(parents=True)
        (site / "tv" / "index.html").write_text("tv report", encoding="utf-8")
        (site / "phone" / "history").mkdir(parents=True)
        (site / "phone" / "history" / "history-trend.json").write_text("[1]", encoding="utf-8")
        (site / "phone" / "stale.txt").write_text("from the previous report", encoding="utf-8")
        (site / ".git").mkdir()
        self.result("emulator-test-results-core", "a-result.json")
        done = self.run_script()
        self.assertEqual(0, done.returncode, done.stderr)
        public = self.root / "public"
        self.assertEqual("tv report", (public / "tv" / "index.html").read_text())
        self.assertEqual("[1]", (public / "phone" / "history" / "history-trend.json").read_text())
        self.assertFalse((public / "phone" / "stale.txt").exists())
        self.assertFalse((public / ".git").exists())

    def test_the_run_is_named_in_the_report(self):
        self.result("emulator-tv-test-results", "a-result.json")
        self.env.update(GITHUB_RUN_ID="42", GITHUB_RUN_NUMBER="7", GITHUB_WORKFLOW="Emulator",
                        GITHUB_SERVER_URL="https://github.com", GITHUB_REPOSITORY="me/repo")
        done = self.run_script("tv")
        self.assertEqual(0, done.returncode, done.stderr)
        self.assertIn("executor.json", (self.root / "public" / "tv" / "input.txt").read_text())

    def test_no_results_is_an_error_and_nothing_is_written(self):
        (self.root / "artifacts").mkdir()
        done = self.run_script()
        self.assertEqual(1, done.returncode)
        self.assertIn("no Allure results", done.stderr)
        self.assertFalse((self.root / "public").exists())

    def test_an_unknown_suite_is_refused(self):
        self.assertEqual(2, self.run_script("tablet").returncode)


if __name__ == "__main__":
    unittest.main()
