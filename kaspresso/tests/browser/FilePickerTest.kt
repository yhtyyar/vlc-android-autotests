package org.videolan.vlc.kaspresso.tests.browser

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ActivityScenario
import com.kaspersky.kaspresso.testcases.core.testcontext.TestContext
import io.qameta.allure.kotlin.Description
import io.qameta.allure.kotlin.Epic
import io.qameta.allure.kotlin.Feature
import io.qameta.allure.kotlin.Severity
import io.qameta.allure.kotlin.SeverityLevel
import io.qameta.allure.kotlin.Story
import org.junit.Assert.assertEquals
import org.junit.Test
import org.videolan.vlc.R
import org.videolan.vlc.gui.browser.EXTRA_MRL
import org.videolan.vlc.gui.browser.FilePickerActivity
import org.videolan.vlc.kaspresso.KaspressoUITest
import org.videolan.vlc.kaspresso.screens.FileBrowserScreen
import org.videolan.vlc.kaspresso.utils.BrowserFixture
import org.videolan.vlc.kaspresso.utils.BrowserFixture.EMPTY_FOLDER
import org.videolan.vlc.kaspresso.utils.BrowserFixture.FOLDER
import org.videolan.vlc.kaspresso.utils.BrowserFixture.PARENT
import org.videolan.vlc.kaspresso.utils.BrowserFixture.ROOT
import org.videolan.vlc.kaspresso.utils.BrowserFixture.SUBTITLES
import org.videolan.vlc.kaspresso.utils.BrowserFixture.UNKNOWN_FILE
import org.videolan.vlc.kaspresso.utils.knownDefect
import org.videolan.vlc.kaspresso.utils.pressSystemBack

/**
 * TC-021: the window the player picks a subtitle file with. `FilePickerFragmentUITest` of VLC opens two folders and counts
 * three rows in the second one; here the result the player gets back is checked, as well as what is offered.
 *
 * The files are listed without their extensions here, unlike in the browser. A `.txt` file is offered as well: there are
 * subtitle formats that use it, and VLC goes by the extension.
 */
@Epic("VLC Android")
@Feature("File picker")
class FilePickerTest : KaspressoUITest() {

    /** Opened for a result, as the player does it, see [pickerTest]. */
    override val startActivity: Class<out Activity>? = null

    private lateinit var picker: ActivityScenario<FilePickerActivity>

    private val storage get() = context.getString(R.string.internal_memory)

    private val subtitlesRow = SUBTITLES.substringBeforeLast('.')
    private val textRow = UNKNOWN_FILE.substringBeforeLast('.')

    private fun pickerTest() = before {
        BrowserFixture.create()
        BrowserFixture.addSubtitles()
        BrowserFixture.resetDisplaySettings(context, showHidden = false)
        picker = ActivityScenario.launchActivityForResult(Intent(context, FilePickerActivity::class.java))
    }.after {
        picker.close()
        BrowserFixture.delete()
    }

    @Test
    @Story("Subtitles from a file")
    @Severity(SeverityLevel.CRITICAL)
    @Description("TC-021.1: Only folders and subtitles are offered, and the player gets the file that was tapped")
    fun pickingAFile() = pickerTest().run {
        openFolder()
        step("The video and the tracks are not offered") {
            FileBrowserScreen.assertRows(FOLDER, EMPTY_FOLDER, subtitlesRow, textRow)
            device.screenshots.take("picker_folders_and_subtitles")
        }
        step("Tap the subtitles: the window closes and returns the file") {
            FileBrowserScreen.row(subtitlesRow).click()
            val result = picker.result
            assertEquals(Activity.RESULT_OK, result.resultCode)
            assertEquals(
                Uri.fromFile(BrowserFixture.file(SUBTITLES)).toString(),
                result.resultData.getStringExtra(EXTRA_MRL)
            )
        }
    }

    @Test
    @Story("Subtitles from a file")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-021.2: Back goes from a folder without subtitles up to the storage and then closes without a result")
    fun leavingWithoutAFile() = pickerTest().run {
        openFolder()
        openFolderWithoutSubtitles()
        listOf(subtitlesRow, ROOT, PARENT).forEach { row ->
            step("Back: one level up, where \"$row\" is") {
                pressSystemBack()
                FileBrowserScreen.row(row).isDisplayed()
            }
        }
        step("Back out of the storage and once more: the window closes, nothing is picked") {
            // What is shown in between is the matter of the next test.
            repeat(2) { pressSystemBack() }
            assertEquals(Activity.RESULT_CANCELED, picker.result.resultCode)
        }
    }

    @Test
    @Story("Subtitles from a file")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-021.4: Back out of a storage shows the storages again")
    fun backFromAStorageShowsTheStorages() = pickerTest().run {
        step("Open the internal storage") {
            FileBrowserScreen.row(storage).click()
            FileBrowserScreen.row(PARENT).isDisplayed()
        }
        step("Back shows the storages") {
            pressSystemBack()
            device.screenshots.take("picker_back_from_storage")
            knownDefect("The subtitle picker does not go back to the storages") {
                FileBrowserScreen.row(storage).isDisplayed()
            }
        }
    }

    @Test
    @Story("Subtitles from a file")
    @Severity(SeverityLevel.MINOR)
    @Description("TC-021.3: A folder without subtitles says that there are no subtitles in it")
    fun aFolderWithoutSubtitlesSaysSo() = pickerTest().run {
        openFolder()
        openFolderWithoutSubtitles()
        step("The text is about subtitles") {
            knownDefect("The subtitle picker says that there are no media files") {
                FileBrowserScreen.emptyText.hasText(R.string.no_subs_found)
            }
        }
    }

    private fun TestContext<Unit>.openFolderWithoutSubtitles() = step("There is only a track in \"$FOLDER\"") {
        FileBrowserScreen.row(FOLDER).click()
        FileBrowserScreen.emptyText.isDisplayed()
        device.screenshots.take("picker_no_subtitles")
    }

    private fun TestContext<Unit>.openFolder() = step("Go to the folder with the subtitles") {
        listOf(storage, PARENT, ROOT).forEach { FileBrowserScreen.row(it).click() }
    }
}
