package org.videolan.vlc.kaspresso.screens

import android.view.View
import androidx.annotation.StringRes
import com.kaspersky.kaspresso.screens.KScreen
import io.github.kakaocup.kakao.recycler.KRecyclerItem
import io.github.kakaocup.kakao.recycler.KRecyclerView
import io.github.kakaocup.kakao.text.KTextView
import org.hamcrest.Matcher
import org.videolan.vlc.R

/** The bottom sheet behind the three dots of any row or card (ContextSheet). */
object ContextSheetScreen : KScreen<ContextSheetScreen>() {
    override val layoutId: Int = R.layout.contextual_sheet
    override val viewClass: Class<*>? = null

    val title = KTextView { withId(R.id.ctx_title) }

    private val options = KRecyclerView(
        builder = { withId(R.id.ctx_list) },
        itemTypeBuilder = { itemType(::ContextOptionRow) }
    )

    fun choose(@StringRes title: Int) = option(title).click()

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
