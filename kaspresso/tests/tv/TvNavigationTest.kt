package org.videolan.vlc.kaspresso.tests.tv

import androidx.test.uiautomator.By
import io.qameta.allure.kotlin.Description
import io.qameta.allure.kotlin.Epic
import io.qameta.allure.kotlin.Feature
import io.qameta.allure.kotlin.Severity
import io.qameta.allure.kotlin.SeverityLevel
import io.qameta.allure.kotlin.Story
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import com.kaspersky.kaspresso.testcases.core.testcontext.TestContext
import org.junit.Test
import org.videolan.vlc.R
import org.videolan.vlc.kaspresso.screens.tv.TvMainScreen
import org.videolan.vlc.kaspresso.tv.Remote
import org.videolan.vlc.kaspresso.tv.Remote.Key
import org.videolan.vlc.kaspresso.tv.TvUITest

/**
 * TC-101 … TC-104: the remote control on the leanback home screen.
 *
 * What a phone suite cannot check and a TV user feels immediately: where the focus is, whether it is visible,
 * whether it comes back where it left, and whether a key press can lose it altogether. None of these are
 * assertions about a tap; all of them are assertions about focus.
 */
@Epic("VLC Android")
@Feature("Android TV")
class TvNavigationTest : TvUITest() {

    private companion object {
        /** The home screen has at least Video, Audio, Browsing and Other, whatever the library holds. */
        const val ROWS_DOWN = 3
    }

    /** Read from the app's own resources, so the test does not depend on the emulator's language. */
    private val settingsLabel: String by lazy { context.getString(R.string.preferences) }

    @Test
    @Story("Home screen")
    @Severity(SeverityLevel.BLOCKER)
    @Description("TC-101: the leanback home screen opens with its rows and the focus on its first section, Video.")
    fun homeScreenOpensWithFocus() = run {
        step("Wait for the TV home screen") {
            TvMainScreen.awaitLoaded(this)
            device.screenshots.take("tv_home")
        }
        step("The focus is in the headers, on the first section") {
            flakySafely {
                assertTrue("the focus is not in the headers", TvMainScreen.headersAreFocused(this))
                assertEquals(context.getString(R.string.video), Remote.awaitFocusLabel(this))
            }
        }
    }

    @Test
    @Story("D-pad")
    @Severity(SeverityLevel.CRITICAL)
    @Description(
        "TC-102: Right goes from the headers into the rows of cards, and every Down after it lands on a card of " +
            "the next row: the focus neither leaves the rows nor stands still."
    )
    fun dpadWalksTheRowsWithoutLosingFocus() = run {
        step("Wait for the TV home screen") { TvMainScreen.awaitLoaded(this) }
        step("Right takes the focus into the first row") {
            Remote.press(this, Key.RIGHT)
            flakySafely { assertTrue("the focus is not in the rows", TvMainScreen.rowsAreFocused(this)) }
        }
        repeat(ROWS_DOWN) { press ->
            step("Down, ${press + 1} of $ROWS_DOWN: the focus is on a card of another row") {
                val before = Remote.awaitFocusLabel(this)
                Remote.pressOnly(this, Key.DOWN)
                flakySafely {
                    assertTrue("the focus left the rows", TvMainScreen.rowsAreFocused(this))
                    assertNotEquals("the focus did not move", before, Remote.awaitFocusLabel(this))
                }
            }
        }
        device.screenshots.take("tv_rows_walked")
    }

    @Test
    @Story("D-pad")
    @Severity(SeverityLevel.CRITICAL)
    @Description("TC-103: the focused element is on screen and inside the rows, so the user can see where they are.")
    fun theFocusedElementIsVisible() = run {
        step("Wait for the TV home screen") { TvMainScreen.awaitLoaded(this) }
        step("The focus starts in the headers; Right takes it into the row of cards") {
            assertTrue("the focus did not start in the headers", TvMainScreen.headersAreFocused(this))
            Remote.press(this, Key.RIGHT)
            val focused = Remote.focused(this)
            assertNotNull("nothing is focused after moving into a row", focused)
            val bounds = focused!!.visibleBounds
            assertFalse("the focused element is not visible on screen: $bounds", bounds.isEmpty)
            device.screenshots.take("tv_focus_visible")
        }
        step("The focus is inside the rows, not somewhere off the layout") {
            val rows = device.uiDevice.findObject(TvMainScreen.rowsDock)
            assertNotNull("the rows container is gone", rows)
            assertNotNull("Right did not take the focus into the rows", rows!!.findObject(By.focused(true)))
        }
    }

    @Test
    @Story("Back")
    @Severity(SeverityLevel.CRITICAL)
    @Description(
        "TC-104: opening Settings from the Other row with the centre key and pressing Back returns to the " +
            "home screen with the focus on the very card it was opened from."
    )
    fun backReturnsTheFocusToTheCardItLeftFrom() = run {
        step("Wait for the TV home screen") { TvMainScreen.awaitLoaded(this) }

        var cardLabel = ""
        step("Walk down to the \"$settingsLabel\" card") {
            cardLabel = TvMainScreen.focusCard(this, context.getString(R.string.other), settingsLabel)
        }

        step("Open it with the centre key") {
            Remote.pressOnly(this, Key.CENTER)
            flakySafely(timeoutMs = 10_000) {
                assertFalse(
                    "the centre key did not leave the home screen",
                    device.uiDevice.hasObject(TvMainScreen.rowsDock)
                )
            }
            device.screenshots.take("tv_settings_opened")
        }

        step("Press Back and land on the same card") {
            Remote.pressOnly(this, Key.BACK)
            TvMainScreen.awaitLoaded(this)
            flakySafely {
                assertEquals(
                    "Back did not restore the focus to the card it was opened from",
                    cardLabel, Remote.awaitFocusLabel(this)
                )
            }
            device.screenshots.take("tv_back_focus_restored")
        }
    }
}
