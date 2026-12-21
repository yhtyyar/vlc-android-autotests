package org.videolan.vlc.kaspresso.tests

import androidx.annotation.StringRes
import androidx.recyclerview.widget.RecyclerView
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.contrib.RecyclerViewActions
import androidx.test.espresso.matcher.ViewMatchers.hasDescendant
import androidx.test.espresso.matcher.ViewMatchers.withContentDescription
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import io.qameta.allure.kotlin.Description
import io.qameta.allure.kotlin.Epic
import io.qameta.allure.kotlin.Feature
import io.qameta.allure.kotlin.Severity
import io.qameta.allure.kotlin.SeverityLevel
import io.qameta.allure.kotlin.Story
import kotlin.math.abs
import org.hamcrest.Matchers.containsString
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.videolan.tools.ENABLE_SEEK_BUTTONS
import org.videolan.tools.Settings
import org.videolan.tools.VIDEO_HUD_TIMEOUT
import org.videolan.tools.putSingle
import org.videolan.vlc.R
import org.videolan.vlc.kaspresso.KaspressoUITest
import org.videolan.vlc.kaspresso.screens.MainScreen
import org.videolan.vlc.kaspresso.screens.PlayerScreen
import org.videolan.vlc.kaspresso.utils.PlaybackProbe
import org.videolan.vlc.kaspresso.utils.TestMediaProvider
import org.videolan.vlc.kaspresso.utils.awaitThat
import org.videolan.vlc.kaspresso.utils.awaitUi
import org.videolan.vlc.kaspresso.utils.staysThat
import java.util.regex.Pattern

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
        const val VIDEO_NAME = "sample_video"

        /** The video is 300 s; seek tests start here so a jump either way stays inside it. */
        const val SEEK_START_MS = 60_000L

        /** Tolerance for a position read from the service after a seek. */
        const val SEEK_TOLERANCE_MS = 1_500L
    }

    @Before
    fun prepare() {
        TestMediaProvider.ensureVideo()
        PlaybackProbe.reset()
        // The seek buttons are in the view tree only when ENABLE_SEEK_BUTTONS is on (default false).
        Settings.getInstance(context).putSingle(ENABLE_SEEK_BUTTONS, true)
        // The HUD hides itself after videoHudDelay seconds; -1 keeps it up. Settings is a lazy singleton whose
        // init() read the preferences before this @Before ran, so set the cached field as well as the preference.
        Settings.getInstance(context).putSingle(VIDEO_HUD_TIMEOUT, -1)
        Settings.videoHudDelay = -1
    }

    @After
    fun stopPlayback() = PlaybackProbe.reset()

    /** App open, the sample video started from the Video tab (not by position: older recordings share the grid). */
    private fun openSampleVideo() {
        ensureAppIsOpen()
        MainScreen {
            videoTab.click()
            awaitUi("the video grid is shown") { videoGridList.isVisible() }
        }
        // "New external storage detected" can modally absorb the click meant for the grid.
        dismissTransientDialogsIfPresent()
        awaitUi("the $VIDEO_NAME tile can be opened") {
            onView(withId(R.id.video_grid)).perform(
                RecyclerViewActions.actionOnItem<RecyclerView.ViewHolder>(
                    hasDescendant(withText(containsString(VIDEO_NAME))), click()
                )
            )
        }
        PlaybackProbe.await("the video is playing", 20_000) { it.playing && it.timeMs > 0 }
    }

    /**
     * The HUD (play, seek buttons, seek bar) is hidden until the screen is tapped, and a tap on a shown HUD can
     * hide it again, so tap only while the play button is not there.
     */
    private fun showVideoControls() {
        val uiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        val playButton = By.res(Pattern.compile(".*:id/player_overlay_play"))
        repeat(3) {
            if (uiDevice.wait(Until.hasObject(playButton), 1_500)) {
                awaitUi("the play button is shown") { PlayerScreen.playPauseButton.isVisible() }
                return
            }
            uiDevice.click(uiDevice.displayWidth / 2, uiDevice.displayHeight / 2)
        }
        assertTrue("the video HUD did not appear after 3 taps", uiDevice.wait(Until.hasObject(playButton), 1_500))
        awaitUi("the play button is shown") { PlayerScreen.playPauseButton.isVisible() }
    }

    private fun assertOverlayPlayPause(@StringRes description: Int) {
        onView(withId(R.id.player_overlay_play)).check(matches(withContentDescription(description)))
    }

    /** Opens the video, puts it at [SEEK_START_MS] and pauses it, all through the service (the setup is not under test). */
    private fun openPausedAtSeekStart() {
        openSampleVideo()
        // Observed: in run 50754492557 a setTime right after pause() was not applied (the time stayed at 1.4 s), and
        // in another attempt the video played on to 68.8 s. The cause is not established; seeking while playing,
        // then pausing, worked in the runs since.
        val window = (SEEK_START_MS - SEEK_TOLERANCE_MS)..(SEEK_START_MS + 5_000)
        PlaybackProbe.seekTo(SEEK_START_MS)
        PlaybackProbe.await("the video plays near the seek start") { it.playing && it.timeMs in window }
        PlaybackProbe.pause()
        PlaybackProbe.await("the video is paused near the seek start") { !it.playing && it.timeMs in window }
        showVideoControls()
    }

    @Test
    @Story("Playback starts")
    @Severity(SeverityLevel.CRITICAL)
    @Description("TC-003.1: a tapped video opens the player, plays, and the HUD shows title, seek bar, time and length.")
    fun videoStartsAndShowsHud() = run {
        step("Open the sample video") { openSampleVideo() }

        step("The HUD shows the video and the service plays it") {
            showVideoControls()
            val snap = PlaybackProbe.await("the service has a title") { !it.title.isNullOrBlank() }
            assertTrue("the service plays the video", snap.playing)
            awaitUi("the title shows $VIDEO_NAME") {
                onView(withId(R.id.player_overlay_title)).check(matches(withText(containsString(VIDEO_NAME))))
            }
            awaitUi("play/pause offers Pause") { assertOverlayPlayPause(R.string.pause) }
            PlayerScreen {
                seekBar.isVisible()
                currentTime.isVisible()
                totalTime.isVisible()
            }
            awaitThat("the playback time advances", probe = { PlaybackProbe.snapshot()!!.timeMs }, ok = { it > snap.timeMs + 1_000 })
            device.screenshots.take("video_started")
        }
    }

    @Test
    @Story("Pause and resume")
    @Severity(SeverityLevel.CRITICAL)
    @Description("TC-003.2: Pause stops the playback time and flips the button to Play; Play resumes it.")
    fun pauseAndResume() = run {
        step("Open the sample video and show the HUD") {
            openSampleVideo()
            showVideoControls()
        }

        step("Pause: the button offers Play, the service stops, the time stands still") {
            awaitUi("play/pause offers Pause while playing") { assertOverlayPlayPause(R.string.pause) }
            PlayerScreen.playPauseButton.click()
            awaitUi("play/pause offers Play") { assertOverlayPlayPause(R.string.play) }
            val paused = PlaybackProbe.await("the service is paused") { !it.playing }
            staysThat(
                "the playback time does not advance while paused",
                probe = { PlaybackProbe.snapshot()!!.timeMs },
                ok = { abs(it - paused.timeMs) <= 300 },
            )
            device.screenshots.take("video_paused")
        }

        step("Play: the button offers Pause, the service plays, the time advances") {
            val pausedAt = PlaybackProbe.snapshot()!!.timeMs
            PlayerScreen.playPauseButton.click()
            awaitUi("play/pause offers Pause again") { assertOverlayPlayPause(R.string.pause) }
            PlaybackProbe.await("the service plays again") { it.playing }
            awaitThat("the time advances after Play", probe = { PlaybackProbe.snapshot()!!.timeMs }, ok = { it > pausedAt + 500 })
            device.screenshots.take("video_resumed")
        }
    }

    @Test
    @Story("Seek")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-003.3: Forward moves the playback position ahead by the configured jump delay.")
    fun forwardSeeksByJumpDelay() = run {
        step("Open the video paused at 60 s") { openPausedAtSeekStart() }

        step("Forward: the position moves ahead by the jump delay") {
            val delayMs = Settings.videoJumpDelay * 1_000L
            val before = PlaybackProbe.snapshot()!!.timeMs
            PlayerScreen.forwardButton.click()
            awaitThat(
                "the position is ${delayMs}ms past $before",
                probe = { PlaybackProbe.snapshot()!!.timeMs },
                ok = { it in (before + delayMs - SEEK_TOLERANCE_MS)..(before + delayMs + SEEK_TOLERANCE_MS) },
            )
            device.screenshots.take("video_forward")
        }
    }

    @Test
    @Story("Seek")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-003.4: Rewind moves the playback position back by the configured jump delay.")
    fun rewindSeeksBackByJumpDelay() = run {
        step("Open the video paused at 60 s") { openPausedAtSeekStart() }

        step("Rewind: the position moves back by the jump delay") {
            val delayMs = Settings.videoJumpDelay * 1_000L
            val before = PlaybackProbe.snapshot()!!.timeMs
            PlayerScreen.rewindButton.click()
            awaitThat(
                "the position is ${delayMs}ms before $before",
                probe = { PlaybackProbe.snapshot()!!.timeMs },
                ok = { it in (before - delayMs - SEEK_TOLERANCE_MS)..(before - delayMs + SEEK_TOLERANCE_MS) },
            )
            device.screenshots.take("video_rewind")
        }
    }

    @Test
    @Story("Navigation")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-003.5: Back leaves the player and shows the video grid again.")
    fun backReturnsToVideoGrid() = run {
        step("Open the sample video and show the HUD") {
            openSampleVideo()
            showVideoControls()
        }

        step("Back: the video grid is shown again") {
            UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()).pressBack()
            MainScreen {
                awaitUi("the video grid is shown") { videoGridList.isVisible() }
                videoTab.isVisible()
            }
            assertFalse("the player screen is gone", UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
                .hasObject(By.res(Pattern.compile(".*:id/player_overlay_play"))))
            device.screenshots.take("video_back_to_grid")
        }
    }
}
