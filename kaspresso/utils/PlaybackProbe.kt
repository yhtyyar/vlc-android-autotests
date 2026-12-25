package org.videolan.vlc.kaspresso.utils

import android.support.v4.media.session.PlaybackStateCompat
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import com.kaspersky.kaspresso.testcases.core.testcontext.BaseTestContext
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
        /** File name of the media libvlc has loaded, see [awaitTrackPlaying]. */
        val loadedFile: String?,
        /** Position reported by libvlc itself; -1 while the media is still opening. */
        val playerTimeMs: Long,
        /** Length of the loaded media reported by libvlc itself; 0 or less while it is not known. */
        val playerLengthMs: Long,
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
                loadedFile = it.mediaplayer.media?.let { media ->
                    // getMedia() retains the media: release it, or every poll leaks one.
                    media.uri?.lastPathSegment.also { media.release() }
                },
                playerTimeMs = it.mediaplayer.time,
                playerLengthMs = it.mediaplayer.length,
            )
        }
    }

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

/**
 * Waits with Kaspresso's [flakySafely][BaseTestContext.flakySafely] until the service reports a state accepted by
 * [ok], and returns that state. The service may not exist yet. On timeout the error has [what] and the last state.
 */
fun BaseTestContext.awaitPlayback(what: String, timeoutMs: Long = 10_000, ok: (PlaybackProbe.Snap) -> Boolean): PlaybackProbe.Snap =
    flakySafely(timeoutMs = timeoutMs) {
        val snap = PlaybackProbe.snapshot()
        // The state goes into the message itself: the CI summary shows only its first line.
        if (snap == null || !ok(snap)) throw AssertionError("Playback service: $what; last state: $snap")
        snap
    }

/** Where [fileName] was at a moment of the test, see [awaitPlayingOnFrom]. */
class PlaybackMark(val fileName: String, val playedToMs: Long, val takenAtMs: Long)

/**
 * Moves the track to the middle of nowhere and remembers the place. Minutes from the start on purpose: right after
 * the start "it plays on from where it was" and "it started again from zero" are the same two seconds, and a test
 * that cannot tell them apart proves nothing.
 */
fun BaseTestContext.markPlayback(fileName: String, atMs: Long = 120_000): PlaybackMark {
    PlaybackProbe.seekTo(atMs)
    val snap = awaitTrackPlaying(fileName, fromMs = atMs)
    return PlaybackMark(fileName, snap.playerTimeMs, SystemClock.elapsedRealtime())
}

/**
 * The same file plays on from [mark]: past the place, and no further than the time that has gone by since allows. An
 * interruption may take the player's time away, never give it any, so a pause in between only makes the window wider.
 */
fun BaseTestContext.awaitPlayingOnFrom(mark: PlaybackMark, timeoutMs: Long = 20_000): PlaybackProbe.Snap =
    awaitPlayback("${mark.fileName} plays on from ${mark.playedToMs} ms", timeoutMs) {
        val latest = mark.playedToMs + SystemClock.elapsedRealtime() - mark.takenAtMs + CLOCK_TOLERANCE_MS
        it.loadedFile == mark.fileName && it.playing && it.playerTimeMs in mark.playedToMs + ADVANCE_MS..latest
    }

/** How much further the track must have played for "it goes on" to mean anything. */
private const val ADVANCE_MS = 500L

/** libvlc reports its time in steps, and it may be ahead of the clock of the test by one. */
private const val CLOCK_TOLERANCE_MS = 1_000L

/**
 * Waits until [fileName] is really the track being played, at [fromMs] or later.
 *
 * next() changes the queue index at once, but the new file is opened by a coroutine a moment later; until then the
 * previous track keeps playing and the service reports its time. A command sent in that gap goes to the old track:
 * a pause() was lost and the test failed 10 s later with the second track at 9110 ms (runs 50812116248,
 * 50828875638). So ask libvlc which file it has loaded and how far it is.
 */
fun BaseTestContext.awaitTrackPlaying(fileName: String, fromMs: Long = 1_000, timeoutMs: Long = 20_000): PlaybackProbe.Snap =
    awaitPlayback("$fileName plays past $fromMs ms", timeoutMs) {
        it.loadedFile == fileName && it.playing && it.playerLengthMs > 0 && it.playerTimeMs >= fromMs
    }
