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

/**
 * Page Object для экрана браузера файлов (FileBrowserFragment).
 * Layout: res/layout/directory_browser.xml
 *
 * Показывает содержимое конкретной папки/директории.
 * Для корневого экрана (MainBrowserFragment) см. [MainBrowserScreen].
 */
object FileBrowserScreen : KScreen<FileBrowserScreen>() {
    override val layoutId: Int? = null
    override val viewClass: Class<*>? = null

    val fileList = KRecyclerView(
        builder = { withId(R.id.network_list); isDisplayed() },
        itemTypeBuilder = { itemType(::BrowserRow) }
    )

    val emptyState = KView { withId(R.id.empty_loading) }
    val emptyText = KTextView { withId(R.id.emptyTextView); isDisplayed() }

    /** Star in the toolbar of an open folder; its description says what the next tap will do. */
    val favoriteButton = KView { withId(R.id.ml_menu_save) }

    fun assertTitle(title: String) = MainScreen.toolbar.hasDescendant { withText(title) }

    /** Scrolls to the row of this file or folder and returns it. */
    fun row(name: String, checks: BrowserRow.() -> Unit = {}): BrowserRow =
        fileList.childWith<BrowserRow> {
            withDescendant {
                withId(R.id.title)
                withText(name)
            }
        }.apply(checks)

    /** The whole list: these names, in this order, and nothing else. */
    fun assertRows(vararg names: String) {
        fileList.hasSize(names.size)
        names.forEachIndexed { position, name -> fileList.childAt<BrowserRow>(position) { title.hasText(name) } }
    }
}

class BrowserRow(parent: Matcher<View>) : KRecyclerItem<BrowserRow>(parent) {
    val title = KTextView(parent) { withId(R.id.title) }

    /** What is inside a folder. VLC counts it in the background, so it appears some time after the row itself. */
    val content = KTextView(parent) { withId(R.id.text) }
    val icon = KView(parent) { withId(R.id.item_icon) }
    val more = KView(parent) { withId(R.id.item_more) }
}

/** The bar that replaces the toolbar while rows are selected. */
object BrowserSelectionBar : KScreen<BrowserSelectionBar>() {
    override val layoutId: Int? = null
    override val viewClass: Class<*>? = null

    val info = KView { withId(R.id.action_mode_file_info) }
    val play = KView { withId(R.id.action_mode_file_play) }
    val delete = KView { withId(R.id.action_mode_file_delete) }
    val addToPlaylist = KView { withId(R.id.action_mode_file_add_playlist) }

    private val title = KTextView { withId(androidx.appcompat.R.id.action_bar_title); isDisplayed() }

    fun assertSelected(count: Int) =
        title.hasText(InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.selection_count, count))

    fun assertIsClosed() = play.doesNotExist()
}
