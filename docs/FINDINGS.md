# Findings from running the suite

Notes collected while writing the tests and running them on an emulator (Pixel 7a image, API 35),
and later on the GitHub Actions emulator (Pixel 5 profile, API 30, Google APIs image).
They describe VLC for Android at the pinned upstream commit and the test-infrastructure
pitfalls I hit. Each item was confirmed from a UI dump, a stack trace or logcat, not guessed.

## Observations about VLC for Android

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
- **Streams entry.** In the More tab the click listener is attached to the `TitleListView`'s inner
  `action_button`, not to the view itself; clicking the view is a silent no-op.
- **The Directories tab root is `MainBrowserFragment`** (Favorites / Local / Network rows), not
  `FileBrowserFragment`; the latter is one level deeper.
- **History section is hidden when empty** (`MoreFragment` calls `setGone()`), so its visibility depends
  on what ran before in the same process.
- **Audio playback hang (TC-004): cause found.** Not a libvlc bug: the `waiting decoder fifos to empty`
  line only marks the end of the 60 s fixture. Evidence from CI runs 50551266550 and 50606925668 (artifacts
  `main-looper-watchdog.txt`, `snapshot-N.txt`):
  1. `KaspressoConfig` / `KaspressoUITest` set window, transition and animator scale to 1.0 and turned on
     `show_touches` / `pointer_location` before every test, overriding the emulator's disabled animations.
     With that, the first Espresso click while a track played failed with `AppNotIdleException` /
     `PerformException` after the 3 min idling timeout. These overlays and animations are now opt-in
     (`demoMode=true`); the default run pins all three scales to 0. After that change the same click took 5 s.
  2. A track that is left playing still starves the following tests. The playing row of the track list shows
     `MiniVisualizer` (upstream `gui/view/MiniVisualizer.kt`): three `ObjectAnimator`s with
     `repeatCount = INFINITE`, so the view redraws every frame. On the software-GL emulator (swiftshader,
     2 vCPU) the dump showed: `RenderThread` at ~70% CPU with `100%sys / 85%host` for the VM, the main thread
     inside `HardwareRenderer.nSyncAndDrawFrame`, a new sync barrier on the main looper in every sample
     (`barrier=1679, 2509, 3748, 5551, 7342, 9129`), and Espresso actions in `MoreMenuTest` taking 2 and 4
     minutes (`AppNotIdleException`). The service outlives the activity, so the damage hit the next test, not
     TC-004. `AudioPlaybackTest` now stops the playback service in `@After`; with that, no test
     hung and the whole suite finished in about 8 minutes (run 50606925668; run 50612936377 the same).
     `FileBrowserTest` (124-132 s) and `NavigationTest` (88-100 s) were still 3-4x slower than
     usual when they ran after TC-004; without TC-004 (run 50647298558) they took 28 s and 25 s, so a TC-004
     session leaves something behind that slows the next tests (not isolated). The mechanism (infinite animators + software rendering) is inferred from the dumps and the
     source; I did not isolate `MiniVisualizer` by disabling it, so treat it as the best-supported cause.
  3. Whether this is an app bug: an infinite animator on a list row is normal on real hardware; it only
     breaks Espresso's idle detection on a software renderer. I would not file it upstream.
  Once playback worked, TC-004 itself had wrong assumptions (never reached before, the click hung): a row tap
  only starts playback and shows the mini player (the test now taps the header to expand it); the fixtures
  have no tags, so the app hides the artist view; a tap queues one track and the app hides the shuffle button
  for a one-track queue (`canShuffle`), which is refreshed only on a playback-state update, not on append.
  The test now enqueues the second track through `PlaybackService.append` and waits for the button in the
  Shuffle step. That still failed in run 50621093093 (button still hidden), so TC-004 is opt-in again (manual
  `audio` input); the next step is to assert on `PlaybackService` state instead of the view.
- **Espresso turns a tap into a long press on a loaded emulator.** logcat: `MotionEvents: Overslept and turned
  a tap into a long press`; a card tap in `FileBrowserTest` entered selection mode and the test failed once
  (run 50549012654). Default mode sets `long_press_timeout` to 2000 ms for the run and restores 400.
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
  indexes them as videos. Tests must look for their own fixture by name instead of "any video".
- A long-lived emulator accumulates those artifacts and makes `Medialibrary.forceRescan()` very slow;
  `TestMediaProvider.rescanAndAwait()` bounds the wait at 30 s.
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
