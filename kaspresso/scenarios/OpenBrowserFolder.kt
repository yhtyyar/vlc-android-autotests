package org.videolan.vlc.kaspresso.scenarios

import com.kaspersky.kaspresso.testcases.api.scenario.Scenario
import com.kaspersky.kaspresso.testcases.core.testcontext.TestContext
import org.videolan.vlc.kaspresso.screens.FileBrowserScreen
import org.videolan.vlc.kaspresso.screens.MainBrowserScreen
import org.videolan.vlc.kaspresso.screens.MainScreen
import org.videolan.vlc.kaspresso.utils.BrowserFixture
import org.videolan.vlc.kaspresso.utils.ensureAppIsOpen

/** Browse tab → internal storage → each folder of [path]; the toolbar names the folder that is open. */
class OpenBrowserFolder(
    private vararg val path: String = arrayOf(BrowserFixture.PARENT, BrowserFixture.ROOT)
) : Scenario() {

    override val steps: TestContext<Unit>.() -> Unit = {
        step("Open the internal storage in the Browse tab") {
            ensureAppIsOpen()
            MainScreen.directoriesTab.click()
            MainBrowserScreen.openFirstStorage()
        }
        path.forEach { folder ->
            step("Open the folder \"$folder\"") {
                FileBrowserScreen.row(folder).click()
                FileBrowserScreen.assertTitle(folder)
            }
        }
    }
}
