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
import org.videolan.vlc.kaspresso.screens.AboutScreen
import org.videolan.vlc.kaspresso.screens.MainScreen
import org.videolan.vlc.kaspresso.screens.MoreScreen
import org.videolan.vlc.kaspresso.screens.NetworkStreamScreen
import org.videolan.vlc.kaspresso.screens.SettingsScreen
import org.videolan.vlc.kaspresso.utils.ensureAppIsOpen

/**
 * TC-006: every entry of the More tab leads to its screen and Back leads to More.
 *
 * History is not in the list: `MoreFragment` hides it while nothing has been played, so whether it is there depends on
 * the tests that ran before.
 */
@Epic("VLC Android")
@Feature("More")
class MoreMenuTest : KaspressoUITest() {

    @Test
    @Story("Entries of the More tab")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-006: Streams, Settings and About open their screens, Back returns to More every time")
    fun allMoreMenuItemsAreAccessible() = run {
        step("Open More") {
            ensureAppIsOpen()
            MainScreen.moreTab.click()
        }

        step("Streams: the address field and Play") {
            MoreScreen.streamsActionButton.click()
            NetworkStreamScreen {
                urlInputLayout.isDisplayed()
                playButton.isDisplayed()
                closeSoftKeyboard()
                pressBack()
            }
            MoreScreen.streamsEntry.isVisible()
        }

        step("Settings: the list of preferences") {
            MoreScreen.settingsButton.click()
            SettingsScreen {
                assertTitle(R.string.preferences)
                preferencesList.isDisplayed()
                pressBack()
            }
            MoreScreen.settingsButton.isDisplayed()
        }

        step("About: the name of the app and its version") {
            MoreScreen.aboutButton.click()
            AboutScreen {
                appName.hasText(R.string.app_name_full)
                versionCard.isVisible()
                pressBack()
            }
            MoreScreen.aboutButton.isDisplayed()
        }
    }
}
