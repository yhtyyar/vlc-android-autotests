package org.videolan.vlc.kaspresso.utils

import android.content.Context
import kotlinx.coroutines.runBlocking
import org.videolan.medialibrary.interfaces.Medialibrary
import org.videolan.resources.AndroidDevices
import org.videolan.vlc.repository.DirectoryRepository
import org.videolan.vlc.gui.helpers.MedialibraryUtils

/** Which folders the media library scans: the internal storage and nothing else, as after a fresh start. */
object MediaFoldersFixture {

    /**
     * The other tests need their media back in the library: without the storage in the list of its folders a rescan
     * finds nothing, and [TestMediaProvider] would wait for the files in vain.
     */
    fun reset(context: Context) {
        val repository = DirectoryRepository.getInstance(context)
        runBlocking { repository.getCustomDirectories().forEach { repository.deleteCustomDirectory(it.path).join() } }

        val storage = AndroidDevices.EXTERNAL_PUBLIC_DIRECTORY
        if (!MedialibraryUtils.isScanned("file://$storage")) Medialibrary.getInstance().discover(storage)
    }
}
