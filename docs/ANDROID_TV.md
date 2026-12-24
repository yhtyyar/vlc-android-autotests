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
| TC-103 | `TvNavigationTest` | Critical | The focused element is visible on screen and inside the rows container |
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
  (`browse_container_dock`, `browse_headers_dock`, `title_orb`) are leanback's own, addressed under the
  application package because that is how a library's resources are merged and how UiAutomator reports them.
- **No sleeps, no raw `onView`** — `scripts/lint_tests.sh` fails the build on either, in all three pipelines.
  Waiting is `flakySafely` on the focus or on the playback service.
- **Bounded walks.** Reaching a card means pressing Right and Down until it is focused, at most a fixed number
  of times. A card that can be seen but never focused fails the test instead of hanging it — that is the TC-107
  defect, caught by the helper rather than by a separate assertion.
- **Labels come from the app's resources** (`context.getString(R.string.preferences)`), so the suite does not
  depend on the emulator's language.
- **A second base class.** `kaspresso/tv/TvUITest.kt` repeats the preconditions of `KaspressoUITest`
  (permissions per API level, no update dialog, all-files access) because that class hard-codes
  `ActivityScenarioRule(MainActivity)` as a typed property and nothing can override it. Once the TV suite has
  a green run on CI the two should share one base; the duplication is deliberate and recorded here.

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

## Not verified by a run

Everything below is honest ignorance, not an estimate:

- **The suite has never executed.** No emulator and no Gradle here, and the CI minutes are rationed. The
  Kotlin has not been compiled; the ids, the focus order and the timeouts are read from upstream sources and
  from the leanback layout, not observed.
- **The image coordinates in the workflow** (`target: android-tv`, `arch: x86`, `profile: tv_1080p`,
  API 30) are chosen from what the Android TV system images publish — TV images are x86 at that level — and
  have not been started.
- **TC-104 assumes the Other row is reachable** with a bounded walk on any library state. On a device with
  many rows of media the bound may need raising; the test fails with "never managed to focus it", which says
  so plainly.
- **Search is not covered.** `MainTvFragment` adds the search orb only when Play Services are present, so on
  a plain `android-tv` image there is nothing to press. A test that is skipped on the only image CI runs
  would be decoration; it is left out until the suite runs on a `google-tv` image.
