"""Unit tests of scripts/test_catalog.py. Run: python3 -m unittest discover -s scripts/tests"""
import pathlib
import sys
import tempfile
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent.parent))
import test_catalog  # noqa: E402

PHONE = '''package org.videolan.vlc.kaspresso.tests

@Epic("VLC Android")
@Feature("Audio playback")
class AudioTest : KaspressoUITest() {

    @Test
    @Story("Start")
    @Severity(SeverityLevel.CRITICAL)
    @Description("TC-004.2: Pause keeps the position | and the title")
    fun pause() = playerTest {
        step("Pause") { }
    }

    @Test
    @Story("Start")
    @Severity(SeverityLevel.BLOCKER)
    @Description(
        "TC-004.1: a tapped track (the first one) plays, " +
            "and the player says \\"playing\\"."
    )
    @Smoke
    fun starts() = playerTest { }

    @Test
    @Story("Next")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-004.10: Next goes to the next track")
    fun next() = everyTrack(Section.MAIN)
}
'''
TV = '''package org.videolan.vlc.kaspresso.tests.tv

@Feature("Android TV")
class TvTest : TvUITest() {

    @Test
    @Severity(SeverityLevel.MINOR)
    @Description("TC-101: the first card has the focus")
    fun focus() = run { }
}
'''


def read(files):
    with tempfile.TemporaryDirectory() as root:
        for path, text in files.items():
            file = pathlib.Path(root, path)
            file.parent.mkdir(parents=True, exist_ok=True)
            file.write_text(text, encoding="utf-8")
        return test_catalog.read_tests(pathlib.Path(root))


class ReadTests(unittest.TestCase):
    def setUp(self):
        self.tests, self.errors = read({"AudioTest.kt": PHONE, "tv/TvTest.kt": TV})

    def test_every_test_is_read_in_the_order_of_its_id(self):
        self.assertEqual([], self.errors)
        self.assertEqual(["TC-004.1", "TC-004.2", "TC-004.10", "TC-101"], [t["id"] for t in self.tests])

    def test_each_test_keeps_its_own_annotations(self):
        by_id = {t["id"]: t for t in self.tests}
        self.assertEqual("AudioTest.pause", by_id["TC-004.2"]["test"])
        self.assertEqual("Critical", by_id["TC-004.2"]["priority"])
        self.assertEqual("Normal", by_id["TC-004.10"]["priority"])
        self.assertEqual("AudioTest.next", by_id["TC-004.10"]["test"])

    def test_a_description_split_over_lines_is_joined_and_unescaped(self):
        first = self.tests[0]
        self.assertEqual('a tapped track (the first one) plays, and the player says "playing".', first["text"])

    def test_feature_smoke_and_tv_are_read(self):
        by_id = {t["id"]: t for t in self.tests}
        self.assertEqual("Audio playback", by_id["TC-004.1"]["feature"])
        self.assertTrue(by_id["TC-004.1"]["smoke"])
        self.assertFalse(by_id["TC-004.2"]["smoke"])
        self.assertTrue(by_id["TC-101"]["tv"])
        self.assertFalse(by_id["TC-004.1"]["tv"])
        self.assertEqual("**4 tests**: 3 for the phone, 1 for Android TV. 1 of them are the smoke set.",
                         test_catalog.totals(self.tests))

    def test_the_perf_suite_is_named_apart(self):
        tests = [dict(t, perf=t["id"] == "TC-004.2") for t in self.tests]
        self.assertIn("2 for the phone, 1 for Android TV, 1 that measure resources.", test_catalog.totals(tests))


class Errors(unittest.TestCase):
    def test_a_test_without_a_tc_id_is_an_error(self):
        _, errors = read({"A.kt": PHONE.replace("TC-004.2: Pause", "Pause")})
        self.assertEqual(1, len(errors))
        self.assertIn("AudioTest.pause has no @Description that starts with a TC id", errors[0])

    def test_a_test_without_a_description_is_an_error(self):
        text = PHONE.replace('    @Description("TC-004.10: Next goes to the next track")\n', "")
        _, errors = read({"A.kt": text})
        self.assertIn("AudioTest.next", errors[0])

    def test_a_test_without_a_severity_is_an_error(self):
        _, errors = read({"A.kt": PHONE.replace("    @Severity(SeverityLevel.NORMAL)\n", "")})
        self.assertIn("AudioTest.next has no @Severity", errors[0])

    def test_an_id_used_twice_is_an_error(self):
        _, errors = read({"A.kt": PHONE.replace("TC-004.10", "TC-004.2")})
        self.assertEqual(["TC-004.2 is used twice: AudioTest.pause and AudioTest.next"], errors)


class Render(unittest.TestCase):
    def setUp(self):
        self.tests, _ = read({"AudioTest.kt": PHONE, "tv/TvTest.kt": TV})

    def test_the_catalog_has_a_row_for_every_test_and_escapes_the_table_bar(self):
        catalog = test_catalog.render_catalog(self.tests)
        self.assertIn("**4 tests**: 3 for the phone, 1 for Android TV. 1 of them are the smoke set.", catalog)
        self.assertEqual(4, catalog.count("\n| TC-"))
        self.assertIn("| TC-004.2 | `AudioTest.pause` | Critical |  | Pause keeps the position \\| and the title |", catalog)
        self.assertIn("| TC-004.1 | `AudioTest.starts` | Blocker | yes |", catalog)

    def test_the_readme_block_counts_tests_by_area(self):
        block = test_catalog.render_readme_block(self.tests)
        self.assertIn("| Audio playback | 3 | TC-004 |", block)
        self.assertIn("| Android TV | 1 | TC-101 |", block)

    def test_only_the_block_between_the_markers_is_replaced(self):
        readme = f"before\n{test_catalog.START}\nold\n{test_catalog.END}\nafter\n"
        self.assertEqual(f"before\n{test_catalog.START}\nnew\n{test_catalog.END}\nafter\n",
                         test_catalog.replace_block(readme, f"{test_catalog.START}\nnew\n{test_catalog.END}"))
        self.assertIsNone(test_catalog.replace_block("no markers", "block"))

    def test_the_documents_of_the_repository_match_its_tests(self):
        self.assertEqual(0, test_catalog.main(["--check"]))


if __name__ == "__main__":
    unittest.main()
