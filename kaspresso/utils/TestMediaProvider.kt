package org.videolan.vlc.kaspresso.utils

import android.content.ContentValues
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.kaspersky.kaspresso.testcases.core.testcontext.BaseTestContext
import java.io.File
import org.videolan.medialibrary.interfaces.Medialibrary

/**
 * Puts the generated sample media (application/app/src/androidTest/assets/media/, see
 * scripts/gen_media.sh) into /sdcard/Download/kaspresso_test_media so playback tests exercise
 * real content (a missing fixture fails the test, nothing is skipped). Assets are read through the androidTest APK's
 * own context (only it has them); see [pushAsset] for how the file reaches shared storage.
 */
object TestMediaProvider {

    private const val ASSET_DIR = "media"
    // Use /sdcard/Download — always world-readable and scanned by MediaStore / VLC medialibrary.
    const val SUBDIR = "kaspresso_test_media"
    private const val DEVICE_DIR = "/sdcard/Download/$SUBDIR"

    const val VIDEO = "sample_video.mp4"

    /** What VLC writes under the video: the name of the file without the extension. */
    const val VIDEO_TITLE = "sample_video"

    // Three distinct tracks: "next" needs somewhere to go, and the app offers shuffle only for more than
    // two queued tracks (PlaylistManager.canShuffle() = size > 2).
    val AUDIO = listOf("sample_audio.mp3", "sample_audio_2.mp3", "sample_audio_3.mp3")

    /** Makes the sample video available in the media library; does nothing when it is already indexed. */
    fun ensureVideo(test: BaseTestContext) = ensure(test, listOf(VIDEO)) { videoIndexed(it) }

    /** Makes the sample tracks available in the media library; does nothing when they are already indexed. */
    fun ensureAudio(test: BaseTestContext) = ensure(test, AUDIO) { audioIndexed(it) }

    /** Whether the media library lists the sample tracks right now: all of them, or not a single one. */
    fun hasAudio() = AUDIO.all { audioIndexed(it) }
    fun hasNoAudio() = AUDIO.none { audioIndexed(it) }

    /** VLC starts a scan with every test (KaspressoUITest) and refuses some actions while it runs, without a word. */
    fun awaitEndOfScan(test: BaseTestContext) =
        test.flakySafely(timeoutMs = 60_000, failureMessage = "The media library is still scanning") {
            if (Medialibrary.getInstance().isWorking) throw AssertionError("the media library is working")
        }

    private fun videoIndexed(fileName: String) = Medialibrary.getInstance()
        .getPagedVideos(Medialibrary.SORT_DEFAULT, false, true, false, 500, 0)
        .any { it.uri.toString().endsWith("/$fileName") }

    private fun audioIndexed(fileName: String) = Medialibrary.getInstance()
        .getPagedAudio(Medialibrary.SORT_DEFAULT, false, true, false, 500, 0)
        .any { it.uri.toString().endsWith("/$fileName") }

    /**
     * Writing the files and scanning takes up to half a minute, so a fixture the library already has (an earlier
     * test of the same run put it there) is left alone.
     *
     * reload() looks for new files in all entry points. forceRescan() was used before: it re-parses media already
     * in the database and never found a freshly written file on the CI emulator. The request is asynchronous,
     * so wait for the result that matters: the library lists the files.
     */
    private fun ensure(test: BaseTestContext, fileNames: List<String>, indexed: (String) -> Boolean) {
        if (fileNames.all(indexed)) return
        fileNames.forEach { pushAsset(test.device.uiDevice, it) }
        Medialibrary.getInstance().reload()
        test.flakySafely(timeoutMs = 60_000, failureMessage = "The media library does not list the test media") {
            val missing = fileNames.filterNot(indexed)
            if (missing.isNotEmpty()) throw AssertionError("missing: $missing")
        }
    }

    /**
     * Android 10+: the file is written through MediaStore from the app process (the instrumentation
     * runs inside VLC's process), so VLC owns it and can read it under scoped storage.
     * The earlier shell `cp` from Android/data/<pkg>/files silently failed on the API 30 CI emulator:
     * shell cannot read other apps' Android/data there, and MediaProvider logged AccessDeniedException
     * for the target, so the playback tests were skipped with "not in the media library".
     */
    private fun pushAsset(device: UiDevice, assetName: String): File {
        val target = File(DEVICE_DIR, assetName)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) writeViaMediaStore(device, assetName) else copyViaShell(device, assetName)
        check(target.exists() && target.length() > 0) { "Test media was not written: $target" }
        return target
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun writeViaMediaStore(device: UiDevice, assetName: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val resolver = instrumentation.targetContext.contentResolver
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/$SUBDIR/"

        // A copy left by an earlier run would make MediaStore save the new one as "name (1).ext",
        // and the tests look the file up by its exact name.
        device.executeShellCommand("rm -f $DEVICE_DIR/$assetName")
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
    private fun copyViaShell(device: UiDevice, assetName: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()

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
