package org.videolan.vlc.kaspresso.screens

import com.kaspersky.components.kautomator.component.text.UiButton
import com.kaspersky.kaspresso.screens.KScreen
import io.github.kakaocup.kakao.common.views.KView
import io.github.kakaocup.kakao.image.KImageView
import io.github.kakaocup.kakao.progress.KSeekBar
import io.github.kakaocup.kakao.text.KTextView
import org.videolan.vlc.R

/**
 * Page Object для аудио-плеера (AudioPlayer).
 * Layout: res/layout/audio_player.xml
 *
 * Есть два режима отображения:
 *  1. Развёрнутый полноэкранный плеер
 *  2. Сжатый мини-плеер внизу экрана
 */
object AudioPlayerScreen : KScreen<AudioPlayerScreen>() {
    override val layoutId: Int? = null
    override val viewClass: Class<*>? = null

    // ======== Expanded Player Controls ========
    val playPauseButton = KImageView { withId(R.id.play_pause) }

    /**
     * Held for a second, Next and Previous wind the track instead of changing it (LongSeekListener in AudioPlayer).
     * An Espresso click waits for an idle main thread between touch down and touch up; on the CI emulator that once
     * took 7 s and Next became a fast-forward (run 51545716351). Kautomator taps through UiAutomator, which does not.
     */
    val nextButton = UiButton { withId(R.id.next) }
    val previousButton = UiButton { withId(R.id.previous) }

    val shuffleButton = KImageView { withId(R.id.shuffle) }
    val repeatButton = KImageView { withId(R.id.repeat) }

    // ======== Track Info ========
    // R.id.title/artist also exist in every audio-list row and in the offscreen
    // prev/next pages of the media switcher, so they must be scoped to the switcher's
    // currently *displayed* page to resolve to a single view.
    val trackTitle = KTextView {
        withId(R.id.title)
        isDescendantOfA { withId(R.id.audio_media_switcher) }
        isDisplayed()
    }
    val artist = KTextView {
        withId(R.id.artist)
        isDescendantOfA { withId(R.id.audio_media_switcher) }
        isDisplayed()
    }
    val coverArt = KImageView { withId(R.id.cover) }

    // ======== Progress ========
    val timeline = KSeekBar { withId(R.id.timeline) }
    val currentTime = KTextView { withId(R.id.time) }
    val totalTime = KTextView { withId(R.id.length) }

    // ======== Mini Player (Collapsed) ========
    val miniPlayPauseButton = KImageView { withId(R.id.header_play_pause) }
    val miniNextButton = KImageView { withId(R.id.header_next) }
    val miniPreviousButton = KImageView { withId(R.id.header_previous) }
    val miniProgressBar = KView { withId(R.id.progressBar) }
    val miniTitle = KTextView { withId(R.id.header_title) }

    /**
     * A tap on a track row only starts playback and shows the collapsed mini player (title, time,
     * play/pause); the full controls exist only in the expanded player. Tapping this header (as a user
     * does) slides it up.
     */
    val miniPlayerHeader = KView {
        withId(R.id.header)
        isDescendantOfA { withId(R.id.content_layout) }
        isDisplayed()
    }

    /**
     * The bottom sheet that holds the player. It is on screen both as the mini player and expanded, so a check
     * after a configuration change can use it without knowing which of the two the app restored.
     */
    val playerContainer = KView { withId(R.id.audio_player_container) }
}
