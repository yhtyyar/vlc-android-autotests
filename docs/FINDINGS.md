# Findings from running the suite

Notes collected while writing the tests and running them on an emulator (Pixel 7a image, API 35),
and later on the GitHub Actions emulator (Pixel 5 profile, API 30, Google APIs image).
They describe VLC for Android at the pinned upstream commit and the test-infrastructure
pitfalls I hit. Each item was confirmed from a UI dump, a stack trace or logcat, not guessed.

## Defects of VLC the tests keep an eye on

All of them are in the pinned upstream commit and were seen on the API 30 emulator of GitHub Actions. All but the seventh
have a test with `knownDefect(...)`: the check runs every time, the test ends as skipped while the defect is there and
fails once VLC is fixed. The names below are the ones in the reports. None of this has been reported to VideoLAN yet, and
I have not looked for existing issues.

1. **Hidden files come back after going up and into the folder again** (TC-018.9). Turn "Show hidden files" off in a
   folder: the hidden file goes. Go up and open the folder again: it is back, with the setting still off.
   `BrowserProvider.fetch()` shows a list saved in `prefetchLists`, read before the setting was changed.
2. **Files stay hidden after the multimedia filter is turned off** (TC-018.10). Open a folder with "Show only multimedia
   files" on and turn it off: other files do not appear. `BrowserProvider.initBrowser()` calls
   `setIgnoreFileTypes(".")` only when the browser is created, and `updateShowAllFiles()` refreshes with the old one.
3. **Selected playlists are counted as zero** (TC-020.10). Select two playlists: the bar says 0.
   `fillActionMode()` in `UiTools.kt` counts tracks, albums, artists, video groups and folders and has no branch for
   `Playlist`. `Genre` has none either; that one I only read in the code.
4. **A folder that was just added has no menu** (TC-017.3). Settings, Media library folders, add a custom path: its row has
   no menu, so it cannot be removed before the screen is opened again. `StorageBrowserAdapter` keeps the list of
   custom folders in `customDirsLocation` and does not read it again after a folder was added.
5. **Tab titles are cut off in seven translations** (TC-022.3). On a screen 392 dp wide Playlists becomes "Listes de le…" in
   French and "Wiedergabe…" in German; also in Catalan, Czech, Hebrew, Hungarian and Romanian. The other nine
   complete translations and Russian fit, and the test fails if one of them stops fitting.
6. **Crash when a selection is saved to a playlist that already has one of the tracks** (TC-022.4). For one duplicate
   `SavePlaylistDialog` passes only the name of the playlist to `duplicate_three_options_secondary`. Languages without a
   singular have one form, "%d … %s", so `getQuantityString` throws `IllegalFormatException`. The test makes the same
   call: it throws in 17 of the translations (`co hi id in ja km ko lo ms my sat th tt vi zgh-MA zh-CN zh-TW`). I have
   not reproduced it through the screens: an exception there would end the process the tests live in.
7. **The delete dialog never stops drawing when animations are off.** `ConfirmDeleteDialog` starts its animation again
   from `onAnimationEnd`. With the animator scale at 0, which is also what "Remove animations" in the accessibility
   settings does, it ends at once, so it is restarted every frame. Espresso cannot get an idle main thread there;
   `DeleteDialogScreen` works through UiAutomator. The cost for the battery was not measured.
8. **The subtitle picker says that there are no media files** (TC-021.3). Pick a subtitle file for a video and open a
   folder that has none, but has a track: "No media files found, please transfer some files to your device or adjust your
   preferences." `FilePickerFragment.onViewCreated()` sets the right text, "No subtitles in this directory", and
   `BaseBrowserFragment.updateEmptyView()` writes the general one over it.

9. **The main screen is redrawn without end** (TC-025.1). While the round button is shown above the bottom bar, the window
   draws a frame at every refresh of the display, with nothing on it changing. `main.xml` ties the button to the top of the
   bar (`layout_anchor="@+id/navigation"`) and also makes it keep clear of the bar (`layout_dodgeInsetEdges="bottom"`, the
   bar has `layout_insetEdge="bottom"`) with a margin of 16 dp. The two rules want the button in different places. Before
   each frame `CoordinatorLayout.onChildViewsChanged()` puts it on the bar (`offsetChildToAnchor`), then lifts it off again
   (`offsetChildByInset`), and each move asks for the next frame. In the method trace of run 51823865933 both moves are
   there once in each of the 18 frames recorded. The cost on a phone, in battery or processor time, was not measured.
   For the tests it was the most expensive defect of all: Espresso waits for an idle main thread before every action, and
   on an emulator that draws slower than the display refreshes there is none. `EndlessRedraw` takes the second rule away
   from the button in all tests but TC-025.1.

10. **The subtitle picker does not go back to the storages** (TC-021.4). Open the internal storage in the picker and press
    Back: the same folder stays, with the path "Browser > Internal memory" above it. The next Back closes the window.
    `FilePickerFragment.browseUp()` clears its own address and calls
    `viewModel.refresh()`, but the address of the provider is a `val`: it reads the old folder again. Seen in run
    51821125260.
11. **Refresh in the menu does not read the open folder again** (TC-018.11). Open a folder in the Browse tab, add a file to
    it with another app, choose Refresh in the menu: the file does not appear. Pulling the list down does show it
    (TC-018.13). A folder is opened in `SecondaryActivity`, and its `ml_menu_refresh` branch only calls `reloadLibrary()`,
    the scan of the media library; `MainActivity.forceRefresh()` asks the fragment first (`IRefreshable`). The log of run
    51843271090 has the scan right after the tap ("Queuing global reload request") and no reading of the folder. Both
    activities also ignore Refresh without a word while a scan is running.

## Observations about VLC for Android

- **The subtitle picker lists names without extensions.** `clip.srt` and `clip.ass` would both be "clip" there; the
  browser shows the whole name. A `.txt` file is offered as subtitles too, with the same icon (run 51795279193).
- **Duplicate navigation ids.** `main.xml` contains both a `BottomNavigationView` and a
  `NavigationRailView`, and both inflate the same `bottom_navigation` menu. `withId(R.id.nav_video)`
  therefore matches two views (`AmbiguousViewMatcherException`). The upstream Espresso suite avoids
  this by deep-linking with `EXTRA_TARGET`; here `MainScreen` scopes the matchers to `R.id.navigation`.
- **Debug build shows an update dialog on every fresh install.** `MainActivity.onCreate()` shows a
  "nightly build update" `AlertDialog` when `KEY_SHOW_UPDATE` is not set, which takes window focus
  from the activity (seen as `WindowLeaked` in logcat). Upstream `BaseUITest` does not seed this
  preference; `KaspressoUITest` does, before the activity launches.
- **Seek buttons are off by default.** `player_overlay_forward` / `player_overlay_rewind` are not in the
  view tree unless the `ENABLE_SEEK_BUTTONS` preference is true (default `false`). The HUD also
  auto-hides after `videoHudDelay` seconds; the video test sets it to `-1` (never hide) to avoid races.
- **Several `audio_list` RecyclerViews at once.** The Artists/Albums/Songs/Genres pages of the audio tab
  are kept alive by the ViewPager, so `R.id.audio_list` is ambiguous unless narrowed with `isDisplayed()`.
- **The first video after an install can start 20 s late: libvlc builds its font cache first.** In run 51561618718
  `rewindSeeksBackByJumpDelay`, the first video test of the run, failed after 20 s with `playing=false, timeMs=0`,
  before any seek. The libvlc thread that opens the video logged `Building font databases.` and stayed silent for
  20.05 s; Fontconfig cache files appeared at the end of that gap, and the codec opened within 0.3 s after it. In the
  next video tests of the same run the same step took under 0.03 s. In eight other saved runs the first video waited
  9-16 s for the same step, so the old 20 s limit was close to the edge every time. Why it takes that long on this
  emulator is not established, and I have not measured it on a phone. `PlayVideo` now waits up to 60 s for the start;
  the limits of the other checks are unchanged.
- **Streams entry.** In the More tab the click listener is attached to the `TitleListView`'s inner
  `action_button`, not to the view itself; clicking the view is a silent no-op.
- **The Directories tab root is `MainBrowserFragment`** (Favorites / Local / Network rows), not
  `FileBrowserFragment`; the latter is one level deeper.
- **History section is hidden when empty** (`MoreFragment` calls `setGone()`), so its visibility depends
  on what ran before in the same process.
- **Audio playback hang (TC-004): gone, cause only partly explained.** Not a libvlc bug: the
  `waiting decoder fifos to empty` line only marks the end of the 60 s fixture.
  1. **Established.** `KaspressoConfig` / `KaspressoUITest` set window, transition and animator scale to 1.0
     and turned on `show_touches` / `pointer_location` before every test, overriding the emulator's disabled
     animations. With that, the first Espresso click while a track played failed with `AppNotIdleException` /
     `PerformException` after the 3 min idling timeout. These overlays and animations are now opt-in
     (`demoMode=true`); the default run pins all three scales to 0, and the same click took 5 s
     (run 50549012654).
  2. **Established, mechanism not.** With animations off, a track left playing after TC-004 still made the
     next test (`MoreMenuTest`) crawl: Espresso steps took 2 and 4 minutes (`AppNotIdleException`), and
     the watchdog and snapshot artifacts of run 50551266550 showed `RenderThread` at ~70% CPU (`100%sys / 85%host`
     for the VM), the main thread inside `HardwareRenderer.nSyncAndDrawFrame`, and a new sync barrier in the
     main looper in every sample (`barrier=1679 ... 9129`). Stopping the playback service in `@After` removed
     the hang: no test hung and the suite finished in about 8 minutes (runs 50606925668, 50612936377,
     50621093093).
  3. **Hypothesis, not confirmed.** I suspected `MiniVisualizer` (upstream `gui/view/MiniVisualizer.kt`, three
     `ObjectAnimator`s with `repeatCount = INFINITE` in the playing row). But run 50551266550 had
     `animator_duration_scale = 0`, and on API 26+ a `ValueAnimator` at scale 0 ends immediately instead of
     repeating, so those animators may not be the source of the per-frame redraws. Which view invalidates
     every frame, or whether the load comes from software rendering of the playing player UI alone, was not
     isolated, and I did not spend CI runs on it.
  4. **Not explained.** `FileBrowserTest` (124-132 s) and `NavigationTest` (88-100 s) were 3-4x slower than
     usual when they ran after TC-004, even with the service stopped; without TC-004 (run 50647298558) they
     took 28 s and 25 s. Not seen since the move to Kaspresso waits: in runs 51561618718 and 51561618835 both ran after
     nine audio tests and took 24-31 s. Which change removed the slowdown was not isolated.
  I would not file this upstream: nothing shows an app defect, only a slow software renderer.
  Once playback worked, TC-004 itself had wrong assumptions (never reached before, the click hung): a row tap
  only starts playback and shows the mini player (the test now taps the header to expand it); the fixtures
  have no tags, so the app hides the artist view; a tap queues one track and the app hides the shuffle button
  for a short queue.
  **Hidden Shuffle: cause found.** `PlaylistManager.canShuffle()` is `size > 2`. With one or two queued tracks
  the app offers no shuffle at all, which is why the button was missing in the first versions of TC-004 (the
  earlier suspicion about a refresh on playback-state updates was not the cause). Confirmed by the
  test `shuffleIsNotOfferedForTwoTracks` (service `canShuffle == false` and the button hidden for two tracks);
  `shuffleTogglesOnAndOff` queues three tracks. TC-004 is back in the regular run (26/26 in run 50759733226).
- **Observation: about 60 s of waiting for an idle main thread in audio tests after the first.** From the
  second audio test on, each test lost about 100 s before its first step: about 13 s in `ensureAppIsOpen`
  and about 60 s while Espresso waited for the main thread to become idle. The Espresso idle message names the
  queue: it always holds `android.widget.ViewFlipper$2` (`EmptyLoadingStateView`). The cause is not proven.
  What the runs show:
  1. Run 50688121654: after a player session every UiAutomator find and click ran into its 10 s idle
     timeout (`Could not detect idle state`), five times, about 50 s in `ensureAppIsOpen` per test. The
     UiAutomator idle wait is now 1 s; `ensureAppIsOpen` took about 13 s afterwards (run 50754492557) and
     logs its duration.
  2. The remaining ~60 s of Espresso idle waiting did not go away with that change.
  3. Hypothesis: the app (or the service that outlives the activity) keeps the main thread busy or keeps
     sending accessibility events after a player session. A hidden activity does not draw, so `baseTearDown`
     calls `pressHome()` before `ActivityScenarioRule` closes the activity: a watchdog dump of run 50681716548
     showed the instrumentation thread in `Instrumentation.waitForIdleSync()` for 29 minutes. That the
     activity keeps redrawing there is also a hypothesis.
  4. Checked and ruled out: the library indexing the suite's own recordings. With `.nomedia` in `Documents/` (run
     51545716300) the audio tests took as long as without it (run 51545716351): 111-139 s and 106-134 s.
  Next step (T3): run with Android Test Orchestrator and `clearPackageData`, so every test starts a fresh
  process, and compare the per-test time.
- **After `next()` the previous track plays on for a moment.** `PlaylistManager.next()` changes the current index at
  once, but the new file is opened by a coroutine (`playIndex` -> `PlayerController.startPlayback`). Until then the old
  track keeps playing and the service reports its time. My test took "index 1, time over 1 s" for "the second track
  plays" and sent `pause()` in that gap; the pause went to the old track and was lost. The test then failed 10 s later
  with the time at about 9110 ms, simply how far the second track had played (runs 50812116248, 50828875638). I first
  read that as a position stuck after a seek; it was a race in the test. `awaitTrackPlaying` now asks libvlc which file
  is loaded and how far it is.
- **A slow tap on Next or Previous winds the track instead of changing it.** `AudioPlayer.LongSeekListener` treats a
  touch of one second or longer as a seek. An Espresso click waits for an idle main thread between touch down and touch
  up; in run 51545716351 that took 7 s (`Overslept and turned a tap into a long press`), and the test found the first
  track at 337 s instead of the second track. A longer `long_press_timeout` does not help, the second is VLC's own
  limit. The tests tap these two buttons through Kautomator (UiAutomator), which does not wait for idle in between.
- **Espresso turns a tap into a long press on a loaded emulator.** logcat: `MotionEvents: Overslept and turned
  a tap into a long press`; a card tap in `FileBrowserTest` entered selection mode and the test failed once
  (run 50549012654). Default mode sets `long_press_timeout` to 2000 ms and restores the original value after each test.
- **"What's new" sheet on a fresh install.** `MainActivity` shows `WhatsNewDialog` ("What's new in VLC
  for Android 3.7") when `KEY_SHOW_WHATS_NEW` is true and `KEY_LAST_WHATS_NEW` is not 3.7. On a clean CI
  emulator it covered the main screen after a launcher start; `KaspressoUITest` now sets the preference
  to false, like `KEY_SHOW_UPDATE`.
- **Empty library hides the video grid.** With no media, `video_grid`'s `SwipeRefreshLayout` is `GONE` and
  the empty state ("No media files found") is shown; a test that expects the grid on a fresh device fails.
- **Storages section is not clickable as a whole.** Like Streams, `local_browser_entry` is a
  `TitleListView`; the click handler is on the cards of its inner `R.id.list`.

## Test-infrastructure pitfalls

- `GrantPermissionRule` throws `IllegalArgumentException: Unknown permission` for permissions that do
  not exist on the running API level (`READ_MEDIA_*` and `POST_NOTIFICATIONS` appear in API 33), so the
  permission list is built from `Build.VERSION.SDK_INT`.
- Kaspresso's screen recordings land in `/storage/emulated/0/Documents/`, and the VLC media library
  indexes them as videos. Tests must look for their own fixture by name instead of "any video". `NavigationTest`
  silently relied on this: it expects the video grid, which VLC hides when the library is empty, and it failed as soon
  as the recordings were kept out of the library with a `.nomedia` file (run 51545716300). It now brings its own video,
  and `scripts/ci_emulator_tests.sh` puts `.nomedia` there.
- A long-lived emulator accumulates those artifacts and makes a library rescan very slow; `TestMediaProvider` waits
  up to 60 s for the fixtures and then fails the test.
- `getExternalFilesDir(null)` of the androidTest context returns `null`; staging files must use the
  target app's context.
- Kaspresso's `withAllureSupport()` is deprecated upstream; no verified replacement yet.
- On the API 30 CI emulator Kaspresso logs `AllureResultsWriteException: Could not create Allure results
  directory` for every step, so no Allure results are produced there. Not investigated.
- **Shell cannot copy fixtures out of `Android/data` on Android 11.** The old `TestMediaProvider` staged
  files in the app's external files dir and ran `cp` as shell; on API 30 the copy silently produced
  nothing usable (MediaProvider: `AccessDeniedException` for the target), so playback tests were
  skipped by `Assume`. Fixtures are now written through `MediaStore.Downloads` from the app process, and
  a missing file fails the test instead of skipping it.
- **`Medialibrary.forceRescan()` does not discover new files**; it re-parses known media. A freshly
  written `sample_video.mp4` was never indexed until `reload()` was used.
- **All-files access on Android 11+.** VLC's onboarding asks for `MANAGE_EXTERNAL_STORAGE`;
  `READ_EXTERNAL_STORAGE` alone is not how the app is meant to run there. The base test grants it with
  `appops set` from shell before the activity starts.
- The default AVD profile of android-emulator-runner is a 320x640 screen; CI uses `pixel_5`.
