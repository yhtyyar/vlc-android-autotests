package org.videolan.vlc.kaspresso.screens

import android.view.View
import androidx.annotation.StringRes
import com.kaspersky.kaspresso.screens.KScreen
import io.github.kakaocup.kakao.check.KCheckBox
import io.github.kakaocup.kakao.common.views.KView
import io.github.kakaocup.kakao.recycler.KRecyclerItem
import io.github.kakaocup.kakao.recycler.KRecyclerView
import io.github.kakaocup.kakao.text.KTextView
import org.hamcrest.Matcher
import org.videolan.vlc.R
import org.videolan.vlc.kaspresso.matchers.cannotScrollVertically
import org.videolan.vlc.kaspresso.utils.rowWith

/**
 * The settings (PreferencesActivity and the screens inside it): a RecyclerView, each row is a Preference. A row is found
 * by the title the user reads and not by its key, which only the Preference object has.
 */
object SettingsScreen : KScreen<SettingsScreen>() {
    override val layoutId: Int? = null
    override val viewClass: Class<*>? = null

    val preferencesList = KRecyclerView(
        builder = { withId(R.id.recycler_view); isDisplayed() },
        itemTypeBuilder = { itemType(::PreferenceRow) }
    )

    val toolbar = KView { withId(R.id.main_toolbar) }

    /**
     * Scrolls to the row with this title and returns it. Clickable, because a category header can carry the very
     * same text ("Video" and "Subtitles Background" are both a header and a row below it), and a header is not.
     */
    fun row(@StringRes title: Int, checks: PreferenceRow.() -> Unit = {}): PreferenceRow =
        preferencesList.rowWith<PreferenceRow> {
            isClickable()
            withDescendant {
                withId(android.R.id.title)
                withText(title)
            }
        }.apply(checks)

    fun assertTitle(@StringRes title: Int) = toolbar.hasDescendant { withText(title) }

    /** For a test of the language: the text itself, not the resource the view would look up in its own language. */
    fun assertTitle(title: String) = toolbar.hasDescendant { withText(title) }

    fun assertListEndIsShown() = assertListCannotScroll(1)

    fun assertListStartIsShown() = assertListCannotScroll(-1)

    /**
     * [direction] as in View.canScrollVertically: 1 = down, -1 = up. Through Kakao, so the check is retried
     * by Kaspresso while the list is still settling after the scroll that led to it.
     */
    private fun assertListCannotScroll(direction: Int) = preferencesList.matches {
        withMatcher(cannotScrollVertically(direction))
    }
}

class PreferenceRow(parent: Matcher<View>) : KRecyclerItem<PreferenceRow>(parent) {
    val title = KTextView(parent) { withId(android.R.id.title) }
    val summary = KTextView(parent) { withId(android.R.id.summary) }
    val checkBox = KCheckBox(parent) { withId(android.R.id.checkbox) }

    fun assertChecked(expected: Boolean) = if (expected) checkBox.isChecked() else checkBox.isNotChecked()
}
