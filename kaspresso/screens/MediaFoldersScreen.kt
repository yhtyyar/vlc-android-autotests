package org.videolan.vlc.kaspresso.screens

import android.view.View
import androidx.appcompat.widget.AppCompatEditText
import com.kaspersky.kaspresso.screens.KScreen
import io.github.kakaocup.kakao.common.views.KView
import io.github.kakaocup.kakao.edit.KEditText
import io.github.kakaocup.kakao.recycler.KRecyclerItem
import io.github.kakaocup.kakao.recycler.KRecyclerView
import io.github.kakaocup.kakao.text.KButton
import io.github.kakaocup.kakao.text.KTextView
import org.hamcrest.Matcher
import org.videolan.vlc.R
import org.videolan.vlc.gui.helpers.ThreeStatesCheckbox
import org.videolan.vlc.kaspresso.matchers.hasTickState

/** Settings → Media library folders (MLStorageBrowserFragment): what is scanned for media, with a tick for each folder. */
object MediaFoldersScreen : KScreen<MediaFoldersScreen>() {
    override val layoutId: Int? = null
    override val viewClass: Class<*>? = null

    private val folders = KRecyclerView(
        builder = {
            withId(R.id.list)
            isDescendantOfA { withId(R.id.local_browser_entry) }
        },
        itemTypeBuilder = { itemType(::MediaFolderRow) }
    )

    val message = KTextView { withId(com.google.android.material.R.id.snackbar_text) }

    fun assertIsOpen() = MainScreen.toolbar.hasDescendant { withText(R.string.directories_summary) }

    fun folder(name: String, checks: MediaFolderRow.() -> Unit = {}): MediaFolderRow =
        folders.childWith<MediaFolderRow> {
            withDescendant {
                withId(R.id.title)
                withText(name)
            }
        }.apply(checks)

    fun assertNotListed(name: String) = folders.hasNotDescendant { withText(name) }
}

class MediaFolderRow(parent: Matcher<View>) : KRecyclerItem<MediaFolderRow>(parent) {
    /** Disabled while the library adds or drops the folder. */
    val tick = KView(parent) { withId(R.id.browser_checkbox) }
    val more = KView(parent) { withId(R.id.item_more) }

    fun assertTicked(ticked: Boolean) = tick.matches {
        withMatcher(hasTickState(if (ticked) ThreeStatesCheckbox.STATE_CHECKED else ThreeStatesCheckbox.STATE_UNCHECKED))
    }
}

/** "Add a custom path": the path of a folder is typed by hand. */
object AddPathDialogScreen : KScreen<AddPathDialogScreen>() {
    override val layoutId: Int? = null
    override val viewClass: Class<*>? = null

    val title = KTextView { withId(androidx.appcompat.R.id.alertTitle) }
    val explanation = KTextView { withId(android.R.id.message) }
    val confirm = KButton { withId(android.R.id.button1) }

    // Made in code, without an id; the only text field of the dialog.
    val path = KEditText { isInstanceOf(AppCompatEditText::class.java) }
}
