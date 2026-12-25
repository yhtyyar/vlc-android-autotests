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
import org.videolan.vlc.kaspresso.screens.MainScreen
import org.videolan.vlc.kaspresso.utils.EndlessRedraw
import org.videolan.vlc.kaspresso.utils.PlaybackProbe
import org.videolan.vlc.kaspresso.utils.TestMediaProvider
import org.videolan.vlc.kaspresso.utils.knownDefect

/** TC-025: a screen on which nothing happens is not drawn, so it costs neither the processor nor the battery. */
@Epic("VLC Android")
@Feature("Resources")
class StillScreenTest : KaspressoUITest() {

    @Test
    @Story("Drawing")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-025.1: The list of tracks is not drawn again and again while nothing changes on it")
    fun listOfTracksComesToRest() = prepare {
        TestMediaProvider.ensureAudio(this)
        PlaybackProbe.reset()
    }.run {
        step("Open the list of tracks, with the shuffle button above the bottom bar") {
            MainScreen {
                audioTab.click()
                tracksSubTab.click()
                roundButton.isDisplayed()
            }
        }
        step("Without the rule that lifts the button off the bar the screen comes to rest") {
            assertEquals("frames in the quietest second", 0, EndlessRedraw.framesInTheQuietestSecond())
        }
        step("As VLC ships it, the screen comes to rest too") {
            EndlessRedraw.switch(on = true)
            val frames = EndlessRedraw.framesInTheQuietestSecond()
            knownDefect("The main screen is redrawn without end") {
                assertEquals("frames in the quietest second", 0, frames)
            }
        }
    }
}
