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
- **Audio playback hang (not root-caused, reproduced in CI).** Locally (API 35): libvlc logged
  `input: EOF reached` followed by an endless `waiting decoder fifos to empty`, and the instrumentation
  process hung. On the CI emulator (API 30, run 50507224247) with real media: the click on the track
  started playback (AudioTrack delivered ~60 s of audio, then libvlc logged
  `waiting decoder fifos to empty`), but Espresso's `perform(click())` never got an idle main thread and
  failed with `PerformException` after the 3-minute idling timeout; the instrumentation then did not
  finish and was killed at the 10-minute limit. Whether the app or the test (Espresso waiting on a
  busy main looper during playback) is at fault is not established. `AudioPlaybackTest` is excluded
  from the default CI run for this reason; the manual `audio` input of the Emulator workflow runs it.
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
