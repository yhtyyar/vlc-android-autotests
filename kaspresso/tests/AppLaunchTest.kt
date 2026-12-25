package org.videolan.vlc.kaspresso.tests

import android.app.Activity
import io.qameta.allure.kotlin.Description
import io.qameta.allure.kotlin.Epic
import io.qameta.allure.kotlin.Feature
import io.qameta.allure.kotlin.Severity
import io.qameta.allure.kotlin.SeverityLevel
import io.qameta.allure.kotlin.Story
import org.junit.Test
import org.videolan.vlc.gui.MainActivity
import org.videolan.vlc.kaspresso.KaspressoUITest
import org.videolan.vlc.kaspresso.screens.MainScreen
import org.videolan.vlc.kaspresso.suites.Smoke
import org.videolan.vlc.kaspresso.utils.dismissTransientDialogsIfPresent
import org.videolan.vlc.kaspresso.utils.openAppFromLauncher

/**
 * TC-001: the app starts from its icon.
 *
 * The one test that goes through the launcher and `StartActivity`, the door every user comes in by; the others open the
 * main screen directly. The process itself is already running, because the test lives in it, so this is not a cold
 * start: how long that takes is measured from the host (docs/REPORT.md).
 */
@Epic("VLC Android")
@Feature("Launch")
class AppLaunchTest : KaspressoUITest() {

    override val startActivity: Class<out Activity>? = null

    @Test
    @Story("Start from the launcher")
    @Severity(SeverityLevel.BLOCKER)
    @Description("TC-001: A tap on the icon in the launcher opens the main screen with its five tabs")
    @Smoke
    fun userLaunchesAppFromHomeScreen() = run {
        step("Go home, open the app list, tap the icon of VLC") { openAppFromLauncher() }

        step("Close the questions of a first start: the main screen is in front") {
            dismissTransientDialogsIfPresent()
            device.activities.isCurrent(MainActivity::class.java)
        }

        step("All five tabs are on the screen") {
            MainScreen {
                listOf(videoTab, audioTab, directoriesTab, playlistsTab, moreTab).forEach { it.isDisplayed() }
            }
        }
    }
}
