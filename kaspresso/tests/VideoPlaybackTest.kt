package org.videolan.vlc.kaspresso.tests

import com.kaspersky.kaspresso.testcases.core.testcontext.BaseTestContext
import com.kaspersky.kaspresso.testcases.core.testcontext.TestContext
import io.qameta.allure.kotlin.Description
import io.qameta.allure.kotlin.Epic
import io.qameta.allure.kotlin.Feature
import io.qameta.allure.kotlin.Severity
import io.qameta.allure.kotlin.SeverityLevel
import io.qameta.allure.kotlin.Story
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.videolan.tools.ENABLE_SEEK_BUTTONS
import org.videolan.tools.Settings
import org.videolan.tools.VIDEO_HUD_TIMEOUT
import org.videolan.tools.putSingle
import org.videolan.vlc.R
import org.videolan.vlc.kaspresso.KaspressoUITest
import org.videolan.vlc.kaspresso.scenarios.PlayVideo
import org.videolan.vlc.kaspresso.scenarios.ShowVideoControls
import org.videolan.vlc.kaspresso.screens.MainScreen
import org.videolan.vlc.kaspresso.screens.PlayerScreen
import org.videolan.vlc.kaspresso.suites.Smoke
import org.videolan.vlc.kaspresso.utils.PlaybackProbe
import org.videolan.vlc.kaspresso.utils.TestMediaProvider
import org.videolan.vlc.kaspresso.utils.awaitPlayback
import org.videolan.vlc.kaspresso.utils.isGoneFromEveryWindow
import org.videolan.vlc.kaspresso.utils.pressSystemBack

/**
 * TC-003: video player controls.
 *
 * Every test is independent: it starts from a stopped player, opens the sample video from the Video tab and
 * checks the controls twice, on what the HUD shows (content description, texts) and on what the playback
 * service did ([PlaybackProbe]). Seeking is checked on a paused video, where the time does not move by itself,
 * so the expected position is exact within a small tolerance.
 */
@Epic("VLC Android")
@Feature("Video playback")
class VideoPlaybackTest : KaspressoUITest() {

    private companion object {
        /** The video is 300 s; seek tests start here so a jump either way stays inside it. */
        const val SEEK_START_MS = 60_000L

        /** Tolerance for a position read from the service after a seek. */
        const val SEEK_TOLERANCE_MS = 1_500L
    }

    /** The playback service outlives the activity, so the player is stopped before and after every test. */
    private fun playerTest(steps: TestContext<Unit>.() -> Unit) = before {
        TestMediaProvider.ensureVideo(this)
        PlaybackProbe.reset()
        // The seek buttons are in the view tree only when ENABLE_SEEK_BUTTONS is on (default false).
        Settings.getInstance(context).putSingle(ENABLE_SEEK_BUTTONS, true)
        // The HUD hides itself after videoHudDelay seconds; -1 keeps it up. Settings is a lazy singleton whose
        // init() read the preferences before this block ran, so set the cached field as well as the preference.
        Settings.getInstance(context).putSingle(VIDEO_HUD_TIMEOUT, -1)
        Settings.videoHudDelay = -1
    }.after {
        PlaybackProbe.reset()
    }.run(steps)

    private fun BaseTestContext.awaitPosition(expectedMs: Long) =
        awaitPlayback("the position is $expectedMs ms, give or take $SEEK_TOLERANCE_MS") {
            abs(it.timeMs - expectedMs) <= SEEK_TOLERANCE_MS
        }

    /** Opens the video, puts it at [SEEK_START_MS] and pauses it, all through the service (the setup is not under test). */
    private fun TestContext<Unit>.openPausedAtSeekStart() {
        scenario(PlayVideo(TestMediaProvider.VIDEO_TITLE))
        step("Pause the video at ${SEEK_START_MS / 1_000} s") {
            // Observed: in run 50754492557 a setTime right after pause() was not applied (the time stayed at 1.4 s), and
            // in another attempt the video played on to 68.8 s. The cause is not established; seeking while playing,
            // then pausing, worked in the runs since.
            val window = (SEEK_START_MS - SEEK_TOLERANCE_MS)..(SEEK_START_MS + 5_000)
            PlaybackProbe.seekTo(SEEK_START_MS)
            awaitPlayback("the video plays near the seek start") { it.playing && it.timeMs in window }
            PlaybackProbe.pause()
            awaitPlayback("the video is paused near the seek start") { !it.playing && it.timeMs in window }
        }
        scenario(ShowVideoControls())
    }

    @Test
    @Story("Playback starts")
    @Severity(SeverityLevel.CRITICAL)
    @Description("TC-003.1: a tapped video opens the player, plays, and the HUD shows title, seek bar, time and length.")
    @Smoke
    fun videoStartsAndShowsHud() = playerTest {
        scenario(PlayVideo(TestMediaProvider.VIDEO_TITLE))
        scenario(ShowVideoControls())

        step("The HUD shows the video and the service plays it") {
            val snap = awaitPlayback("the service has a title") { !it.title.isNullOrBlank() }
            assertTrue("the service plays the video", snap.playing)
            PlayerScreen {
                title.containsText(TestMediaProvider.VIDEO_TITLE)
                playPauseButton.matches { withContentDescription(R.string.pause) }
                seekBar.isVisible()
                currentTime.isVisible()
                totalTime.isVisible()
            }
            awaitPlayback("the playback time advances") { it.timeMs > snap.timeMs + 1_000 }
            device.screenshots.take("video_started")
        }
    }

    @Test
    @Story("Pause and resume")
    @Severity(SeverityLevel.CRITICAL)
    @Description("TC-003.2: Pause stops the playback time and flips the button to Play; Play resumes it.")
    fun pauseAndResume() = playerTest {
        scenario(PlayVideo(TestMediaProvider.VIDEO_TITLE))
        scenario(ShowVideoControls())

        step("Pause: the button offers Play, the service stops, the time stands still") {
            PlayerScreen.playPauseButton {
                matches { withContentDescription(R.string.pause) }
                click()
                matches { withContentDescription(R.string.play) }
            }
            val paused = awaitPlayback("the service is paused") { !it.playing }
            continuously(timeoutMs = 1_500, intervalMs = 250, failureMessage = "The playback time advances while paused") {
                assertEquals(paused.timeMs.toDouble(), PlaybackProbe.snapshot()!!.timeMs.toDouble(), 300.0)
            }
            device.screenshots.take("video_paused")
        }

        step("Play: the button offers Pause, the service plays, the time advances") {
            val pausedAt = PlaybackProbe.snapshot()!!.timeMs
            PlayerScreen.playPauseButton {
                click()
                matches { withContentDescription(R.string.pause) }
            }
            awaitPlayback("the time advances after Play") { it.playing && it.timeMs > pausedAt + 500 }
            device.screenshots.take("video_resumed")
        }
    }

    @Test
    @Story("Seek")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-003.3: Forward moves the playback position ahead by the configured jump delay.")
    fun forwardSeeksByJumpDelay() = playerTest {
        openPausedAtSeekStart()

        step("Forward: the position moves ahead by the jump delay") {
            val delayMs = Settings.videoJumpDelay * 1_000L
            val before = PlaybackProbe.snapshot()!!.timeMs
            PlayerScreen.forwardButton.click()
            awaitPosition(before + delayMs)
            device.screenshots.take("video_forward")
        }
    }

    @Test
    @Story("Seek")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-003.4: Rewind moves the playback position back by the configured jump delay.")
    fun rewindSeeksBackByJumpDelay() = playerTest {
        openPausedAtSeekStart()

        step("Rewind: the position moves back by the jump delay") {
            val delayMs = Settings.videoJumpDelay * 1_000L
            val before = PlaybackProbe.snapshot()!!.timeMs
            PlayerScreen.rewindButton.click()
            awaitPosition(before - delayMs)
            device.screenshots.take("video_rewind")
        }
    }

    @Test
    @Story("Navigation")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-003.5: Back leaves the player and shows the video grid again.")
    fun backReturnsToVideoGrid() = playerTest {
        scenario(PlayVideo(TestMediaProvider.VIDEO_TITLE))
        scenario(ShowVideoControls())

        step("Back: the video grid is shown again") {
            pressSystemBack()
            MainScreen {
                videoGridList.isVisible()
                videoTab.isVisible()
            }
            assertTrue("the player overlay is gone", isGoneFromEveryWindow(PlayerScreen.playButtonInAnyWindow))
            device.screenshots.take("video_back_to_grid")
        }
    }
}
