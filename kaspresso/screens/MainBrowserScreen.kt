package org.videolan.vlc.kaspresso.screens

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
