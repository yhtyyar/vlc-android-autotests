package org.videolan.vlc.kaspresso.screens

import com.kaspersky.kaspresso.screens.KScreen
import io.github.kakaocup.kakao.text.KButton
import io.github.kakaocup.kakao.text.KTextView
import org.videolan.vlc.R

/** The bottom sheet VLC asks for a confirmation with before it drops data (ConfirmPreferenceChangeDialog). */
object ConfirmDialogScreen : KScreen<ConfirmDialogScreen>() {
    override val layoutId: Int = R.layout.dialog_confirm_audio_playqueue
    override val viewClass: Class<*>? = null

    val message = KTextView { withId(R.id.message) }
    val accept = KButton { withId(R.id.accept_button) }
    val cancel = KButton { withId(R.id.cancel_button) }
}
