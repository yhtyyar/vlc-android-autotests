"""Unit tests of scripts/l10n_check.py: every check catches its defect and stays silent on a correct translation.

Run: python3 -m unittest discover -s scripts/tests
"""
import contextlib
import io
import json
import pathlib
import shutil
import sys
import tempfile
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1]))
import l10n_check  # noqa: E402


def string(text, key="s", attributes=""):
    return f'<string name="{key}"{attributes}>{text}</string>'


def plural(key="p", **forms):
    return f'<plurals name="{key}">' + "".join(
        f'<item quantity="{q}">{text}</item>' for q, text in forms.items()) + "</plurals>"


def array(key, *items):
    return f'<string-array name="{key}">' + "".join(f"<item>{i}</item>" for i in items) + "</string-array>"


class L10nTestCase(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.root = pathlib.Path(folder.name)
        self.res = self.root / "app" / "src" / "main" / "res"

    def write(self, folder, *entries):
        path = self.res / folder / "strings.xml"
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text("<resources>" + "\n".join(entries) + "</resources>", encoding="utf-8")

    def findings(self, english, translation, locale="ru"):
        """English and translated entries (strings of XML or one text) -> [Finding]"""
        shutil.rmtree(self.res, ignore_errors=True)
        for folder, entries in (("values", english), (f"values-{locale}", translation)):
            entries = [entries] if isinstance(entries, str) else entries
            self.write(folder, *(e if e.startswith(("<string", "<plurals")) else string(e) for e in entries))
        return l10n_check.check_module(self.res)[2]

    def codes(self, *args, **kwargs):
        return sorted({f.code for f in self.findings(*args, **kwargs)})

    def run_main(self, *args):
        out = io.StringIO()
        with contextlib.redirect_stdout(out), contextlib.redirect_stderr(out):
            try:
                code = l10n_check.main([str(self.res), *map(str, args)])
            except SystemExit as stop:
                code = stop.code
        return code, out.getvalue()


class AaptTextTest(unittest.TestCase):
    """Expected values were taken from `aapt2 compile` and `aapt2 dump apc` (build-tools 36.0.0)."""

    def test_same_as_aapt2(self):
        for raw, shown in (("  text  ", "text"), ("a   b", "a b"), ("a\n   b", "a b"), ('"  a   b  "', "  a   b  "),
                           ('say "hello  there" now', "say hello  there now"), (r"say \"hello\"", 'say "hello"'),
                           (r"\u0020x\u0020", " x "), (r"a\n  b", "a\n b"), (r"a\qb \- c", "aqb - c")):
            with self.subTest(raw=raw):
                self.assertEqual(l10n_check.aapt_text(raw)[0], shown)


class FormatTest(L10nTestCase):
    def test_correct(self):
        for en, tr in (("Delete %s?", "Удалить %s?"), ("%1$s of %2$d", "%2$d: %1$s"), ("%d%%", "%d %%"),
                       ("%1$.3f", "%1$.2f"), ("%d files", "%s файлов"), ("100% free", "100% бесплатно")):
            with self.subTest(en=en, tr=tr):
                self.assertEqual(self.codes(en, tr), [])

    def test_crash(self):
        for en, tr in (("Delete %s?", "Удалить %d?"), ("Delete %s?", "Удалить %1$s и %2$s?"), ("%s", "%1$ s"),
                       ("%d%%", "%d%"), ("Done %s", "Готово % s"), ("%s", "% с")):
            with self.subTest(en=en, tr=tr):
                self.assertEqual(self.codes(en, tr), ["format-crash"])

    def test_lost_value(self):
        self.assertEqual(self.codes("Enter this code: %s", "Код"), ["format-lost"])

    def test_placeholder_in_a_string_that_is_not_formatted(self):
        self.assertEqual(self.codes("Ready", "Готово %s"), ["format-literal"])
        self.assertEqual(self.codes("Playing at %sx", "Скорость %sx"), [])

    def test_digit_stuck_to_the_placeholder(self):
        self.assertEqual(self.codes("Enter this code: %s", "Введите код: 1%s"), ["stray-digit"])
        self.assertEqual(self.codes("v1%s", "в1%s"), [])


class PluralTest(L10nTestCase):
    EN = plural(one="1 album", other="%d albums")

    def test_correct(self):
        self.assertEqual(self.codes(self.EN, plural(one="%d альбом", few="%d альбома", many="%d альбомов",
                                                    other="%d альбома")), [])
        self.assertEqual(self.codes(self.EN, plural(one="1 Album", other="%d Alben"), "de"), [])
        self.assertEqual(self.codes(self.EN, plural(other="%d 枚"), "ja"), [])

    def test_form_without_the_number_is_used_for_21(self):
        found = self.findings(self.EN, plural(one="1 альбом", few="%d альбома", many="%d альбомов", other="%d"))
        self.assertEqual([(f.code, f.key) for f in found], [("plural-number", "p[one]")])
        self.assertIn("1, 21, 31, 41", found[0].message)

    def test_french_uses_one_for_zero(self):
        self.assertEqual(self.codes(self.EN, plural(one="1 album", other="%d albums"), "fr"), ["plural-zero"])

    def test_missing_forms(self):
        self.assertEqual(self.codes(self.EN, plural(one="%d альбом", other="%d альбомов")), ["plural-category"])
        self.assertEqual(self.codes(self.EN, plural(one="%d альбом")), ["plural-other"])

    def test_code_passes_other_arguments_for_one(self):
        """The two English forms cannot take the same arguments, so a language without 'one' crashes on quantity 1."""
        en = plural(one="1 of the items is in %s", other="%d of the items are in %s")
        self.assertEqual(self.codes(en, plural(other="%d × %s"), "ja"), ["format-crash"])
        self.assertEqual(self.codes(en, plural(one="1 × %s", other="%d × %s"), "de"), [])
        self.assertEqual(self.codes(en, plural(one="1 × %s", other="%s × %d"), "hi"), ["format-crash"])

    def test_english_forms_with_the_plural_rule_of_the_device(self):
        found = self.findings([self.EN, string("Play", "play")], string("Играть", "play"))
        self.assertEqual([(f.code, f.key) for f in found], [("plural-number", "p[one]")])
        self.assertIn("no translation", found[0].message)

    def test_every_rule_covers_every_number(self):
        for locale, rule in l10n_check.PLURAL_RULES.items():
            self.assertLessEqual({rule(n) for n in l10n_check.QUANTITIES},
                                 {"zero", "one", "two", "few", "many", "other"}, locale)

    def test_unknown_language_is_not_guessed(self):
        self.assertEqual(self.codes(self.EN, plural(one="1 album", other="%d album"), "tt"), [])


class ArrayTest(L10nTestCase):
    def test_length(self):
        en = array("mode_entries", "Low", "High")
        self.assertEqual(self.codes(en, array("mode_entries", "Низкий")), ["array-length"])
        self.assertEqual(self.codes(en, array("mode_entries", "Низкий", "Высокий")), [])

    def test_entries_against_values(self):
        for suffix in ("_entries", "_list", ""):
            en = [array("mode" + suffix, "Low", "High"), array("mode_values", "0", "1", "2")]
            with self.subTest(suffix=suffix):
                self.assertEqual([(f.code, f.locale) for f in self.findings(en, [])], [("array-length", "en")])

    def test_two_options_with_one_name(self):
        en = [string("Low", "low"), string("Lowest", "lowest"), array("q", "@string/low", "@string/lowest")]
        self.assertEqual(self.codes(en, [string("Низкое", "low"), string("низкое", "lowest")]), ["array-duplicate"])
        self.assertEqual(self.codes(en, [string("Низкое", "low"), string("Самое низкое", "lowest")]), [])


class TextTest(L10nTestCase):
    def test_correct(self):
        for en, tr in (("Say \\\"hi\\\"", "Скажи «привет»"), ("a\\nb", "а\\nб"), ("Don\\'t", '"Don\'t"'),
                       ("Search…", "Поиск..."), ("Read/unread", "Прочитано/непрочитано"), ("Done.", "Готово"),
                       ("Up to 60000 ms", "До 60 000 мс"), ("Hz %d ", "Гц %d"), ("Play %s now", "%sი"), ("%1$s or %2$s", "%2$s%1$s")):
            with self.subTest(en=en, tr=tr):
                self.assertEqual(self.codes(en, tr), [])

    def test_defects(self):
        for code, en, tr in (("apostrophe", "It is", "It's"), ("quote-eaten", "File \\\"%s\\\" lost", 'Файл "%s" пропал'),
                             ("stray-escape", "a\\nb\\nc", "а\\nб/nв"), ("stray-escape", "a", "а \\\\n"),
                             ("empty", "Play", " "), ("markup", "<b>Play</b> it", "Играть"),
                             ("markup", "&lt;b>Play&lt;/b> it", "Играть"), ("newline", "Codec: %s\\n", "Кодек: %s"),
                             ("newline-inside", "One\\nTwo", "Раз, два"), ("edge-space", "by", "\\u0020от"),
                             ("double-space", "a b", '"а  б"'), ("glued", "%d movies", "%dфильма"),
                             ("glued", "Ends at: %s", "До:%s"), ("glued", "Play %s", "Играть%s"),
                             ("mixed-script", "Seconds", "\u0063екунды"), ("number-lost", "At least 15 min", "Недолго"),
                             ("punctuation", "Sure?", "Точно"), ("identical", "Source code", "Source code"),
                             ("length", "Clear log", "Очистить журнал событий приложения")):
            with self.subTest(code=code, en=en):
                self.assertEqual(self.codes(en, tr), [code])

    def test_names_are_not_untranslated(self):
        for name in ("Android Auto", "MIDI SoundFont", "OK", "%d x"):
            self.assertEqual(self.codes(name, name), [], name)

    def test_extra_key(self):
        self.assertEqual(self.codes(string("A", "a"), [string("А", "a"), string("Б", "b")]), ["extra-key"])


class ModuleTest(L10nTestCase):
    def test_coverage_counts_only_translatable(self):
        self.write("values", string("Play", "a"), string("Stop", "b"), string("VLC", "c", ' translatable="false"'),
                   array("v", "0", "1"))
        self.write("values-ru", string("Играть", "a"))
        self.write("values-land", '<dimen name="x">1dp</dimen>')
        module, coverage, _, missing = l10n_check.check_module(self.res)
        self.assertEqual((module, list(coverage)), ("app", ["ru"]))
        self.assertEqual((coverage["ru"]["translated"], coverage["ru"]["total"]), (1, 2))
        self.assertEqual(missing, {"ru": ["b"]})

    def test_two_folders_of_one_language(self):
        self.write("values", string("Play", "a"))
        self.write("values-in", string("Putar", "a"))
        self.write("values-id", string("Mainkan", "a"))
        self.assertEqual([f.code for f in l10n_check.check_module(self.res)[2]], ["alias-folder"])
        self.write("values-id", string("Putar", "a"))
        self.assertEqual(l10n_check.check_module(self.res)[2], [])

    def test_linked_folder_is_read_once(self):
        """values-iw is a link to values-he upstream."""
        self.write("values", string("Play", "a"))
        self.write("values-he", string("נגן", "a"))
        try:
            (self.res / "values-iw").symlink_to("values-he", target_is_directory=True)
        except OSError:
            self.skipTest("no permission to create links")
        self.assertEqual(list(l10n_check.check_module(self.res)[1]), ["he"])


class CommandLineTest(L10nTestCase):
    def setUp(self):
        super().setUp()
        self.write("values", string("Delete %s", "a"), string("%d files", "b"))
        self.write("values-ru", string("Удалить %d", "a"), string("%dфайлов", "b"))
        self.baseline = self.root / "baseline.json"

    def test_exit_codes_and_baseline(self):
        self.assertEqual(self.run_main()[0], 1)
        self.assertEqual(self.run_main("--baseline", self.baseline, "--update-baseline")[0], 0)
        self.assertEqual(json.loads(self.baseline.read_text(encoding="utf-8")),
                         {"known": ["app/ru/a/format-crash", "app/ru/b/glued"]})
        self.assertEqual(self.run_main("--baseline", self.baseline, "--strict")[0], 0)

        self.write("values-ru", string("Удалить %d", "a"), string("%", "b"))
        code, out = self.run_main("--baseline", self.baseline)
        self.assertEqual(code, 1)
        self.assertIn("NEW error: app values-ru/strings.xml:2 b [format-crash]", out)
        self.assertIn("new since the baseline: 1 errors, 0 warnings; 1 baseline entries are fixed", out)

    def test_strict_fails_on_a_warning(self):
        self.write("values-ru", string("%dфайлов", "b"))
        self.assertEqual(self.run_main()[0], 0)
        self.assertEqual(self.run_main("--strict")[0], 1)

    def test_reports(self):
        self.run_main("--json", self.root / "o.json", "--markdown", self.root / "o.md")
        report = json.loads((self.root / "o.json").read_text(encoding="utf-8"))
        self.assertEqual([f["id"] for f in report["findings"]], ["app/ru/a/format-crash", "app/ru/b/glued"])
        self.assertEqual(report["coverage"]["app"]["ru"]["percent"], 100.0)
        self.assertIn("| error | format-crash | app values-ru/strings.xml:1 | `a` |",
                      (self.root / "o.md").read_text(encoding="utf-8"))

    def test_bad_arguments(self):
        self.assertEqual(self.run_main("--locale", "xx")[0], 2)
        self.assertEqual(self.run_main("--update-baseline")[0], 2)
        self.assertEqual(self.run_main(self.root)[0], 2)


if __name__ == "__main__":
    unittest.main()
