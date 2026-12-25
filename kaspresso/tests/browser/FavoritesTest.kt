package org.videolan.vlc.kaspresso.tests.browser

import io.qameta.allure.kotlin.Description
import io.qameta.allure.kotlin.Epic
import io.qameta.allure.kotlin.Feature
import io.qameta.allure.kotlin.Severity
import io.qameta.allure.kotlin.SeverityLevel
import io.qameta.allure.kotlin.Story
import org.junit.Assert.assertTrue
import org.junit.Test
import org.videolan.vlc.R
import org.videolan.vlc.kaspresso.KaspressoUITest
import org.videolan.vlc.kaspresso.scenarios.OpenBrowserFolder
import org.videolan.vlc.kaspresso.screens.ContextSheetScreen
import org.videolan.vlc.kaspresso.screens.FileBrowserScreen
import org.videolan.vlc.kaspresso.screens.MainBrowserScreen
import org.videolan.vlc.kaspresso.screens.MainScreen
import org.videolan.vlc.kaspresso.utils.BrowserFixture
import org.videolan.vlc.kaspresso.utils.BrowserFixture.PARENT
import org.videolan.vlc.kaspresso.utils.BrowserFixture.ROOT
import org.videolan.vlc.kaspresso.utils.FavoritesFixture
import org.videolan.vlc.kaspresso.utils.ensureAppIsOpen

/**
 * TC-019: favorite folders. From `FileBrowserFragmentUITest` of VLC, which counts the rows of the first screen before and
 * after ("one more than there was"); here the section starts empty and is asserted by the names in it.
 */
@Epic("VLC Android")
@Feature("File browser")
class FavoritesTest : KaspressoUITest() {

    private fun favoritesTest() = before {
        BrowserFixture.create()
        FavoritesFixture.clear(context)
    }.after {
        FavoritesFixture.clear(context)
        BrowserFixture.delete()
    }

    @Test
    @Story("Favorite folders")
    @Severity(SeverityLevel.CRITICAL)
    @Description("TC-019.1: The star of an open folder puts it on the first screen of the browser and takes it off again")
    fun theStarOfAnOpenFolder() = favoritesTest().run {
        step("Without favorites the Browse tab has no such section") {
            ensureAppIsOpen()
            MainScreen.directoriesTab.click()
            MainBrowserScreen {
                localEntry.isDisplayed()
                assertNoFavorites()
            }
        }

        scenario(OpenBrowserFolder(PARENT, ROOT))
        step("Give the folder a star") {
            FileBrowserScreen {
                assertFolderIsFavorite(false)
                favoriteButton.click()
                assertFolderIsFavorite(true)
            }
        }
        step("Back on the first screen the folder is the only favorite") {
            repeat(3) { FileBrowserScreen.pressBack() }
            MainBrowserScreen.assertFavorites(ROOT)
            device.screenshots.take("favorites_one_folder")
        }

        step("Open it from there: it is the same folder, with the star on") {
            MainBrowserScreen.favorite(ROOT).click()
            FileBrowserScreen {
                assertTitle(ROOT)
                row(BrowserFixture.VIDEO).isDisplayed()
                assertFolderIsFavorite(true)
            }
        }
        step("Take the star off") {
            FileBrowserScreen {
                favoriteButton.click()
                assertFolderIsFavorite(false)
                pressBack()
            }
        }
        step("The section is gone with its last folder") { MainBrowserScreen.assertNoFavorites() }
    }

    @Test
    @Story("Favorite folders")
    @Severity(SeverityLevel.NORMAL)
    @Description(
        "TC-019.2: The menu of a folder and of a storage adds them to the favorites, sorted by name; " +
            "removing a favorite does not touch the folder"
    )
    fun theMenusOfAFolderAndOfAStorage() = favoritesTest().run {
        val storage = context.getString(R.string.internal_memory)

        scenario(OpenBrowserFolder(PARENT))
        step("Add the folder by its menu") {
            FileBrowserScreen.row(ROOT).more.click()
            ContextSheetScreen.choose(R.string.favorites_add)
            repeat(2) { FileBrowserScreen.pressBack() }
            MainBrowserScreen.assertFavorites(ROOT)
        }
        step("Add the storage by its menu: it goes first, the names are sorted") {
            MainBrowserScreen.storage(storage).more.click()
            ContextSheetScreen.choose(R.string.favorites_add)
            MainBrowserScreen.assertFavorites(storage, ROOT)
            device.screenshots.take("favorites_folder_and_storage")
        }

        step("Remove the folder from the favorites: the storage stays") {
            MainBrowserScreen.favorite(ROOT).more.click()
            ContextSheetScreen.choose(R.string.favorites_remove)
            MainBrowserScreen.assertFavorites(storage)
        }
        step("The folder itself is still on the device") {
            assertTrue("${BrowserFixture.root} is gone", BrowserFixture.file(BrowserFixture.VIDEO).exists())
        }
    }
}
