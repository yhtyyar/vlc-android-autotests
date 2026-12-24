package org.videolan.vlc.kaspresso.tests.browser

import io.qameta.allure.kotlin.Description
import io.qameta.allure.kotlin.Epic
import io.qameta.allure.kotlin.Feature
import io.qameta.allure.kotlin.Severity
import io.qameta.allure.kotlin.SeverityLevel
import io.qameta.allure.kotlin.Story
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.videolan.vlc.R
import org.videolan.vlc.kaspresso.KaspressoUITest
import org.videolan.vlc.kaspresso.scenarios.OpenBrowserFolder
import org.videolan.vlc.kaspresso.screens.BrowserSelectionBar
import org.videolan.vlc.kaspresso.screens.ContextSheetScreen
import org.videolan.vlc.kaspresso.screens.DeleteDialogScreen
import org.videolan.vlc.kaspresso.screens.FileBrowserScreen
import org.videolan.vlc.kaspresso.utils.BrowserFixture
import org.videolan.vlc.kaspresso.utils.BrowserFixture.EMPTY_FOLDER
import org.videolan.vlc.kaspresso.utils.BrowserFixture.FOLDER
import org.videolan.vlc.kaspresso.utils.BrowserFixture.TRACK_10
import org.videolan.vlc.kaspresso.utils.BrowserFixture.TRACK_2
import org.videolan.vlc.kaspresso.utils.BrowserFixture.UNKNOWN_FILE
import org.videolan.vlc.kaspresso.utils.BrowserFixture.VIDEO
import org.videolan.vlc.kaspresso.utils.stepForEach

/**
 * TC-018.5 … TC-018.8: what can be done with a file. From `FileBrowserFragmentUITest` of VLC, which checked that the
 * menus open and that a few of the options are there; here the set of options is exact, and Delete is carried through.
 */
@Epic("VLC Android")
@Feature("Браузер файлов")
class FileActionsTest : KaspressoUITest() {

    private class Menu(val row: String, vararg val options: Int)

    private val menus = listOf(
        Menu(
            FOLDER,
            R.string.play, R.string.append, R.string.insert_next, R.string.favorites_add, R.string.rename,
            R.string.delete, R.string.this_folder, R.string.group_ban_folder
        ),
        Menu(
            VIDEO,
            R.string.play_all, R.string.play_as_audio, R.string.append, R.string.insert_next,
            R.string.download_subtitles, R.string.info, R.string.add_to_playlist, R.string.rename, R.string.delete,
            R.string.mark_as_played
        ),
        Menu(
            TRACK_2,
            R.string.play_all, R.string.append, R.string.insert_next, R.string.info, R.string.add_to_playlist,
            R.string.rename, R.string.delete
        ),
        Menu(UNKNOWN_FILE, R.string.play, R.string.insert_next, R.string.rename, R.string.delete)
    )

    private fun fileTest() = before {
        BrowserFixture.create()
        BrowserFixture.resetDisplaySettings(context, showHidden = false)
    }.after {
        BrowserFixture.delete()
    }

    @Test
    @Story("Контекстное меню")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-018.5: Меню папки, видео, аудио и неизвестного файла: ровно те действия, которые к ним применимы")
    fun contextMenuFitsTheKindOfFile() = fileTest().run {
        scenario(OpenBrowserFolder())
        step("The contents of \"$FOLDER\" are counted: the menu depends on it") {
            FileBrowserScreen.row(FOLDER).content.isDisplayed()
        }
        stepForEach(menus, { "The menu of \"${it.row}\" has ${it.options.size} options" }) { menu ->
            FileBrowserScreen.row(menu.row).more.click()
            ContextSheetScreen {
                title.hasText(menu.row)
                assertOptions(*menu.options)
                device.screenshots.take("browser_menu_${menu.row.substringBefore('.').replace(' ', '_')}")
                pressBack()
            }
        }
    }

    @Test
    @Story("Множественный выбор")
    @Severity(SeverityLevel.NORMAL)
    @Description(
        "TC-018.6: Долгое нажатие и нажатие на значок выделяют строку, счётчик верен, " +
            "«Information» есть только для одного медиафайла, снятие последнего выделения закрывает панель"
    )
    fun selectingSeveralRows() = fileTest().run {
        scenario(OpenBrowserFolder())
        step("Long press selects the video") {
            FileBrowserScreen.row(VIDEO).longClick()
            BrowserSelectionBar {
                assertSelected(1)
                info.isDisplayed()
                play.isDisplayed()
                delete.isDisplayed()
                addToPlaylist.isDisplayed()
            }
        }
        step("A tap adds the folder; information about two rows is not offered") {
            FileBrowserScreen.row(FOLDER).click()
            BrowserSelectionBar {
                assertSelected(2)
                info.doesNotExist()
            }
            device.screenshots.take("browser_two_selected")
        }
        step("A tap on the video takes it out; information about a folder is not offered") {
            FileBrowserScreen.row(VIDEO).click()
            BrowserSelectionBar {
                assertSelected(1)
                info.doesNotExist()
            }
        }
        step("A tap on the last selected row closes the selection") {
            FileBrowserScreen.row(FOLDER).click()
            BrowserSelectionBar.assertIsClosed()
        }
        step("A tap on the icon of a row starts a new selection") {
            FileBrowserScreen.row(TRACK_2).icon.click()
            BrowserSelectionBar.assertSelected(1)
        }
        step("Back leaves the selection, not the folder") {
            FileBrowserScreen.pressBack()
            BrowserSelectionBar.assertIsClosed()
            FileBrowserScreen.assertTitle(BrowserFixture.ROOT)
        }
    }

    @Test
    @Story("Удаление")
    @Severity(SeverityLevel.CRITICAL)
    @Description("TC-018.7: Удаление спрашивает, называя файл; отмена его оставляет, согласие убирает из списка и с диска")
    fun deletingOneFile() = fileTest().run {
        scenario(OpenBrowserFolder())
        step("Choose Delete and change your mind") {
            FileBrowserScreen.row(TRACK_2).more.click()
            ContextSheetScreen.choose(R.string.delete)
            DeleteDialogScreen {
                question.hasText(context.getString(R.string.confirm_delete, TRACK_2))
                cancel.click()
            }
            FileBrowserScreen.row(TRACK_2).isDisplayed()
            assertTrue("Cancel deleted the file", BrowserFixture.file(TRACK_2).exists())
        }
        step("Choose Delete and confirm") {
            FileBrowserScreen.row(TRACK_2).more.click()
            ContextSheetScreen.choose(R.string.delete)
            DeleteDialogScreen.delete.click()
        }
        step("The file is gone from the list and from the storage, the others are not") {
            FileBrowserScreen.assertRows(FOLDER, EMPTY_FOLDER, VIDEO, UNKNOWN_FILE, TRACK_10)
            flakySafely { assertFalse("the file is still on the storage", BrowserFixture.file(TRACK_2).exists()) }
        }
    }

    @Test
    @Story("Удаление")
    @Severity(SeverityLevel.CRITICAL)
    @Description("TC-018.8: Несколько выделенных файлов удаляются вместе, вопрос называет их число, соседние файлы целы")
    fun deletingSeveralFiles() = fileTest().run {
        scenario(OpenBrowserFolder())
        step("Select both tracks and delete them") {
            FileBrowserScreen.row(TRACK_2).longClick()
            FileBrowserScreen.row(TRACK_10).click()
            BrowserSelectionBar {
                assertSelected(2)
                delete.click()
            }
        }
        step("The question counts the files") {
            DeleteDialogScreen {
                question.hasText(context.getString(R.string.confirm_delete_files, "2"))
                delete.click()
            }
        }
        step("Both are gone, the rest of the folder is untouched") {
            FileBrowserScreen.assertRows(FOLDER, EMPTY_FOLDER, VIDEO, UNKNOWN_FILE)
            flakySafely {
                val left = listOf(TRACK_2, TRACK_10).filter { BrowserFixture.file(it).exists() }
                assertTrue("still on the storage: $left", left.isEmpty())
            }
            assertTrue("the video was deleted too", BrowserFixture.file(VIDEO).exists())
            device.screenshots.take("browser_two_deleted")
        }
    }
}
