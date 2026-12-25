package org.videolan.vlc.kaspresso.tests.settings

import androidx.annotation.StringRes
import com.kaspersky.kaspresso.testcases.core.testcontext.TestContext
import io.qameta.allure.kotlin.Description
import io.qameta.allure.kotlin.Epic
import io.qameta.allure.kotlin.Feature
import io.qameta.allure.kotlin.Severity
import io.qameta.allure.kotlin.SeverityLevel
import io.qameta.allure.kotlin.Story
import org.junit.Assert.assertEquals
import org.junit.Test
import org.videolan.tools.Settings
import org.videolan.vlc.R
import org.videolan.vlc.kaspresso.KaspressoUITest
import org.videolan.vlc.kaspresso.scenarios.OpenDisplaySettings
import org.videolan.vlc.kaspresso.screens.DisplaySettingsScreen
import org.videolan.vlc.kaspresso.screens.MainScreen
import org.videolan.vlc.kaspresso.utils.AppSettingsSnapshot
import org.videolan.vlc.kaspresso.utils.TestMediaProvider
import org.videolan.vlc.kaspresso.utils.ensureAppIsOpen

/**
 * TC-024: the display settings of the Video tab. `PreferencesUIUITest` of VLC looks for the grouping in the settings, where
 * it was before, and fails there.
 */
@Epic("VLC Android")
@Feature("Settings")
class VideoDisplaySettingsTest : KaspressoUITest() {

    @Test
    @Story("Grouping of the videos")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-024.1: The Video tab shows folders or single videos as chosen, at once, and the choice is kept")
    fun groupingOfTheVideos() = before {
        TestMediaProvider.ensureVideo(this)
        AppSettingsSnapshot.reset(context, GROUPING)
    }.after {
    }.run {
        step("Open the Video tab") {
            ensureAppIsOpen()
            MainScreen {
                videoTab.click()
                videoGridList.isVisible()
            }
        }
        group(R.string.video_min_group_length_folder, stored = "0")
        step("The folder is in the list, the video in it is not") {
            MainScreen {
                assertVideoCardIsListed(TestMediaProvider.SUBDIR)
                videoCard(TestMediaProvider.VIDEO_TITLE).doesNotExist()
            }
        }
        group(R.string.video_min_group_length_disable, stored = "-1")
        step("The video is in the list, the folder is not") {
            MainScreen {
                assertVideoCardIsListed(TestMediaProvider.VIDEO_TITLE)
                videoCard(TestMediaProvider.SUBDIR).doesNotExist()
            }
        }
        step("Open the display settings again: the last choice is there") {
            scenario(OpenDisplaySettings(R.string.sortby_name))
            DisplaySettingsScreen.assertVideosAreGrouped(R.string.video_min_group_length_disable)
        }
    }

    private fun TestContext<Unit>.group(@StringRes how: Int, stored: String) =
        step("Choose \"${context.getString(how)}\" in the display settings") {
            scenario(OpenDisplaySettings(R.string.sortby_name))
            DisplaySettingsScreen.groupVideos(how)
            flakySafely { assertEquals(stored, Settings.getInstance(context).getString(GROUPING, null)) }
        }

    private companion object {
        const val GROUPING = "video_min_group_length"
    }
}
