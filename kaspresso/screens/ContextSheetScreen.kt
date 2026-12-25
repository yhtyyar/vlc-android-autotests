package org.videolan.vlc.kaspresso.screens

import android.view.View
import androidx.annotation.StringRes
import com.kaspersky.components.kautomator.component.text.UiTextView
import com.kaspersky.kaspresso.screens.KScreen
import io.github.kakaocup.kakao.recycler.KRecyclerItem
import io.github.kakaocup.kakao.recycler.KRecyclerView
import io.github.kakaocup.kakao.text.KTextView
import org.hamcrest.Matcher
import org.videolan.vlc.R
import org.videolan.vlc.kaspresso.matchers.hasAnyId

/** The bottom sheet behind the three dots of any row or card (ContextSheet). */
object ContextSheetScreen : KScreen<ContextSheetScreen>() {
    override val layoutId: Int = R.layout.contextual_sheet
    override val viewClass: Class<*>? = null

    /** The sheet has two titles and shows one of them: next to the cover when there is one, on its own when not. */
    val title = KTextView {
        withMatcher(hasAnyId(R.id.ctx_title, R.id.ctx_cover_title))
        isDisplayed()
    }

    private val options = KRecyclerView(
        builder = { withId(R.id.ctx_list) },
        itemTypeBuilder = { itemType(::ContextOptionRow) }
    )

    fun choose(@StringRes title: Int) = option(title).click()

    /** Opens [DeleteDialogScreen], see there why this tap does not go through Espresso. */
    fun chooseDelete() {
        option(R.string.delete).isDisplayed()
        UiTextView {
            withId(R.id.context_option_title)
            withText(R.string.delete)
        }.click()
    }

    /** Exactly these options: one that is missing and one that should not be there both fail. */
    fun assertOptions(@StringRes vararg titles: Int) {
        options.hasSize(titles.size)
        titles.forEach { option(it).isDisplayed() }
    }

    private fun option(@StringRes title: Int): ContextOptionRow = options.childWith {
        withDescendant {
            withId(R.id.context_option_title)
            withText(title)
        }
    }
}

class ContextOptionRow(parent: Matcher<View>) : KRecyclerItem<ContextOptionRow>(parent)
