# vlc-android-autotests

[![CI](https://github.com/yhtyyar/vlc-android-autotests/actions/workflows/ci.yml/badge.svg)](https://github.com/yhtyyar/vlc-android-autotests/actions/workflows/ci.yml)
[![Emulator](https://github.com/yhtyyar/vlc-android-autotests/actions/workflows/emulator.yml/badge.svg)](https://github.com/yhtyyar/vlc-android-autotests/actions/workflows/emulator.yml)

UI autotests for [VLC for Android](https://code.videolan.org/videolan/vlc-android), written by me in Kotlin on
[Kaspresso](https://github.com/KasperskyLab/Kaspresso) (Espresso / UiAutomator / Kakao). The suite is written as
manual-tester-style scenarios (TC-001 … TC-009): numbered steps, screenshots per step, Allure annotations.

The repository contains only my code. It is laid over a pinned upstream commit by `scripts/apply.sh`, so nothing
from VLC is copied here.

## Test cases

| ID | Class | Priority | Scenario |
|---|---|---|---|
| TC-001 | `AppLaunchTest` | Blocker | Press Home, launch VLC from the launcher icon, main screen is shown |
| TC-002 | `NavigationTest` | Blocker | Switch through every bottom-navigation tab (Video, Audio, Browse, Playlists, More) |
| TC-003 | `VideoPlaybackTest` | Critical | Open a video from the library: play / pause / forward / rewind, player controls visible, back |
| TC-004 | `AudioPlaybackTest` | Critical | Open a track: play / pause / next / previous / shuffle / repeat, back |
| TC-005 | `SearchTest` | Normal | Open the toolbar search, type a query, close it |
| TC-006 | `MoreMenuTest` | Normal | Every entry on the More tab is present and navigable |
| TC-007 | `SettingsTest` | Normal | Settings screen opens and scrolls |
| TC-008 | `FileBrowserTest` | Normal | Directories tab root (Favorites / Local / Network) and entry into Local |
| TC-009 | `NetworkStreamTest` | Normal | Streams screen accepts a URL |

Not covered: Android TV (D-pad) navigation, equalizer, subtitles, playlist creation. Playlist creation has no
standalone flow in the app, only the "Add to playlist" context menu, which the upstream Espresso tests already cover.

## Layout

```
kaspresso/                       copied into org.videolan.vlc.kaspresso of the upstream app module
  KaspressoConfig.kt             Kaspresso.Builder: Allure support; demo mode (touches, animations) opt-in
  KaspressoUITest.kt             base TestCase: permissions by API level, activity rule, launch from launcher
  screens/                       Page Objects (KScreen): Main, Player, AudioPlayer, Settings, More, ...
  matchers/                      custom Hamcrest matchers
  utils/TestMediaProvider.kt     pushes media fixtures to the device and waits for a library rescan
  tests/                         TC-xxx test classes
patches/build.gradle.patch       adds Kaspresso / Allure dependencies to application/app/build.gradle
scripts/apply.sh                 fetches pinned upstream, applies the patch, copies tests, generates media
scripts/gen_media.sh             ffmpeg: 640x360 test-pattern video, two sine-tone mp3 files (no third-party media)
scripts/run_with_recording.sh    runs tests on a connected device with screenrecord and Allure results pull
scripts/ci_emulator_tests.sh     CI: runs the suite on the booted emulator, collects JUnit XML, logcat, screenshots
scripts/junit_summary.py         CI: JUnit XML -> Markdown table for the job summary
docs/FINDINGS.md                 what I found in VLC and in the test setup while writing the suite
```

Tests are split into three layers: test classes only describe steps; Page Objects own view ids and matchers; utils
own device and media handling. View ids come from the app's layouts, not from guesses.

## Run locally

Requirements: JDK 17, Android SDK, Gradle 9.3.1 (upstream does not commit a wrapper), ffmpeg, git, an emulator or device.

```bash
scripts/apply.sh                      # clones upstream at the pinned SHA into ./upstream and overlays the tests
cd upstream
echo "sdk.dir=$ANDROID_HOME" > local.properties

# compile only, no device needed
gradle :application:app:compileDebugAndroidTestKotlin

# run on a connected device or emulator (debug build: prebuilt libvlc from Maven, no native build)
gradle :application:app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.package=org.videolan.vlc.kaspresso
```

The pinned upstream commit is `cfee6d308b77` (Groovy build files). The upstream Espresso tests stay in the checkout;
the package filter above runs only this suite.

## CI

Two GitHub Actions workflows, both on the pinned upstream with the tests applied by `scripts/apply.sh`:

- **CI** (`ci.yml`), every push and PR: `:application:app:compileDebugAndroidTestKotlin`.
- **Emulator** (`emulator.yml`), on push to `main` when tests, scripts, the patch or the workflow change, and
  manually: builds the `debug` APK and the androidTest APK, boots an API 30 x86_64 emulator (Google APIs image,
  Pixel 5 profile, KVM, cached AVD snapshot) on `ubuntu-24.04` and runs `org.videolan.vlc.kaspresso` with
  `connectedDebugAndroidTest` (`scripts/ci_emulator_tests.sh`). About 13 minutes end to end, of which ~8 on the
  emulator.

No native build is needed: upstream's `debug` build type takes prebuilt `org.videolan.android:libvlc-all` and
`medialibrary-all` from Maven (`dev` is the one that uses a local libvlcjni build).

Result of the last emulator run on the T1 branch
([run 50647298558](https://github.com/yhtyyar/vlc-android-autotests/actions/runs/50647298558)):

| ID | Test | Result in CI |
|---|---|---|
| TC-001 | `AppLaunchTest` | passed |
| TC-002 | `NavigationTest` | passed |
| TC-003 | `VideoPlaybackTest` | passed |
| TC-004 | `AudioPlaybackTest` | **opt-in** (manual `audio` input): no longer hangs, fails at the Shuffle step, see below |
| TC-005 | `SearchTest` | passed |
| TC-006 | `MoreMenuTest` | passed |
| TC-007 | `SettingsTest` | passed |
| TC-008 | `FileBrowserTest` | passed |
| TC-009 | `NetworkStreamTest` | passed |

The default run executes the 8 tests above (about 8 min); TC-004 runs only with the manual `audio` input. The same
8 passed in the last runs; that is a handful of runs, not a flakiness statistic.

Artifacts of every run (`emulator-test-results`, 14 days): JUnit XML, the Gradle HTML report, full logcat, and
Kaspresso's per-test screenshots (each step and the failure point), video and view-hierarchy dumps. The job
summary has a pass/fail/skip table.

**What CI does not do:**

- Check that video frames are decoded: the emulator uses software rendering, and the player surface is blank in
  screenshots. `VideoPlaybackTest` checks the player controls and their state, not the picture.
- Produce Allure results: on API 30 Kaspresso logs `Could not create Allure results directory`. Kaspresso's own
  screenshots and logs are collected instead.
- Test other API levels, screen sizes, Android TV or physical devices.

## Known limitations

- `AudioPlaybackTest` (TC-004) is opt-in. The hang is gone; the cause is only partly explained (forced
  animations were one cause; why a track left playing slows later tests is not established; see
  `docs/FINDINGS.md`). It still fails at the Shuffle step: the shuffle button stays hidden until the player's
  `canShuffle` is refreshed, which happens only on a playback-state update. The plan is to assert on
  `PlaybackService` state instead of the view (T2).
- When TC-004 ran before them (runs 50606925668, 50612936377, 50621093093), `FileBrowserTest` (124-132 s) and
  `NavigationTest` (88-100 s) were 3-4x slower than usual; without TC-004 (run 50647298558) they take 28 s and
  25 s. So the residue of a TC-004 session (playback, player UI) still slows the next tests, even with the
  service stopped in `@After`.
- Visual demo mode (touches, pointer trail, animations) is off by default; enable it with
  `-Pandroid.testInstrumentationRunnerArguments.demoMode=true`. Animations in CI must stay off.
- Playback tests depend on timing (HUD auto-hide, rescan after pushing media) and use `flakySafely` and `Assume`
  to skip rather than fail when the fixture is not indexed in time.
- Test descriptions and some comments are in Russian.
- Written against one upstream revision; newer VLC versions (Kotlin DSL build files) need the patch reworked.

## Credits

- [VLC for Android](https://code.videolan.org/videolan/vlc-android), © VideoLAN and contributors, GPL-2.0-or-later
  (GitHub mirror: [videolan/vlc-android](https://github.com/videolan/vlc-android)). This project is not affiliated with VideoLAN.
- [Kaspresso](https://github.com/KasperskyLab/Kaspresso) and [Kakao](https://github.com/KakaoCup/Kakao) for the test
  framework; [Allure Kotlin](https://github.com/allure-framework/allure-kotlin) for reporting.

## License

GPL-2.0-or-later, same as VLC for Android; see [LICENSE](LICENSE).
