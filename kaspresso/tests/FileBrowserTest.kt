package org.videolan.vlc.kaspresso.tests

import io.qameta.allure.kotlin.Description
import io.qameta.allure.kotlin.Epic
import io.qameta.allure.kotlin.Feature
import io.qameta.allure.kotlin.Severity
import io.qameta.allure.kotlin.SeverityLevel
import io.qameta.allure.kotlin.Story
import org.junit.Test
import org.videolan.vlc.R
import org.videolan.vlc.kaspresso.KaspressoUITest
import org.videolan.vlc.kaspresso.screens.FileBrowserScreen
import org.videolan.vlc.kaspresso.screens.MainBrowserScreen
import org.videolan.vlc.kaspresso.screens.MainScreen
import org.videolan.vlc.kaspresso.suites.Smoke
import org.videolan.vlc.kaspresso.utils.ensureAppIsOpen

/**
 * TC-008: the root of the file browser. What is inside a folder, its order, menus and selection: TC-018.
 */
@Epic("VLC Android")
@Feature("File browser")
class FileBrowserTest : KaspressoUITest() {

    @Test
    @Story("Root of the browser")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-008: Browse shows its three sections; the internal storage opens and Back returns to the root")
    @Smoke
    fun fileBrowserNavigationWorks() = run {
        step("Open the app") { ensureAppIsOpen() }

        step("Browse shows Favorites, Storages and Local network") {
            MainScreen.directoriesTab.click()
            MainBrowserScreen {
                favoritesEntry.isVisible()
                localEntry.isVisible()
                networkEntry.isVisible()
            }
        }

        step("The first storage is the internal memory, and it lists the Download folder") {
            MainBrowserScreen.openFirstStorage()
            FileBrowserScreen {
                assertTitle(context.getString(R.string.internal_memory))
                row("Download").title.isDisplayed()
            }
        }

        step("Back returns to the root of the browser") {
            FileBrowserScreen.pressBack()
            MainBrowserScreen.localEntry.isDisplayed()
        }
    }
}
