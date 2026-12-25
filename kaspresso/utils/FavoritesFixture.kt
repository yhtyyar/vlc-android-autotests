package org.videolan.vlc.kaspresso.utils

import android.content.Context
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.videolan.vlc.repository.BrowserFavRepository

/**
 * Favorite folders of the browser. A fresh install already has some (Movies, Music, Download…), and which of them are
 * shown depends on the folders of the device, so a test that asserts the whole section starts from an empty one.
 */
object FavoritesFixture {

    fun clear(context: Context) = runBlocking {
        val repository = BrowserFavRepository.getInstance(context)
        repository.getFavDao().first().forEach { repository.deleteBrowserFav(it.uri) }
    }
}
