package org.videolan.vlc.kaspresso.screens

import android.view.View
import androidx.test.platform.app.InstrumentationRegistry
import com.kaspersky.components.kautomator.component.text.UiButton
import com.kaspersky.kaspresso.screens.KScreen
import io.github.kakaocup.kakao.common.builders.ViewBuilder
import io.github.kakaocup.kakao.common.views.KView
import io.github.kakaocup.kakao.recycler.KRecyclerItem
import io.github.kakaocup.kakao.recycler.KRecyclerView
import io.github.kakaocup.kakao.text.KTextView
import org.hamcrest.Matcher
import org.videolan.vlc.R

/** The content of one folder (FileBrowserFragment). The root of the browser is [MainBrowserScreen]. */
object FileBrowserScreen : KScreen<FileBrowserScreen>() {
    override val layoutId: Int? = null
    override val viewClass: Class<*>? = null

    val fileList = KRecyclerView(
        builder = { withId(R.id.network_list); isDisplayed() },
        itemTypeBuilder = { itemType(::BrowserRow) }
    )

    val emptyText = KTextView { withId(R.id.emptyTextView); isDisplayed() }

    /** Star in the toolbar of an open folder. */
    val favoriteButton = KView { withId(R.id.ml_menu_save) }

    /** The description of the star says what the next tap will do, and so whether the folder is a favorite now. */
    fun assertFolderIsFavorite(favorite: Boolean) = favoriteButton.matches {
        withContentDescription(if (favorite) R.string.favorites_remove else R.string.favorites_add)
    }

    fun assertTitle(title: String) = MainScreen.toolbar.hasDescendant { withText(title) }

    /**
     * Scrolls to the row of this file or folder and returns it; the row has to be there.
     *
     * The scroll is a step of its own, so that Kaspresso repeats it while the folder is being read. `childWith` scrolls
     * too, but once and without a word when the row is not there yet, and then a tap waits in vain for a row that is
     * below the edge of the list (the file picker is a small window, run 51753735999).
     *
     * It takes a finished matcher: Kakao wraps a builder in one that counts the views it has seen, and a repeated
     * attempt starts with the count of the failed one and never matches (run 51783851817).
     */
    fun row(name: String, checks: BrowserRow.() -> Unit = {}): BrowserRow {
        val isTheRow: ViewBuilder.() -> Unit = {
            withDescendant {
                withId(R.id.title)
                withText(name)
            }
        }
        fileList.scrollTo(ViewBuilder().apply(isTheRow).getViewMatcher())
        return fileList.childWith<BrowserRow>(isTheRow).apply(checks)
    }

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

    /** Opens [DeleteDialogScreen], see there why this one is not tapped through Espresso. */
    val delete = UiButton { withId(R.id.action_mode_file_delete) }
    val addToPlaylist = KView { withId(R.id.action_mode_file_add_playlist) }

    private val title = KTextView { withId(androidx.appcompat.R.id.action_bar_title); isDisplayed() }

    fun assertSelected(count: Int) =
        title.hasText(InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.selection_count, count))

    fun assertIsClosed() = play.doesNotExist()
}
