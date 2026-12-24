package org.videolan.vlc.kaspresso.screens

import com.kaspersky.kaspresso.screens.KScreen
import io.github.kakaocup.kakao.common.views.KView
import io.github.kakaocup.kakao.edit.KEditText
import io.github.kakaocup.kakao.recycler.KRecyclerView
import org.videolan.vlc.R
import org.videolan.vlc.kaspresso.matchers.isAudioTrackRow
import org.videolan.vlc.kaspresso.matchers.isNavigationTab

/**
 * Page Object для главного экрана VLC (MainActivity).
 *
 * Экран содержит:
 *  - BottomNavigationView с 5 табами: Video, Audio, Browse, Playlists, More
 *  - Toolbar с иконкой поиска
 *  - FAB (кнопка "Play all") — видна только на вкладке Video
 *  - Fragment placeholder для контента
 */
object MainScreen : KScreen<MainScreen>() {
    override val layoutId: Int? = null
    override val viewClass: Class<*>? = null

    // ======== Bottom Navigation Tabs ========
    // The tab lives in one of two navigation containers, see matchers/VlcMatchers.isNavigationTab.
    val videoTab = KView { withMatcher(isNavigationTab(R.id.nav_video)) }
    val audioTab = KView { withMatcher(isNavigationTab(R.id.nav_audio)) }
    val directoriesTab = KView { withMatcher(isNavigationTab(R.id.nav_directories)) }
    val playlistsTab = KView { withMatcher(isNavigationTab(R.id.nav_playlists)) }
    val moreTab = KView { withMatcher(isNavigationTab(R.id.nav_more)) }

    // ======== Toolbar ========
    val toolbar = KView { withId(R.id.main_toolbar) }
    val searchButton = KView { withId(R.id.ml_menu_filter) }
    val sortButton = KView { withId(R.id.ml_menu_sortby) }
    val searchField = KEditText { withId(androidx.appcompat.R.id.search_src_text) }

    // ======== Content Area ========
    val fragmentPlaceholder = KView { withId(R.id.fragment_placeholder) }

    // FAB — кнопка "Play all", видна на вкладке Video
    val playAllFab = KView { withId(R.id.fab) }

    // ======== Video Tab Content ========
    // Видео-грид: RecyclerView с карточками видео.
    val videoGridList = KRecyclerView(
        builder = { withId(R.id.video_grid) },
        itemTypeBuilder = {}
    )

    // Пустая библиотека: грид скрыт (GONE), вместо него EmptyLoadingState. В ViewPager вкладки
    // Video таких view несколько, поэтому сужаем до показанного.
    val videoGridEmptyState = KView {
        withId(R.id.empty_loading)
        isDisplayed()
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

    // ======== Audio Tab Content ========
    // RecyclerView со списком аудио-файлов
    val audioList = KRecyclerView(
        builder = { withId(R.id.audio_list); isDisplayed() },
        itemTypeBuilder = {}
    )

    /** The Audio tab opens on ARTISTS (cards without file names); the files are listed on this sub-tab. */
    val tracksSubTab = KView {
        withText("TRACKS")
        isDisplayed()
    }

    /** A row of the TRACKS list, matched by the file name in its content description. */
    fun trackRow(fileName: String) = KView { withMatcher(isAudioTrackRow(fileName)) }

    // ======== Playlists Tab Content ========
    val playlistsList = KRecyclerView(
        builder = { withId(R.id.audio_list); isDisplayed() },
        itemTypeBuilder = {}
    )
}
