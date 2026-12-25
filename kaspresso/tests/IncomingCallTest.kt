package org.videolan.vlc.kaspresso.tests

import com.kaspersky.kaspresso.testcases.core.testcontext.TestContext
import io.qameta.allure.kotlin.Description
import io.qameta.allure.kotlin.Epic
import io.qameta.allure.kotlin.Feature
import io.qameta.allure.kotlin.Severity
import io.qameta.allure.kotlin.SeverityLevel
import io.qameta.allure.kotlin.Story
import org.junit.Assert.assertEquals
import org.junit.Test
import org.videolan.vlc.kaspresso.KaspressoUITest
import org.videolan.vlc.kaspresso.scenarios.PlayAudioTrack
import org.videolan.vlc.kaspresso.screens.AudioPlayerScreen
import org.videolan.vlc.kaspresso.utils.AdbServerSupport
import org.videolan.vlc.kaspresso.utils.PlaybackMark
import org.videolan.vlc.kaspresso.utils.PlaybackProbe
import org.videolan.vlc.kaspresso.utils.TestMediaProvider
import org.videolan.vlc.kaspresso.utils.awaitPlayback
import org.videolan.vlc.kaspresso.utils.awaitPlayingOnFrom
import org.videolan.vlc.kaspresso.utils.markPlayback
import org.videolan.vlc.kaspresso.utils.packageInFront

/**
 * TC-012: a call comes in over the player, and the player comes back when the call is over.
 *
 * `device.phone` is Kaspresso talking to the emulator console (`emu gsm call` / `emu gsm cancel`), which only
 * the host can do: the commands travel through Kaspresso's ADB server, so the test is opt-in and skipped
 * without `-e adbServer true` ([AdbServerSupport]). There is no way to raise a real incoming call from inside
 * the device, and a broadcast of `PHONE_STATE` is not one: it is a protected intent, and faking the state
 * would test the test, not the app.
 *
 * What is asserted is the app's side of the interruption: the player gives the audio up while the phone
 * rings, keeps the same media loaded, and plays on afterwards. The screenshot of the ringing phone over the
 * player goes to the artifacts.
 */
@Epic("VLC Android")
@Feature("Interruptions")
class IncomingCallTest : KaspressoUITest() {

    private companion object {
        const val TRACK = "sample_audio.mp3"

        /** The emulator's own second line; any number does, this is the one the console examples use. */
        const val CALLER = "5556"
    }

    private fun callTest(steps: TestContext<Unit>.() -> Unit) = before {
        TestMediaProvider.ensureAudio(this)
        PlaybackProbe.reset()
    }.after {
        // A call left ringing would be the first thing the next test sees. It may already be over, and
        // cancelling a call that is not there answers with an error, which is not a reason to fail here.
        runCatching { device.phone.cancelCall(CALLER) }
        PlaybackProbe.reset()
    }.run(steps)

    @Test
    @Story("Incoming call")
    @Severity(SeverityLevel.CRITICAL)
    @Description(
        "TC-012: an incoming call over the audio player stops the playback, and when the call is over the " +
            "same track plays on by itself from the same place, with the player on screen."
    )
    fun anIncomingCallStopsThePlayerAndThePlayerComesBack() {
        AdbServerSupport.require("device.phone (the emulator console)")
        callTest {
            scenario(PlayAudioTrack(TRACK))
            lateinit var mark: PlaybackMark

            step("The phone rings while the track plays") {
                mark = markPlayback(TRACK)
                device.phone.emulateCall(CALLER)
                awaitPlayback("the player gives the audio up to the call", timeoutMs = 20_000) { !it.playing }
                device.screenshots.take("call_over_player")
            }

            // Nothing is launched and nothing is pressed from here on: coming back is what the app has to do itself.
            step("The call is over: the track plays on by itself from where the call interrupted it") {
                device.phone.cancelCall(CALLER)
                awaitPlayingOnFrom(mark)
            }

            step("VLC is in front with its player on screen") {
                flakySafely(timeoutMs = 20_000) {
                    assertEquals("VLC is not the app in front", VLC_PACKAGE, packageInFront())
                }
                AudioPlayerScreen.playerContainer.isDisplayed()
                device.screenshots.take("call_over_player_back")
            }
        }
    }
}
