package org.videolan.vlc.kaspresso.screens

import android.widget.TextView
import androidx.annotation.IdRes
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

    /** The tabs in their order, each with the string that is its title. */
    val tabs = mapOf(
        R.id.nav_video to R.string.video,
        R.id.nav_audio to R.string.audio,
        R.id.nav_directories to R.string.browse,
        R.id.nav_playlists to R.string.playlists,
        R.id.nav_more to R.string.more,
    )

    /** The title of a tab. The bar has two views for it, for the chosen tab and for the others, and shows one. */
    fun tabTitle(@IdRes tab: Int) = KTextView {
        isAssignableFrom(TextView::class.java)
        isDescendantOfA { withMatcher(isNavigationTab(tab)) }
        isDisplayed()
    }

    fun assertTabsFollowEachOther(rightToLeft: Boolean) = tabs.keys.zipWithNext { tab, next ->
        val view = KView { withMatcher(isNavigationTab(tab)) }
        if (rightToLeft) view.isCompletelyRightOf { withMatcher(isNavigationTab(next)) }
        else view.isCompletelyLeftOf { withMatcher(isNavigationTab(next)) }
    }

    val toolbar = KView { withId(R.id.main_toolbar) }
    val searchButton = KView { withId(R.id.ml_menu_filter) }
    val searchField = KEditText { withId(androidx.appcompat.R.id.search_src_text) }

    /** The round button above the bottom bar: plays the videos, shuffles the tracks. */
    val roundButton = KView { withId(R.id.fab) }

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

    /** The same for a card that may be further down: the videos Kaspresso records of the tests are in the library too. */
    fun assertVideoCardIsListed(name: String) {
        videoGridList.scrollTo { withDescendant { containsText(name) } }
        videoCard(name).isDisplayed()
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
