package org.videolan.vlc.kaspresso.tests.tv

import androidx.test.uiautomator.By
import io.qameta.allure.kotlin.Description
import io.qameta.allure.kotlin.Epic
import io.qameta.allure.kotlin.Feature
import io.qameta.allure.kotlin.Severity
import io.qameta.allure.kotlin.SeverityLevel
import io.qameta.allure.kotlin.Story
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.videolan.vlc.kaspresso.screens.tv.TvMainScreen
import org.videolan.vlc.kaspresso.tv.Remote
import org.videolan.vlc.kaspresso.tv.Remote.Key
import org.videolan.vlc.kaspresso.tv.TvUITest

/**
 * TC-107: the remote must not be able to lose the focus, whatever it presses.
 *
 * On a touch screen a mis-laid-out element is still reachable with a finger. On a television an element the
 * focus cannot reach does not exist, and a screen where nothing is focused is a dead remote.
 */
@Epic("VLC Android")
@Feature("Android TV")
class TvFocusTrapTest : TvUITest() {

    @Test
    @Story("D-pad")
    @Severity(SeverityLevel.NORMAL)
    @Description(
        "TC-107: pressing Right past the end of a row, and then a long burst of keys, always leaves the " +
            "screen with something focused and inside the rows - no dead end, no focus lost in the layout."
    )
    fun aLongBurstOfKeysNeverLosesTheFocus() = run {
        step("Wait for the TV home screen") { TvMainScreen.awaitLoaded(this) }

        step("Press Right twenty times: the end of a row is not a dead end") {
            // Remote.press fails by itself when nothing of VLC is focused after the key.
            Remote.pressRepeatedly(this, Key.RIGHT, 20)
            assertTrue("after twenty presses the focus is not in the rows", TvMainScreen.rowsAreFocused(this))
        }

        step("A mixed burst of keys leaves the focus somewhere sensible") {
            val keys = listOf(Key.DOWN, Key.RIGHT, Key.UP, Key.LEFT, Key.DOWN, Key.LEFT, Key.LEFT, Key.RIGHT)
            keys.forEach { Remote.press(this, it) }
            device.screenshots.take("tv_focus_after_burst")
            val rows = device.uiDevice.findObject(TvMainScreen.rowsDock)
            val focusInRows = rows?.findObject(By.focused(true))
            // Left out of the first column opens the headers, which is leanback's own behaviour and correct;
            // what must never happen is a screen where nothing at all is focused.
            assertTrue(
                "after the burst the focus is neither in the rows nor in the headers",
                focusInRows != null || TvMainScreen.headersAreFocused(this)
            )
            assertNotNull("after the burst nothing on screen has focus", Remote.focused(this))
        }
    }
}
