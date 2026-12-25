package org.videolan.vlc.kaspresso.utils

import android.graphics.Rect
import android.view.View
import androidx.core.view.children
import androidx.recyclerview.widget.RecyclerView
import androidx.test.espresso.PerformException
import androidx.test.espresso.UiController
import androidx.test.espresso.ViewAction
import androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom
import androidx.test.espresso.util.HumanReadables
import io.github.kakaocup.kakao.common.builders.ViewBuilder
import io.github.kakaocup.kakao.recycler.KRecyclerItem
import io.github.kakaocup.kakao.recycler.KRecyclerView
import org.hamcrest.Matcher

/**
 * Goes down the list until the row that matches [row] is on the screen, whole. Fails when the list ends before that,
 * and Kaspresso repeats it, so a list that is still being filled is waited for.
 *
 * Kakao scrolls with `RecyclerViewActions.scrollToHolder`, which looks for the row among rows filled off the screen.
 * The file browser of VLC fills them through data binding, and that writes the texts one frame later: every row it
 * looks at is still empty, and none is ever found (run 51791267721, "Found 0 items matching").
 */
fun KRecyclerView.scrollToRow(row: Matcher<View>) = act { ScrollToRow(row) }

/**
 * The row that [isTheRow] describes, brought to the screen; it has to be in the list.
 *
 * `childWith` scrolls too, but not in every list ([scrollToRow]) and without a word when it could not. Then a tap waits
 * in vain for a row that is below the edge.
 */
inline fun <reified T : KRecyclerItem<*>> KRecyclerView.rowWith(noinline isTheRow: ViewBuilder.() -> Unit): T {
    scrollToRow(ViewBuilder().apply(isTheRow).getViewMatcher())
    return childWith(isTheRow)
}

private class ScrollToRow(private val row: Matcher<View>) : ViewAction {

    override fun getConstraints(): Matcher<View> = isAssignableFrom(RecyclerView::class.java)

    override fun getDescription() = "go down the list to the row: $row"

    override fun perform(uiController: UiController, view: View) {
        val list = view as RecyclerView
        if (list.shownRow() == null) {
            list.scrollToPosition(0)
            uiController.loopMainThreadUntilIdle()
        }
        while (list.shownRow() == null) {
            if (!list.canScrollVertically(DOWN)) throw noSuchRow(list)
            // Half a screen, so that no row is jumped over.
            list.scrollBy(0, list.height / 2)
            uiController.loopMainThreadUntilIdle()
        }
        // The row can be cut by the edge of the list, and a tap needs nearly all of it.
        list.shownRow()?.let { it.requestRectangleOnScreen(Rect(0, 0, it.width, it.height), true) }
        uiController.loopMainThreadUntilIdle()
    }

    private fun RecyclerView.shownRow(): View? = children.firstOrNull { row.matches(it) }

    private fun noSuchRow(list: RecyclerView) = PerformException.Builder()
        .withActionDescription(description)
        .withViewDescription(HumanReadables.describe(list))
        .withCause(NoSuchElementException("the list ended without the row, rows in it: ${list.adapter?.itemCount}"))
        .build()

    private companion object {
        /** As in [View.canScrollVertically]. */
        const val DOWN = 1
    }
}
