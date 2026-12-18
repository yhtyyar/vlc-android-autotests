# Findings from running the suite

Notes collected while writing the tests and running them on an emulator (Pixel 7a image, API 35).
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
- **Possible native hang (not root-caused).** During the audio playback scenario, libvlc logged
  `input: EOF reached` followed by an endless `waiting decoder fifos to empty`, and the instrumentation
  process hung. Reproduced several times on one emulator; needs investigation on a clean environment.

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
