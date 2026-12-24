package org.videolan.vlc.kaspresso.scenarios

import androidx.test.espresso.Espresso.openActionBarOverflowOrOptionsMenu
import androidx.test.uiautomator.By
import com.kaspersky.kaspresso.testcases.api.scenario.Scenario
import com.kaspersky.kaspresso.testcases.core.testcontext.TestContext
import io.github.kakaocup.kakao.common.views.KView
import org.videolan.vlc.R
import org.videolan.vlc.kaspresso.KaspressoUITest
import org.videolan.vlc.kaspresso.screens.DisplaySettingsScreen

/**
 * Opens the display settings of the list on screen. The toolbar shows the item as an icon when there is room and
 * keeps it in the overflow menu when there is not; which of the two depends on the width of the screen, not on the
 * behaviour under test, so both are accepted.
 */
class OpenDisplaySettings : Scenario() {

    override val steps: TestContext<Unit>.() -> Unit = {
        step("Open the display settings") {
            if (device.uiDevice.hasObject(By.res(KaspressoUITest.VLC_PACKAGE, "ml_menu_display_options"))) {
                KView { withId(R.id.ml_menu_display_options) }.click()
            } else {
                openActionBarOverflowOrOptionsMenu(device.targetContext)
                KView { withText(R.string.display_settings) }.click()
            }
            DisplaySettingsScreen.ascending(R.string.sortby_filename).isDisplayed()
        }
    }
}
