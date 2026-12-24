# Localization check of VLC for Android

VLC for Android is translated into 74 locales. `scripts/l10n_check.py` compares every translation with the English
text and reports what a user would notice: a crash, a wrong number, a lost value, a broken line. The Russian
translation I also read by hand, string by string, because a script does not see a wrong meaning.

Everything here describes the pinned upstream commit `cfee6d308b77`. **Nothing in this document was reproduced on a
device or an emulator.** Each finding is confirmed by the string files and by the source line that shows the string.

## How to run

Python 3, standard library only. `scripts/apply.sh` puts the upstream sources into `./upstream` first.

```bash
R="upstream/application/resources/src/main/res upstream/medialibrary/res"

python3 scripts/l10n_check.py $R                                   # all languages, findings to the console
python3 scripts/l10n_check.py $R --locale ru                       # one language
python3 scripts/l10n_check.py $R --json l10n.json --markdown l10n.md

python3 -m unittest discover -s scripts/tests                      # tests of the script itself
```

For CI there is a list of the findings known today, `scripts/l10n_baseline.json`. With it only new ones fail the run:

```bash
python3 scripts/l10n_check.py $R --baseline scripts/l10n_baseline.json            # new errors
python3 scripts/l10n_check.py $R --baseline scripts/l10n_baseline.json --strict   # new errors and new warnings
python3 scripts/l10n_check.py $R --baseline scripts/l10n_baseline.json --update-baseline
```

Exit code: 0 no new errors, 1 new errors, 2 bad arguments. Update the baseline after moving the upstream pin, and read
the diff: that diff is the list of what upstream translators broke or fixed.

## Result

| | Findings | Languages with the most |
|---|---|---|
| Errors | 136 | be, br, bs, hr, is, lt, lv, ru, sr (11 each) |
| Warnings | 211 | ko 24, cy 23, fa 16, pt-rBR 12 |
| Info | 528 | not part of the baseline |

A finding is one string or one plural form in one language, so one mistake that 11 languages share counts many times:
115 of the 136 errors are the same plural problem (L2 below).

### Coverage

1293 entries can be translated (strings and plurals of `application/resources`; `medialibrary` adds 4).

| Locales | Translated |
|---|---|
| ca, cs, de, en-rGB, et, fi, fr, he, hu, it, ja, ko, ro, sc, sk, sv | 1293 (100 %) |
| zh-rCN | 1290 (99.8 %) |
| co, tr, zh-rTW | 1287 (99.5 %) |
| el, ka, nl, pt, sl | 1282 (99.1 %) |
| **ru** | **869 (67.2 %)** |
| sq | 186 (14.4 %) |
| km | 174 (13.5 %) |
| lo, mr | 142 (11.0 %) |
| bs | 137 (10.6 %) |
| fo, uz | 136 (10.5 %) |
| pa | 117 (9.0 %) |
| wa | 61 (4.7 %) |
| af | 30 (2.3 %) |

25 locales are at 99 % or more, 25 are below 50 %. A missing string is shown in English, so a language at 50 % is a
screen where the two languages alternate. In Russian the remote access strings (`remote_access_*`, `ra_*`, 80 of them) are all English, and so are the three
smallest subtitle sizes: one list of choices is in two languages. `values-zgh-rMA/strings.xml` exists
and is empty.

100 % does not mean correct: Korean and Czech are complete and are in the list below.

## Findings in all languages

Severity is my estimate of the effect on the user. Files are in `application/resources/src/main/res`.

### L1. Crash when a selection is saved to a playlist (critical)

`duplicate_three_options_secondary`, `SavePlaylistDialog.kt:366`. When exactly one of the selected tracks is already in
the playlist, the code passes one argument, the title; for other numbers it passes the count and the title:

```kotlin
if (duplicateItemsCount == 1) getQuantityString(pluralSecondary, duplicateItemsCount, playlist.title)
else getQuantityString(pluralSecondary, duplicateItemsCount, duplicateItemsCount, playlist.title)
```

That works only where the language has a separate form for 1. Japanese, Korean, Malay, Vietnamese and Chinese have one
form for every number, `%d … "%s"`, so `%d` receives the title and `java.util.Formatter` throws
`IllegalFormatConversionException`. Indonesian, Khmer, Lao, Burmese and Thai have no translation of this string, but
Android picks the plural form by the language of the device, so they crash on the English text.

| Locales | Text |
|---|---|
| ja, ko, ms, vi, zh-rCN, zh-rTW | translated, one form (`values-ja/strings.xml:1179`, `values-ko/strings.xml:1180`) |
| id, in, km, lo, my, th | English text, form `other` |
| hi (`values-hi/strings.xml:637`) | the arguments are swapped, `"%s" … %d`: crash for 2 and more tracks |

Steps to try: select two or more tracks, one of which is already in the playlist, Add to playlist, choose it, Save.
The code is quoted in short. The fix belongs there: always pass both arguments, with `%1$d` and `%2$s` in the strings.
Hindi needs `"%2$s" … %1$d` in any case.

### L2. 21 albums are shown as 1 (major)

In Russian, Ukrainian, Belarusian, Croatian, Serbian, Bosnian, Slovenian, Latvian, Lithuanian, Icelandic and Breton
the plural form `one` is not only for 1. In Russian it is also 21, 31, 101 (in Slovenian 101, 201). The English text has the number written
in it ("1 album"), and the translators copied that:

| Key | Russian, form `one` | 21 is shown as | Should be |
|---|---|---|---|
| `albums_quantity` (`values-ru/strings.xml:76`) | Альбомов: 1 | Альбомов: 1 | Альбомов: %d |
| `media_quantity` (`:88`) | 1 медиафайл | 1 медиафайл | %d медиафайл |
| `videos_quantity` (`:100`) | 1 видео | 1 видео | %d видео |
| `track_quantity` (`:118`) | 1 дорожка | 1 дорожка | %d дорожка |

Seen in the artist and genre lists (`AudioBrowserAdapter.kt:175`), the Save to playlist dialog and the TV home screen
(`MainTvModel.kt:197`). 115 findings, 11 languages. The rule for translators is short: always write `%d` in `one`.

French, Brazilian Portuguese, Hindi, Persian, Amharic, Kabyle, Punjabi and Walloon use `one` for 0 as well, so an
empty list would read "1 …" (warning `plural-zero`, 78). I have not checked which of these screens show 0.

### L3. The one-time code is wrong or missing (major)

`ra_code`, "Enter this code: %s": the notification with the code for remote access
(`NotificationHelper.createRemoteAccessOtpNotification`).

| Locale | Translation | The user sees for 123456 |
|---|---|---|
| cs (`values-cs/strings.xml:1360`) | Vložte tento kód: 1%s | 1123456, a code that does not work |
| ko (`values-ko/strings.xml:1315`) | 코드 | "Code", without the code |

### L4. A crash report is sent as a bug report (major)

`feedback_entries`. In Spanish and Brazilian Portuguese "Report a bug" and "Report a crash" have the same text:
"Informar de un error" (`values-es/strings.xml:610`, `:611`) and "Relatar um problema" (`values-pt-rBR/strings.xml:841`,
`:842`). It looks like a cosmetic defect, but `FeedbackActivity.kt:298` finds the chosen type by its text:

```kotlin
val feedbackTypePosition = feedbackTypeEntries.indexOf(binding.feedbackTypeEntry.text.toString())
```

`indexOf` returns the first match, so a crash becomes a bug: the subject starts with `[Bug]` instead of `[Crash]`, and
a beta build sends the mail to the support address instead of the crash address. The form that opens after a crash
selects "Report a crash" by itself and is affected too. A translation should never be used as an identifier.
The same check finds `casting_quality` in Ukrainian (`values-uk/strings.xml:528`, `:529`) and Amharic: "Low" and
"Lowest" are the same word.

### L5. A digit is stuck to the value (major)

| Key | File | Translation | Effect |
|---|---|---|---|
| `sub_result_by_name_season` | `values-vi/strings.xml:910` | Phần 1%s | season 2 is shown as 12 (subtitle search) |
| `sub_result_by_name_episode` | `values-vi/strings.xml:911` | Tập 1%s | episode 5 is shown as 15 |
| `audio_delay_bt` | `values-pt-rBR/strings.xml:968` | … para 1%s ms … | a delay of 50 ms is shown as 150 |
| `share_file`, `share_message` | `values-pt-rBR/strings.xml:855`, `:856` | Compartilhar 1%s, Aqui está 1%s | the file name gets a "1", also in the text sent to another person |
| `ringtone_set` | `values-hi/strings.xml:69` | फ़ाइल '1%1$s' … | the same |
| `ml_external_storage_msg` | `values-ga/strings.xml:489` | … gléas 1%1$s … | the same |

It looks like `%1$s` typed as `1%s`.

### L6. Korean strings without their values (major)

22 strings of `values-ko` show no value. Many read like a name of the key, not a translation: `fastplay_title`
"Playing at %sx" is 빠른 재생 ("fast playback", `:417`), `remote_access_notification` "Remote access active on %s" has no
address (`:504`), `open_subtitles_limits` has no number of downloads (`:755`), `whats_new_title` no version (`:662`).
`podcast_mode_help` lost both limits, 60 and 15 minutes (`:1352`).

### L7. Two folders for Indonesian (major, needs a device)

`values-id` and `values-in` are the same language (`in` is the old code) and hold different texts: 92 keys only in
`values-id`, 18 only in `values-in`, 71 translated differently. By the platform source
(`ResourcesImpl.adjustLanguageTag`) the system asks for `in`, so the more complete `values-id` is probably never shown.
Hebrew is done right: `values-iw` is a link to `values-he`.

### L8. Broken lines and words (minor)

- `/n` instead of `\n`, shown as text: ar `hardware_acceleration_summary` (`:331`), sv `thank_you_desc` (`:1058`).
- The line break at the end is lost: 7 `track_*_info` strings in fa, 1 each in ga, km and mr. The lines of the media
  information follow each other without a break.
- No space before the value, 61 strings in 29 languages: fr `saved` "Enregistrement de%s" (`:817`), ro `play_media`
  "Redă%s" (`:1164`), hr `rename_media` "Preimenuj%1$s" (`:507`).
- A Latin letter inside a Cyrillic word, invisible to the eye but not to search: ru
  `replaygain_peak_protection_summary` (`:385`), be `talkback_action_forward` and `talkback_action_rewind` (`:1047`,
  `:1046`), tt `hardware_acceleration_disabled` (`:185`).

## Russian: reading for meaning

All 857 translated strings and the 12 plurals were read next to the English text, and for each doubtful one I looked up the place where the app shows it. Line
numbers are of `values-ru/strings.xml`. A translation that is only not to my taste is not in the first two tables.

### Wrong meaning

| Key, line | English | Russian now | Where | Suggestion | Severity |
|---|---|---|---|---|---|
| `permission_expanation_allow` :535 | You will be able to only play streams or network media | Воспроизведение потоков или сетевых медиаресурсов не будет работать. | Onboarding without the permission, empty lists, TV onboarding | Вы сможете воспроизводить только потоки и медиа из сети | major: says the opposite |
| `clear_media_db_message` :756, `clear_app_data_message` :757 | You will lose your progresses, bookmarks… | …сохранённые позиции, избранное… | Confirmation before data is deleted | …сохранённые позиции, закладки… | major: warns about the wrong data |
| `bookmarks` :128, `bookmarks_title` :863 | Bookmarks | Избранное | Player menu, bookmarks panel | Закладки | major: "Избранное" is Favorites, another feature; `add_bookmark` already says "закладка" |
| `seek_tap_description` :250 | Double tap to go 10 sec forward or backward | Долгое касание — переход на 10 сек.… | Tips over the video player | Двойное касание — переход на 10 сек.… | major: teaches the wrong gesture |
| `sortby_number` :19 | Nb tracks | Номер дорожки | Sort menu, display settings | По количеству дорожек | major: number of a track, not the number of tracks |
| `login` :202 | Login | Войти | Hint of the user name field in the network login dialog | Имя пользователя | major, needs a code change: the same key is the sign-in button of the subtitle dialog |
| `disable_track` :935 | Disable track | Отключённая дорожка | First item of the track list | Отключить дорожку | minor: a state instead of an action |
| `audio_delay_bt` :848 | Audio delay set to %s ms… | …установлена задержка звука %s | Message in the player | …задержка звука %s мс | minor: no unit |
| `share_message` :735 | Here is %s | Здесь %s | Text sent with a shared file | Вот %s | minor, but another person reads it |
| `enable_android_auto_seek_buttons_summary` :338 | Try holding steering wheel previous and next buttons… | …попробуйте нажимать кнопки… | Android Auto settings | …попробуйте удерживать кнопки… | minor: the advice does not work |
| `playback_rewind` :619 | Rewind | Перемотка | Notification button, next to "Быстро вперёд" | Перемотка назад | minor: no direction |
| `controls_prefs_category` :413 | Controls | Параметры | Title of the audio and video controls settings | Управление | minor |
| `casting` :740 | Casting | Подбор актёров | TV, header over the list of actors | В ролях | minor |
| `recently_added` :754 | Recently added | По дате добавления | TV home, header of the row | Недавно добавленные | minor |
| `movies_quantity` :106 | %d movies | %d видео | TV home, under "Фильмы" | %d фильм / фильма / фильмов | minor |
| `removed_from_playlist_anonymous` :660 | Item(s) removed from playlist | Элементы, удалённые из плейлиста | Message after an action | Элементы удалены из плейлиста | minor: a heading instead of a result |
| `scanned_directory_added` :729 | …added to your scanned directories | …добавлена в число просканированных | Message in the browser | …в число сканируемых | minor |
| `track_info_copied_to_clipboard` :70 | Track info copied to clipboard | Дорожка скопирована… | Message | Сведения о дорожке скопированы… | minor |
| `clear_media_db` :432 | Clear media database | Очистить базу метаданных | Advanced settings | Очистить базу медиатеки | minor |
| `audio_delay_end` :780 | Sound spotted | Звук ожидается | Second button of the audio delay helper | the English text is unclear too, ask the authors | trivial |

### Language errors

| Key, line | Russian now | Suggestion |
|---|---|---|
| `track_number` :683 | %d дорожки ("1 дорожки", "5 дорожки") | Дорожек: %d. English uses a plain string here, so no form fits every number |
| `audio_digital_failed` :610 | Не удалось изменить состояние вывода цифрового вывода звука | Не удалось изменить состояние цифрового вывода звука |
| `enable_android_auto_speed_buttons_summary` :336 | …в наплывающем меню | …во всплывающем меню, as in the next setting |
| `movies_quantity`, form `few` :108 | %dвидео | a space after `%d` |
| `track_samplerate_value` :773 | %1$dГц | %1$d Гц |
| `audio_queue_progress_finished` :785 | Заканчивается на:%s | Закончится в %s |

### Consistency and taste

Not defects, but one word per thing would help:

- Seek is "переход", "перемотка", "промотка", "перемещение" and "позиционирование" in different settings.
- "Списки воспроизведения" only in `clear_history_message` (:437), "плейлист" everywhere else.
- "Каталог" and "папка", "наушники" and "гарнитура", "ТВ-шоу" and "ТВ-сериал" are used for the same thing.
- `start` (:890) is "Поехали!" on the button that starts the remote access server and in its notification. Everything
  around it is neutral.

## What is checked

| Code | Level | What the user gets |
|---|---|---|
| `format-crash` | error | A placeholder of another type or number: the app throws when the string is shown |
| `plural-number` | error | A form without `%d` is used for 21, 31… and shows 1 |
| `plural-other` | error | No form for some numbers and no `other`: `Resources.NotFoundException` |
| `array-length` | error | Names and values of a list do not match: another option is saved, or a crash |
| `apostrophe` | error | An unescaped apostrophe: the build stops |
| `empty` | error | A blank label. Android does not fall back to English for an empty string |
| `stray-digit` | error | A digit stuck to the placeholder: another number is shown |
| `format-lost` | warning | A value is not shown |
| `format-literal` | warning | The user sees `%s` |
| `plural-zero` | warning | As `plural-number`, but only for 0 |
| `plural-category` | warning | A form the language needs is missing: wrong grammar |
| `array-duplicate` | warning | Two options with one name |
| `quote-eaten`, `stray-escape`, `markup` | warning | Lost quotes, a visible `/n` or backslash, broken bold text |
| `number-lost` | warning | A limit or a duration from the English text is missing |
| `mixed-script` | warning | Latin letters in a Cyrillic word: search does not find it, TalkBack can misread it |
| `alias-folder` | warning | Two folders of one language with different texts |
| `glued`, `newline` | warning | Words or lines run together |
| `newline-inside`, `edge-space`, `double-space`, `extra-key`, `identical`, `punctuation`, `length` | info | Hints for a person who reads the translation |

False alarms are the main risk of such a script, so it compares strings as the device shows them, not as they are
written in XML. I checked these parts against the real tools:

- text after aapt2: 62,630 strings compiled and dumped with aapt2 36.0.0, no differences;
- format errors: 7,349 cases through the real `java.util.Formatter`, no disagreements;
- plural rules: 79 languages against ICU 77.1 for 0…1000. 78 match; `pt` for 0 differs on purpose, the script follows
  European Portuguese.

`scripts/tests` holds 28 tests on small fixtures: each check finds its defect and stays silent on a correct string. The
test for linked folders is skipped where links cannot be created (Windows without the permission).

## What it does not do

- It does not understand meaning. All of "Wrong meaning" above was found by reading, and I read only Russian. For
  other languages I rely on the structure of the string.
- It does not see two arguments of the same type in the wrong order.
- It does not read the Kotlin code. `format-crash` means "crashes if formatted like the English text"; the place in
  the code for L1 was found by hand.
- It does not measure text on a screen. `length` is a hint, clipping needs a device or a screenshot test.
- Plural forms of Corsican and Tatar are not checked: ICU has no rules for them.
- The baseline stores the key and the check, not the text. A second defect of the same kind in the same string is not
  reported as new.
- Android Lint has its own checks for plurals and format strings. I did not run it, because that needs the Gradle
  build. Upstream sets `abortOnError = false` and disables `MissingTranslation` and `ExtraTranslation`.
