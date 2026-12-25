package org.videolan.vlc.kaspresso.screens

import com.kaspersky.kaspresso.screens.KScreen
import io.github.kakaocup.kakao.common.views.KView
import io.github.kakaocup.kakao.edit.KEditText
import io.github.kakaocup.kakao.edit.KTextInputLayout
import io.github.kakaocup.kakao.text.KButton
import io.github.kakaocup.kakao.text.KTextView
import org.videolan.vlc.R

/** "Add to playlist": into one that exists or into a new one (SavePlaylistDialog). */
object AddToPlaylistScreen : KScreen<AddToPlaylistScreen>() {
    override val layoutId: Int = R.layout.dialog_playlist
    override val viewClass: Class<*>? = null

    /** How many files are going to be added. */
    val mediaCount = KTextView { withId(R.id.medias) }

    val newName = KTextInputLayout { withId(R.id.dialog_playlist_name) }
    val create = KButton { withId(R.id.dialog_playlist_create) }
    val save = KButton { withId(R.id.dialog_playlist_save) }

    /** The mark of the chosen playlist. Only one row can have it here: the tests start without playlists. */
    val chosenMark = KView {
        withId(R.id.selected_check)
        isDescendantOfA { withId(android.R.id.list) }
        isDisplayed()
    }
}

/** RenameDialog. */
object RenameDialogScreen : KScreen<RenameDialogScreen>() {
    override val layoutId: Int = R.layout.dialog_rename
    override val viewClass: Class<*>? = null

    val newName = KEditText { withId(R.id.new_name) }
    val rename = KButton { withId(R.id.rename_button) }
}
