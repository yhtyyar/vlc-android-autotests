package org.videolan.vlc.kaspresso.utils

import android.support.v4.media.session.PlaybackStateCompat
import androidx.test.platform.app.InstrumentationRegistry
import org.videolan.medialibrary.interfaces.Medialibrary
import org.videolan.vlc.PlaybackService

/**
 * Second source of truth for the player tests. The instrumentation runs inside VLC's process, so a test can
 * look at what the playback service did, not only at what the buttons show: a click that changes the icon
 * but does nothing is a failed test. Most service getters are @MainThread, so every read goes through it.
 */
object PlaybackProbe {

    data class Snap(
        val playing: Boolean,
        val timeMs: Long,
        val lengthMs: Long,
        val index: Int,
        val queue: Int,
        val title: String?,
        val shuffling: Boolean,
        val repeat: Int,
        val hasNext: Boolean,
        val canShuffle: Boolean,
    )

    private fun <T> onMain(block: () -> T): T {
        var result: Any? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync { result = block() }
        @Suppress("UNCHECKED_CAST")
        return result as T
    }

    /** The service state now, or null while the service is not running. */
    fun snapshot(): Snap? = onMain {
        PlaybackService.instance?.let {
            Snap(
                playing = it.isPlaying,
                timeMs = it.getTime(),
                lengthMs = it.length,
                index = it.currentMediaPosition,
                queue = it.mediaListSize,
                title = it.title,
                shuffling = it.isShuffling,
                repeat = it.repeatType,
                hasNext = it.hasNext(),
                canShuffle = it.canShuffle(),
            )
        }
    }

    /** Waits until the service reports a state accepted by [ok]; the service may not exist yet. */
    fun await(what: String, timeoutMs: Long = 10_000, ok: (Snap) -> Boolean): Snap =
        awaitThat(what, timeoutMs, probe = { snapshot() }, ok = { it != null && ok(it) })!!

    fun seekTo(ms: Long) = onMain { checkNotNull(PlaybackService.instance) { "PlaybackService is not running" }.setTime(ms) }

    fun pause() = onMain { checkNotNull(PlaybackService.instance) { "PlaybackService is not running" }.pause() }

    /** Moves to the next track through the service, for test setup that must not depend on the Next button. */
    fun next() = onMain { checkNotNull(PlaybackService.instance) { "PlaybackService is not running" }.next() }

    /** Adds a fixture to the end of the queue, like the "Append" context action. */
    fun append(fileName: String) {
        val media = Medialibrary.getInstance()
            .getPagedAudio(Medialibrary.SORT_DEFAULT, false, true, false, 100, 0)
            .firstOrNull { it.uri.toString().endsWith("/$fileName") }
            ?: error("$fileName is not indexed in the media library")
        onMain { checkNotNull(PlaybackService.instance) { "PlaybackService is not running" }.append(media) }
    }

    /**
     * Stops playback and puts shuffle and repeat back. They live in the service, which outlives the activity, so
     * without this a test would start with what the previous one left. A track left playing also keeps the
     * playing row's animators redrawing and slows the tests after it (docs/FINDINGS.md, TC-004).
     */
    fun reset() {
        onMain {
            PlaybackService.instance?.let {
                // Through the same calls as the buttons, while a track is loaded, and only when they differ.
                if (it.isShuffling) it.shuffle()
                if (it.repeatType != PlaybackStateCompat.REPEAT_MODE_NONE) it.repeatType = PlaybackStateCompat.REPEAT_MODE_NONE
                it.stop()
            }
        }
    }
}
