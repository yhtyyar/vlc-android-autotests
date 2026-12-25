package org.videolan.vlc.kaspresso.screens

import com.kaspersky.kaspresso.screens.KScreen
import io.github.kakaocup.kakao.common.views.KView
import io.github.kakaocup.kakao.edit.KTextInputLayout
import org.videolan.vlc.R

/** The Streams screen (MRLPanelFragment): an address field and Play. */
object NetworkStreamScreen : KScreen<NetworkStreamScreen>() {
    override val layoutId: Int? = null
    override val viewClass: Class<*>? = null

    val urlInputLayout = KTextInputLayout { withId(R.id.mrl_edit) }
    val playButton = KView { withId(R.id.play) }
}
