package org.videolan.vlc.kaspresso.tests.settings

import io.qameta.allure.kotlin.Description
import io.qameta.allure.kotlin.Epic
import io.qameta.allure.kotlin.Feature
import io.qameta.allure.kotlin.Severity
import io.qameta.allure.kotlin.SeverityLevel
import io.qameta.allure.kotlin.Story
import org.junit.Test
import org.videolan.television.ui.MainTvActivity
import org.videolan.tools.KEY_TV_ONBOARDING_DONE
import org.videolan.tools.Settings
import org.videolan.tools.putSingle
import org.videolan.vlc.R
import org.videolan.vlc.kaspresso.KaspressoUITest
import org.videolan.vlc.kaspresso.scenarios.OpenSettingsSection
import org.videolan.vlc.kaspresso.screens.MainScreen
import org.videolan.vlc.kaspresso.screens.MoreScreen
import org.videolan.vlc.kaspresso.screens.SettingsScreen
import org.videolan.vlc.kaspresso.settings.SettingsSection
import org.videolan.vlc.kaspresso.utils.AppSettingsSnapshot
import org.videolan.vlc.kaspresso.utils.ensureAppIsOpen

/**
 * TC-016.3: "Android TV interface" on a phone.
 *
 * Upstream's `checkAndroidTvSetting_appDueRestart` stops at the result code of the settings screen. What the code is
 * for happens one screen earlier: the main screen gets it, closes itself and starts the app anew.
 */
@Epic("VLC Android")
@Feature("Settings")
class TvInterfaceSettingTest : KaspressoUITest() {

    @Test
    @Story("Android TV interface")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-016.3: With the TV interface on, leaving the settings opens the home screen of Android TV")
    fun tvInterfaceOpensAfterTheSettings() = prepare {
        AppSettingsSnapshot.reset(context, "tv_ui")
        // Otherwise the first start of the TV interface opens its welcome screens, which are not what is tested here.
        Settings.getInstance(context).putSingle(KEY_TV_ONBOARDING_DONE, true)
    }.run {
        step("Open the settings from the main screen") {
            ensureAppIsOpen()
            MainScreen.moreTab.click()
            MoreScreen.settingsButton.click()
        }
        scenario(OpenSettingsSection(SettingsSection.INTERFACE))
        step("The TV interface is off on a phone; turn it on") {
            SettingsScreen.row(R.string.tv_ui_title) {
                assertChecked(false)
                click()
                assertChecked(true)
            }
        }
        step("Leave the settings: the home screen of Android TV is in front") {
            SettingsScreen {
                pressBack()
                assertTitle(R.string.preferences)
                pressBack()
            }
            flakySafely(timeoutMs = 30_000) { device.activities.isCurrent(MainTvActivity::class.java) }
        }
    }
}
