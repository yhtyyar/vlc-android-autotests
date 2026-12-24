package org.videolan.vlc.kaspresso.screens

import androidx.test.espresso.matcher.ViewMatchers.isChecked
import com.kaspersky.kaspresso.screens.KScreen
import io.github.kakaocup.kakao.list.KAbsListView

/**
 * The dialog of a single-choice setting (androidx ListPreference): an AlertDialog with a ListView of radio rows.
 * The rows come from an adapter, so an option below the fold is not in the view hierarchy; Kakao reaches it through
 * `onData`, which scrolls the list to it.
 */
object ChoiceDialogScreen : KScreen<ChoiceDialogScreen>() {
    override val layoutId: Int? = null
    override val viewClass: Class<*>? = null

    private val options = KAbsListView(
        builder = { withId(androidx.appcompat.R.id.select_dialog_listview) },
        itemTypeBuilder = {}
    )

    fun choose(position: Int) = options.emptyChildAt(position) { click() }

    fun assertSelected(position: Int, text: String) = options.emptyChildAt(position) {
        matches {
            withText(text)
            withMatcher(isChecked())
        }
    }

    fun assertOptionCount(count: Int) = options.hasSize(count)

    fun assertClosed() = options.doesNotExist()
}
