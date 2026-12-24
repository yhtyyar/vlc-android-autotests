package org.videolan.vlc.kaspresso.tests.tv

import com.kaspersky.kaspresso.testcases.core.testcontext.TestContext
import io.qameta.allure.kotlin.Description
import io.qameta.allure.kotlin.Epic
import io.qameta.allure.kotlin.Feature
import io.qameta.allure.kotlin.Severity
import io.qameta.allure.kotlin.SeverityLevel
import io.qameta.allure.kotlin.Story
import org.junit.Test
import org.videolan.vlc.R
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
    }

    /** The fixture and the service outlive a single test, so both are set up and cleared here. */
    private fun playbackTest(steps: TestContext<Unit>.() -> Unit) = before {
        TestMediaProvider.ensureVideo(this)
        PlaybackProbe.reset()
    }.after {
        PlaybackProbe.reset()
    }.run(steps)

    /** Retried as a whole: the medialibrary may still be scanning, and the row gets the card only after that. */
    private fun TestContext<Unit>.focusTheVideoCard() = flakySafely(timeoutMs = 60_000) {
        TvMainScreen.focusCard(this, context.getString(R.string.video), VIDEO_CARD)
    }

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
            focusTheVideoCard()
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
            focusTheVideoCard()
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
}
