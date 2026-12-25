package org.videolan.vlc.kaspresso.tests.browser

import android.app.Activity
import androidx.test.espresso.Espresso.openActionBarOverflowOrOptionsMenu
import com.kaspersky.kaspresso.testcases.core.testcontext.TestContext
import io.github.kakaocup.kakao.common.views.KView
import io.qameta.allure.kotlin.Description
import io.qameta.allure.kotlin.Epic
import io.qameta.allure.kotlin.Feature
import io.qameta.allure.kotlin.Severity
import io.qameta.allure.kotlin.SeverityLevel
import io.qameta.allure.kotlin.Story
import org.junit.Assert.assertTrue
import org.junit.Test
import org.videolan.vlc.R
import org.videolan.vlc.gui.preferences.PreferencesActivity
import org.videolan.vlc.kaspresso.KaspressoUITest
import org.videolan.vlc.kaspresso.screens.AddPathDialogScreen
import org.videolan.vlc.kaspresso.screens.ContextSheetScreen
import org.videolan.vlc.kaspresso.screens.MediaFoldersScreen
import org.videolan.vlc.kaspresso.screens.SettingsScreen
import org.videolan.vlc.kaspresso.utils.BrowserFixture
import org.videolan.vlc.kaspresso.utils.MediaFoldersFixture
import org.videolan.vlc.kaspresso.utils.TestMediaProvider
import org.videolan.vlc.kaspresso.utils.knownDefect

/**
 * TC-017: the folders the media library scans. From `StorageBrowserFragmentUITest` of VLC, which taps "Add a custom path"
 * and the tick of the storage without looking at what they do; here the path is typed in, and the tick is checked by the
 * media that leave the library and come back.
 */
@Epic("VLC Android")
@Feature("Media library folders")
class MediaFoldersTest : KaspressoUITest() {

    override val startActivity: Class<out Activity>? = PreferencesActivity::class.java

    private val storage get() = context.getString(R.string.internal_memory)

    @Test
    @Story("Folders to scan")
    @Severity(SeverityLevel.CRITICAL)
    @Description("TC-017.1: Without its tick the internal storage and its media leave the library, with the tick they come back")
    fun theTickOfTheInternalStorage() = before {
        MediaFoldersFixture.reset(context)
        TestMediaProvider.ensureAudio(this)
    }.after {
        MediaFoldersFixture.reset(context)
    }.run {
        openMediaFolders()
        step("The internal storage is scanned") { MediaFoldersScreen.folder(storage).assertTicked(true) }

        step("Take the tick off: the library forgets the tracks") {
            MediaFoldersScreen.folder(storage) {
                tick.click()
                assertTicked(false)
            }
            flakySafely(timeoutMs = 30_000) { assertTrue("The library still has tracks", TestMediaProvider.hasNoAudio()) }
            device.screenshots.take("media_folders_storage_is_off")
        }
        step("The files themselves are left alone: tick the storage again, and the tracks are back") {
            MediaFoldersScreen.folder(storage) {
                flakySafely(timeoutMs = 30_000) { tick.isEnabled() }
                tick.click()
                assertTicked(true)
            }
            flakySafely(timeoutMs = 60_000) { assertTrue("The tracks did not come back", TestMediaProvider.hasAudio()) }
        }
    }

    @Test
    @Story("Custom path")
    @Severity(SeverityLevel.NORMAL)
    @Description(
        "TC-017.2: A path that does not exist is refused by name, an existing folder is listed and kept, " +
            "removing it from the list does not delete it"
    )
    fun addingAndRemovingACustomPath() = customPathTest().run {
        val wrongPath = "${BrowserFixture.root}/no such folder"

        openMediaFolders()
        step("Type a path that does not exist") {
            addPath(wrongPath)
            MediaFoldersScreen {
                message.hasText(context.getString(R.string.directorynotfound, wrongPath))
                assertNotListed("no such folder")
            }
        }
        step("Type the path of a folder, with a space after it") {
            addPath("${BrowserFixture.root} ")
            // Not ticked, although the storage it lies in is: the tick stands for an entry of its own in the library.
            MediaFoldersScreen.folder(BrowserFixture.ROOT).assertTicked(false)
            device.screenshots.take("media_folders_custom_path")
        }

        step("Open the screen again") { reopenStartActivity() }
        openMediaFolders()
        step("The folder is still listed; its menu can only take it off the list") {
            MediaFoldersScreen.folder(BrowserFixture.ROOT).more.click()
            ContextSheetScreen {
                assertOptions(R.string.remove_custom_path)
                choose(R.string.remove_custom_path)
            }
            MediaFoldersScreen {
                assertNotListed(BrowserFixture.ROOT)
                folder(storage).isDisplayed()
            }
        }
        step("The folder is still on the device") {
            assertTrue("${BrowserFixture.root} is gone", BrowserFixture.file(BrowserFixture.VIDEO).exists())
        }
    }

    @Test
    @Story("Custom path")
    @Severity(SeverityLevel.MINOR)
    @Description("TC-017.3: A folder can be taken off the list right after it was added, without leaving the screen")
    fun aNewCustomPathHasItsMenuAtOnce() = customPathTest().run {
        openMediaFolders()
        step("Add a folder") {
            addPath(BrowserFixture.root.path)
            MediaFoldersScreen.folder(BrowserFixture.ROOT).isDisplayed()
        }
        step("Its row has the menu") {
            knownDefect("A folder that was just added has no menu") {
                MediaFoldersScreen.folder(BrowserFixture.ROOT).more.isDisplayed()
            }
        }
    }

    private fun customPathTest() = before {
        MediaFoldersFixture.reset(context)
        BrowserFixture.create()
    }.after {
        MediaFoldersFixture.reset(context)
        BrowserFixture.delete()
    }

    private fun TestContext<Unit>.openMediaFolders() = step("Open Settings → Media library folders") {
        SettingsScreen.row(R.string.medialibrary_directories).click()
        MediaFoldersScreen.assertIsOpen()
    }

    private fun addPath(path: String) {
        openActionBarOverflowOrOptionsMenu(context)
        KView { withText(R.string.add_custom_path) }.click()
        AddPathDialogScreen {
            title.hasText(R.string.add_custom_path)
            explanation.hasText(R.string.add_custom_path_description)
            this.path.replaceText(path)
            confirm.click()
        }
    }
}
