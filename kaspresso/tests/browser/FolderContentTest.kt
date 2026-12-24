package org.videolan.vlc.kaspresso.tests.browser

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
import org.videolan.vlc.kaspresso.utils.BrowserFixture.TRACK_10
import org.videolan.vlc.kaspresso.utils.BrowserFixture.TRACK_2
import org.videolan.vlc.kaspresso.utils.BrowserFixture.UNKNOWN_FILE
import org.videolan.vlc.kaspresso.utils.BrowserFixture.VIDEO

/**
 * TC-018.1 … TC-018.4: what a folder shows. From `FileBrowserFragmentUITest` of VLC, on a folder of a known shape
 * instead of the storage of the device (see [BrowserFixture]), so the whole list is asserted and not "at least one row".
 */
@Epic("VLC Android")
@Feature("Браузер файлов")
class FolderContentTest : KaspressoUITest() {

    private fun folderTest(showHidden: Boolean = false) = before {
        BrowserFixture.create()
        BrowserFixture.resetDisplaySettings(context, showHidden)
    }.after {
        BrowserFixture.delete()
    }

    @Test
    @Story("Навигация по папкам")
    @Severity(SeverityLevel.CRITICAL)
    @Description("TC-018.1: Заголовок называет открытую папку, Back возвращает на один уровень вверх")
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
    @Story("Сортировка")
    @Severity(SeverityLevel.NORMAL)
    @Description(
        "TC-018.2: Папки стоят перед файлами, числа в именах сравниваются как числа, обратный порядок " +
            "применяется сразу и сохраняется после выхода из папки"
    )
    fun sortingByFileName() = folderTest().run {
        scenario(OpenBrowserFolder())
        step("Folders first, then files; track 2 before track 10") {
            FileBrowserScreen.assertRows(FOLDER, EMPTY_FOLDER, VIDEO, UNKNOWN_FILE, TRACK_2, TRACK_10)
        }

        scenario(OpenDisplaySettings())
        step("Reverse the order") {
            DisplaySettingsScreen.descending(R.string.sortby_filename).click()
            DisplaySettingsScreen.pressBack()
        }
        step("Both groups are reversed, and folders are still first") {
            FileBrowserScreen.assertRows(EMPTY_FOLDER, FOLDER, TRACK_10, TRACK_2, UNKNOWN_FILE, VIDEO)
            device.screenshots.take("browser_sorted_descending")
        }

        step("Leave the folder and open it again") {
            FileBrowserScreen.pressBack()
            FileBrowserScreen.row(BrowserFixture.ROOT).click()
        }
        step("The order is remembered") {
            FileBrowserScreen.assertRows(EMPTY_FOLDER, FOLDER, TRACK_10, TRACK_2, UNKNOWN_FILE, VIDEO)
        }
    }

    @Test
    @Story("Поиск в папке")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-018.3: Поиск оставляет подходящие строки, без совпадений называет запрос, очистка возвращает список")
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
            FileBrowserScreen.assertRows(FOLDER, EMPTY_FOLDER, VIDEO, UNKNOWN_FILE, TRACK_2, TRACK_10)
        }
    }

    @Test
    @Story("Настройки отображения")
    @Severity(SeverityLevel.NORMAL)
    @Description(
        "TC-018.4: «Show only multimedia files» и «Show hidden files» меняют список сразу, в обе стороны, " +
            "и действуют после повторного входа в папку"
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
            FileBrowserScreen.assertRows(FOLDER, EMPTY_FOLDER, VIDEO, UNKNOWN_FILE, TRACK_2, TRACK_10)
        }

        scenario(OpenDisplaySettings())
        step("Leave only the multimedia files") {
            DisplaySettingsScreen {
                onlyMultimedia.isNotChecked()
                onlyMultimedia.click()
                pressBack()
            }
            FileBrowserScreen.assertRows(FOLDER, EMPTY_FOLDER, VIDEO, TRACK_2, TRACK_10)
        }

        step("Leave the folder and open it again: the text file is still not listed") {
            FileBrowserScreen.pressBack()
            FileBrowserScreen.row(BrowserFixture.ROOT).click()
            FileBrowserScreen.assertRows(FOLDER, EMPTY_FOLDER, VIDEO, TRACK_2, TRACK_10)
        }

        scenario(OpenDisplaySettings())
        step("Turn the filter off: the text file is back") {
            DisplaySettingsScreen {
                onlyMultimedia.isChecked()
                onlyMultimedia.click()
                pressBack()
            }
            FileBrowserScreen.assertRows(FOLDER, EMPTY_FOLDER, VIDEO, UNKNOWN_FILE, TRACK_2, TRACK_10)
        }
    }
}
