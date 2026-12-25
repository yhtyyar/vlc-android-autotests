# Mutation runs: do the tests fail when the app is broken?

A test that checks a control must fail when the control is broken. To see whether the suite does that, the app under
test is built with a deliberate defect (a *mutant*) and the tests of that part of the app run against it. A test that stays
green (a *survivor*) is either expected (it does not touch the broken code) or a weak spot.

## The mutant `noop-controls`

`patches/mutants/noop-controls.patch` adds `return` at the top of these handlers of the pinned upstream, so the click
does nothing:

- audio player (`AudioPlayer.kt`): `onPlayPauseClick`, `onNextClick`, `onPreviousClick`, `onRepeatClick`, `onShuffleClick`;
- video player (`VideoPlayerActivity.kt`): `jump` (Forward and Rewind) and `doPlayPause`.

`scripts/apply.sh` applies it after the normal patch when `MUTANT=noop-controls` is set.

## How to run

GitHub: Actions, workflow **Emulator**, *Run workflow*, input `mutant` = `noop-controls`. The run is expected to be
red. The job summary starts with "Mutation run: noop-controls — expected red, survivors listed below" and lists the
tests that passed; everything else in the table is a killed test. Leave `mutant` empty for a normal run.

## Expected survivors

Tests that do not click a broken control stay green:

- TC-004.1 (starts playing), TC-004.7 (no shuffle for two tracks), TC-004.9 (Back);
- TC-003.1 (video starts, HUD), TC-003.5 (Back);
- TC-001, TC-002, TC-005 … TC-009 (no player controls).

Every test that clicks Play/Pause, Next, Previous, Shuffle, Repeat, Forward or Rewind must be killed:
TC-004.2, .3, .4, .5, .6, .8 and TC-003.2, .3, .4.

## Result of run 50779118646

Run [50779118646](https://github.com/yhtyyar/vlc-android-autotests/actions/runs/50779118646) on commit `f9908d2`,
before the fixes below: **18 passed, 8 failed** (the 18 include the 5 `AwaitSelfTest` self-tests, which do not touch the app). These results refer to `f9908d2`; TC-004.3, .4 and .5 changed
afterwards, so they will be checked again with a new mutation run.

Killed (8):

| Test | Failed at |
|---|---|
| TC-003.2 `VideoPlaybackTest.pauseAndResume` | play/pause offers Play |
| TC-003.3 `VideoPlaybackTest.forwardSeeksByJumpDelay` | position 10 s past 60 s, stayed at 60 s |
| TC-003.4 `VideoPlaybackTest.rewindSeeksBackByJumpDelay` | position 10 s before 60 s, stayed at 60 s |
| TC-004.2 `AudioPlaybackTest.pauseStopsPlaybackAndPlayResumes` | play/pause offers Play |
| TC-004.4 `AudioPlaybackTest.previousSwitchesToPreviousTrack` | the service is on the second track (the Next click in the setup did nothing) |
| TC-004.5 `AudioPlaybackTest.previousAfterFiveSecondsRestartsTrack` | the track restarted |
| TC-004.6 `AudioPlaybackTest.shuffleTogglesOnAndOff` | the button shows Shuffle On |
| TC-004.8 `AudioPlaybackTest.repeatCyclesThroughAllModes` | the button shows Repeat all |

Survived as expected (12 scenario tests): `AppLaunchTest`, `NavigationTest`, `SearchTest`, `MoreMenuTest`, `SettingsTest`,
`FileBrowserTest`, `NetworkStreamTest`, `VideoPlaybackTest.videoStartsAndShowsHud`, `VideoPlaybackTest.backReturnsToVideoGrid`,
`AudioPlaybackTest.playerShowsTrackAndStartsPlaying`, `AudioPlaybackTest.backCollapsesPlayerToTrackList`,
`AudioPlaybackTest.shuffleIsNotOfferedForTwoTracks`.

**Survived unexpectedly (1): TC-004.3 `AudioPlaybackTest.nextSwitchesToNextTrack`.** The mutant empties `onNextClick`,
yet the test passed. Cause (analysis of the run, not a proven trace): the fixture tracks lasted 60 s and the audio test
took about 130 s on the CI emulator, so by the time of the click the first track had played to its end and VLC moved
to the second one by itself; the test took that automatic change for the work of the Next button. This was a false
pass, and a weakness the suite had until this run.

## Fix

- `scripts/gen_media.sh`: the three mp3 fixtures last 600 s, so a test never sees the natural end of a track.
- `AudioPlaybackTest`: before a click or a service call that must change the track, the test asserts that more than
  30 s of the current track are left (`assertFarFromTrackEnd`), with the remaining time in the message.
- TC-004.4 and TC-004.5 prepare the second track through `PlaybackProbe.next()` (the service), not the Next button,
  so a dead Next cannot hide the Previous check; TC-004.5 now has two tracks and checks that Previous stays on the
  second one.

These changes are confirmed by the run below.

## Result of run 51547592820

Run [51547592820](https://github.com/yhtyyar/vlc-android-autotests/actions/runs/51547592820) on commit `b376370`, after
the tests moved to Kaspresso's own waits: **12 passed, 9 failed** out of 21, exactly the expected set. No test survived
unexpectedly. (The suite has 21 tests since then: the 5 `AwaitSelfTest` self-tests went away with the helper they tested.)

| Test | Failed at |
|---|---|
| TC-003.2 `VideoPlaybackTest.pauseAndResume` | play/pause offers Play |
| TC-003.3 `VideoPlaybackTest.forwardSeeksByJumpDelay` | position 10 s past 60 s |
| TC-003.4 `VideoPlaybackTest.rewindSeeksBackByJumpDelay` | position 10 s before 60 s |
| TC-004.2 `AudioPlaybackTest.pauseStopsPlaybackAndPlayResumes` | play/pause offers Play |
| TC-004.3 `AudioPlaybackTest.nextSwitchesToNextTrack` | the second track plays |
| TC-004.4 `AudioPlaybackTest.previousSwitchesToPreviousTrack` | the service moved back to the first track |
| TC-004.5 `AudioPlaybackTest.previousAfterFiveSecondsRestartsTrack` | the track restarted |
| TC-004.6 `AudioPlaybackTest.shuffleTogglesOnAndOff` | the button shows Shuffle On |
| TC-004.8 `AudioPlaybackTest.repeatCyclesThroughAllModes` | the button shows Repeat all |

TC-004.3, the false pass of the previous run, now fails, and TC-004.4 and TC-004.5 fail at the Previous click instead of
in the setup.

After this run Next and Previous were moved from Kakao to Kautomator taps (`6fc18f8`), so the mutation run was repeated.
Run [51569164363](https://github.com/yhtyyar/vlc-android-autotests/actions/runs/51569164363) on commit `c9bb3f7`:
**12 passed, 9 failed**, the same nine tests at the same checks as in the table above.

## The mutant `noop-files`

For the tests of the Browse tab. `patches/mutants/noop-files.patch` keeps every screen working and takes the effect away:
a favorite is not written, a file is reported as deleted and stays, the search does not filter, the file picker returns
nothing, the tick of a media folder is ignored, the chosen order is not applied, pulling the list down reads nothing.

Run [51844919533](https://github.com/yhtyyar/vlc-android-autotests/actions/runs/51844919533) on commit `b03ff67`, five classes of `tests.browser`. Killed (7):

| Test | Failed at |
|---|---|
| TC-017.1 `MediaFoldersTest.theTickOfTheInternalStorage` | the library still has the tracks |
| TC-018.3 `FolderContentTest.filteringTheFolder` | 6 rows instead of 2 |
| TC-018.7 `FileActionsTest.deletingOneFile` | the file is still on the storage |
| TC-018.8 `FileActionsTest.deletingSeveralFiles` | both files are still on the storage |
| TC-019.1 `FavoritesTest.theStarOfAnOpenFolder` | the star does not offer "Remove from favorites" |
| TC-019.2 `FavoritesTest.theMenusOfAFolderAndOfAStorage` | no favorite in the list |
| TC-021.1 `FilePickerTest.pickingAFile` | the picker returns "canceled" |

TC-018.11 failed too, but it failed without the mutant as well (a defect of VLC, FINDINGS 11), so it proves nothing here.

**Survived unexpectedly (1): TC-018.2 `FolderContentTest.sortingByFileName`.** The mutant was wrong, not the test: it
emptied `BrowserModel.sort()`, and an open folder is sorted in `BaseBrowserFragment.onDisplaySettingChanged()`. The mutant
now empties that branch, and the pull gesture for the new TC-018.13. Run [51854497291](https://github.com/yhtyyar/vlc-android-autotests/actions/runs/51854497291) on commit `af95551`,
`FolderContentTest` only: TC-018.2, TC-018.3 and TC-018.13 failed, each at the check of the rows.

Not touched by the mutant, so green: TC-017.2, TC-018.1, TC-018.4, TC-018.5, TC-018.6, TC-018.12, TC-021.2.

## The mutant `noop-lists-and-settings`

For playlists and settings: a playlist is not saved or renamed, a dragged track is not moved, Play on a playlist does
nothing, and every setting looks changed on the screen but is not saved (`isPersistent = false`).

Runs [51844923372](https://github.com/yhtyyar/vlc-android-autotests/actions/runs/51844923372) and [51844927581](https://github.com/yhtyyar/vlc-android-autotests/actions/runs/51844927581) on commit `b03ff67`. Killed (24):

| Tests | Failed at |
|---|---|
| TC-013.1 … TC-013.7 `SettingsTogglesTest` | none of the 37 switches is saved |
| TC-014.1 … TC-014.7 `SettingsChoicesTest` | none of the 12 choices is saved |
| TC-015.2, TC-015.3 `SettingsDependenciesTest` | the history switch; the rows that a switch should reveal |
| TC-016.1, TC-016.2 `AppearanceSettingsTest` | the theme and the language are not kept |
| TC-020.2, TC-020.5 `PlaylistsTest` | the dialog stays open; the old name is still there |
| TC-020.8, TC-020.9 `PlaylistTracksTest` | nothing plays; the track is back in its old place |
| TC-023.1, TC-023.2 `PlayerControlSettingsTest` | none of the 19 settings is saved |

Not touched by the mutant, so green: TC-015.1, TC-020.1, TC-020.3, TC-020.4, TC-020.6, TC-020.7. TC-020.10 is skipped, a
defect of VLC.

## The mutant `leak-per-video`

For TC-026.5 of the perf suite: `VideoPlayerActivity` keeps 8 MB each time it is opened, twice the limit of the test.

Run [51856242928](https://github.com/yhtyyar/vlc-android-autotests/actions/runs/51856242928) on commit `febe155`, TC-026.5 only: it failed, as it should, with "8709 KB more after each video".
The Java heap went from 31 to 103 MB over the ten videos, 8 MB a time; the native heap stayed where it was.
