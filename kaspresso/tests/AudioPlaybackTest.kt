package org.videolan.vlc.kaspresso.tests

import android.support.v4.media.session.PlaybackStateCompat
import com.kaspersky.kaspresso.testcases.core.testcontext.BaseTestContext
import com.kaspersky.kaspresso.testcases.core.testcontext.TestContext
import io.github.kakaocup.kakao.common.matchers.ProgressMatcher
import io.qameta.allure.kotlin.Description
import io.qameta.allure.kotlin.Epic
import io.qameta.allure.kotlin.Feature
import io.qameta.allure.kotlin.Severity
import io.qameta.allure.kotlin.SeverityLevel
import io.qameta.allure.kotlin.Story
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.videolan.vlc.R
import org.videolan.vlc.kaspresso.KaspressoUITest
import org.videolan.vlc.kaspresso.scenarios.PlayAudioTrack
import org.videolan.vlc.kaspresso.screens.AudioPlayerScreen
import org.videolan.vlc.kaspresso.screens.MainScreen
import org.videolan.vlc.kaspresso.suites.Smoke
import org.videolan.vlc.kaspresso.utils.PlaybackProbe
import org.videolan.vlc.kaspresso.utils.TestMediaProvider
import org.videolan.vlc.kaspresso.utils.awaitPlayback
import org.videolan.vlc.kaspresso.utils.awaitTrackPlaying
import org.videolan.vlc.kaspresso.utils.pressSystemBack

/**
 * TC-004: audio player controls.
 *
 * Every test is independent: it starts from a stopped player with shuffle and repeat off, opens the first sample
 * track from the Audio tab and expands the player. Every control is checked twice, on what the user sees
 * (content description, texts) and on what the playback service did ([PlaybackProbe]). A control that changes
 * its icon but does nothing fails the second check.
 */
@Epic("VLC Android")
@Feature("Audio playback")
class AudioPlaybackTest : KaspressoUITest() {

    private companion object {
        const val FIRST = "sample_audio.mp3"
        const val SECOND = "sample_audio_2.mp3"
        const val THIRD = "sample_audio_3.mp3"

        /** PlaylistManager.PREVIOUS_LIMIT_DELAY: Previous restarts the track when it played longer than this. */
        const val PREVIOUS_LIMIT_MS = 5_000L

        /** A track change under test must come from the control, not from the track running out (fixtures last 600 s). */
        const val FAR_FROM_END_MS = 30_000L
    }

    /**
     * The playback service outlives the activity, so the player is stopped before and after every test. A track left
     * playing keeps the equalizer animators of the playing row (MiniVisualizer, infinite ObjectAnimators) redrawing
     * every frame, which on the software-GL CI emulator starves the main thread of the tests that run after this one
     * (docs/FINDINGS.md, TC-004). Shuffle and repeat live in the service too.
     */
    private fun playerTest(steps: TestContext<Unit>.() -> Unit) = before {
        TestMediaProvider.ensureAudio(this)
        PlaybackProbe.reset()
    }.after {
        PlaybackProbe.reset()
    }.run(steps)

    /** Appends fixtures after the first one until the queue holds [total] tracks. */
    private fun BaseTestContext.queueTracks(total: Int): PlaybackProbe.Snap {
        listOf(SECOND, THIRD).take(total - 1).forEach { PlaybackProbe.append(it) }
        return awaitPlayback("$total tracks are queued") { it.queue == total }
    }

    /** Fails when the current track is close to its end: VLC would then move on by itself and mask a dead Next. */
    private fun assertFarFromTrackEnd(snap: PlaybackProbe.Snap) {
        val leftMs = snap.playerLengthMs - snap.playerTimeMs
        assertTrue("the track must not end by itself during the test: $leftMs ms left", leftMs > FAR_FROM_END_MS)
    }

    @Test
    @Story("Playback starts")
    @Severity(SeverityLevel.CRITICAL)
    @Description("TC-004.1: a tapped track opens the player, plays, and the player shows its title, time and length.")
    @Smoke
    fun playerShowsTrackAndStartsPlaying() = playerTest {
        scenario(PlayAudioTrack(FIRST))

        step("The service plays the track and the player shows it") {
            awaitTrackPlaying(FIRST)
            val snap = awaitPlayback("the service reports the time and the length") { it.timeMs > 0 && it.lengthMs > 0 }
            assertEquals(FIRST, snap.title)
            AudioPlayerScreen {
                trackTitle.hasText(FIRST)
                playPauseButton.matches { withContentDescription(R.string.pause) }
                currentTime.notMatches { withText("0:00") }
                totalTime.notMatches { withText("0:00") }
                timeline.notMatches { withMatcher(ProgressMatcher(0)) }
            }
            device.screenshots.take("audio_playing")
        }
    }

    @Test
    @Story("Pause and resume")
    @Severity(SeverityLevel.CRITICAL)
    @Description("TC-004.2: Pause stops the playback time and flips the button to Play; Play resumes it.")
    fun pauseStopsPlaybackAndPlayResumes() = playerTest {
        scenario(PlayAudioTrack(FIRST))

        step("Pause: the button offers Play, the service stops, the time stands still") {
            AudioPlayerScreen.playPauseButton {
                matches { withContentDescription(R.string.pause) }
                click()
                matches { withContentDescription(R.string.play) }
            }
            val paused = awaitPlayback("the service is paused") { !it.playing }
            continuously(timeoutMs = 1_500, intervalMs = 250, failureMessage = "The playback time advances while paused") {
                assertEquals(paused.timeMs.toDouble(), PlaybackProbe.snapshot()!!.timeMs.toDouble(), 300.0)
            }
            device.screenshots.take("audio_paused")
        }

        step("Play: the button offers Pause, the service plays, the time advances") {
            val pausedAt = PlaybackProbe.snapshot()!!.timeMs
            AudioPlayerScreen.playPauseButton {
                click()
                matches { withContentDescription(R.string.pause) }
            }
            awaitPlayback("the time advances after Play") { it.playing && it.timeMs > pausedAt + 500 }
            device.screenshots.take("audio_resumed")
        }
    }

    @Test
    @Story("Next track")
    @Severity(SeverityLevel.CRITICAL)
    @Description("TC-004.3: Next moves to the next queued track, which starts playing from the beginning.")
    fun nextSwitchesToNextTrack() = playerTest {
        scenario(PlayAudioTrack(FIRST))
        step("Queue two more tracks") { queueTracks(3) }

        step("Next: the service moves one track on and the player shows its title") {
            val before = awaitPlayback("a next track is available") { it.hasNext }
            assertFarFromTrackEnd(before)
            AudioPlayerScreen.nextButton.click()
            val after = awaitTrackPlaying(SECOND, fromMs = 1)
            assertEquals("the queue moved one track on", before.index + 1, after.index)
            assertEquals(SECOND, after.title)
            assertTrue("the next track starts from the beginning: $after", after.playerTimeMs < PREVIOUS_LIMIT_MS)
            AudioPlayerScreen.trackTitle.hasText(SECOND)
            device.screenshots.take("audio_next")
        }
    }

    @Test
    @Story("Previous track")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-004.4: Previous right after a track change goes back to the previous track.")
    fun previousSwitchesToPreviousTrack() = playerTest {
        scenario(PlayAudioTrack(FIRST))
        step("Queue two more tracks and go to the next one") {
            assertFarFromTrackEnd(queueTracks(3))
            // The setup goes through the service, not the Next button: a broken Next must not mask the Previous check.
            PlaybackProbe.next()
            assertFarFromTrackEnd(awaitTrackPlaying(SECOND))
            // Previous goes back only within 5 s of the start; pausing keeps a slow emulator from outrunning that.
            PlaybackProbe.pause()
            awaitPlayback("the second track is paused within the Previous limit") {
                !it.playing && it.playerTimeMs in 0 until PREVIOUS_LIMIT_MS && it.timeMs < PREVIOUS_LIMIT_MS
            }
        }

        step("Previous: the service is back on the first track and the player shows its title") {
            AudioPlayerScreen.previousButton.click()
            val back = awaitPlayback("the service moved back to the first track") { it.index == 0 && it.loadedFile == FIRST }
            assertEquals(FIRST, back.title)
            AudioPlayerScreen.trackTitle.hasText(FIRST)
            device.screenshots.take("audio_previous")
        }
    }

    @Test
    @Story("Previous track")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-004.5: Previous after more than 5 s of playback restarts the current track instead of leaving it.")
    fun previousAfterFiveSecondsRestartsTrack() = playerTest {
        scenario(PlayAudioTrack(FIRST))
        step("Queue a second track, go to it and play past 5 s") {
            assertFarFromTrackEnd(queueTracks(2))
            // Through the service, not the Next button: Previous must be the only control under test here.
            PlaybackProbe.next()
            assertFarFromTrackEnd(awaitTrackPlaying(SECOND, fromMs = PREVIOUS_LIMIT_MS + 1_000, timeoutMs = 30_000))
            // The app decides by the time the service reports, which follows libvlc in steps of about a second.
            awaitPlayback("the service is past the Previous limit") { it.timeMs > PREVIOUS_LIMIT_MS }
        }

        step("Previous: same track, back at the start (not the first track)") {
            AudioPlayerScreen.previousButton.click()
            val after = awaitPlayback("the track restarted") { it.timeMs < PREVIOUS_LIMIT_MS }
            assertEquals("Previous did not leave the second track", 1, after.index)
            assertEquals(SECOND, after.title)
            device.screenshots.take("audio_previous_restart")
        }
    }

    @Test
    @Story("Shuffle")
    @Severity(SeverityLevel.CRITICAL)
    @Description("TC-004.6: Shuffle switches on and off, in the button state and in the service.")
    fun shuffleTogglesOnAndOff() = playerTest {
        scenario(PlayAudioTrack(FIRST))
        step("Queue two more tracks: shuffle needs more than two") {
            queueTracks(3)
            val snap = awaitPlayback("the service offers shuffle") { it.canShuffle }
            assertFalse("shuffle starts off", snap.shuffling)
        }

        step("Shuffle on") {
            AudioPlayerScreen.shuffleButton {
                isDisplayed()
                click()
                matches { withContentDescription(R.string.shuffle_on) }
            }
            awaitPlayback("the service shuffles") { it.shuffling }
            device.screenshots.take("audio_shuffle_on")
        }

        step("Shuffle off") {
            AudioPlayerScreen.shuffleButton {
                click()
                matches { withContentDescription(R.string.shuffle) }
            }
            awaitPlayback("the service stops shuffling") { !it.shuffling }
            device.screenshots.take("audio_shuffle_off")
        }
    }

    @Test
    @Story("Shuffle")
    @Severity(SeverityLevel.NORMAL)
    @Description(
        "TC-004.7: with only two tracks queued the app offers no shuffle (PlaylistManager.canShuffle() is " +
            "size > 2). This is why the shuffle button was missing in the first version of TC-004."
    )
    fun shuffleIsNotOfferedForTwoTracks() = playerTest {
        scenario(PlayAudioTrack(FIRST))
        step("Queue one more track") { queueTracks(2) }

        step("The service does not offer shuffle and the button is not shown") {
            val snap = awaitPlayback("the service has two tracks and is playing") { it.queue == 2 && it.playing }
            assertFalse("the service does not offer shuffle for two tracks", snap.canShuffle)
            AudioPlayerScreen.shuffleButton.isNotDisplayed()
            device.screenshots.take("audio_no_shuffle_for_two")
        }
    }

    @Test
    @Story("Repeat")
    @Severity(SeverityLevel.CRITICAL)
    @Description("TC-004.8: Repeat cycles none -> all -> single -> none, in the button state and in the service.")
    fun repeatCyclesThroughAllModes() = playerTest {
        scenario(PlayAudioTrack(FIRST))
        step("Repeat is off") {
            AudioPlayerScreen.repeatButton.matches { withContentDescription(R.string.repeat_none) }
            assertEquals(PlaybackStateCompat.REPEAT_MODE_NONE, PlaybackProbe.snapshot()!!.repeat)
        }

        val cycle = listOf(
            Triple("all", R.string.repeat_all, PlaybackStateCompat.REPEAT_MODE_ALL),
            Triple("single", R.string.repeat_single, PlaybackStateCompat.REPEAT_MODE_ONE),
            Triple("none", R.string.repeat_none, PlaybackStateCompat.REPEAT_MODE_NONE),
        )
        for ((name, description, mode) in cycle) {
            step("Repeat click: $name") {
                AudioPlayerScreen.repeatButton {
                    click()
                    matches { withContentDescription(description) }
                }
                awaitPlayback("the service repeats: $name") { it.repeat == mode }
                device.screenshots.take("audio_repeat_$name")
            }
        }
    }

    @Test
    @Story("Navigation")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-004.9: Back collapses the player to the mini player and shows the audio list; playback goes on.")
    fun backCollapsesPlayerToTrackList() = playerTest {
        scenario(PlayAudioTrack(FIRST))

        step("Back: the full player is gone, the list is shown, the track keeps playing") {
            pressSystemBack()
            AudioPlayerScreen.playPauseButton.isNotDisplayed()
            MainScreen {
                audioList.isVisible()
                audioTab.isVisible()
            }
            assertTrue("the playback was not stopped by Back", PlaybackProbe.snapshot()!!.playing)
            device.screenshots.take("audio_back_to_list")
        }
    }
}
