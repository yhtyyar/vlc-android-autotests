package org.videolan.vlc.kaspresso.screens

import com.kaspersky.kaspresso.screens.KScreen
import io.github.kakaocup.kakao.text.KButton
import io.github.kakaocup.kakao.text.KTextView
import org.videolan.vlc.R

/** The bottom sheet that asks before a file, a folder or a playlist is deleted (ConfirmDeleteDialog). */
object DeleteDialogScreen : KScreen<DeleteDialogScreen>() {
    override val layoutId: Int = R.layout.dialog_confirm_delete
    override val viewClass: Class<*>? = null

    val question = KTextView { withId(R.id.title) }
    val delete = KButton { withId(R.id.delete_button) }
    val cancel = KButton { withId(R.id.cancel_button) }
}
