package org.videolan.vlc.kaspresso.scenarios

import com.kaspersky.kaspresso.testcases.api.scenario.Scenario
import com.kaspersky.kaspresso.testcases.core.testcontext.TestContext
import org.videolan.vlc.R
import org.videolan.vlc.kaspresso.screens.SettingsScreen
import org.videolan.vlc.kaspresso.settings.SettingsSection

/** From the first settings screen into [section]; the toolbar title proves which screen it is. */
class OpenSettingsSection(private val section: SettingsSection) : Scenario() {

    override val steps: TestContext<Unit>.() -> Unit = {
        step("Open the settings screen ${section.name}") {
            SettingsScreen {
                assertTitle(R.string.preferences)
                section.row?.let { title ->
                    row(title).click()
                    assertTitle(title)
                }
            }
        }
    }
}
