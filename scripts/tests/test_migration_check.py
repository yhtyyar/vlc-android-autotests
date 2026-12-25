"""Unit tests of scripts/migration_check.py. Run: python3 -m unittest discover -s scripts/tests"""
import pathlib
import sys
import tempfile
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent.parent))
import migration_check  # noqa: E402

UPSTREAM = '''
class PlaylistUITest : BaseUITest() {
    @Test
    fun empty() { }

    @Test
    @SdkSuppress(maxSdkVersion = Build.VERSION_CODES.O)
    fun old() { }

    // @Test
    // fun off() { }

    /* @Test
    fun offAsWell() { } */
}
'''
GOOD = '''**2 tests**: 1 ported, 0 merged, 1 not ported, 0 deferred.

| Upstream test | Baseline | Status | Kaspresso | What is different |
|---|---|---|---|---|
| `PlaylistUITest.empty` | passed | ported | TC-020.1 | the text |
| `PlaylistUITest.old` | not run | not ported |  | hidden on Android 11 |
'''
NAMES = ["PlaylistUITest.empty", "PlaylistUITest.old"]


def errors(document, upstream=NAMES):
    return migration_check.check(document, upstream, {"TC-020.1"})


class UpstreamTests(unittest.TestCase):
    def test_annotations_between_and_comments(self):
        with tempfile.TemporaryDirectory() as folder:
            (pathlib.Path(folder) / "PlaylistUITest.kt").write_text(UPSTREAM, encoding="utf-8")
            self.assertEqual(NAMES, migration_check.upstream_tests(folder))


class Check(unittest.TestCase):
    def test_a_complete_table(self):
        self.assertEqual([], errors(GOOD))

    def test_a_test_that_is_new_in_upstream(self):
        self.assertEqual(["PlaylistUITest.added: no row"], errors(GOOD, NAMES + ["PlaylistUITest.added"]))

    def test_a_test_that_is_gone_from_upstream(self):
        self.assertEqual(["PlaylistUITest.old: there is no such test in upstream"], errors(GOOD, NAMES[:1]))

    def test_two_rows_for_one_test(self):
        row = GOOD.splitlines()[4]
        found = errors(GOOD + row + "\n")
        self.assertIn("PlaylistUITest.empty: 2 rows", found)

    def test_a_test_case_that_does_not_exist(self):
        self.assertEqual(["PlaylistUITest.empty: there is no test case TC-999"], errors(GOOD.replace("TC-020.1", "TC-999")))

    def test_covered_by_nothing(self):
        self.assertEqual(["PlaylistUITest.empty: ported, but no test case is named"], errors(GOOD.replace("TC-020.1", "")))

    def test_no_reason(self):
        self.assertEqual(["PlaylistUITest.old: the last column is empty"], errors(GOOD.replace("hidden on Android 11", "")))

    def test_an_unknown_status_and_the_totals(self):
        found = errors(GOOD.replace("| not ported |", "| skipped |"))
        self.assertIn("PlaylistUITest.old: unknown status 'skipped'", found)
        self.assertEqual(2, len(found))

    def test_totals_that_differ_from_the_rows(self):
        self.assertEqual(1, len(errors(GOOD.replace("**2 tests**", "**3 tests**"))))


if __name__ == "__main__":
    unittest.main()
