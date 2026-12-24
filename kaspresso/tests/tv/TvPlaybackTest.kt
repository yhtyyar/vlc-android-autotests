package org.videolan.vlc.kaspresso.tests.tv

import androidx.test.uiautomator.By
import io.qameta.allure.kotlin.Description
import io.qameta.allure.kotlin.Epic
import io.qameta.allure.kotlin.Feature
import io.qameta.allure.kotlin.Severity
import io.qameta.allure.kotlin.SeverityLevel
import io.qameta.allure.kotlin.Story
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.kaspersky.kaspresso.testcases.core.testcontext.TestContext
import org.videolan.vlc.kaspresso.screens.tv.TvMainScreen
import org.videolan.vlc.kaspresso.tv.Remote
import org.videolan.vlc.kaspresso.tv.Remote.Key
import org.videolan.vlc.kaspresso.tv.TvUITest
import org.videolan.vlc.kaspresso.utils.PlaybackProbe
import org.videolan.vlc.kaspresso.utils.TestMediaProvider
import org.videolan.vlc.kaspresso.utils.awaitPlayback
import org.videolan.vlc.kaspresso.utils.awaitTrackPlaying

/**
 * TC-105 and TC-106: starting and controlling playback with nothing but the remote.
 *
 * Like the phone player tests, every control is checked twice: on the screen and on the playback service
 * ([PlaybackProbe]), because a remote key that moves the overlay but not the player is exactly the kind of
 * defect a screenshot-only test passes.
 */
@Epic("VLC Android")
@Feature("Android TV")
class TvPlaybackTest : TvUITest() {

    private companion object {
        const val VIDEO = "sample_video.mp4"
        const val VIDEO_CARD = "sample_video"
        const val MAX_ROWS = 12
        const val MAX_CARDS_IN_ROW = 12
    }

    /** The fixture and the service outlive a single test, so both are set up and cleared here. */
    private fun playbackTest(steps: TestContext<Unit>.() -> Unit) = before {
        TestMediaProvider.ensureVideo(this)
        PlaybackProbe.reset()
    }.after {
        PlaybackProbe.reset()
    }.run(steps)

    @Test
    @Story("Playback")
    @Severity(SeverityLevel.CRITICAL)
    @Description(
        "TC-105: the sample video is found in the Video row, started with the centre key, and the playback " +
            "service really plays that file - not merely a player screen that opened."
    )
    fun theCentreKeyStartsTheVideoThePlayerReports() = playbackTest {
        step("Wait for the TV home screen") { TvMainScreen.awaitLoaded(this) }

        step("Focus the video card and press the centre key") {
            focusCard(VIDEO_CARD)
            device.screenshots.take("tv_video_card_focused")
            Remote.pressOnly(this, Key.CENTER)
        }

        step("The service plays the sample video") {
            awaitTrackPlaying(VIDEO, fromMs = 500, timeoutMs = 60_000)
            device.screenshots.take("tv_video_playing")
        }
    }

    @Test
    @Story("Playback")
    @Severity(SeverityLevel.CRITICAL)
    @Description(
        "TC-106: the media play/pause key of the remote pauses the playing video and starts it again, and " +
            "the playback service agrees both times."
    )
    fun theMediaKeyPausesAndResumes() = playbackTest {
        step("Wait for the TV home screen") { TvMainScreen.awaitLoaded(this) }

        step("Start the sample video from the Video row") {
            focusCard(VIDEO_CARD)
            Remote.pressOnly(this, Key.CENTER)
            awaitTrackPlaying(VIDEO, fromMs = 500, timeoutMs = 60_000)
        }

        step("Press play/pause: the service pauses") {
            Remote.pressOnly(this, Key.PLAY_PAUSE)
            awaitPlayback("the video is paused after the media key") { !it.playing }
            device.screenshots.take("tv_video_paused")
        }

        step("Press play/pause again: the service plays on") {
            val pausedAt = PlaybackProbe.snapshot()!!.playerTimeMs
            Remote.pressOnly(this, Key.PLAY_PAUSE)
            awaitPlayback("the video plays again past $pausedAt ms", timeoutMs = 15_000) {
                it.playing && it.playerTimeMs > pausedAt
            }
            device.screenshots.take("tv_video_resumed")
        }
    }

    /**
     * Moves the focus onto the card whose label contains [text]. The walk is bounded: a card that is on
     * screen but cannot be reached with the remote is a defect, not a reason to loop.
     */
    private fun TestContext<Unit>.focusCard(text: String) {
        TvMainScreen.awaitCard(this, text, timeoutMs = 60_000)
        repeat(MAX_ROWS) {
            repeat(MAX_CARDS_IN_ROW) {
                if (Remote.awaitFocusLabel(this).contains(text, ignoreCase = true)) return
                Remote.press(this, Key.RIGHT)
            }
            Remote.press(this, Key.DOWN)
        }
        throw AssertionError("\"$text\" is on screen but the remote never managed to focus it")
    }
}
