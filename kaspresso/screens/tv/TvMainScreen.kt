package org.videolan.vlc.kaspresso.screens.tv

import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Until
import com.kaspersky.kaspresso.testcases.core.testcontext.BaseTestContext
import org.videolan.vlc.kaspresso.tv.Remote

/**
 * Page Object of the TV home screen (`MainTvActivity`, a leanback `BrowseSupportFragment`).
 *
 * The ids come from two places: `tv_main.xml` of the television module (`tv_container`, `browse_fragment`,
 * `tv_main_progress`) and the leanback library's own `lb_browse_fragment.xml` (`browse_headers_dock`,
 * `browse_container_dock`). All of them are addressed under the application's package, because
 * that is how the resources of a library end up in the merged resource table and how UiAutomator reports
 * them (`org.videolan.vlc.debug:id/browse_container_dock`).
 *
 * They are written as strings rather than as `R.id` constants: a leanback id is not in VLC's own `R`, and a
 * string that stops resolving gives "no node with id ..." in the report instead of a compile error in a
 * module this repository does not own.
 */
object TvMainScreen {

    private const val PKG = "org.videolan.vlc.debug"

    /** `MainTvFragment` builds ten rows at most. */
    private const val MAX_ROWS = 12

    /** Enough to cross a row of the home screen in either direction. */
    private const val MAX_CARDS_IN_ROW = 12

    /** Rows of cards (Video, Audio, Browsing, Other...): the part the remote walks through. */
    val rowsDock: BySelector = By.res(PKG, "browse_container_dock")

    /** The header column on the left; `MainTvFragment` sets `headersState = HEADERS_ENABLED`. */
    private val headersDock: BySelector = By.res(PKG, "browse_headers_dock")

    private val progress: BySelector = By.res(PKG, "tv_main_progress")

    /**
     * Waits until the home screen has finished loading: the rows are there and the progress bar is gone.
     * The medialibrary scan runs in the background, so this is the first thing every TV test does.
     */
    fun awaitLoaded(test: BaseTestContext, timeoutMs: Long = 30_000) {
        test.flakySafely(timeoutMs = timeoutMs) {
            val device = test.device.uiDevice
            // UiDevice.wait returns false instead of null when the condition never holds, so the result is
            // checked and not elvis-ed; flakySafely is what actually waits here.
            if (!device.wait(Until.hasObject(rowsDock), 1_000)) {
                throw AssertionError("the TV home screen has no rows yet")
            }
            if (device.hasObject(progress)) throw AssertionError("the TV home screen is still loading")
        }
    }

    /**
     * Walks to a card the way a viewer does: left into the header column, down to [header], right into its row, right
     * along the cards. Returns the label that is focused in the end.
     *
     * Through the headers and not row by row, because that is where the focus starts, and because a row further
     * down is not laid out yet: looking for its card on the screen first finds nothing. The walk is bounded, so a
     * card the remote cannot reach fails the test instead of looping; on a television that is a defect of its own.
     */
    fun focusCard(test: BaseTestContext, header: String, card: String): String {
        repeat(MAX_CARDS_IN_ROW) {
            if (!headersAreFocused(test)) Remote.press(test, Remote.Key.LEFT)
        }
        if (!headersAreFocused(test)) throw AssertionError("Left never brought the focus to the headers")

        val headers = mutableListOf(Remote.awaitFocusLabel(test))
        while (headers.last() != header && headers.size < MAX_ROWS) headers += Remote.press(test, Remote.Key.DOWN)
        if (headers.last() != header) throw AssertionError("no \"$header\" among the headers: ${headers.distinct()}")

        val cards = mutableListOf(Remote.press(test, Remote.Key.RIGHT))
        while (!cards.last().contains(card) && cards.size < MAX_CARDS_IN_ROW) cards += Remote.press(test, Remote.Key.RIGHT)
        if (!cards.last().contains(card)) {
            throw AssertionError("the remote never reached \"$card\" in the row \"$header\": ${cards.distinct()}")
        }
        return cards.last()
    }

    /** True while a card of one of the rows holds the focus. */
    fun rowsAreFocused(test: BaseTestContext): Boolean =
        test.device.uiDevice.findObject(rowsDock)?.findObject(By.focused(true)) != null

    /** True while the headers column holds the focus (the remote went left out of the rows). */
    fun headersAreFocused(test: BaseTestContext): Boolean {
        val headers = test.device.uiDevice.findObject(headersDock) ?: return false
        return headers.findObject(By.focused(true)) != null
    }
}
