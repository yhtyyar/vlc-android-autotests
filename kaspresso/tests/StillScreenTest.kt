package org.videolan.vlc.kaspresso.tests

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
import org.videolan.vlc.kaspresso.utils.EndlessRedraw
import org.videolan.vlc.kaspresso.utils.PlaybackProbe
import org.videolan.vlc.kaspresso.utils.TestMediaProvider
import org.videolan.vlc.kaspresso.utils.knownDefect

/** TC-025: a screen on which nothing happens is not drawn, so it costs neither the processor nor the battery. */
@Epic("VLC Android")
@Feature("Resources")
class StillScreenTest : KaspressoUITest() {

    private companion object {
        const val SECONDS = 75
        const val SETTLES_IN_S = 10
        const val QUIET_S = 20
    }

    @Test
    @Story("Drawing")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-025.1: Opened again after the player was stopped, VLC does not draw its screen while nothing changes on it")
    fun screenComesToRestAfterThePlayer() = prepare {
        TestMediaProvider.ensureAudio(this)
        PlaybackProbe.reset()
    }.run {
        lateinit var opened: EndlessRedraw.Counter
        scenario(PlayAudioTrack("sample_audio.mp3"))
        step("Stop the player and open VLC again, as it is shipped") {
            PlaybackProbe.reset()
            EndlessRedraw.stopPreventing()
            opened = EndlessRedraw.watchTheNextScreen(SECONDS)
            reopenStartActivity()
        }
        lateinit var seconds: List<EndlessRedraw.Second>
        step("Count the frames while nothing happens") {
            seconds = opened.seconds()
            seconds.forEachIndexed { i, second -> testLogger.i("second ${i + 1}: ${second.frames} frames, ${second.shown}") }
        }
        step("Without the rule that lifts the round button off the bottom bar the screen comes to rest") {
            EndlessRedraw.switch(on = false)
            assertEquals("frames in the quietest second", 0, EndlessRedraw.framesInTheQuietestSecond())
        }
        step("As VLC ships it, the screen comes to rest too") {
            knownDefect("The main screen is redrawn without end") {
                val settled = seconds.drop(SETTLES_IN_S)
                assertEquals("frames in the quietest second, ${settled.first().shown}", 0, settled.take(QUIET_S).minOf { it.frames })
            }
        }
    }
}
