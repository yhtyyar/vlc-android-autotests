package org.videolan.vlc.kaspresso.screens

import com.kaspersky.kaspresso.screens.KScreen
import io.github.kakaocup.kakao.text.KButton
import org.videolan.vlc.R

/**
 * "Restart VLC" after a theme or language change. Only "Later" is described: "Restart now" kills the process, and the
 * instrumentation lives in it.
 */
object RestartDialogScreen : KScreen<RestartDialogScreen>() {
    override val layoutId: Int? = null
    override val viewClass: Class<*>? = null

    val later = KButton { withText(R.string.restart_message_Later) }
}
