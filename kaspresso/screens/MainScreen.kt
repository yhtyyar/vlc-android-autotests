package org.videolan.vlc.kaspresso.screens

import android.view.View
import androidx.recyclerview.widget.RecyclerView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.contrib.RecyclerViewActions
import androidx.test.espresso.matcher.ViewMatchers
import androidx.test.espresso.matcher.ViewMatchers.hasDescendant
import com.kaspersky.kaspresso.screens.KScreen
import io.github.kakaocup.kakao.common.views.KView
import io.github.kakaocup.kakao.edit.KEditText
import io.github.kakaocup.kakao.image.KImageView
import io.github.kakaocup.kakao.recycler.KRecyclerView
import io.github.kakaocup.kakao.text.KTextView
import org.hamcrest.Matcher
import org.hamcrest.Matchers.containsString
import org.hamcrest.Matchers.startsWith
import org.videolan.vlc.R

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
    val videoTab = KView { withMatcher(tabMatcher(R.id.nav_video)) }
    val audioTab = KView { withMatcher(tabMatcher(R.id.nav_audio)) }
    val directoriesTab = KView { withMatcher(tabMatcher(R.id.nav_directories)) }
    val playlistsTab = KView { withMatcher(tabMatcher(R.id.nav_playlists)) }
    val moreTab = KView { withMatcher(tabMatcher(R.id.nav_more)) }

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
    // Видео-грид (GridView, не RecyclerView)
    val videoGridList = KView { withId(R.id.video_grid) }
    // Пустая библиотека: грид скрыт (GONE), вместо него EmptyLoadingState. В ViewPager вкладки
    // Video таких view несколько, поэтому сужаем до показанного.
    val videoGridEmptyState = KView {
        withId(R.id.empty_loading)
        isDisplayed()
    }

    /** Opens a video by its name, not by position: older recordings can share the grid. */
    fun openVideo(name: String) {
        videoGridList.act {
            RecyclerViewActions.actionOnItem<RecyclerView.ViewHolder>(
                hasDescendant(ViewMatchers.withText(containsString(name))), click()
            )
        }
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

    /**
     * A row of the TRACKS list. Its content description is rich and unique ("Audio track: sample_audio.mp3,
     * Duration: ..."); the comma matters, "sample_audio_2.mp3" also starts with "sample_audio".
     */
    fun trackRow(fileName: String) = KView {
        withMatcher(ViewMatchers.withContentDescription(startsWith("Audio track: $fileName,")))
    }

    // ======== Playlists Tab Content ========
    val playlistsList = KRecyclerView(
        builder = { withId(R.id.audio_list); isDisplayed() },
        itemTypeBuilder = {}
    )
}

/**
 * Создаёт Hamcrest matcher для bottom-navigation таба.
 * Разрешает неоднозначность между BottomNavigationView и NavigationRailView
 * (один из них скрыт — GONE) за счёт проверки isDisplayed().
 */
private fun tabMatcher(@androidx.annotation.IdRes menuItemId: Int): Matcher<View> {
    return org.hamcrest.Matchers.allOf(
        androidx.test.espresso.matcher.ViewMatchers.withId(menuItemId),
        androidx.test.espresso.matcher.ViewMatchers.isDisplayed(),
        org.hamcrest.Matchers.anyOf(
            androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA(
                org.hamcrest.Matchers.allOf(
                    androidx.test.espresso.matcher.ViewMatchers.withId(R.id.navigation),
                    androidx.test.espresso.matcher.ViewMatchers.isDisplayed()
                )
            ),
            androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA(
                org.hamcrest.Matchers.allOf(
                    androidx.test.espresso.matcher.ViewMatchers.withId(R.id.navigation_rail),
                    androidx.test.espresso.matcher.ViewMatchers.isDisplayed()
                )
            )
        )
    )
}
