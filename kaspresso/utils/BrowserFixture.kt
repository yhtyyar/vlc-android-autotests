package org.videolan.vlc.kaspresso.utils

import android.content.Context
import android.os.Environment
import androidx.core.content.edit
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.videolan.tools.Settings

/**
 * A folder of a known shape for the file browser tests. The Espresso tests of VLC look at whatever the storage of the
 * device happens to hold ("at least one row", "the first folder"), so they can only assert that something is there;
 * with a folder of its own a test can assert the exact list.
 *
 * `.nomedia` keeps the files out of the media library, where they would show up in the Video and Audio tests, and
 * is itself the hidden file the "Show hidden files" switch is tested with.
 *
 * The files are written directly: the instrumentation runs in the process of VLC, which has access to all files.
 */
object BrowserFixture {

    const val PARENT = "Download"
    const val ROOT = "kaspresso_browser"

    const val FOLDER = "concerts"
    const val EMPTY_FOLDER = "empty folder"
    const val HIDDEN_FILE = ".nomedia"
    const val VIDEO = "clip.mp4"
    const val UNKNOWN_FILE = "notes.txt"

    /** Not in the folder until a test asks for them with [addSubtitles] and [addNewTrack]. */
    const val SUBTITLES = "clip.srt"
    const val NEW_TRACK = "new track.mp3"

    /**
     * In this order for a person; "10" comes first when the names are compared as plain text. VLC compares a number by
     * its value only at the start of a name: "track 10" does stand before "track 2" (docs/FINDINGS.md).
     */
    const val TRACK_2 = "2 track.mp3"
    const val TRACK_10 = "10 track.mp3"

    /** Inside [FOLDER]. */
    const val NESTED_TRACK = "live.mp3"

    val root get() = File(Environment.getExternalStorageDirectory(), "$PARENT/$ROOT")

    fun file(name: String) = File(root, name)

    fun create() {
        delete()
        check(file(FOLDER).mkdirs() && file(EMPTY_FOLDER).mkdir()) { "Cannot create the folders in $root" }
        file(HIDDEN_FILE).createNewFile()
        file(UNKNOWN_FILE).writeText("not a media file")
        copyAsset("sample_video.mp4", file(VIDEO))
        listOf(TRACK_2, TRACK_10, "$FOLDER/$NESTED_TRACK").forEach { copyAsset("sample_audio.mp3", file(it)) }
    }

    fun addNewTrack() = copyAsset("sample_audio.mp3", file(NEW_TRACK))

    fun addSubtitles() = file(SUBTITLES).writeText("1\n00:00:00,000 --> 00:00:02,000\nHello\n")

    fun delete() {
        root.deleteRecursively()
        check(!root.exists()) { "Cannot delete $root" }
    }

    /** Which files the browser lists and in what order: the defaults of a fresh install, but for the two filters. */
    fun resetDisplaySettings(context: Context, showHidden: Boolean, onlyMultimedia: Boolean = false) {
        Settings.getInstance(context).edit(commit = true) {
            putBoolean("browser_show_only_multimedia", onlyMultimedia)
            putBoolean("browser_show_hidden_files", showHidden)
            remove("BrowserModel")
            remove("BrowserModel_desc")
        }
        Settings.init(context)
    }

    private fun copyAsset(name: String, target: File) {
        InstrumentationRegistry.getInstrumentation().context.assets.open("media/$name").use { input ->
            target.outputStream().use { input.copyTo(it) }
        }
    }
}
