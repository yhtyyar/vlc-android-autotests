package org.videolan.vlc.kaspresso.screens

import com.kaspersky.kaspresso.screens.KScreen
import io.github.kakaocup.kakao.common.views.KView
import io.github.kakaocup.kakao.edit.KEditText
import io.github.kakaocup.kakao.recycler.KRecyclerView
import io.github.kakaocup.kakao.text.KTextView
import org.videolan.vlc.R
import org.videolan.vlc.kaspresso.matchers.isAudioTrackRow
import org.videolan.vlc.kaspresso.matchers.isNavigationTab

/** The main screen (MainActivity): five tabs, the toolbar and what the Video and Audio tabs show. */
object MainScreen : KScreen<MainScreen>() {
    override val layoutId: Int? = null
    override val viewClass: Class<*>? = null

    // The tab lives in one of two navigation containers, see matchers/VlcMatchers.isNavigationTab.
    val videoTab = KView { withMatcher(isNavigationTab(R.id.nav_video)) }
    val audioTab = KView { withMatcher(isNavigationTab(R.id.nav_audio)) }
    val directoriesTab = KView { withMatcher(isNavigationTab(R.id.nav_directories)) }
    val playlistsTab = KView { withMatcher(isNavigationTab(R.id.nav_playlists)) }
    val moreTab = KView { withMatcher(isNavigationTab(R.id.nav_more)) }

    val toolbar = KView { withId(R.id.main_toolbar) }
    val searchButton = KView { withId(R.id.ml_menu_filter) }
    val searchField = KEditText { withId(androidx.appcompat.R.id.search_src_text) }

    /** What an empty list says. Every tab has such a view, the one on the screen is meant. */
    val emptyStateText = KTextView {
        withId(R.id.emptyTextView)
        isDisplayed()
    }

    val videoGridList = KRecyclerView(
        builder = { withId(R.id.video_grid) },
        itemTypeBuilder = {}
    )

    /** The card of a video, found by its name. Only a card that is laid out: scroll the grid first when it is long. */
    fun videoCard(name: String) = KView {
        withId(R.id.ml_item_title)
        containsText(name)
        isDescendantOfA { withId(R.id.video_grid) }
    }

    /**
     * Opens a video by its name, not by position: older recordings can share the grid. The rows carry no id
     * of their own, so the card is found by the text inside it; the grid is scrolled to it first, because a
     * row that is not laid out yet is not in the view hierarchy at all.
     */
    fun openVideo(name: String) = videoGridList {
        scrollTo { withDescendant { containsText(name) } }
        emptyChildWith { withDescendant { containsText(name) } }.click()
    }

    val audioList = KRecyclerView(
        builder = { withId(R.id.audio_list); isDisplayed() },
        itemTypeBuilder = {}
    )

    /** The Audio tab opens on ARTISTS (cards without file names); the files are listed on this sub-tab. */
    val tracksSubTab = KView {
        withText(R.string.tracks)
        isDisplayed()
    }

    /** A row of the TRACKS list, matched by the file name in its content description. */
    fun trackRow(fileName: String) = KView { withMatcher(isAudioTrackRow(fileName)) }
}
