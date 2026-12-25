package org.videolan.vlc.kaspresso.screens

import android.view.View
import androidx.annotation.StringRes
import com.kaspersky.kaspresso.screens.KScreen
import io.github.kakaocup.kakao.common.views.KView
import io.github.kakaocup.kakao.recycler.KRecyclerItem
import io.github.kakaocup.kakao.recycler.KRecyclerView
import io.github.kakaocup.kakao.text.KTextView
import org.hamcrest.Matcher
import org.videolan.vlc.R
import org.videolan.vlc.kaspresso.utils.rowWith

/** The menu of the audio and of the video player (PlayerOptionsDelegate): a list on top of the player. */
object PlayerOptionsScreen : KScreen<PlayerOptionsScreen>() {
    override val layoutId: Int = R.layout.player_options
    override val viewClass: Class<*>? = null

    /** The button that opens it, in the expanded audio player and among the controls of the video player. */
    val openInAudioPlayer = KView { withId(R.id.adv_function) }
    val openInVideoPlayer = KView { withId(R.id.player_overlay_adv_function) }

    private val options = KRecyclerView(
        builder = { withId(R.id.options_list); isDisplayed() },
        itemTypeBuilder = { itemType(::PlayerOptionRow) }
    )

    fun choose(@StringRes option: Int) = options.rowWith<PlayerOptionRow> {
        withDescendant {
            withId(R.id.option_title)
            withText(option)
        }
    }.click()
}

class PlayerOptionRow(parent: Matcher<View>) : KRecyclerItem<PlayerOptionRow>(parent)

/** "Control settings" of a player: a bottom sheet with a settings screen in it, so its rows are those of [SettingsScreen]. */
object PlayerControlSettingsScreen : KScreen<PlayerControlSettingsScreen>() {
    override val layoutId: Int = R.layout.dialog_audio_controls_settings
    override val viewClass: Class<*>? = null

    /** The id says "video", but the sheet of the audio player has the same one. */
    val title = KTextView { withId(R.id.video_controls_title) }
}
