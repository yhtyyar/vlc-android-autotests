# Mutation run: do the player tests fail when the controls do nothing?

A test that checks a control must fail when the control is broken. To see whether the suite does that, the app under
test is built with a deliberate defect (a *mutant*) and the whole suite runs against it. A test that stays green
(a *survivor*) is either expected (it does not touch the broken code) or a weak spot.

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
before the fixes below: **18 passed, 8 failed**. These results refer to `f9908d2`; TC-004.3, .4 and .5 changed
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

Survived as expected (11): `AppLaunchTest`, `NavigationTest`, `SearchTest`, `MoreMenuTest`, `SettingsTest`,
`FileBrowserTest`, `NetworkStreamTest`, `VideoPlaybackTest.videoStartsAndShowsHud`, `VideoPlaybackTest.backReturnsToVideoGrid`,
`AudioPlaybackTest.playerShowsTrackAndStartsPlaying`, `AudioPlaybackTest.backCollapsesPlayerToTrackList`,
`AudioPlaybackTest.shuffleIsNotOfferedForTwoTracks` (12 tests with the five `AwaitSelfTest` ones not counted;
the self-tests do not touch the app and are not listed in the table above).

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

These changes are not yet confirmed by a run. A repeated mutation run on the new commit should show
`nextSwitchesToNextTrack` killed, and TC-004.4 and TC-004.5 killed at the Previous click instead of in the setup.
