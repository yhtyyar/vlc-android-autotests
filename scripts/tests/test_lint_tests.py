"""Unit tests of scripts/lint_tests.sh: every rule must be able to fail. Run: python3 -m unittest discover -s scripts/tests"""
import pathlib
import shutil
import subprocess
import tempfile
import unittest

SCRIPT = pathlib.Path(__file__).resolve().parent.parent / "lint_tests.sh"
# The full path: on Windows a bare "bash" is the launcher of WSL, whatever PATH says.
BASH = shutil.which("bash")

REFUSED = {
    "tests/Sleep.kt": ("Thread.sleep(500)", "sleep in tests"),
    "tests/ClockSleep.kt": ("SystemClock.sleep(500)", "sleep in tests"),
    "tests/UnitSleep.kt": ("TimeUnit.SECONDS.sleep(1)", "sleep in tests"),
    "tests/OnView.kt": ("onView(withId(R.id.play)).perform(click())", "raw onView"),
    "tests/Device.kt": ("device.uiDevice.pressBack()", "raw UiDevice"),
    "tests/Literal.kt": ('val tab = KView { withText("Tracks") }', "literal"),
    "screens/Literal.kt": ('val tab = KView { withText("Tracks") }', "literal"),
    "utils/Selector.kt": ('UiSelector().text("Video")', "literal"),
}
ACCEPTED = {
    "utils/SystemUi.kt": "device.uiDevice.pressBack()",
    "tests/tv/ATvTest.kt": "device.uiDevice.findObject(rows)",
    "tests/ATest.kt": "KView { withText(R.string.tracks) }",
    "tests/Time.kt": 'currentTime.notMatches { withText("0:00") }',
    "screens/AScreen.kt": "title.hasText(name)",
}


def lint(files: dict) -> subprocess.CompletedProcess:
    with tempfile.TemporaryDirectory() as root:
        for path, line in files.items():
            file = pathlib.Path(root, path)
            file.parent.mkdir(parents=True, exist_ok=True)
            file.write_text(line + "\n", encoding="utf-8")
        return subprocess.run([BASH, SCRIPT.as_posix(), pathlib.Path(root).as_posix()], capture_output=True, text=True)


@unittest.skipUnless(BASH, "needs bash")
class LintTest(unittest.TestCase):
    def test_every_bad_line_is_listed_and_every_rule_names_its_reason(self):
        result = lint({path: line for path, (line, _) in REFUSED.items()})
        self.assertEqual(result.returncode, 1)
        for path, (line, reason) in REFUSED.items():
            with self.subTest(path):
                self.assertIn(f"{path}:1:{line}", result.stdout)
                self.assertIn(reason, result.stdout + result.stderr)

    def test_good_code_is_accepted(self):
        result = lint(ACCEPTED)
        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)


if __name__ == "__main__":
    unittest.main()
