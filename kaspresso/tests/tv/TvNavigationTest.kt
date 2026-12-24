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

    /** Read from the app's own resources, so the test does not depend on the emulator's language. */
    private val settingsLabel: String by lazy { context.getString(R.string.preferences) }

    @Test
    @Story("Home screen")
    @Severity(SeverityLevel.BLOCKER)
    @Description("TC-101: the leanback home screen opens with its rows and something holds the focus.")
    fun homeScreenOpensWithFocus() = run {
        step("Wait for the TV home screen") {
            TvMainScreen.awaitLoaded(this)
            device.screenshots.take("tv_home")
        }
        step("Something holds the focus") {
            val focused = Remote.awaitFocusLabel(this)
            assertTrue("the home screen opened with nothing focused", focused.isNotBlank())
        }
    }

    @Test
    @Story("D-pad")
    @Severity(SeverityLevel.CRITICAL)
    @Description(
        "TC-102: walking down the rows with the D-pad never leaves the screen without a focused element, " +
            "and the focus really moves instead of standing still."
    )
    fun dpadWalksTheRowsWithoutLosingFocus() = run {
        step("Wait for the TV home screen") { TvMainScreen.awaitLoaded(this) }

        // Collected into a list declared here: Kaspresso's step() is a reporting block, not an expression
        // whose value can be taken.
        val visited = mutableListOf<String>()
        step("Press Down five times and note what is focused after each press") {
            visited += Remote.awaitFocusLabel(this)
            visited += Remote.pressRepeatedly(this, Key.DOWN, 5)
        }

        step("Every press left something focused") {
            visited.forEachIndexed { i, label ->
                assertTrue("press $i left the screen with nothing focused", label.isNotBlank())
            }
        }
        step("The focus did move") {
            // The last row of the home screen keeps the focus when Down has nowhere left to go, so what is
            // asserted is that the walk is not stuck from the start, not that every single press changes it.
            assertTrue(
                "the focus never moved while walking down the rows: $visited",
                visited.distinct().size > 1
            )
        }
    }

    @Test
    @Story("D-pad")
    @Severity(SeverityLevel.CRITICAL)
    @Description("TC-103: the focused element is on screen and inside the rows, so the user can see where they are.")
    fun theFocusedElementIsVisible() = run {
        step("Wait for the TV home screen") { TvMainScreen.awaitLoaded(this) }
        step("Move one row down and look at the focused node") {
            Remote.press(this, Key.DOWN)
            val focused = Remote.focused(this)
            assertNotNull("nothing is focused after moving down a row", focused)
            val bounds = focused!!.visibleBounds
            assertFalse("the focused element is not visible on screen: $bounds", bounds.isEmpty)
            device.screenshots.take("tv_focus_visible")
        }
        step("The focus is inside the rows, not somewhere off the layout") {
            val rows = device.uiDevice.findObject(TvMainScreen.rowsDock)
            assertNotNull("the rows container is gone", rows)
            assertNotNull(
                "the focus left the rows container without the test asking it to",
                rows!!.findObject(By.focused(true))
            )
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
            cardLabel = focusCard(settingsLabel)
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
            val afterBack = Remote.awaitFocusLabel(this)
            assertEquals("Back did not restore the focus to the card it was opened from", cardLabel, afterBack)
            device.screenshots.take("tv_back_focus_restored")
        }
    }

    /**
     * Moves the focus onto the card whose label contains [text] and returns the label that is then focused.
     *
     * Down walks the rows and Right walks a row; the Other row is the last one built in `MainTvFragment`, so
     * a bounded walk reaches it on any library. The walk stops as soon as the card is focused, which is also
     * the assertion: a card that can be seen but never focused is a defect of its own on a television.
     */
    private fun TestContext<Unit>.focusCard(text: String): String {
        TvMainScreen.awaitCard(this, text)
        repeat(MAX_ROWS) {
            repeat(MAX_CARDS_IN_ROW) {
                val label = Remote.awaitFocusLabel(this)
                if (label.contains(text, ignoreCase = true)) return label
                Remote.press(this, Key.RIGHT)
            }
            Remote.press(this, Key.DOWN)
        }
        throw AssertionError("\"$text\" is on screen but the remote never managed to focus it")
    }

    private companion object {
        /** `MainTvFragment` builds ten rows at most; the walk is bounded so a failure is a failure, not a hang. */
        const val MAX_ROWS = 12

        /** Enough to cross a row of cards on the home screen. */
        const val MAX_CARDS_IN_ROW = 12
    }
}
