package org.videolan.vlc.kaspresso.tests.playlists

import androidx.core.content.pm.ShortcutManagerCompat
import io.qameta.allure.kotlin.Description
import io.qameta.allure.kotlin.Epic
import io.qameta.allure.kotlin.Feature
import io.qameta.allure.kotlin.Severity
import io.qameta.allure.kotlin.SeverityLevel
import io.qameta.allure.kotlin.Story
import org.junit.Assert.assertEquals
import org.junit.Test
import org.videolan.vlc.R
import org.videolan.vlc.kaspresso.KaspressoUITest
import org.videolan.vlc.kaspresso.scenarios.OpenBrowserFolder
import org.videolan.vlc.kaspresso.scenarios.OpenDisplaySettings
import org.videolan.vlc.kaspresso.scenarios.OpenPlaylists
import org.videolan.vlc.kaspresso.screens.AddToPlaylistScreen
import org.videolan.vlc.kaspresso.screens.BrowserSelectionBar
import org.videolan.vlc.kaspresso.screens.ContextSheetScreen
import org.videolan.vlc.kaspresso.screens.DeleteDialogScreen
import org.videolan.vlc.kaspresso.screens.DisplaySettingsScreen
import org.videolan.vlc.kaspresso.screens.FileBrowserScreen
import org.videolan.vlc.kaspresso.screens.MainScreen
import org.videolan.vlc.kaspresso.screens.PlaylistSelectionBar
import org.videolan.vlc.kaspresso.screens.PlaylistsScreen
import org.videolan.vlc.kaspresso.screens.RenameDialogScreen
import org.videolan.vlc.kaspresso.suites.Smoke
import org.videolan.vlc.kaspresso.utils.BrowserFixture
import org.videolan.vlc.kaspresso.utils.PlaylistFixture
import org.videolan.vlc.kaspresso.utils.TestMediaProvider
import org.videolan.vlc.kaspresso.utils.knownDefect

/**
 * TC-020.1 … TC-020.7: the list of playlists. From `PlaylistFragmentUITest` of VLC. What is different:
 *  - its test of adding files looks for the row at position 3 of the storage and for a menu item that is gone; here the
 *    files are known, and the playlist is followed from the dialog to its card;
 *  - it checks that the menu has "at least five" options; here the set is exact, and Rename and Delete are carried out;
 *  - sorting and search were checked for being on screen; here for what they do to the list.
 */
@Epic("VLC Android")
@Feature("Playlists")
class PlaylistsTest : KaspressoUITest() {

    private companion object {
        const val ROCK = "Rock"
        const val JAZZ = "Jazz"
    }

    /** Starts with exactly [playlists], each of the three sample tracks, and leaves none behind. */
    private fun playlistsTest(vararg playlists: String) = before {
        PlaylistFixture.deleteAll()
        if (playlists.isNotEmpty()) TestMediaProvider.ensureAudio(this)
        playlists.forEach(PlaylistFixture::create)
    }.after {
        PlaylistFixture.deleteAll()
    }

    @Test
    @Story("Empty list")
    @Severity(SeverityLevel.MINOR)
    @Description("TC-020.1: Without playlists the tab says so")
    @Smoke
    fun emptyListSaysSo() = playlistsTest().run {
        scenario(OpenPlaylists())
        step("No rows and an explanation instead") {
            PlaylistsScreen.assertPlaylists()
            MainScreen.emptyStateText.hasText(R.string.noplaylist)
        }
    }

    @Test
    @Story("New playlist")
    @Severity(SeverityLevel.CRITICAL)
    @Description("TC-020.2: Files selected in the browser become a playlist; a name that is taken is refused")
    fun newPlaylistFromSelectedFiles() = before {
        PlaylistFixture.deleteAll()
        BrowserFixture.create()
        BrowserFixture.resetDisplaySettings(context, showHidden = false)
    }.after {
        PlaylistFixture.deleteAll()
        BrowserFixture.delete()
    }.run {
        scenario(OpenBrowserFolder())
        step("Select two tracks and choose Add to playlist") {
            FileBrowserScreen.row(BrowserFixture.TRACK_2).longClick()
            FileBrowserScreen.row(BrowserFixture.TRACK_10).click()
            BrowserSelectionBar {
                assertSelected(2)
                addToPlaylist.click()
            }
            AddToPlaylistScreen.mediaCount.hasText(context.resources.getQuantityString(R.plurals.media_quantity, 2, 2))
        }
        step("Create a playlist: it is chosen at once") {
            AddToPlaylistScreen {
                newName.edit.replaceText(ROCK)
                create.click()
                chosenMark.isDisplayed()
            }
        }
        step("The same name again is refused") {
            AddToPlaylistScreen {
                newName.edit.replaceText(ROCK)
                create.click()
                newName.hasError(context.getString(R.string.playlist_existing, ROCK))
            }
            assertEquals("playlists in the library", listOf(ROCK), PlaylistFixture.names())
        }
        step("Save") {
            AddToPlaylistScreen {
                save.click()
                save.doesNotExist()
            }
        }
        step("Leave the folder") { reopenStartActivity() }
        scenario(OpenPlaylists())
        step("The playlist is there with both tracks") {
            PlaylistsScreen {
                assertPlaylists(ROCK)
                playlist(ROCK) { content.containsText(context.getString(R.string.track_number, 2)) }
            }
        }
    }

    @Test
    @Story("Card of a playlist")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-020.3: The card shows the name, the number of tracks and how long they last together")
    fun cardShowsNameCountAndLength() = playlistsTest(ROCK).run {
        scenario(OpenPlaylists())
        step("Three tracks of ten minutes") {
            PlaylistsScreen.playlist(ROCK) {
                content.containsText(context.getString(R.string.track_number, 3))
                content.containsText("30:00")
            }
        }
    }

    @Test
    @Story("Context menu")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-020.4: The menu of a playlist has exactly the actions that apply to it")
    fun contextMenuOfAPlaylist() = playlistsTest(ROCK).run {
        val options = mutableListOf(
            R.string.play, R.string.shuffle_play, R.string.play_as_audio, R.string.append, R.string.insert_next,
            R.string.info, R.string.add_to_playlist, R.string.favorites_add, R.string.rename, R.string.delete
        )
        // Whether shortcuts can be pinned is up to the launcher of the device.
        if (ShortcutManagerCompat.isRequestPinShortcutSupported(context)) options += R.string.create_shortcut

        scenario(OpenPlaylists())
        step("Open the menu: ${options.size} options") {
            PlaylistsScreen.playlist(ROCK).more.click()
            ContextSheetScreen {
                title.hasText(ROCK)
                assertOptions(*options.toIntArray())
            }
        }
    }

    @Test
    @Story("Rename and delete")
    @Severity(SeverityLevel.CRITICAL)
    @Description("TC-020.5: A playlist gets a new name; Delete asks first, Cancel keeps it, OK removes only this one")
    fun renamingAndDeleting() = playlistsTest(ROCK, JAZZ).run {
        val renamed = "Classic rock"
        scenario(OpenPlaylists())
        step("Rename $ROCK") {
            PlaylistsScreen.playlist(ROCK).more.click()
            ContextSheetScreen.choose(R.string.rename)
            RenameDialogScreen {
                newName.hasText(ROCK)
                newName.replaceText(renamed)
                rename.click()
            }
            PlaylistsScreen.assertPlaylists(renamed, JAZZ)
        }
        step("Choose Delete and change your mind") {
            PlaylistsScreen.playlist(renamed).more.click()
            ContextSheetScreen.chooseDelete()
            DeleteDialogScreen {
                assertAsksAbout(context.getString(R.string.confirm_delete_playlist, renamed))
                cancel.click()
            }
            PlaylistsScreen.assertPlaylists(renamed, JAZZ)
        }
        step("Choose Delete and confirm") {
            PlaylistsScreen.playlist(renamed).more.click()
            ContextSheetScreen.chooseDelete()
            DeleteDialogScreen.delete.click()
        }
        step("Only the other playlist is left") {
            PlaylistsScreen.assertPlaylists(JAZZ)
            flakySafely { assertEquals("playlists in the library", listOf(JAZZ), PlaylistFixture.names()) }
        }
    }

    @Test
    @Story("Selection")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-020.6: A long press selects, information is offered for a single playlist only, Back leaves the selection")
    fun selectingPlaylists() = playlistsTest(ROCK, JAZZ).run {
        scenario(OpenPlaylists())
        step("Long press selects the playlist") {
            PlaylistsScreen.playlist(ROCK).longClick()
            PlaylistSelectionBar {
                play.isDisplayed()
                info.isDisplayed()
            }
        }
        step("A tap adds the other one; information about two is not offered") {
            PlaylistsScreen.playlist(JAZZ).click()
            PlaylistSelectionBar {
                play.isDisplayed()
                info.doesNotExist()
            }
        }
        step("Back leaves the selection, not the tab") {
            PlaylistsScreen.pressBack()
            PlaylistSelectionBar.assertIsClosed()
            PlaylistsScreen.assertPlaylists(JAZZ, ROCK)
        }
    }

    @Test
    @Story("Selection")
    @Severity(SeverityLevel.MINOR)
    @Description("TC-020.10: The bar says how many playlists are selected")
    fun selectedPlaylistsAreCounted() = playlistsTest(ROCK, JAZZ).run {
        scenario(OpenPlaylists())
        step("Select both playlists") {
            PlaylistsScreen.playlist(ROCK).longClick()
            PlaylistsScreen.playlist(JAZZ).click()
            PlaylistSelectionBar.info.doesNotExist()
            device.screenshots.take("playlists_two_selected")
        }
        step("The bar says 2") {
            knownDefect("Selected playlists are counted as zero") { PlaylistSelectionBar.assertSelected(2) }
        }
    }

    @Test
    @Story("Sorting and search")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-020.7: The list is sorted by name both ways and remembers it; search keeps the names that match")
    fun sortingAndSearch() = playlistsTest(ROCK, JAZZ).run {
        scenario(OpenPlaylists())
        step("By name, whatever was created first") { PlaylistsScreen.assertPlaylists(JAZZ, ROCK) }

        scenario(OpenDisplaySettings(sort = R.string.sortby_name))
        step("Reverse the order") {
            DisplaySettingsScreen.descending(R.string.sortby_name).click()
            DisplaySettingsScreen.pressBack()
            PlaylistsScreen.assertPlaylists(ROCK, JAZZ)
        }
        step("Leave the tab and come back: the order is remembered") {
            MainScreen.audioTab.click()
            MainScreen.playlistsTab.click()
            PlaylistsScreen.assertPlaylists(ROCK, JAZZ)
        }

        step("Search for a part of a name, in another case") {
            MainScreen.searchButton.click()
            MainScreen.searchField.replaceText("JAZ")
            PlaylistsScreen.assertPlaylists(JAZZ)
        }
        step("Search for something no name contains") {
            MainScreen.searchField.replaceText("anasjfd")
            MainScreen.emptyStateText.hasText(context.getString(R.string.empty_search, "anasjfd"))
        }
        step("Clear the search: both are back") {
            MainScreen.searchField.replaceText("")
            PlaylistsScreen.assertPlaylists(ROCK, JAZZ)
        }
    }
}
