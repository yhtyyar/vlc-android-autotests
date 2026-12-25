package org.videolan.vlc.kaspresso.tests.browser

import androidx.test.espresso.Espresso.openActionBarOverflowOrOptionsMenu
import io.github.kakaocup.kakao.common.views.KView
import io.qameta.allure.kotlin.Description
import io.qameta.allure.kotlin.Epic
import io.qameta.allure.kotlin.Feature
import io.qameta.allure.kotlin.Severity
import io.qameta.allure.kotlin.SeverityLevel
import io.qameta.allure.kotlin.Story
import org.junit.Test
import org.videolan.vlc.R
import org.videolan.vlc.kaspresso.KaspressoUITest
import org.videolan.vlc.kaspresso.scenarios.OpenBrowserFolder
import org.videolan.vlc.kaspresso.scenarios.OpenDisplaySettings
import org.videolan.vlc.kaspresso.screens.DisplaySettingsScreen
import org.videolan.vlc.kaspresso.screens.FileBrowserScreen
import org.videolan.vlc.kaspresso.screens.MainBrowserScreen
import org.videolan.vlc.kaspresso.screens.MainScreen
import org.videolan.vlc.kaspresso.utils.BrowserFixture
import org.videolan.vlc.kaspresso.utils.BrowserFixture.EMPTY_FOLDER
import org.videolan.vlc.kaspresso.utils.BrowserFixture.FOLDER
import org.videolan.vlc.kaspresso.utils.BrowserFixture.HIDDEN_FILE
import org.videolan.vlc.kaspresso.utils.BrowserFixture.NEW_TRACK
import org.videolan.vlc.kaspresso.utils.BrowserFixture.TRACK_10
import org.videolan.vlc.kaspresso.utils.BrowserFixture.TRACK_2
import org.videolan.vlc.kaspresso.utils.BrowserFixture.UNKNOWN_FILE
import org.videolan.vlc.kaspresso.utils.BrowserFixture.VIDEO
import org.videolan.vlc.kaspresso.utils.TestMediaProvider
import org.videolan.vlc.kaspresso.utils.knownDefect

/**
 * TC-018.1 … TC-018.4, TC-018.9 … TC-018.11, TC-018.13: what a folder shows. From `FileBrowserFragmentUITest` of VLC, on a folder of a known shape
 * instead of the storage of the device (see [BrowserFixture]), so the whole list is asserted and not "at least one row".
 */
@Epic("VLC Android")
@Feature("File browser")
class FolderContentTest : KaspressoUITest() {

    private fun folderTest(showHidden: Boolean = false, onlyMultimedia: Boolean = false) = before {
        BrowserFixture.create()
        BrowserFixture.resetDisplaySettings(context, showHidden, onlyMultimedia)
    }.after {
        BrowserFixture.delete()
    }

    @Test
    @Story("Way through the folders")
    @Severity(SeverityLevel.CRITICAL)
    @Description("TC-018.1: The title names the open folder, Back goes up one level at a time")
    fun backGoesUpOneFolderAtATime() = folderTest().run {
        scenario(OpenBrowserFolder(BrowserFixture.PARENT, BrowserFixture.ROOT, FOLDER))
        step("The folder shows its only file") { FileBrowserScreen.assertRows(BrowserFixture.NESTED_TRACK) }

        listOf(
            BrowserFixture.ROOT, BrowserFixture.PARENT, context.getString(R.string.internal_memory)
        ).forEach { parent ->
            step("Back opens \"$parent\"") {
                FileBrowserScreen.pressBack()
                FileBrowserScreen.assertTitle(parent)
            }
        }
        step("One more Back shows the root of the browser") {
            FileBrowserScreen.pressBack()
            MainBrowserScreen.localEntry.isDisplayed()
        }
    }

    @Test
    @Story("Sorting")
    @Severity(SeverityLevel.NORMAL)
    @Description(
        "TC-018.2: Folders stand before files, a number at the start of a name compares as a number, the reverse order " +
            "applies at once and is kept after leaving the folder"
    )
    fun sortingByFileName() = folderTest().run {
        scenario(OpenBrowserFolder())
        step("Folders first, then files; track 2 before track 10") {
            FileBrowserScreen.assertRows(FOLDER, EMPTY_FOLDER, TRACK_2, TRACK_10, VIDEO, UNKNOWN_FILE)
        }

        scenario(OpenDisplaySettings())
        step("Reverse the order") {
            DisplaySettingsScreen.descending(R.string.sortby_filename).click()
            DisplaySettingsScreen.pressBack()
        }
        step("Both groups are reversed, and folders are still first") {
            FileBrowserScreen.assertRows(EMPTY_FOLDER, FOLDER, UNKNOWN_FILE, VIDEO, TRACK_10, TRACK_2)
            device.screenshots.take("browser_sorted_descending")
        }

        step("Leave the folder and open it again") {
            FileBrowserScreen.pressBack()
            FileBrowserScreen.row(BrowserFixture.ROOT).click()
        }
        step("The order is remembered") {
            FileBrowserScreen.assertRows(EMPTY_FOLDER, FOLDER, UNKNOWN_FILE, VIDEO, TRACK_10, TRACK_2)
        }
    }

    @Test
    @Story("Search in a folder")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-018.3: Search keeps the rows that match, names the query when none does, and gives the list back when cleared")
    fun filteringTheFolder() = folderTest().run {
        scenario(OpenBrowserFolder())
        step("Type a part of two names") {
            MainScreen.searchButton.click()
            MainScreen.searchField.replaceText("TRACK")
        }
        step("Only the two tracks are left, the case does not matter") {
            FileBrowserScreen.assertRows(TRACK_2, TRACK_10)
        }

        step("Type something no name contains") { MainScreen.searchField.replaceText("anasjfd") }
        step("The screen says what was searched for") {
            FileBrowserScreen.emptyText.hasText(context.getString(R.string.empty_search, "anasjfd"))
            device.screenshots.take("browser_nothing_found")
        }

        step("Clear the search") { MainScreen.searchField.replaceText("") }
        step("The whole folder is back") {
            FileBrowserScreen.assertRows(FOLDER, EMPTY_FOLDER, TRACK_2, TRACK_10, VIDEO, UNKNOWN_FILE)
        }
    }

    @Test
    @Story("Refresh")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-018.11: Refresh in the menu shows a file that has appeared in the open folder")
    fun refreshShowsANewFile() = folderTest().run {
        scenario(OpenBrowserFolder())
        step("A new track gets into the folder past VLC") {
            FileBrowserScreen.assertRows(FOLDER, EMPTY_FOLDER, TRACK_2, TRACK_10, VIDEO, UNKNOWN_FILE)
            BrowserFixture.addNewTrack()
        }
        step("The scan of the media library is over: while it runs VLC ignores Refresh") {
            TestMediaProvider.awaitEndOfScan(this)
        }
        step("Choose Refresh in the menu") {
            openActionBarOverflowOrOptionsMenu(context)
            KView { withText(R.string.refresh) }.click()
        }
        step("The track is listed, in its place") {
            knownDefect("Refresh in the menu does not read the open folder again") {
                FileBrowserScreen.assertRows(FOLDER, EMPTY_FOLDER, TRACK_2, TRACK_10, VIDEO, NEW_TRACK, UNKNOWN_FILE)
            }
        }
    }

    @Test
    @Story("Refresh")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-018.13: Pulling the list down shows a file that has appeared in the open folder")
    fun pullingTheListDownShowsANewFile() = folderTest().run {
        scenario(OpenBrowserFolder())
        step("A new track gets into the folder past VLC") {
            FileBrowserScreen.assertRows(FOLDER, EMPTY_FOLDER, TRACK_2, TRACK_10, VIDEO, UNKNOWN_FILE)
            BrowserFixture.addNewTrack()
        }
        step("Pull the list down") { FileBrowserScreen.pullToRefresh.swipeDown() }
        step("The track is listed, in its place") {
            FileBrowserScreen.assertRows(FOLDER, EMPTY_FOLDER, TRACK_2, TRACK_10, VIDEO, NEW_TRACK, UNKNOWN_FILE)
        }
    }

    @Test
    @Story("Display settings")
    @Severity(SeverityLevel.NORMAL)
    @Description(
        "TC-018.4: \"Show only multimedia files\" and \"Show hidden files\" change the list at once and still apply " +
            "when the browser is opened anew"
    )
    fun hiddenAndUnknownFilesFollowTheDisplaySettings() = folderTest(showHidden = true).run {
        scenario(OpenBrowserFolder())
        step("By default everything is listed") {
            FileBrowserScreen.fileList.hasSize(7)
            listOf(HIDDEN_FILE, UNKNOWN_FILE).forEach { FileBrowserScreen.row(it).isDisplayed() }
        }

        scenario(OpenDisplaySettings())
        step("Hide the hidden files") {
            DisplaySettingsScreen {
                hiddenFiles.isChecked()
                hiddenFiles.click()
                pressBack()
            }
            FileBrowserScreen.assertRows(FOLDER, EMPTY_FOLDER, TRACK_2, TRACK_10, VIDEO, UNKNOWN_FILE)
        }

        scenario(OpenDisplaySettings())
        step("Leave only the multimedia files") {
            DisplaySettingsScreen {
                onlyMultimedia.isNotChecked()
                onlyMultimedia.click()
                pressBack()
            }
            FileBrowserScreen.assertRows(FOLDER, EMPTY_FOLDER, TRACK_2, TRACK_10, VIDEO)
        }

        step("Open the browser anew") { reopenStartActivity() }
        scenario(OpenBrowserFolder())
        step("Neither the text file nor the hidden one is listed") {
            FileBrowserScreen.assertRows(FOLDER, EMPTY_FOLDER, TRACK_2, TRACK_10, VIDEO)
        }
    }

    @Test
    @Story("Display settings")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-018.10: The other files are back when \"Show only multimedia files\" is turned off in an open folder")
    fun otherFilesComeBackWithoutTheFilter() = folderTest(onlyMultimedia = true).run {
        scenario(OpenBrowserFolder())
        step("The text file is not listed") {
            FileBrowserScreen.assertRows(FOLDER, EMPTY_FOLDER, TRACK_2, TRACK_10, VIDEO)
        }
        scenario(OpenDisplaySettings())
        step("Turn the filter off") {
            DisplaySettingsScreen {
                onlyMultimedia.isChecked()
                onlyMultimedia.click()
                pressBack()
            }
            device.screenshots.take("browser_filter_turned_off")
        }
        step("The text file is back") {
            knownDefect("Files stay hidden after the multimedia filter is turned off") {
                FileBrowserScreen.assertRows(FOLDER, EMPTY_FOLDER, TRACK_2, TRACK_10, VIDEO, UNKNOWN_FILE)
            }
        }
    }

    @Test
    @Story("Display settings")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-018.9: A file hidden by the display settings stays hidden after going one folder up and back")
    fun hiddenFilesStayHiddenAfterGoingUpAndBack() = folderTest(showHidden = true).run {
        scenario(OpenBrowserFolder())
        scenario(OpenDisplaySettings())
        step("Hide the hidden files") {
            DisplaySettingsScreen {
                hiddenFiles.click()
                pressBack()
            }
            FileBrowserScreen.assertRows(FOLDER, EMPTY_FOLDER, TRACK_2, TRACK_10, VIDEO, UNKNOWN_FILE)
        }
        step("Go up and open the folder again") {
            FileBrowserScreen.pressBack()
            FileBrowserScreen.row(BrowserFixture.ROOT).click()
            FileBrowserScreen.row(VIDEO).isDisplayed()
            device.screenshots.take("browser_hidden_file_after_return")
        }
        step("The hidden file is still not listed") {
            knownDefect("Hidden files come back after going up and into the folder again") {
                FileBrowserScreen.assertRows(FOLDER, EMPTY_FOLDER, TRACK_2, TRACK_10, VIDEO, UNKNOWN_FILE)
            }
        }
    }
}
