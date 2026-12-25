package org.videolan.vlc.kaspresso.scenarios

import androidx.annotation.StringRes
import androidx.test.espresso.Espresso.openActionBarOverflowOrOptionsMenu
import com.kaspersky.kaspresso.testcases.api.scenario.Scenario
import com.kaspersky.kaspresso.testcases.core.testcontext.TestContext
import io.github.kakaocup.kakao.common.views.KView
import org.videolan.vlc.R
import org.videolan.vlc.kaspresso.screens.DisplaySettingsScreen
import org.videolan.vlc.kaspresso.utils.isOnScreen

/**
 * Opens the display settings of the list on screen. The toolbar shows the item as an icon when there is room and
 * keeps it in the overflow menu when there is not; which of the two depends on the width of the screen, not on the
 * behaviour under test, so both are accepted. [sort] is one of the orders this list offers.
 */
class OpenDisplaySettings(@StringRes private val sort: Int = R.string.sortby_filename) : Scenario() {

    override val steps: TestContext<Unit>.() -> Unit = {
        step("Open the display settings") {
            if (isOnScreen("ml_menu_display_options")) {
                KView { withId(R.id.ml_menu_display_options) }.click()
            } else {
                openActionBarOverflowOrOptionsMenu(device.targetContext)
                KView { withText(R.string.display_settings) }.click()
            }
            DisplaySettingsScreen.ascending(sort).isDisplayed()
        }
    }
}
