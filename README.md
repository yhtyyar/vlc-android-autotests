# vlc-android-autotests

[![CI](https://github.com/yhtyyar/vlc-android-autotests/actions/workflows/ci.yml/badge.svg)](https://github.com/yhtyyar/vlc-android-autotests/actions/workflows/ci.yml)
[![Emulator](https://github.com/yhtyyar/vlc-android-autotests/actions/workflows/emulator.yml/badge.svg)](https://github.com/yhtyyar/vlc-android-autotests/actions/workflows/emulator.yml)

UI autotests for [VLC for Android](https://code.videolan.org/videolan/vlc-android), written by me in Kotlin on
[Kaspresso](https://github.com/KasperskyLab/Kaspresso) (Espresso / UiAutomator / Kakao). The suite is written as
manual-tester-style scenarios (TC-001 … TC-012): numbered steps, screenshots per step, Allure annotations. The player
tests (TC-003, TC-004) check every control twice: on what the screen shows and on what the playback service did, and
the interruption tests (TC-010 … TC-012) take the player away from the app: rotation, a lost network, a call.

There is no `Thread.sleep` in the suite. Waiting for the app is Kaspresso's job: Kakao checks retry by themselves,
`flakySafely` waits for a state of the playback service, `continuously` checks that a paused track stays where it is,
and repeated actions (play a track, play a video, show the video controls) are `Scenario`s. CI fails on a sleep or a
raw `onView` in the tests.

The repository contains only my code. It is laid over a pinned upstream commit by `scripts/apply.sh`, so nothing
from VLC is copied here.

## Test cases

24 tests, TC-001 … TC-012. Two of them need an ADB server on the host (see below) and are skipped without it, so a
plain emulator run reports 22 passed and 2 skipped.

| ID | Class | Priority | What is asserted |
|---|---|---|---|
| TC-001 | `AppLaunchTest` | Blocker | Launch from the launcher icon (Home, app list, tap): the bottom navigation is shown and the Video tab opens |
| TC-002 | `NavigationTest` | Blocker | Each bottom-navigation tab (Video, Audio, Browse, Playlists, More) opens and shows its content; back to Video |
| TC-003.1 | `VideoPlaybackTest` | Critical | A tapped video plays (service) and the HUD shows title, seek bar, time and length; the time advances |
| TC-003.2 | `VideoPlaybackTest` | Critical | Pause: button offers Play, service paused, time stands still (±300 ms); Play: service plays, time advances |
| TC-003.3 | `VideoPlaybackTest` | Normal | Forward moves the position by the configured jump delay (service time, ±tolerance) |
| TC-003.4 | `VideoPlaybackTest` | Normal | Rewind moves the position back by the jump delay |
| TC-003.5 | `VideoPlaybackTest` | Normal | Back leaves the player: the video grid is shown, the player overlay is gone |
| TC-004.1 | `AudioPlaybackTest` | Critical | A tapped track plays, the player shows title, time, timeline and length; the queue holds one track |
| TC-004.2 | `AudioPlaybackTest` | Critical | Pause: button offers Play, service paused, time stands still (±300 ms); Play: service plays, time advances |
| TC-004.3 | `AudioPlaybackTest` | Critical | Next: the service moves to the next queued track, which starts near 0 and is shown in the title |
| TC-004.4 | `AudioPlaybackTest` | Normal | Previous within 5 s goes back to the first track (second track reached through the service, not the Next button) |
| TC-004.5 | `AudioPlaybackTest` | Normal | Previous after more than 5 s on the second track restarts it (same index, time < 5 s), it does not go to the first track |
| TC-004.6 | `AudioPlaybackTest` | Critical | Shuffle on and off with three tracks queued: button description and service state |
| TC-004.7 | `AudioPlaybackTest` | Normal | With two tracks queued the app offers no shuffle (`canShuffle` false, button hidden) |
| TC-004.8 | `AudioPlaybackTest` | Critical | Repeat cycles none, all, single, none: button description and service repeat mode |
| TC-004.9 | `AudioPlaybackTest` | Normal | Back collapses the player to the audio list; playback goes on |
| TC-005 | `SearchTest` | Normal | The toolbar search opens, accepts a query and closes |
| TC-006 | `MoreMenuTest` | Normal | Every More entry is present; Streams and Settings open and Back returns |
| TC-007 | `SettingsTest` | Normal | The settings list opens, scrolls to its end and back to its start (checked with `canScrollVertically`) |
| TC-008 | `FileBrowserTest` | Normal | The Directories tab root (Favorites / Local / Network) and entry into Local |
| TC-009 | `NetworkStreamTest` | Normal | The Streams screen accepts and clears a URL |
| TC-010 | `ScreenRotationTest` | Critical | Rotation while a track plays, twice: the orientation really changes (resumed activity), the player is still on screen, the queue still holds one track and the time goes on from where it was |
| TC-011 | `NetworkLossTest` | Critical | A network stream, then `device.network.disable()`: playback stalls; with the network back the same stream plays again. Needs an ADB server |
| TC-012 | `IncomingCallTest` | Critical | `device.phone.emulateCall()` over the audio player: the player gives the audio up, and after `cancelCall` VLC is in front again with the same track, playing on. Needs an ADB server |

The fixtures are generated by `scripts/gen_media.sh`: one 300 s video and three 600 s mp3 files (440, 660 and 880 Hz).
TC-004 is part of the regular run. It was opt-in and failed at the Shuffle step in an earlier version; the cause was
that `PlaylistManager.canShuffle()` is `size > 2`, so the Shuffle button does not exist for a queue of one or two
tracks (`TestMediaProvider.kt` now provides three tracks; `shuffleIsNotOfferedForTwoTracks` pins the rule, see
`docs/FINDINGS.md`).

TC-011 and TC-012 drive the emulator itself (`device.network`, `device.phone`), which Kaspresso can only do through
its ADB server: `java -jar adbserver-desktop.jar` on the host, and the suite run with `-e adbServer true`. Without
that flag both are skipped by an assumption rather than failed, and they are not part of the CI run, which starts no
such daemon. TC-010 needs nothing: it asks the ADB server to rotate the device when one is there, and falls back to
UiAutomator's own rotation when it is not.

### Android TV

VLC ships one APK, and on a television its launcher entry is `MainTvActivity`, the leanback UI of the upstream
`application/television` module the app module already depends on. Seven more tests (TC-101 ... TC-107) drive that
UI with a remote control instead of a finger: where the focus is after each key, whether it is visible, whether
Back returns it to the card it left, whether the centre key and the media key reach the playback service, and
whether any burst of keys can leave the screen with nothing focused. On a television an element the D-pad cannot
reach does not exist, and none of that is reachable with `click()`. What is covered, how it is written and what has
not been verified by a run is in [`docs/ANDROID_TV.md`](docs/ANDROID_TV.md); the workflow is manual
(`.github/workflows/emulator-tv.yml`), because it is a second emulator run as long as the phone one.

Not covered: equalizer, subtitles, playlist creation, TV search (`MainTvFragment` shows the search orb only with
Play Services, which a plain `android-tv` image has not). Playlist creation has no standalone flow in the app, only
the "Add to playlist" context menu, which the upstream Espresso tests already cover.

Six of the app-facing findings are written up as bug reports in
[Issues](https://github.com/yhtyyar/vlc-android-autotests/issues?q=is%3Aissue+label%3Aupstream): steps, expected
versus actual, the artifact that shows it, severity and a "done when". They describe VLC for Android at the pinned
commit, not this suite, and they are filed here rather than upstream: I have only reproduced them on an emulator.
The rest of the notes, including the test-infrastructure pitfalls, stay in `docs/FINDINGS.md`.

## Kaspresso, not bare Espresso

Kaspresso is Espresso underneath, so the question is what it adds. Every item below is something this suite
actually ran into; the file is where it is solved.

| What bare Espresso does | What the suite does instead |
|---|---|
| `Thread.sleep` around anything asynchronous, because there is no idling resource for the playback service | `flakySafely` retries the assertion until the service reports the state (`utils/PlaybackProbe.kt`), `continuously` checks that a paused track *stays* put. CI fails the build on a sleep (`scripts/lint_tests.sh`) |
| `onView(allOf(withId(...), isDescendantOfA(...)))` repeated in every test | The view is named once as a Page Object (`screens/`) and used through Kakao. Only four matchers are hand-written, and they are the ones Kakao has no word for (`matchers/VlcMatchers.kt`) |
| A tap on Next that the loaded emulator turns into a long press, because Espresso waits for an idle main thread between touch down and touch up | The same two buttons are driven through Kautomator (UiAutomator), which does not wait for idle. This is a real VLC behaviour, written up as [issue #4](https://github.com/yhtyyar/vlc-android-autotests/issues/4) |
| No way to stage a lost network, an incoming call or a rotation from inside the test process | `device.network`, `device.phone` and `device.exploit` do it from the host (TC-010 … TC-012). This is the part of a media player that breaks in the field and that bare Espresso cannot reach at all |
| A failure is a stack trace: "no view matches" — of a screen nobody can see any more | Every step is named (`step("...")`), screenshotted, and on failure the view hierarchy is dumped next to the screenshot (`KaspressoConfig.kt`), so a wrong matcher is told apart from a screen that is genuinely wrong |
| A system dialog ("isn't responding", a permission prompt) silently fails the next assertion | Kaspresso's system-dialogs safety closes them; the permissions the API level actually has are granted before the activity starts (`KaspressoUITest.kt`) |
| The test reads as code | The test reads as a manual test case: numbered steps with Allure annotations, so the report is the same artifact a manual tester would hand over |

Two of the interruption tests need Kaspresso's ADB server (`adbserver-desktop.jar`) on the host, which no pipeline
here starts. They are skipped with the reason in the report rather than passing quietly — the same rule the rest of
the suite follows: a test that did not really run must not look green.

## Layout

```
kaspresso/                       copied into org.videolan.vlc.kaspresso of the upstream app module
  KaspressoConfig.kt             Kaspresso.Builder: Allure support, view-hierarchy dump on a failed step; demo mode opt-in
  KaspressoUITest.kt             base TestCase: permissions by API level, activity rule, device settings
  scenarios/                     Kaspresso Scenarios: PlayAudioTrack, PlayVideo, ShowVideoControls
  screens/                       Page Objects (KScreen): Main, Player, AudioPlayer, Settings, More, ...
  matchers/                      custom Hamcrest matchers
  utils/AppLauncher.kt           opens VLC from the launcher, closes the dialogs that can cover the main screen
  utils/PlaybackProbe.kt         reads and drives the playback service; awaitPlayback / awaitTrackPlaying on flakySafely
  utils/TestMediaProvider.kt     pushes media fixtures to the device and waits until the library lists them
  utils/MainLooperWatchdog.kt    logs what the main thread is doing when a test runs longer than 90 s
  utils/AdbServerSupport.kt      skips the tests that need Kaspresso's ADB server when the host is not running one
  tests/                         TC-xxx test classes
  tv/                            Android TV: TvUITest (MainTvActivity) and Remote (the D-pad, focus queries)
  screens/tv/                    Page Object of the leanback home screen
  tests/tv/                      TC-101 ... TC-107, the remote-control tests
patches/build.gradle.patch       adds Kaspresso / Allure dependencies to application/app/build.gradle
patches/mutants/                 deliberately broken app builds for mutation runs (noop-controls)
scripts/apply.sh                 fetches pinned upstream, applies the patch, copies tests, generates media
scripts/gen_media.sh             ffmpeg: 640x360 test-pattern video, three sine-tone mp3 files (no third-party media)
scripts/l10n_check.py            compares the 74 translations of the app with English; tests in scripts/tests
scripts/l10n_baseline.json       known localization findings, only new ones fail the check
scripts/lint_tests.sh            the static rules all three CIs check: no sleep, no raw onView
scripts/run_with_recording.sh    runs tests on a connected device with screenrecord and Allure results pull
scripts/ci_emulator_tests.sh     CI: runs the suite on the booted emulator, collects JUnit XML, logcat, screenshots
scripts/ci_emulator_tv_tests.sh  CI: the Android TV part of the suite on a leanback emulator
scripts/ci_setup_android.sh      CI: commandline tools, Gradle and OS packages on a bare container
scripts/boot_emulator.sh         CI: creates and boots the AVD and waits until it is usable (GitLab, Jenkins)
scripts/junit_summary.py         CI: JUnit XML -> Markdown table for the job summary
docs/FINDINGS.md                 what I found in VLC and in the test setup while writing the suite
docs/MUTATION.md                 mutation run: does the suite fail when the player controls do nothing
docs/LOCALIZATION.md             localization check: crashes, wrong numbers and wrong meaning found in the translations
docs/CI.md                       the three pipelines side by side, and what is not verified by a run
docs/ANDROID_TV.md               what the TV suite covers, why focus is the subject, what is unverified
.github/workflows/               GitHub Actions: ci.yml (static check, compile), emulator.yml (suite),
                                 emulator-tv.yml (the TV suite, manual)
.gitlab-ci.yml                   GitLab CI: the same stages, the emulator run manual or scheduled
Jenkinsfile                      Jenkins: the same stages, parameters API_LEVEL / MUTANT / RUN_EMULATOR
```

Tests are split into layers: test classes only describe steps; scenarios hold the steps several tests share; Page
Objects own view ids and matchers; utils own device and media handling. View ids come from the app's layouts, not from guesses.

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

Three pipelines over the same scripts: GitHub Actions, GitLab CI (`.gitlab-ci.yml`) and Jenkins
(`Jenkinsfile`). The stages are the same; what each system has to supply itself (JDK, SDK, emulator) and
what has never been run is in [`docs/CI.md`](docs/CI.md). Only the GitHub workflows have runs behind them
(the badges above); the GitLab and Jenkins pipelines are written, reviewed and unexecuted.

The two GitHub Actions workflows, both on the pinned upstream with the tests applied by `scripts/apply.sh`:

- **CI** (`ci.yml`), every PR and push to `main`: no sleeps and no raw `onView` in the tests, then
  `:application:app:compileDebugAndroidTestKotlin`.
- **Emulator** (`emulator.yml`), on push to `main` when tests, scripts, the patch or the workflow change, and
  manually: builds the `debug` APK and the androidTest APK, boots an API 30 x86_64 emulator (Google APIs image,
  Pixel 5 profile, KVM, cached AVD snapshot) on `ubuntu-24.04` and runs `org.videolan.vlc.kaspresso` with
  `connectedDebugAndroidTest` (`scripts/ci_emulator_tests.sh`). About 20-24 minutes on the
  emulator, more with build and emulator start. A manual `mutant` input runs the suite against a deliberately broken
  app (`docs/MUTATION.md`).

No native build is needed: upstream's `debug` build type takes prebuilt `org.videolan.android:libvlc-all` and
`medialibrary-all` from Maven (`dev` is the one that uses a local libvlcjni build).

Result of the last full emulator runs, two parallel runs of the same commit `c9bb3f7`
([51568048081](https://github.com/yhtyyar/vlc-android-autotests/actions/runs/51568048081),
[51568053473](https://github.com/yhtyyar/vlc-android-autotests/actions/runs/51568053473)): **21 of 21 tests passed in
both**, in 22 and 20 minutes. The suite held 21 tests at that commit; TC-010 … TC-012 came after it and have not
been through a full run yet. On the commit before it one of two runs was red (20 of 21): the first video started too
late for a 20 s wait, see the font cache entry in `docs/FINDINGS.md`. Two green runs are not a flakiness statistic. The
main suite has a 45 minute limit in `scripts/ci_emulator_tests.sh`.

Artifacts of every run (`emulator-test-results-<part>`, 14 days): JUnit XML, the Gradle HTML report, full logcat, and
Kaspresso's per-test screenshots (each step and the failure point), video and view-hierarchy dumps. The job
summary has a pass/fail/skip table.

**What CI does not do:**

- Check that video frames are decoded: the emulator uses software rendering, and the player surface is blank in
  screenshots. `VideoPlaybackTest` checks the player controls and their state, not the picture.
- Produce Allure results: on API 30 Kaspresso logs `Could not create Allure results directory`. Kaspresso's own
  screenshots and logs are collected instead.
- Test other API levels, screen sizes, Android TV or physical devices.
- Raise a call or take the network away by itself: that is Kaspresso's ADB server on the host, which the job does
  not start, so TC-011 and TC-012 are skipped there and only run locally.

## Known limitations

- The audio tests after the first lose about 100 s each before their first step (observation, details in
  `docs/FINDINGS.md`): about 13 s in `ensureAppIsOpen` and about 60 s while Espresso waits for the main thread to
  become idle; the message names the queue, which always holds `android.widget.ViewFlipper$2`
  (`EmptyLoadingStateView`). The cause is not proven. The analysis is planned in T3 (Android Test Orchestrator with
  `clearPackageData`, so each test starts in a fresh process).
- Visual demo mode (touches, pointer trail, animations) is off by default; enable it with
  `-Pandroid.testInstrumentationRunnerArguments.demoMode=true`. Animations in CI must stay off.
- Playback tests depend on timing (HUD auto-hide, rescan after pushing media). They wait for conditions,
  and a fixture that is not indexed in time fails the test; nothing is skipped.
- Test descriptions and some comments are in Russian.
- Written against one upstream revision; newer VLC versions (Kotlin DSL build files) need the patch reworked.

## Credits

- [VLC for Android](https://code.videolan.org/videolan/vlc-android), © VideoLAN and contributors, GPL-2.0-or-later
  (GitHub mirror: [videolan/vlc-android](https://github.com/videolan/vlc-android)). This project is not affiliated with VideoLAN.
- [Kaspresso](https://github.com/KasperskyLab/Kaspresso) and [Kakao](https://github.com/KakaoCup/Kakao) for the test
  framework; [Allure Kotlin](https://github.com/allure-framework/allure-kotlin) for reporting.

## License

GPL-2.0-or-later, same as VLC for Android; see [LICENSE](LICENSE).
