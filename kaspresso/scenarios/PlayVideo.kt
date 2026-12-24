package org.videolan.vlc.kaspresso.scenarios

import androidx.test.uiautomator.Until
import com.kaspersky.kaspresso.testcases.api.scenario.Scenario
import com.kaspersky.kaspresso.testcases.core.testcontext.TestContext
import org.videolan.vlc.kaspresso.screens.MainScreen
import org.videolan.vlc.kaspresso.screens.PlayerScreen
import org.videolan.vlc.kaspresso.utils.awaitPlayback
import org.videolan.vlc.kaspresso.utils.dismissTransientDialogsIfPresent
import org.videolan.vlc.kaspresso.utils.ensureAppIsOpen

/** From any state: the video [name] is started from the Video tab and plays full screen. */
class PlayVideo(private val name: String) : Scenario() {

    override val steps: TestContext<Unit>.() -> Unit = {
        step("Start $name from the Video tab") {
            ensureAppIsOpen()
            MainScreen {
                videoTab.click()
                videoGridList.isVisible()
            }
            // "New external storage detected" can modally absorb the click meant for the grid.
            dismissTransientDialogsIfPresent()
            MainScreen.openVideo(name)
            // The first video after an install waits for libvlc to build its font cache: 20 s in run 51561618718.
            awaitPlayback("the video is playing", 60_000) { it.playing && it.timeMs > 0 }
        }
    }
}

/**
 * The HUD (play, seek buttons, seek bar) is hidden until the screen is tapped, and a tap on a shown HUD can hide
 * it again, so tap only while the play button is not there.
 */
class ShowVideoControls : Scenario() {

    override val steps: TestContext<Unit>.() -> Unit = {
        step("Show the video controls") {
            val shown = Until.hasObject(PlayerScreen.playButtonInAnyWindow)
            flakySafely(timeoutMs = 10_000) {
                with(device.uiDevice) {
                    if (!wait(shown, 1_500)) {
                        click(displayWidth / 2, displayHeight / 2)
                        if (!wait(shown, 1_500)) throw AssertionError("The video HUD did not appear after a tap")
                    }
                }
            }
            PlayerScreen.playPauseButton.isVisible()
        }
    }
}
