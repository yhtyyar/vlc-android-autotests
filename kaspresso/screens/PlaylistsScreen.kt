package org.videolan.vlc.kaspresso.screens

import android.view.View
import androidx.test.platform.app.InstrumentationRegistry
import com.kaspersky.kaspresso.screens.KScreen
import io.github.kakaocup.kakao.common.views.KView
import io.github.kakaocup.kakao.recycler.KRecyclerItem
import io.github.kakaocup.kakao.recycler.KRecyclerView
import io.github.kakaocup.kakao.text.KTextView
import org.hamcrest.Matcher
import org.videolan.vlc.R

/** The Playlists tab (PlaylistFragment): a list of playlists or "No playlist found". */
object PlaylistsScreen : KScreen<PlaylistsScreen>() {
    override val layoutId: Int? = null
    override val viewClass: Class<*>? = null

    /**
     * The Audio tab uses the same layout for its lists, so the id alone does not name this one: what does is the frame
     * around it, which gets the id `playlist_list` only in `playlists_fragment.xml`.
     */
    val list = KRecyclerView(
        builder = {
            withId(R.id.audio_list)
            isDescendantOfA { withId(R.id.playlist_list) }
        },
        itemTypeBuilder = { itemType(::PlaylistCard) }
    )

    /** The list is there even when it is empty. */
    fun assertIsOpen() = list.isDisplayed()

    fun playlist(name: String, checks: PlaylistCard.() -> Unit = {}): PlaylistCard =
        list.childWith<PlaylistCard> {
            withDescendant {
                withId(R.id.title)
                withText(name)
            }
        }.apply(checks)

    /** The whole list: these playlists, in this order, and nothing else. */
    fun assertPlaylists(vararg names: String) {
        list.hasSize(names.size)
        names.forEachIndexed { position, name -> list.childAt<PlaylistCard>(position) { title.hasText(name) } }
    }
}

class PlaylistCard(parent: Matcher<View>) : KRecyclerItem<PlaylistCard>(parent) {
    val title = KTextView(parent) { withId(R.id.title) }

    /** The number of tracks and how long they last together. */
    val content = KTextView(parent) { withId(R.id.subtitle) }
    val more = KView(parent) { withId(R.id.item_more) }
}

/** The bar that replaces the toolbar while playlists are selected. */
object PlaylistSelectionBar : KScreen<PlaylistSelectionBar>() {
    override val layoutId: Int? = null
    override val viewClass: Class<*>? = null

    val play = KView { withId(R.id.action_mode_audio_play) }
    val info = KView { withId(R.id.action_mode_audio_info) }

    private val title = KTextView { withId(androidx.appcompat.R.id.action_bar_title); isDisplayed() }

    fun assertSelected(count: Int) =
        title.hasText(InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.selection_count, count))

    fun assertIsClosed() = play.doesNotExist()
}
