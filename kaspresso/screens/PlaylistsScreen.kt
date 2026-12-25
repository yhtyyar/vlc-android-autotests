package org.videolan.vlc.kaspresso.screens

import com.kaspersky.kaspresso.screens.KScreen
import io.github.kakaocup.kakao.recycler.KRecyclerView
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
        itemTypeBuilder = {}
    )

    /** The list is there even when it is empty. */
    fun assertIsOpen() = list.isDisplayed()
}
