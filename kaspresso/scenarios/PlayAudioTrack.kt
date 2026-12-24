package org.videolan.vlc.kaspresso.scenarios

import com.kaspersky.kaspresso.testcases.api.scenario.Scenario
import com.kaspersky.kaspresso.testcases.core.testcontext.TestContext
import org.junit.Assert.assertEquals
import org.videolan.vlc.kaspresso.screens.AudioPlayerScreen
import org.videolan.vlc.kaspresso.screens.MainScreen
import org.videolan.vlc.kaspresso.utils.awaitTrackPlaying
import org.videolan.vlc.kaspresso.utils.dismissTransientDialogsIfPresent
import org.videolan.vlc.kaspresso.utils.ensureAppIsOpen

/** From any state: [fileName] is started from the Audio tab (a queue of one) and the player is expanded. */
class PlayAudioTrack(private val fileName: String) : Scenario() {

    override val steps: TestContext<Unit>.() -> Unit = {
        step("Open the list of tracks") {
            ensureAppIsOpen()
            MainScreen {
                audioTab.click()
                audioList.isVisible()
            }
            // "New external storage detected" can modally cover the list right before the click.
            dismissTransientDialogsIfPresent()
            MainScreen.tracksSubTab.click()
        }

        step("Start $fileName and expand the player") {
            with(MainScreen.trackRow(fileName)) {
                isDisplayed()
                click()
            }
            AudioPlayerScreen {
                miniPlayerHeader.click()
                playPauseButton.isDisplayed()
            }
            val snap = awaitTrackPlaying(fileName, fromMs = 1)
            assertEquals("a tap on a row queues only that track", 1, snap.queue)
        }
    }
}
