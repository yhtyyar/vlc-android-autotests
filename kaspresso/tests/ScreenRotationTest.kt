package org.videolan.vlc.kaspresso.tests

import android.content.res.Configuration
import com.kaspersky.kaspresso.device.exploit.Exploit
import com.kaspersky.kaspresso.testcases.core.testcontext.BaseTestContext
import com.kaspersky.kaspresso.testcases.core.testcontext.TestContext
import io.qameta.allure.kotlin.Description
import io.qameta.allure.kotlin.Epic
import io.qameta.allure.kotlin.Feature
import io.qameta.allure.kotlin.Severity
import io.qameta.allure.kotlin.SeverityLevel
import io.qameta.allure.kotlin.Story
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.videolan.vlc.kaspresso.KaspressoUITest
import org.videolan.vlc.kaspresso.scenarios.PlayAudioTrack
import org.videolan.vlc.kaspresso.screens.AudioPlayerScreen
import org.videolan.vlc.kaspresso.utils.AdbServerSupport
import org.videolan.vlc.kaspresso.utils.PlaybackProbe
import org.videolan.vlc.kaspresso.utils.TestMediaProvider
import org.videolan.vlc.kaspresso.utils.awaitTrackPlaying

/**
 * TC-010: the screen is turned while a track plays, and turned back.
 *
 * The audio player, not the video player, on purpose. MainActivity, which hosts the audio player, declares no
 * `configChanges`, so turning the screen destroys and recreates it: that is where a player loses its state.
 * VideoPlayerActivity declares `configChanges="orientation|screenSize|..."` and asks for
 * `SCREEN_ORIENTATION_FULL_SENSOR` (the `screen_orientation` preference is "99" by default), so it follows the
 * sensor only; on an emulator, whose sensor nothing moves, it does not turn at all and a rotation test there
 * would assert nothing.
 *
 * The turn itself is Kaspresso's `device.exploit` when the host-side ADB server is declared
 * ([AdbServerSupport]) and UiAutomator when it is not; both end up setting the rotation of the display, so the
 * test runs either way. What is asserted is the same in both cases: the app is laid out in the other
 * orientation, the playback service keeps playing the same file past where it was, and the player is still on
 * screen.
 */
@Epic("VLC Android")
@Feature("Interruptions")
class ScreenRotationTest : KaspressoUITest() {

    private companion object {
        const val TRACK = "sample_audio.mp3"

        /** How much further the track must have played for "it kept playing" to mean anything. */
        const val ADVANCE_MS = 500L
    }

    /** The playback service outlives the activity, and so does a frozen rotation: both are put back here. */
    private fun rotationTest(steps: TestContext<Unit>.() -> Unit) = before {
        TestMediaProvider.ensureAudio(this)
        PlaybackProbe.reset()
    }.after {
        releaseRotation()
        PlaybackProbe.reset()
    }.run(steps)

    @Test
    @Story("Configuration change")
    @Severity(SeverityLevel.CRITICAL)
    @Description(
        "TC-010: turning the screen while a track plays, and turning it back, does not stop the playback and " +
            "leaves the player on screen, although the activity that hosts it is recreated."
    )
    fun rotationKeepsTheTrackPlaying() = rotationTest {
        scenario(PlayAudioTrack(TRACK))

        step("Turn the screen while the track plays") {
            val playedTo = PlaybackProbe.snapshot()!!.playerTimeMs
            turnScreen()
            device.screenshots.take("rotation_turned")
            assertThePlayerKeptPlaying(playedTo)
        }

        step("Turn the screen back") {
            val playedTo = PlaybackProbe.snapshot()!!.playerTimeMs
            turnScreen()
            device.screenshots.take("rotation_turned_back")
            assertThePlayerKeptPlaying(playedTo)
        }
    }

    /** The orientation the app is laid out in right now, read from the activity that is on screen. */
    private fun BaseTestContext.appOrientation(): Int {
        val resumed = checkNotNull(device.activities.getResumed()) {
            "no activity of the app is resumed: the rotation left VLC in the background"
        }
        return resumed.resources.configuration.orientation
    }

    /** Turns the screen away from the orientation it is in, and waits until the app is laid out in the other one. */
    @Suppress("DEPRECATION") // UiDevice.setOrientationLeft/Natural: deprecated in UiAutomator 2.3, present in 2.2 too
    private fun BaseTestContext.turnScreen() {
        val before = appOrientation()
        val toLandscape = before == Configuration.ORIENTATION_PORTRAIT
        if (AdbServerSupport.declared) {
            // user_rotation is ignored while the system turns the screen by the sensor.
            device.exploit.setAutoRotationEnabled(false)
            device.exploit.setOrientation(
                if (toLandscape) Exploit.DeviceOrientation.Landscape else Exploit.DeviceOrientation.Portrait
            )
        } else {
            if (toLandscape) device.uiDevice.setOrientationLeft() else device.uiDevice.setOrientationNatural()
        }
        flakySafely {
            val now = appOrientation()
            assertTrue("the app is still laid out in orientation $before", now != before)
        }
    }

    /** The service plays the same file, past [playedToMs], and the player is still on screen. */
    private fun BaseTestContext.assertThePlayerKeptPlaying(playedToMs: Long) {
        val snap = awaitTrackPlaying(TRACK, fromMs = playedToMs + ADVANCE_MS)
        assertEquals("turning the screen must not change the queue", 1, snap.queue)
        AudioPlayerScreen.playerContainer.isDisplayed()
    }

    /** Natural orientation and the rotation back under the system's control, for the tests that run after. */
    @Suppress("DEPRECATION") // see turnScreen
    private fun BaseTestContext.releaseRotation() {
        if (AdbServerSupport.declared) {
            device.exploit.setOrientation(Exploit.DeviceOrientation.Portrait)
            device.exploit.setAutoRotationEnabled(true)
        } else {
            device.uiDevice.setOrientationNatural()
            device.uiDevice.unfreezeRotation()
        }
    }
}
