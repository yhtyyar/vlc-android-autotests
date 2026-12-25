package org.videolan.vlc.kaspresso.screens

import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import com.kaspersky.kaspresso.screens.KScreen
import io.github.kakaocup.kakao.common.views.KView
import io.github.kakaocup.kakao.image.KImageView
import io.github.kakaocup.kakao.progress.KSeekBar
import io.github.kakaocup.kakao.text.KTextView
import org.videolan.vlc.R
import java.util.regex.Pattern

/** The video player (VideoPlayerActivity). Its controls come up on a tap and hide again after a few seconds. */
object PlayerScreen : KScreen<PlayerScreen>() {
    override val layoutId: Int? = null
    override val viewClass: Class<*>? = null

    // ======== Playback Controls ========
    val playPauseButton = KImageView { withId(R.id.player_overlay_play) }

    /** The same button for UiAutomator, which does not wait for the main thread and sees every window. */
    val playButtonInAnyWindow: BySelector = By.res(Pattern.compile(".*:id/player_overlay_play"))
    val rewindButton = KImageView { withId(R.id.player_overlay_rewind) }
    val forwardButton = KImageView { withId(R.id.player_overlay_forward) }

    // ======== Seek & Time ========
    val seekBar = KSeekBar { withId(R.id.player_overlay_seekbar) }
    val currentTime = KTextView { withId(R.id.player_overlay_time) }
    val totalTime = KTextView { withId(R.id.player_overlay_length) }

    // ======== Title & Info ========
    val title = KTextView { withId(R.id.player_overlay_title) }
}
