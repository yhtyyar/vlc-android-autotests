# Android TV

VLC ships one APK. On a phone the launcher opens `MainActivity`; on a television it opens `MainTvActivity`,
the leanback UI of the upstream `application/television` module, which the app module already depends on
(`implementation project(':application:television')`). So the TV suite needs no second app and no second
build — it starts the other activity of the same debug APK and drives it with a remote control.

## Why a TV suite is not a phone suite with a bigger screen

On a touch screen the test says "click this view". On a television nobody can point at anything: every
interaction is a key event delivered to whatever currently holds focus. That makes focus, not the view, the
subject of the test, and it is where TV UIs actually break:

- an element that is on screen but that the D-pad can never reach does not exist for the user;
- a key press that leaves nothing focused is a dead remote — the only way out is Back or the Home key;
- focus that is not visibly marked leaves the user guessing what Enter will do;
- Back that returns to a screen but drops the focus somewhere else makes browsing a library exhausting;
- the same row behaves differently once it is scrolled, because the card at the edge is a different view.

None of this is reachable with `click()`. All of it is ordinary on a television.

## What is covered

| ID | Class | Priority | What is asserted |
|---|---|---|---|
| TC-101 | `TvNavigationTest` | Blocker | `MainTvActivity` opens, the leanback rows are there, and something holds the focus |
| TC-102 | `TvNavigationTest` | Critical | Five presses of Down: every press leaves something focused, and the focus really moves |
| TC-103 | `TvNavigationTest` | Critical | The focus starts in the headers; Right moves it into the rows, and the focused card is visible |
| TC-104 | `TvNavigationTest` | Critical | Centre opens Settings from the Other row; Back returns with the focus on the very card it was opened from |
| TC-105 | `TvPlaybackTest` | Critical | The sample video is reached with the remote and started with Centre; the playback service really plays that file |
| TC-106 | `TvPlaybackTest` | Critical | The media play/pause key pauses and resumes, confirmed on the service, not on the overlay |
| TC-107 | `TvFocusTrapTest` | Normal | Twenty presses to the right and then a mixed burst of keys never leave the screen without focus |

The player checks go through `PlaybackProbe`, the same second source of truth the phone tests use: a remote
key that moves the overlay but not the player is exactly what a screenshot-only test passes.

## How it is written

- **Focus queries are UiAutomator**, through `kaspresso/tv/Remote.kt`. `By.focused(true)` asks the device what
  has focus; a Kakao matcher would have to name the view it expects, which is the thing under test. The Page
  Object (`kaspresso/screens/tv/TvMainScreen.kt`) names the containers, this file names the keys.
- **Ids.** `tv_main.xml` of the television module gives `tv_container` and `tv_main_progress`; the rest
  (`browse_container_dock`, `browse_headers_dock`) are leanback's own, addressed under the
  application package because that is how a library's resources are merged and how UiAutomator reports them.
- **No sleeps, no raw `onView`** — `scripts/lint_tests.sh` fails the build on either, in all three pipelines.
  Waiting is `flakySafely` on the focus or on the playback service.
- **Bounded walks.** Reaching a card means pressing Down along the headers and Right along the row until it is
  focused, at most a fixed number of times. A card that can be seen but never focused fails the test instead of hanging it — that is the TC-107
  defect, caught by the helper rather than by a separate assertion.
- **Labels come from the app's resources** (`context.getString(R.string.preferences)`), so the suite does not
  depend on the emulator's language.
- **One base class.** `kaspresso/tv/TvUITest.kt` extends the phone suite's `KaspressoUITest` and overrides the
  activity rule, so permissions, settings, the hang watchdog and the metrics are set up in one place.

## Running it

```bash
scripts/apply.sh                       # lay the tests over the pinned upstream
scripts/ci_emulator_tv_tests.sh        # against one connected TV device or emulator
```

In CI: **Emulator (Android TV)** (`.github/workflows/emulator-tv.yml`), manual only. It is a second emulator
run as long as the phone one, and the minutes are not free; the phone workflow stays the one that guards
`main`.

The suite also runs on a phone image — the D-pad keys are ordinary key events and `MainTvActivity` starts
anywhere. The leanback image is what makes the run realistic, so `ci_emulator_tv_tests.sh` writes
`device.txt` with the leanback feature flag, the product and the API level next to the results: a run on a
phone image is a valid run, but the report should not call it an Android TV run.

## What the first run taught

The suite was written from the upstream sources, without a device. Its first run (51677632631, API 30,
`sdk_google_atv_x86`, leanback feature present) passed 3 tests of 7. All four failures were wrong
assumptions of the tests, not defects of VLC:

- **The focus starts in the header column, not in the rows.** TC-103 expected it among the cards. It now checks
  that the focus starts in the headers and that Right takes it into the row.
- **A row below the fold is not laid out.** TC-104 looked for the Settings card on the screen before walking to
  it, and the Other row was further down. The walk now goes the way a viewer goes: down the headers to the
  section, right into its row, right along the cards.
- **Kaspresso's own recordings got into the library.** The Video row said "7 videos" and none of them was the
  fixture, so TC-105 and TC-106 had nothing to press. The script now puts `.nomedia` into the folder with the
  recordings, as the phone script does.

## Limits

- **TV search is not covered.** `MainTvFragment` adds the search orb when Play Services are present, and the image
  used in CI does have them, so this is a gap and not an impossibility.
- **One image.** API 30, 1080p, x86. Other API levels and a real television have not been tried.
