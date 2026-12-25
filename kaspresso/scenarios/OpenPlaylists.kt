package org.videolan.vlc.kaspresso.scenarios

import com.kaspersky.kaspresso.testcases.api.scenario.Scenario
import com.kaspersky.kaspresso.testcases.core.testcontext.TestContext
import org.videolan.vlc.kaspresso.screens.MainScreen
import org.videolan.vlc.kaspresso.screens.PlaylistsScreen
import org.videolan.vlc.kaspresso.utils.ensureAppIsOpen

/** From any state to the Playlists tab. */
class OpenPlaylists : Scenario() {

    override val steps: TestContext<Unit>.() -> Unit = {
        step("Open the Playlists tab") {
            ensureAppIsOpen()
            MainScreen.playlistsTab.click()
            PlaylistsScreen.assertIsOpen()
        }
    }
}
