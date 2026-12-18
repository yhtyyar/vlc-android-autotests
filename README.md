# vlc-android-autotests

[![CI](https://github.com/yhtyyar/vlc-android-autotests/actions/workflows/ci.yml/badge.svg)](https://github.com/yhtyyar/vlc-android-autotests/actions/workflows/ci.yml)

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
  KaspressoConfig.kt             Kaspresso.Builder: Allure support, visible touches, animations on
  KaspressoUITest.kt             base TestCase: permissions by API level, activity rule, launch from launcher
  screens/                       Page Objects (KScreen): Main, Player, AudioPlayer, Settings, More, ...
  matchers/                      custom Hamcrest matchers
  utils/TestMediaProvider.kt     pushes media fixtures to the device and waits for a library rescan
  tests/                         TC-xxx test classes
patches/build.gradle.patch       adds Kaspresso / Allure dependencies to application/app/build.gradle
scripts/apply.sh                 fetches pinned upstream, applies the patch, copies tests, generates media
scripts/gen_media.sh             ffmpeg: 640x360 test-pattern video, two sine-tone mp3 files (no third-party media)
scripts/run_with_recording.sh    runs tests on a connected device with screenrecord and Allure results pull
docs/FINDINGS.md                 what I found in VLC and in the test setup while writing the suite
```

Tests are split into three layers: test classes only describe steps; Page Objects own view ids and matchers; utils
own device and media handling. View ids come from the app's layouts, not from guesses.

## Run locally

Requirements: JDK 17, Android SDK, Gradle 9.3.1 (upstream does not commit a wrapper), ffmpeg, git, an emulator or device.

```bash
scripts/apply.sh                      # clones upstream at the pinned SHA into ./.upstream and overlays the tests
cd .upstream
echo "sdk.dir=$ANDROID_HOME" > local.properties

# compile only, no device needed
gradle :application:app:compileDebugAndroidTestKotlin

# run on a connected device (the app needs libvlc native libraries, see below)
gradle :application:app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.package=org.videolan.vlc.kaspresso
```

The pinned upstream commit is `cfee6d308b77` (Groovy build files). The upstream Espresso tests stay in the checkout;
the package filter above runs only this suite.

## CI

GitHub Actions (`.github/workflows/ci.yml`) on every push and PR: checks out the pinned upstream, applies the tests and
runs `:application:app:compileDebugAndroidTestKotlin`.

**What CI does not do:** it does not run the tests. Running them needs the libvlc native libraries (a full native build
of VLC, hours of work), so CI uses only the libvlcjni Java sources to compile. An emulator job exists as a manual
`workflow_dispatch` option, but it is experimental: the same job failed in my fork, and I have not got a green emulator
run in CI. The tests were run by hand on a local emulator (API 35), where individual scenarios passed; a full green
run of all nine in one go is not demonstrated.

## Known limitations

- `AudioPlaybackTest` (TC-004) has hung the instrumentation process in libvlc's decoder on my emulator; see
  `docs/FINDINGS.md`.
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
