package org.videolan.vlc.kaspresso.utils

import org.videolan.medialibrary.interfaces.Medialibrary
import org.videolan.medialibrary.interfaces.media.Playlist

/**
 * Playlists of a known content, made directly in the media library: how a playlist is made on screen is the subject of
 * one test, not a precondition of all of them. The tests own the library of the debug build, so [deleteAll] is safe.
 */
object PlaylistFixture {

    private val library get() = Medialibrary.getInstance()

    /** A playlist of the sample tracks, in the order of [TestMediaProvider.AUDIO]. They have to be indexed already. */
    fun create(name: String) {
        val indexed = library.getPagedAudio(Medialibrary.SORT_DEFAULT, false, true, false, 500, 0)
        val ids = TestMediaProvider.AUDIO.map { file -> indexed.first { it.uri.toString().endsWith("/$file") }.id }
        val playlist = checkNotNull(library.createPlaylist(name, true, false)) { "Cannot create the playlist $name" }
        check(playlist.append(ids)) { "Cannot add the tracks to $name" }
    }

    fun names(): List<String> = all().map { it.title }

    fun deleteAll() = all().forEach { it.delete() }

    private fun all() = library.getPlaylists(Playlist.Type.All, false)
}
