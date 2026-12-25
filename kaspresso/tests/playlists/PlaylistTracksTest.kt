package org.videolan.vlc.kaspresso.tests.playlists

import io.qameta.allure.kotlin.Description
import io.qameta.allure.kotlin.Epic
import io.qameta.allure.kotlin.Feature
import io.qameta.allure.kotlin.Severity
import io.qameta.allure.kotlin.SeverityLevel
import io.qameta.allure.kotlin.Story
import org.junit.Test
import org.videolan.vlc.kaspresso.KaspressoUITest
import org.videolan.vlc.kaspresso.scenarios.OpenPlaylists
import org.videolan.vlc.kaspresso.screens.PlaylistTracksScreen
import org.videolan.vlc.kaspresso.screens.PlaylistsScreen
import org.videolan.vlc.kaspresso.utils.PlaybackProbe
import org.videolan.vlc.kaspresso.utils.PlaylistFixture
import org.videolan.vlc.kaspresso.utils.TestMediaProvider
import org.videolan.vlc.kaspresso.utils.awaitPlayback
import org.videolan.vlc.kaspresso.utils.awaitTrackPlaying

/**
 * TC-020.8, TC-020.9: the tracks of a playlist. From `HeaderMediaListActivityUITest` of VLC, which checks that there is
 * at least one row and a Play button, and reads the order after a drag from the adapter. Here Play has to play, and the
 * new order is what the user sees, also after the playlist was closed and opened again.
 */
@Epic("VLC Android")
@Feature("Playlists")
class PlaylistTracksTest : KaspressoUITest() {

    private companion object {
        const val PLAYLIST = "Rock"
    }

    private fun tracksTest() = before {
        PlaylistFixture.deleteAll()
        TestMediaProvider.ensureAudio(this)
        PlaylistFixture.create(PLAYLIST)
        PlaybackProbe.reset()
    }.after {
        PlaybackProbe.reset()
        PlaylistFixture.deleteAll()
    }

    @Test
    @Story("Playing a playlist")
    @Severity(SeverityLevel.CRITICAL)
    @Description("TC-020.8: An open playlist lists its tracks in order, Play starts the first one and queues all")
    fun playStartsTheWholePlaylist() = tracksTest().run {
        scenario(OpenPlaylists())
        step("Open the playlist") {
            PlaylistsScreen.playlist(PLAYLIST).click()
            PlaylistTracksScreen {
                name.hasText(PLAYLIST)
                assertTracks(TestMediaProvider.AUDIO)
            }
        }
        step("Tap Play") { PlaylistTracksScreen.play.click() }
        step("The first track plays, all of them are queued") {
            awaitTrackPlaying(TestMediaProvider.AUDIO.first())
            awaitPlayback("the whole playlist is queued") { it.queue == TestMediaProvider.AUDIO.size }
        }
    }

    @Test
    @Story("Order of the tracks")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-020.9: A track dragged to the end stays there after the playlist is opened again")
    fun draggedTrackKeepsItsPlace() = tracksTest().run {
        val (first, second, third) = TestMediaProvider.AUDIO
        val newOrder = listOf(second, third, first)

        scenario(OpenPlaylists())
        step("Drag the first track below the last one") {
            PlaylistsScreen.playlist(PLAYLIST).click()
            PlaylistTracksScreen {
                assertTracks(TestMediaProvider.AUDIO)
                dragDown(position = 0, rows = 2)
                assertTracks(newOrder)
            }
        }
        step("Close the playlist and open it again") {
            PlaylistTracksScreen.pressBack()
            PlaylistsScreen.playlist(PLAYLIST).click()
        }
        step("The new order was saved") { PlaylistTracksScreen.assertTracks(newOrder) }
    }
}
