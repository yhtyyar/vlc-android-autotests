package org.videolan.vlc.kaspresso.screens.tv

import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import com.kaspersky.kaspresso.testcases.core.testcontext.BaseTestContext

/**
 * Page Object of the TV home screen (`MainTvActivity`, a leanback `BrowseSupportFragment`).
 *
 * The ids come from two places: `tv_main.xml` of the television module (`tv_container`, `browse_fragment`,
 * `tv_main_progress`) and the leanback library's own `lb_browse_fragment.xml` (`browse_headers_dock`,
 * `browse_container_dock`, `title_orb`). All of them are addressed under the application's package, because
 * that is how the resources of a library end up in the merged resource table and how UiAutomator reports
 * them (`org.videolan.vlc.debug:id/browse_container_dock`).
 *
 * They are written as strings rather than as `R.id` constants: a leanback id is not in VLC's own `R`, and a
 * string that stops resolving gives "no node with id ..." in the report instead of a compile error in a
 * module this repository does not own.
 */
object TvMainScreen {

    private const val PKG = "org.videolan.vlc.debug"

    /** Rows of cards (Video, Audio, Browsing, Other...): the part the remote walks through. */
    val rowsDock: BySelector = By.res(PKG, "browse_container_dock")

    /** The header column on the left; `MainTvFragment` sets `headersState = HEADERS_ENABLED`. */
    private val headersDock: BySelector = By.res(PKG, "browse_headers_dock")

    /** The search orb, present only when the device has Play Services (`MainTvFragment.onViewCreated`). */
    private val searchOrb: BySelector = By.res(PKG, "title_orb")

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

    /** True when this build shows the search orb at all (no Play Services on a plain TV image, no orb). */
    fun hasSearchOrb(test: BaseTestContext): Boolean = test.device.uiDevice.hasObject(searchOrb)

    /** The card or header carrying [text], or null when it is not on screen. */
    fun card(test: BaseTestContext, text: String): UiObject2? =
        test.device.uiDevice.findObject(By.textContains(text))

    /** Waits for the card or header carrying [text] and returns it. */
    fun awaitCard(test: BaseTestContext, text: String, timeoutMs: Long = 10_000): UiObject2 =
        test.flakySafely(timeoutMs = timeoutMs) {
            card(test, text) ?: throw AssertionError("no card or header with \"$text\" on the TV home screen")
        }

    /** True while the headers column holds the focus (the remote went left out of the rows). */
    fun headersAreFocused(test: BaseTestContext): Boolean {
        val headers = test.device.uiDevice.findObject(headersDock) ?: return false
        return headers.findObject(By.focused(true)) != null
    }
}
