package org.videolan.vlc.kaspresso.scenarios

import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import com.kaspersky.kaspresso.testcases.api.scenario.Scenario
import com.kaspersky.kaspresso.testcases.core.testcontext.TestContext
import org.videolan.vlc.kaspresso.screens.MainScreen
import org.videolan.vlc.kaspresso.screens.PlayerScreen
import org.videolan.vlc.kaspresso.utils.awaitPlayback
import org.videolan.vlc.kaspresso.utils.dismissTransientDialogsIfPresent
import org.videolan.vlc.kaspresso.utils.ensureAppIsOpen
import java.util.regex.Pattern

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
            awaitPlayback("the video is playing", 20_000) { it.playing && it.timeMs > 0 }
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
            val playButton = By.res(Pattern.compile(".*:id/player_overlay_play"))
            flakySafely(timeoutMs = 10_000, failureMessage = "The video HUD did not appear") {
                with(device.uiDevice) {
                    if (!wait(Until.hasObject(playButton), 1_500)) {
                        click(displayWidth / 2, displayHeight / 2)
                        throw AssertionError("the play button is not on screen yet, tapped the video")
                    }
                }
            }
            PlayerScreen.playPauseButton.isVisible()
        }
    }
}
