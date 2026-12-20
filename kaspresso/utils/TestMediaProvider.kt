package org.videolan.vlc.kaspresso.utils

import android.content.ContentValues
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.videolan.medialibrary.interfaces.Medialibrary
import java.io.File

/**
 * Puts the generated sample media (application/app/src/androidTest/assets/media/, see
 * scripts/gen_media.sh) into /sdcard/Download/kaspresso_test_media so playback tests exercise
 * real content (a missing fixture fails the test, nothing is skipped). Assets are read through the androidTest APK's
 * own context (only it has them); see [pushAsset] for how the file reaches shared storage.
 */
object TestMediaProvider {

    private const val ASSET_DIR = "media"
    // Use /sdcard/Download — always world-readable and scanned by MediaStore / VLC medialibrary.
    private const val SUBDIR = "kaspresso_test_media"
    private const val DEVICE_DIR = "/sdcard/Download/$SUBDIR"

    private const val VIDEO = "sample_video.mp4"

    // Three distinct tracks: "next" needs somewhere to go, and the app offers shuffle only for more than
    // two queued tracks (PlaylistManager.canShuffle() = size > 2).
    private val AUDIO = listOf("sample_audio.mp3", "sample_audio_2.mp3", "sample_audio_3.mp3")

    /** Makes the sample video available in the media library; does nothing when it is already indexed. */
    fun ensureVideo() = ensure(listOf(VIDEO)) { videoIndexed(it) }

    /** Makes the sample tracks available in the media library; does nothing when they are already indexed. */
    fun ensureAudio() = ensure(AUDIO) { audioIndexed(it) }

    private fun videoIndexed(fileName: String) = Medialibrary.getInstance()
        .getPagedVideos(Medialibrary.SORT_DEFAULT, false, true, false, 500, 0)
        .any { it.uri.toString().endsWith("/$fileName") }

    private fun audioIndexed(fileName: String) = Medialibrary.getInstance()
        .getPagedAudio(Medialibrary.SORT_DEFAULT, false, true, false, 500, 0)
        .any { it.uri.toString().endsWith("/$fileName") }

    /**
     * Writing the files and scanning takes up to half a minute, so a fixture the library already has (an earlier
     * test of the same run put it there) is left alone. Fails when the library does not report them in time.
     */
    private fun ensure(fileNames: List<String>, indexed: (String) -> Boolean) {
        if (fileNames.all(indexed)) return
        fileNames.forEach { pushAsset(it) }
        rescanAndAwait()
        awaitThat("$fileNames are indexed by the media library", 30_000, probe = { fileNames.filterNot(indexed) }, ok = { it.isEmpty() })
    }

    /**
     * Asks the media library to look for new files (reload = discovery of all entry points) and
     * blocks until it is idle again, bounded by [maxWaitMs] (on a long-lived device with many
     * Kaspresso artifacts under Documents/ the walk has taken minutes).
     *
     * forceRescan() was used before: it re-parses media already in the database and does not
     * discover new files — on the CI emulator a freshly written sample_video was never indexed.
     * The request is asynchronous, so first wait briefly for the library to report it is working;
     * a library that never reports it (a scan too fast to see) is not an error, the caller checks the result.
     */
    fun rescanAndAwait(maxWaitMs: Long = 30_000) {
        val medialibrary = Medialibrary.getInstance()
        medialibrary.reload()
        val start = SystemClock.uptimeMillis()
        waitFor(3_000, 100) { medialibrary.isWorking }
        waitFor(maxWaitMs - (SystemClock.uptimeMillis() - start), 200) { !medialibrary.isWorking }
    }

    /**
     * Android 10+: the file is written through MediaStore from the app process (the instrumentation
     * runs inside VLC's process), so VLC owns it and can read it under scoped storage.
     * The earlier shell `cp` from Android/data/<pkg>/files silently failed on the API 30 CI emulator:
     * shell cannot read other apps' Android/data there, and MediaProvider logged AccessDeniedException
     * for the target, so the playback tests were skipped with "not in the media library".
     */
    private fun pushAsset(assetName: String): File {
        val target = File(DEVICE_DIR, assetName)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) writeViaMediaStore(assetName) else copyViaShell(assetName)
        check(target.exists() && target.length() > 0) { "Test media was not written: $target" }
        return target
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun writeViaMediaStore(assetName: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val resolver = instrumentation.targetContext.contentResolver
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/$SUBDIR/"

        // A copy left by an earlier run would make MediaStore save the new one as "name (1).ext",
        // and the tests look the file up by its exact name.
        UiDevice.getInstance(instrumentation).executeShellCommand("rm -f $DEVICE_DIR/$assetName")
        resolver.delete(
            collection,
            "${MediaStore.MediaColumns.RELATIVE_PATH}=? AND ${MediaStore.MediaColumns.DISPLAY_NAME}=?",
            arrayOf(relativePath, assetName)
        )

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, assetName)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = checkNotNull(resolver.insert(collection, values)) { "MediaStore insert failed for $assetName" }
        checkNotNull(resolver.openOutputStream(uri)) { "Cannot open $uri" }.use { output ->
            instrumentation.context.assets.open("$ASSET_DIR/$assetName").use { it.copyTo(output) }
        }
        resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
    }

    /** Android 9 and older: stage in the app's external dir, then shell `cp` into Download. */
    private fun copyViaShell(assetName: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val device = UiDevice.getInstance(instrumentation)

        val localCopy = File(instrumentation.targetContext.getExternalFilesDir(null), assetName)
        instrumentation.context.assets.open("$ASSET_DIR/$assetName").use { input ->
            localCopy.outputStream().use { output -> input.copyTo(output) }
        }

        device.executeShellCommand("mkdir -p $DEVICE_DIR")
        val devicePath = "$DEVICE_DIR/$assetName"
        device.executeShellCommand("cp ${localCopy.absolutePath} $devicePath")
        // Trigger MediaStore scan so the file is visible to the medialibrary immediately.
        device.executeShellCommand("am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://$devicePath")
    }
}
