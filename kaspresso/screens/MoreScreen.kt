package org.videolan.vlc.kaspresso.screens

import com.kaspersky.kaspresso.screens.KScreen
import io.github.kakaocup.kakao.common.views.KView
import io.github.kakaocup.kakao.text.KButton
import org.videolan.vlc.R

/** The More tab (MoreFragment): Settings, About, Streams; History and Donations come and go. */
object MoreScreen : KScreen<MoreScreen>() {
    override val layoutId: Int? = null
    override val viewClass: Class<*>? = null

    val settingsButton = KButton { withId(R.id.settingsButton) }
    val aboutButton = KButton { withId(R.id.aboutButton) }

    val streamsEntry = KView { withId(R.id.streams_entry) }
    val streamsActionButton = KView {
        withId(R.id.action_button)
        isDescendantOfA { withId(R.id.streams_entry) }
    }
}
