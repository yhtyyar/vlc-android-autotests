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
import org.videolan.vlc.kaspresso.screens.MainScreen
import org.videolan.vlc.kaspresso.screens.MoreScreen
import org.videolan.vlc.kaspresso.screens.SettingsScreen
import org.videolan.vlc.kaspresso.suites.Smoke
import org.videolan.vlc.kaspresso.utils.ensureAppIsOpen

/** TC-007: the way into the settings and back. What the settings do: TC-013 … TC-015. */
@Epic("VLC Android")
@Feature("Settings")
class SettingsTest : KaspressoUITest() {

    @Test
    @Story("The settings screen")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-007: Settings open from More, the list scrolls to its end and back, Back returns to More")
    @Smoke
    fun settingsScreenOpensAndIsScrollable() = run {
        step("Open More, then Settings") {
            ensureAppIsOpen()
            MainScreen.moreTab.click()
            MoreScreen.settingsButton.click()
            SettingsScreen.assertTitle(R.string.preferences)
        }

        step("Scroll to the end: the last row is there") {
            SettingsScreen {
                preferencesList.scrollToEnd()
                assertListEndIsShown()
            }
        }

        step("Scroll back to the start") {
            SettingsScreen {
                preferencesList.scrollTo(0)
                assertListStartIsShown()
            }
        }

        step("Back returns to More") {
            SettingsScreen.pressBack()
            MoreScreen.settingsButton.isDisplayed()
        }
    }
}
