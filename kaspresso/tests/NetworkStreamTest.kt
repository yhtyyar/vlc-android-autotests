package org.videolan.vlc.kaspresso.tests

import io.qameta.allure.kotlin.Description
import io.qameta.allure.kotlin.Epic
import io.qameta.allure.kotlin.Feature
import io.qameta.allure.kotlin.Severity
import io.qameta.allure.kotlin.SeverityLevel
import io.qameta.allure.kotlin.Story
import org.junit.Test
import org.videolan.vlc.kaspresso.KaspressoUITest
import org.videolan.vlc.kaspresso.screens.MainScreen
import org.videolan.vlc.kaspresso.screens.MoreScreen
import org.videolan.vlc.kaspresso.screens.NetworkStreamScreen
import org.videolan.vlc.kaspresso.utils.ensureAppIsOpen

/** TC-009: the screen for opening a stream by its address. Playing one: TC-011. */
@Epic("VLC Android")
@Feature("Network streams")
class NetworkStreamTest : KaspressoUITest() {

    @Test
    @Story("Address of a stream")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-009: The address field takes a url and can be cleared; Back returns to More")
    fun networkStreamScreenAcceptsUrlInput() = run {
        val url = "rtsp://test.example/stream"

        step("Open More, then Streams") {
            ensureAppIsOpen()
            MainScreen.moreTab.click()
            MoreScreen.streamsActionButton.click()
            NetworkStreamScreen {
                urlInputLayout.isDisplayed()
                playButton.isDisplayed()
            }
        }

        step("Type an address") {
            // The field can already hold an address, taken from the history or the clipboard, and typing appends to it.
            NetworkStreamScreen.urlInputLayout.edit {
                clearText()
                typeText(url)
                hasText(url)
            }
        }

        step("Clear it") {
            NetworkStreamScreen.urlInputLayout.edit {
                clearText()
                hasEmptyText()
            }
        }

        step("Back returns to More") {
            // The first Back only takes the keyboard, so it is closed first.
            NetworkStreamScreen {
                closeSoftKeyboard()
                pressBack()
            }
            MoreScreen.settingsButton.isDisplayed()
        }
    }
}
