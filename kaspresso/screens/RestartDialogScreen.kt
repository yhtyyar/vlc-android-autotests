package org.videolan.vlc.kaspresso.screens

import com.kaspersky.kaspresso.screens.KScreen
import io.github.kakaocup.kakao.text.KButton
import io.github.kakaocup.kakao.text.KTextView
import org.videolan.vlc.R

/**
 * "Restart VLC" after a theme or language change. Only "Later" is described: "OK" kills the process, and the
 * instrumentation lives in it.
 */
object RestartDialogScreen : KScreen<RestartDialogScreen>() {
    override val layoutId: Int? = null
    override val viewClass: Class<*>? = null

    val message = KTextView { withId(android.R.id.message) }

    /** Not cached: Kakao would keep looking for the text of the first language this button was seen in. */
    val later = KButton { withText(R.string.restart_message_Later, cacheTextValue = false) }
}
