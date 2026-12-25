package org.videolan.vlc.kaspresso.screens

import com.kaspersky.kaspresso.screens.KScreen
import io.github.kakaocup.kakao.common.views.KView
import io.github.kakaocup.kakao.text.KTextView
import org.videolan.vlc.R

/** `about.xml`: the name of the app, its version and links. */
object AboutScreen : KScreen<AboutScreen>() {
    override val layoutId: Int = R.layout.about
    override val viewClass: Class<*>? = null

    val appName = KTextView { withId(R.id.textView7) }
    val versionCard = KView { withId(R.id.version_card) }
}
