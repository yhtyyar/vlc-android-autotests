#!/usr/bin/env python3
"""Checks Android string translations against the English source (values/ against every values-<lang>/).

Usage:
  scripts/l10n_check.py <res dir>... [--locale ru]... [--json out.json] [--markdown out.md]
                        [--baseline known.json [--update-baseline]] [--strict]

Strings are compared the way the device sees them: after aapt2 has eaten quotes and whitespace, with the plural
category ICU picks for the language, and with the arguments java.util.Formatter would get from the code.

Exit code: 0 - no new errors, 1 - new errors (with --strict also new warnings), 2 - bad arguments.
What every check means is in docs/LOCALIZATION.md.
"""
import argparse
import json
import pathlib
import re
import sys
import unicodedata
import xml.etree.ElementTree as ET
from collections import Counter, defaultdict
from dataclasses import asdict, dataclass

SEVERITIES = ("error", "warning", "info")
CHECKS = {
    # code: (severity, what the user gets)
    "format-crash": ("error", "java.util.Formatter throws when the string is shown"),
    "format-lost": ("warning", "a value the English text shows is not shown"),
    "format-literal": ("warning", "the string is not formatted, so the user sees the raw placeholder"),
    "plural-number": ("error", "a plural form without the number is also used for other numbers"),
    "plural-zero": ("warning", "a plural form without the number is also used for 0, if the app shows 0"),
    "plural-other": ("error", "no form for some numbers and no 'other': Resources.NotFoundException"),
    "plural-category": ("warning", "a form the language needs is missing, 'other' is shown instead"),
    "array-length": ("error", "entries and values do not match: wrong choice or a crash"),
    "array-duplicate": ("warning", "two options of one list have the same name"),
    "apostrophe": ("error", "unescaped apostrophe, aapt2 stops the build"),
    "quote-eaten": ("warning", "unescaped quotes are removed by aapt2"),
    "stray-escape": ("warning", "a broken escape is shown as text"),
    "markup": ("warning", "HTML tags differ from the English text"),
    "empty": ("error", "the translation is empty: a blank label, not the English text"),
    "stray-digit": ("error", "a digit stuck to the placeholder: the user sees another value"),
    "number-lost": ("warning", "a number of the English text (a limit, a duration) is missing"),
    "mixed-script": ("warning", "Latin look-alikes inside a Cyrillic word: search and TalkBack miss the word"),
    "alias-folder": ("warning", "two folders of one language with different content, a device reads only one"),
    "glued": ("warning", "no space between the word and the value"),
    "newline": ("warning", "a line break at the start or the end is lost or added: lines run together"),
    "newline-inside": ("info", "a text of several lines became one line"),
    "edge-space": ("info", "a visible space at the start or the end differs from the English text"),
    "double-space": ("info", "a visible double space"),
    "extra-key": ("info", "the key does not exist in English: a dead translation"),
    "identical": ("info", "the same text as in English, probably not translated"),
    "punctuation": ("info", "the text ends with another punctuation mark"),
    "length": ("info", "much longer than the English label, may be cut off"),
}


# --- Plural rules -----------------------------------------------------------------------------------------------------
# CLDR cardinal rules for whole numbers, compared with ICU 77 for 0..1000. "pt" is Portugal (0 is "other" there, "one" in
# Brazil). "many" of es/fr/it/pt/ca exists only for whole millions and is left out on purpose. A language that is not
# here (Corsican, Tatar, Tamazight: ICU has no rule for them) is not checked for plural forms.

def _only_other(n):
    return "other"


def _one(n):
    return "one" if n == 1 else "other"


def _zero_or_one(n):
    return "one" if n < 2 else "other"


def _ends_with_1(n):
    return "one" if n % 10 == 1 and n % 100 != 11 else "other"


def _east_slavic(n, rest="many"):
    if n % 10 == 1 and n % 100 != 11:
        return "one"
    return "few" if n % 10 in (2, 3, 4) and n % 100 not in (12, 13, 14) else rest


def _south_slavic(n):
    return _east_slavic(n, "other")


def _polish(n):
    return "one" if n == 1 else "many" if n % 10 == 1 else _east_slavic(n)


def _czech(n):
    return "one" if n == 1 else "few" if n in (2, 3, 4) else "other"


def _lithuanian(n):
    if n % 10 == 0 or 11 <= n % 100 <= 19:
        return "other"
    return "one" if n % 10 == 1 else "few"


def _latvian(n):
    if n % 10 == 0 or 11 <= n % 100 <= 19:
        return "zero"
    return "one" if n % 10 == 1 else "other"


def _slovenian(n):
    return {1: "one", 2: "two", 3: "few", 4: "few"}.get(n % 100, "other")


def _romanian(n):
    return "one" if n == 1 else "few" if n == 0 or 1 <= n % 100 <= 19 else "other"


def _one_two(n):
    return {1: "one", 2: "two"}.get(n, "other")


def _arabic(n):
    if n < 3:
        return ("zero", "one", "two")[n]
    return "few" if 3 <= n % 100 <= 10 else "many" if n % 100 >= 11 else "other"


def _welsh(n):
    return {0: "zero", 1: "one", 2: "two", 3: "few", 6: "many"}.get(n, "other")


def _breton(n):
    tens, ones = n % 100 // 10, n % 10
    if ones in (1, 2) and tens not in (1, 7, 9):
        return ("one", "two")[ones - 1]
    return "few" if ones in (3, 4, 9) and tens not in (1, 7, 9) else "other"


def _irish(n):
    if n in (1, 2):
        return ("one", "two")[n - 1]
    return "few" if 3 <= n <= 6 else "many" if 7 <= n <= 10 else "other"


PLURAL_RULES = {lang: rule for langs, rule in (
    ("id in ja km ko lo ms my th vi zh", _only_other),
    ("af ast bg ca da de el en es et eu fi fo gl hu it ka ku ml mr nb ne nl nn pt sc sq sv sw ta te tr ur uz", _one),
    ("am bn fa fr gu hi hy kab kn pa pt-rBR wa", _zero_or_one),
    ("is mk", _ends_with_1),
    ("be ru uk", _east_slavic),
    ("bs hr sr", _south_slavic),
    ("pl", _polish), ("cs sk", _czech), ("lt", _lithuanian), ("lv", _latvian), ("sl", _slovenian),
    ("ro", _romanian), ("he iw sat", _one_two), ("ar", _arabic), ("cy", _welsh), ("ga", _irish), ("br", _breton),
) for lang in langs.split()}
QUANTITIES = range(0, 1001)


def plural_rule(locale):
    return PLURAL_RULES.get(locale) or PLURAL_RULES.get(language(locale))


# --- Reading resources ------------------------------------------------------------------------------------------------

@dataclass
class Text:
    """One string: raw is the XML text, shown is what aapt2 packs into the APK."""
    raw: str
    tags: tuple = ()

    def __post_init__(self):
        self.shown, self.bare_apostrophe, self.bare_quotes = aapt_text(self.raw)
        self.ref = self.raw.strip()[len("@string/"):] if self.raw.strip().startswith("@string/") else None


@dataclass
class Entry:
    """A <string>, <plurals> or <string-array>. forms: {"": Text}, {"one": Text, ...} or {0: Text, ...}"""
    kind: str
    key: str
    forms: dict
    translatable: bool
    line: int
    file: str


@dataclass(frozen=True)
class Finding:
    code: str
    module: str
    locale: str
    key: str
    message: str
    english: str = ""
    translation: str = ""
    where: str = ""

    @property
    def severity(self):
        return CHECKS[self.code][0]

    @property
    def id(self):
        """Stable between runs and between machines: this is what the baseline stores."""
        return f"{self.module}/{self.locale}/{self.key}/{self.code}"


SOFT_SPACE = "\ue000"  # whitespace aapt2 may collapse and trim, unlike \n, \u0020 or a quoted space


def aapt_text(raw):
    """Applies aapt2's rules: returns (text, has unescaped apostrophe, has unescaped quotes inside the text)."""
    out, quoted, apostrophe, quotes, i = [], False, False, [], 0
    while i < len(raw):
        ch = raw[i]
        if ch == "\\" and i + 1 < len(raw):
            i += 1
            code = raw[i + 1:i + 5]
            if raw[i] == "u" and re.fullmatch(r"[0-9a-fA-F]{4}", code):
                out.append(chr(int(code, 16)))
                i += 4
            else:
                out.append({"n": "\n", "t": "\t"}.get(raw[i], raw[i]))
        elif ch == '"':
            quoted = not quoted
            quotes.append(i)
        elif ch in " \t\r\n" and not quoted:
            if not out or out[-1] != SOFT_SPACE:
                out.append(SOFT_SPACE)
        elif ch != "\\":
            apostrophe |= ch == "'" and not quoted
            out.append(ch)
        i += 1
    text = "".join(out).strip(SOFT_SPACE).replace(SOFT_SPACE, " ")
    stripped = raw.strip()
    wrapped = len(quotes) == 2 and stripped.startswith('"') and stripped.endswith('"')
    return text, apostrophe, bool(quotes) and not wrapped


def make_text(element):
    return Text("".join(element.itertext()), tuple(sorted(e.tag for e in element.iter() if e is not element)))


def read_folder(folder):
    """{(kind, key): Entry} of all resource files in one values folder."""
    entries = {}
    for path in sorted(folder.glob("*.xml")):
        source = path.read_text(encoding="utf-8")
        lines = {(m[1], m[2]): source.count("\n", 0, m.start()) + 1
                 for m in re.finditer(r'<(string-array|string|plurals)\b[^>]*?\bname="([^"]+)"', source)}
        for element in ET.fromstring(source.encode("utf-8")):
            if element.tag not in ("string", "plurals", "string-array"):
                continue
            if element.tag == "string":
                forms = {"": make_text(element)}
            elif element.tag == "plurals":
                forms = {item.get("quantity"): make_text(item) for item in element.iter("item")}
            else:
                forms = dict(enumerate(make_text(item) for item in element.iter("item")))
            key = element.get("name")
            entries[element.tag, key] = Entry(element.tag, key, forms, element.get("translatable") != "false",
                                              lines.get((element.tag, key), 0), path.name)
    return entries


LOCALE_FOLDER = re.compile(r"values-((?!car$)[a-z]{2,3}(?:-r[A-Z]{2})?|b\+[A-Za-z0-9+]+)$")


def read_module(res_dir):
    """(English entries, {locale: entries}). A folder that is a link to another one (values-iw -> values-he) is
    read once; git on Windows checks such a link out as a file, so it is skipped there as well."""
    folders = {p.resolve() for p in res_dir.glob("values-*") if p.is_dir()}
    locales = {}
    for folder in sorted(folders):
        match = LOCALE_FOLDER.match(folder.name)
        entries = read_folder(folder) if match else {}
        if entries:
            locales[match[1]] = entries
    return read_folder(res_dir / "values"), locales


def language(locale):
    return re.split(r"[-+]", locale.removeprefix("b+"))[0]


def module_name(res_dir):
    """application/resources/src/main/res -> resources: the same on every machine."""
    return next((p for p in reversed(res_dir.resolve().parts) if p not in ("res", "main", "src")), "res")


# --- java.util.Formatter ----------------------------------------------------------------------------------------------

SPEC = re.compile(r"%(?:(\d+)\$)?([-#+ 0,(]*)(\d+)?(\.\d+)?([a-zA-Z%])")
PLACEHOLDER = re.compile(r"%(?:\d+\$)?[-#+0,(]*\d*(?:\.\d+)?[sSdfxXc]")
FAMILY = {**dict.fromkeys("sSbBhH", "s"), **dict.fromkeys("doxX", "d"), **dict.fromkeys("eEfgGaA", "f"),
          **dict.fromkeys("cC", "c")}


def parse_format(text):
    """({argument index: type}, problem). A problem means Formatter throws whatever the arguments are."""
    args, ordinary, i = {}, 0, 0
    while (i := text.find("%", i)) >= 0:
        match = SPEC.match(text, i)
        if not match:
            return args, "a lone % is not a valid placeholder"
        index, flags, _, precision, conversion = match.groups()
        i = match.end()
        if conversion in "%n":
            continue
        family = FAMILY.get(conversion)
        if not family or index == "0":
            return args, f"{match[0]} is not a valid placeholder"
        if (family == "s" and set(flags) - {"-", "#"}) or (family == "d" and precision):
            return args, f"{match[0]} is not a valid placeholder"
        if index is None:
            ordinary += 1
        position = int(index or ordinary)
        if args.get(position, "s") == "s":  # the strictest use of the argument wins
            args[position] = family
    return args, None


def format_problem(text, given):
    """Why Formatter throws for this text when the code passes the arguments of the English one, or None."""
    args, problem = parse_format(text)
    if problem:
        return problem
    for index, family in sorted(args.items()):
        if index not in given:
            return f"argument {index} is not passed by the code"
        if family not in ("s", given[index]):
            return f"argument {index} is %{given[index]} in English and %{family} here"
    return None


# --- Checks -----------------------------------------------------------------------------------------------------------

END_MARKS = {"…": "…", "...": "…", ":": ":", "：": ":", ".": ".", "。": ".", "।": ".", "۔": ".", "։": ".", "។": ".",
             "?": "?", "؟": "?", "？": "?", "!": "!", "！": "!"}
NO_SPACE_SCRIPTS = ("CJK", "HIRAGANA", "KATAKANA", "HANGUL", "THAI", "LAO", "KHMER", "MYANMAR")
HTML_TAG = re.compile(r"</?(?:b|i|u|br|a|font|small|big|p|ul|li)\b[^>]*>", re.IGNORECASE)
WORD = re.compile(r"[^\W\d_]+")
LOOKALIKES = set("ABCEHIJKMOPSTXYaceijopsxy")  # Latin letters that look the same in Cyrillic


def end_mark(text, locale):
    text = text.rstrip().rstrip("\"'”»)")
    if language(locale) == "el" and text.endswith((";", "\u037e")):
        return "?"
    return next((mark for end, mark in END_MARKS.items() if text.endswith(end)), "")


def script(char):
    return unicodedata.name(char, "").split(" ")[0]


def glued_placeholder(en, tr):
    """"%dвидео" or "на:%s" where English has a space. Suffixes ("%s-ის", "%sga") are normal, so after the
    placeholder only %d is checked; an Arabic or Hebrew one-letter word is written together with the next one."""
    after = re.search(r"%(?:\d+\$)?d([^\W\d_])", tr)
    if after and re.search(r"%(?:\d+\$)?d ", en) and script(after[1]) not in NO_SPACE_SCRIPTS:
        return after[0]
    en, before = PLACEHOLDER.sub("%", en), re.search(r"([^\W\d_]+):?%", PLACEHOLDER.sub("%", tr))
    if before and re.search(r"\w:? %", en) and not re.search(r"\w:?%", en):
        kind = script(before[1][-1])
        if kind not in NO_SPACE_SCRIPTS and (len(before[1]) > 1 or kind not in ("ARABIC", "HEBREW")):
            return before[0]
    return None


def ascii_digits(text):
    """Arabic, Persian, Devanagari... digits as 0-9."""
    return "".join(str(unicodedata.digit(c, c)) for c in text)


def check_text(en, tr, locale):
    """Checks that need only one English text and its translation. Yields (code, message)."""
    if en.shown.strip() and not tr.shown.strip():
        yield "empty", "empty translation"
        return
    if tr.bare_apostrophe:
        yield "apostrophe", "unescaped apostrophe"
    if tr.bare_quotes and not en.bare_quotes:
        yield "quote-eaten", "unescaped quotes disappear, use \\\""
    if tr.shown.count("\\") > en.shown.count("\\") or (
            "/n" in tr.shown and tr.shown.count("\n") < en.shown.count("\n")):
        yield "stray-escape", "a broken \\n or a visible backslash"
    en_tags = Counter(en.tags) + Counter(t.lower() for t in HTML_TAG.findall(en.shown))
    tr_tags = Counter(tr.tags) + Counter(t.lower() for t in HTML_TAG.findall(tr.shown))
    if en_tags != tr_tags:
        yield "markup", f"tags {sorted(en_tags)} became {sorted(tr_tags)}"

    for side, strip in (("start", str.lstrip), ("end", str.rstrip)):
        edges = [t[:len(t) - len(strip(t))] if side == "start" else t[len(strip(t)):] for t in (en.shown, tr.shown)]
        if ("\n" in edges[0]) != ("\n" in edges[1]):
            yield "newline", f"line break at the {side} " + ("lost" if "\n" in edges[0] else "added")
        elif bool(edges[0]) != bool(edges[1]):
            yield "edge-space", f"space at the {side} " + ("lost" if edges[0] else "added")
    if "\n" in en.shown.strip() and "\n" not in tr.shown.strip():
        yield "newline-inside", "no line breaks inside the text any more"
    if re.search(r"\S  +\S", tr.shown) and not re.search(r"\S  +\S", en.shown):
        yield "double-space", "double space"
    glued = glued_placeholder(en.shown, tr.shown)
    if glued:
        yield "glued", f"no space in “{glued}”"
    for word in WORD.findall(PLACEHOLDER.sub(" ", tr.shown)):
        latin = {c for c in word if script(c) == "LATIN"}
        if latin and latin <= LOOKALIKES and any(script(c) == "CYRILLIC" for c in word):
            yield "mixed-script", f"Latin {', '.join(sorted(latin))} in “{word}”"
            break
    marks = end_mark(en.shown, "en"), end_mark(tr.shown, locale)
    # A full stop alone is a matter of style, and Thai, Lao, Khmer and Burmese do without question marks
    if marks[0] != marks[1] and set(marks) != {"", "."} and language(locale) not in ("km", "lo", "my", "th"):
        yield "punctuation", f"ends with “{marks[1]}”, English with “{marks[0]}”"


def check_string(en, tr, locale):
    """All checks of a <string>. Yields (code, message)."""
    yield from check_text(en, tr, locale)
    # "100% free" also looks like a placeholder to Formatter, but nobody formats such a string
    given, english_problem = parse_format(en.shown) if PLACEHOLDER.search(en.shown) else ({}, None)
    if given and not english_problem:
        problem = format_problem(tr.shown, given)
        if problem:
            yield "format-crash", problem
        lost = sorted(set(given) - set(parse_format(tr.shown)[0]))
        if lost and not problem:
            yield "format-lost", "argument " + ", ".join(map(str, lost)) + " is not shown"
    elif PLACEHOLDER.search(tr.shown) or ("%%" in tr.shown and "%%" not in en.shown):
        yield "format-literal", "the English text has no arguments"
    stray = re.search(r"\d%(?:\d+\$)?[sd]", ascii_digits(tr.shown))
    if stray and given and not re.search(r"\d%(?:\d+\$)?[sd]", en.shown):
        yield "stray-digit", f"“{stray[0]}”"
    digits = re.sub(r"(?<=\d)[\s.,’'](?=\d{3})", "", ascii_digits(tr.shown))
    lost = [n for n in re.findall(r"\d{2,}", SPEC.sub(" ", en.shown)) if n not in digits]
    if lost:
        yield "number-lost", "missing: " + ", ".join(lost)

    if language(locale) == "en":
        return
    # Names ("Android Auto", "MIDI SoundFont") have no ordinary word in lower case
    words = WORD.findall(PLACEHOLDER.sub(" ", en.shown))
    if en.shown == tr.shown and len(words) > 1 and any(w.islower() and len(w) > 3 for w in words):
        yield "identical", "same text as in English"
    if len(en.shown) <= 20 and len(tr.shown) >= max(2.5 * len(en.shown), 25):
        yield "length", f"{len(en.shown)} characters became {len(tr.shown)}"


def check_plural(en_forms, tr_forms, locale):
    """Plays every quantity the way Resources.getQuantityString() does. Yields (code, message, form)."""
    rule = plural_rule(locale)
    if not rule or "other" not in en_forms:
        return
    one = parse_format(en_forms.get("one", en_forms["other"]).shown)[0]
    other = parse_format(en_forms["other"].shown)[0]
    # The code normally passes the same arguments for every quantity. When the two English forms cannot take the same
    # ones ("1 of ... %s" and "%d of ... %s"), it has to pass a different list for 1, and the form for 1 must fit it.
    special_one = any(one[i] != other[i] for i in one.keys() & other.keys())
    number = next((i for i, family in sorted(other.items()) if family == "d"), None)

    used, missing = defaultdict(list), defaultdict(list)
    for quantity in QUANTITIES:
        category = rule(quantity)
        if category not in tr_forms:
            missing[category].append(quantity)
            category = "other"
        used[category].append(quantity)
    for category, quantities in missing.items() if tr_forms is not en_forms else ():
        code = "plural-category" if "other" in tr_forms else "plural-other"
        yield code, f"no form '{category}', needed for {examples(quantities)}", category

    for category, quantities in used.items():
        if category not in tr_forms:
            continue
        text = tr_forms[category].shown
        general = [q for q in quantities if q > 1 or not special_one]
        problem = format_problem(text, other) if general else None
        if special_one and 1 in quantities:
            problem_one = format_problem(text, one)
            if problem_one:
                yield "format-crash", f"quantity 1 uses form '{category}': {problem_one}", category
        if problem:
            yield "format-crash", f"form '{category}': {problem}", category
        elif number and general and len(quantities) > 1 and number not in parse_format(text)[0]:
            code = "plural-number" if quantities[-1] > 1 else "plural-zero"
            yield code, f"form '{category}' has no number but is used for {examples(quantities)}", category
        elif number and special_one and category == "one" and general:
            yield "plural-number", f"form 'one' shows argument 1 as text for {examples(general)}", category
        elif general and set(other) - set(parse_format(text)[0]) - {number}:
            yield "format-lost", f"form '{category}' does not show every argument", category


def examples(quantities):
    return ", ".join(map(str, quantities[:4])) + ("…" if len(quantities) > 4 else "")


def check_arrays(english, resolve, locale):
    """Lists of options: same length as their values, no two options with the same name. Yields (code, key, ...)."""
    for (kind, key), entry in english.items():
        if kind != "string-array":
            continue
        translated = resolve(kind, key) or entry
        if len(translated.forms) != len(entry.forms):
            yield "array-length", key, f"{len(entry.forms)} items in English, {len(translated.forms)} here", "", ""
        stem = re.sub(r"_(entries|list|titles)$", "", key)
        values = english.get(("string-array", stem + "_values"))
        if locale == "en" and values and values is not entry and len(values.forms) != len(entry.forms):
            yield "array-length", key, f"{len(entry.forms)} items, but {len(values.forms)} in {values.key}", "", ""
        names = defaultdict(dict)
        for index, item in translated.forms.items():
            en_item = entry.forms.get(index)
            if en_item is None:
                continue
            source, shown = en_item, item
            if item.ref:
                source = english[("string", item.ref)].forms[""]
                shown = (resolve("string", item.ref) or english[("string", item.ref)]).forms[""]
            names[shown.shown.strip().casefold()].setdefault(source.shown, item.ref or index)
        for name, sources in names.items():
            if len(sources) > 1:
                yield ("array-duplicate", key, "same name for: " + ", ".join(map(str, sources.values())),
                       " / ".join(sources), name)


def needs_translation(entry):
    """Arrays are left out: they hold references to strings and values for the code."""
    return entry.translatable and entry.kind != "string-array" and any(
        t.shown and not t.ref for t in entry.forms.values())


def check_locale(module, english, locales, locale):
    """All findings of one locale and the list of keys it does not translate."""
    entries, findings, missing = locales[locale], [], []
    parent = locales.get(language(locale), {}) if language(locale) != locale else {}

    def resolve(kind, key):
        return entries.get((kind, key)) or parent.get((kind, key))

    def add(code, key, message, en="", tr="", entry=None):
        where = f"values-{locale}/{entry.file}:{entry.line}" if entry else f"values-{locale}"
        findings.append(Finding(code, module, locale, key, message, en, tr, where))

    for (kind, key), source in english.items():
        entry = entries.get((kind, key))
        if entry is None and needs_translation(source):
            missing.append(key)
        if kind == "string" and entry and not entry.forms[""].ref:
            en, tr = source.forms[""], entry.forms[""]
            for code, message in check_string(en, tr, locale):
                add(code, key, message, en.shown, tr.shown, entry)
        if kind == "plurals":
            # Without a translation the English forms are used, but the category is still picked by the device language
            forms = (resolve(kind, key) or source).forms
            for code, message, form in check_plural(source.forms, forms, locale):
                note = "" if resolve(kind, key) else " (English text, no translation)"
                shown = forms.get(form)
                add(code, f"{key}[{form}]", message + note, source.forms["other"].shown,
                    shown.shown if shown else "", entry)
            for form, text in (entry.forms if entry else {}).items():
                en = source.forms.get(form, source.forms["other"])
                for code, message in check_text(en, text, locale):
                    add(code, f"{key}[{form}]", message, en.shown, text.shown, entry)
    for code, key, message, en, tr in check_arrays(english, resolve, locale):
        add(code, key, message, en, tr, entries.get(("string-array", key)))
    for (kind, key), entry in entries.items():
        if (kind, key) not in english:
            add("extra-key", key, "not in English", "", next(iter(entry.forms.values())).shown, entry)
    return findings, missing


# Android asks the resources for the old ISO 639 code (ResourcesImpl.adjustLanguageTag), whatever the device says.
OLD_CODES = {"he": "iw", "id": "in", "yi": "ji"}


def check_aliases(module, locales):
    for new, old in OLD_CODES.items():
        if new in locales and old in locales:
            a, b = ({k: {f: t.shown for f, t in e.forms.items()} for k, e in locales[c].items()} for c in (new, old))
            only, differ = len(a.keys() - b.keys()), sum(a[k] != b[k] for k in a.keys() & b.keys())
            if a != b:
                yield Finding("alias-folder", module, new, "*", f"values-{new} and values-{old} are the same language: "
                              f"{only} keys only in values-{new}, {len(b.keys() - a.keys())} only in values-{old}, "
                              f"{differ} translated differently", where=f"values-{new}")


def check_module(res_dir, wanted=()):
    """({locale: coverage}, findings, {locale: missing keys}) of one res directory."""
    module, (english, locales) = module_name(res_dir), read_module(res_dir)
    findings = [Finding(code, module, "en", key, message, en, tr, "values")
                for code, key, message, en, tr in check_arrays(english, lambda *_: None, "en")]
    findings += check_aliases(module, locales)
    if wanted:
        findings = [f for f in findings if f.locale in wanted]
    total = sum(map(needs_translation, english.values()))
    coverage, missing = {}, {}
    for locale in sorted(locales):
        if wanted and locale not in wanted:
            continue
        found, missing[locale] = check_locale(module, english, locales, locale)
        findings += found
        translated = total - len(missing[locale])
        counts = Counter(f.severity for f in found)
        coverage[locale] = {"translated": translated, "total": total, "percent": round(100 * translated / (total or 1), 1),
                            "missing": len(missing[locale]),
                            "identical": sum(f.code == "identical" for f in found),
                            "plural_rule": plural_rule(locale) is not None,
                            **{s: counts[s] for s in SEVERITIES}}
    return module, coverage, findings, missing


# --- Output -----------------------------------------------------------------------------------------------------------

def clip(text, limit=110):
    text = text.replace("\n", "\\n")
    return text if len(text) <= limit else text[:limit - 1] + "…"


def print_report(modules, findings, new_ids, show_info):
    for module, coverage in modules.items():
        if coverage:
            print(f"{module}: {len(coverage)} locales, {next(iter(coverage.values()))['total']} translatable entries")
    for severity in SEVERITIES[:3 if show_info else 2]:
        for f in (f for f in findings if f.severity == severity):
            print(f"{'NEW ' if f.id in new_ids else ''}{severity}: {f.module} {f.where} {f.key} [{f.code}] {f.message}")
            if f.english or f.translation:
                print(f"    en: {clip(f.english)}\n    {f.locale}: {clip(f.translation)}")
    by_code = Counter(f.code for f in findings)
    print("\nBy check:")
    for code, (severity, _) in CHECKS.items():
        if by_code[code]:
            locales = len({f.locale for f in findings if f.code == code})
            print(f"  {severity:8}{code:17}{by_code[code]:5}  in {locales} locales")


def markdown(modules, findings, new_ids):
    def cell(text):
        return clip(text).replace("|", "\\|").replace("`", "'")

    lines = ["# Localization check", ""]
    for module, coverage in modules.items():
        if not coverage:
            continue
        lines += [f"## Coverage: {module}", "", "| Locale | Translated | % | Same as English | Errors | Warnings |",
                  "|---|---|---|---|---|---|"]
        for locale, c in sorted(coverage.items(), key=lambda item: -item[1]["percent"]):
            lines.append(f"| {locale} | {c['translated']} / {c['total']} | {c['percent']} | {c['identical']} "
                         f"| {c['error']} | {c['warning']} |")
        lines.append("")
    lines += ["## Errors and warnings", "", "| | Check | Where | Key | English | Translation | Details |",
              "|---|---|---|---|---|---|---|"]
    for f in findings:
        if f.severity != "info":
            lines.append(f"| {f.severity}{' (new)' if f.id in new_ids else ''} | {f.code} | {f.module} {f.where} "
                         f"| `{f.key}` | {cell(f.english)} | {cell(f.translation)} | {cell(f.message)} |")
    return "\n".join(lines) + "\n"


def write(path, text):
    with open(path, "w", encoding="utf-8", newline="\n") as file:
        file.write(text)


def main(argv=None):
    parser = argparse.ArgumentParser(description="Checks Android string translations against the English source.")
    parser.add_argument("res", nargs="+", type=pathlib.Path, help="res directory with values/ and values-<lang>/")
    parser.add_argument("--locale", action="append", default=[], help="check only this locale (can be repeated)")
    parser.add_argument("--json", help="write all findings, coverage and missing keys")
    parser.add_argument("--markdown", help="write coverage, errors and warnings")
    parser.add_argument("--baseline", help="JSON file with known findings, they do not fail the run")
    parser.add_argument("--update-baseline", action="store_true", help="write the current findings to --baseline")
    parser.add_argument("--strict", action="store_true", help="new warnings fail the run too")
    args = parser.parse_args(argv)
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8", errors="replace")  # a cp1251 console must not stop the check
    for res_dir in args.res:
        if not (res_dir / "values").is_dir():
            parser.error(f"{res_dir} has no values folder")
    if args.update_baseline and (not args.baseline or args.locale):
        parser.error("--update-baseline needs --baseline and all locales")

    modules, findings, missing = {}, [], {}
    for res_dir in args.res:
        module, modules_coverage, found, module_missing = check_module(res_dir, args.locale)
        modules[module], missing[module] = modules_coverage, module_missing
        findings += found
    if args.locale and not any(modules.values()):
        parser.error("no such locale: " + ", ".join(args.locale))
    findings.sort(key=lambda f: (SEVERITIES.index(f.severity), f.code, f.module, f.locale, f.key))

    current = sorted({f.id for f in findings if f.severity != "info"})
    if args.update_baseline:
        write(args.baseline, json.dumps({"known": current}, indent=1) + "\n")
    known = set(json.loads(pathlib.Path(args.baseline).read_text(encoding="utf-8"))["known"]) if args.baseline else set()
    new_ids = {i for i in current if i not in known}

    print_report(modules, findings, new_ids if args.baseline else set(), show_info=bool(args.locale))
    if args.json:
        write(args.json, json.dumps({"coverage": modules, "findings": [
            {"severity": f.severity, "id": f.id, **asdict(f)} for f in findings], "missing": missing},
            ensure_ascii=False, indent=1) + "\n")
    if args.markdown:
        write(args.markdown, markdown(modules, findings, new_ids if args.baseline else set()))

    new = Counter(f.severity for f in findings if f.id in new_ids)
    counts = Counter(f.severity for f in findings)
    print(f"\n{counts['error']} errors, {counts['warning']} warnings, {counts['info']} info", end="")
    if args.baseline:
        fixed = known - set(current) if not args.locale else set()
        print(f"; new since the baseline: {new['error']} errors, {new['warning']} warnings", end="")
        print(f"; {len(fixed)} baseline entries are fixed, update the baseline" if fixed else "", end="")
    print()
    return 1 if new["error"] or (args.strict and new["warning"]) else 0


if __name__ == "__main__":
    sys.exit(main())
