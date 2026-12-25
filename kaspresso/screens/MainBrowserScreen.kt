package org.videolan.vlc.kaspresso.screens

import androidx.annotation.IdRes
import com.kaspersky.kaspresso.screens.KScreen
import io.github.kakaocup.kakao.common.views.KView
import io.github.kakaocup.kakao.recycler.KRecyclerView
import org.videolan.vlc.R

/** The Browse tab (MainBrowserFragment): Favorites, Storages, Local network. */
object MainBrowserScreen : KScreen<MainBrowserScreen>() {
    override val layoutId: Int? = null
    override val viewClass: Class<*>? = null

    val favoritesEntry = KView { withId(R.id.fav_browser_entry) }
    val localEntry = KView { withId(R.id.local_browser_entry) }
    val networkEntry = KView { withId(R.id.network_browser_entry) }

    /** Folders with a star. The section is there only while it has something to show. */
    private val favorites = cardsOf(R.id.fav_browser_entry)

    fun favorite(name: String): BrowserRow = favorites.card(name)

    fun storage(name: String): BrowserRow = cardsOf(R.id.local_browser_entry).card(name)

    /** The whole section: these folders, in this order, and nothing else. */
    fun assertFavorites(vararg names: String) {
        favorites.hasSize(names.size)
        names.forEachIndexed { position, name -> favorites.childAt<BrowserRow>(position) { title.hasText(name) } }
    }

    fun assertNoFavorites() = favoritesEntry.isGone()

    private fun cardsOf(@IdRes section: Int) = KRecyclerView(
        builder = {
            withId(R.id.list)
            isDescendantOfA { withId(section) }
        },
        itemTypeBuilder = { itemType(::BrowserRow) }
    )

    private fun KRecyclerView.card(name: String): BrowserRow = childWith {
        withDescendant {
            withId(R.id.title)
            withText(name)
        }
    }

    /**
     * Opens the first card of the Storages section. A tap on the section itself leads nowhere: the listener is on the
     * cards of the list inside it.
     */
    fun openFirstStorage() = storagesList.emptyFirstChild { click() }

    // The cards carry no id of their own, so they are addressed by position inside the list.
    private val storagesList = KRecyclerView(
        builder = {
            withId(R.id.list)
            isDescendantOfA { withId(R.id.local_browser_entry) }
        },
        itemTypeBuilder = {}
    )
}
