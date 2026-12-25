package org.videolan.vlc.kaspresso.tests

import io.qameta.allure.kotlin.Description
import io.qameta.allure.kotlin.Epic
import io.qameta.allure.kotlin.Feature
import io.qameta.allure.kotlin.Severity
import io.qameta.allure.kotlin.SeverityLevel
import io.qameta.allure.kotlin.Story
import org.junit.Test
import org.videolan.vlc.R
import org.videolan.vlc.kaspresso.KaspressoUITest
import org.videolan.vlc.kaspresso.screens.MainScreen
import org.videolan.vlc.kaspresso.utils.TestMediaProvider
import org.videolan.vlc.kaspresso.utils.ensureAppIsOpen

/**
 * TC-005: search in the video library.
 *
 * Typing a word proves the text field works, not the search. What is checked here is the list under it: a query that
 * matches keeps the video, one that does not says so, and closing the search brings the whole library back.
 */
@Epic("VLC Android")
@Feature("Search")
class SearchTest : KaspressoUITest() {

    @Test
    @Story("Search in the video library")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-005: The query filters the video grid, an unknown one shows the empty state, closing restores the grid")
    fun searchFlowOpensAcceptsInputAndCloses() = prepare {
        TestMediaProvider.ensureVideo(this)
    }.run {
        val noMatch = "zzz no such video"

        step("Open the app and the search") {
            ensureAppIsOpen()
            MainScreen.searchButton.click()
        }

        step("Part of the name, in capitals: the video is found") {
            MainScreen {
                searchField.replaceText("SAMPLE_VID")
                videoCard(TestMediaProvider.VIDEO_TITLE).isDisplayed()
            }
        }

        step("A name that does not exist: no videos, and the screen says for what") {
            MainScreen {
                searchField.replaceText(noMatch)
                emptyStateText.hasText(context.getString(R.string.empty_search, noMatch))
            }
        }

        step("Close the search: the library is back") {
            MainScreen {
                // The field keeps the first Back for itself: it gives up the focus and the keyboard. The second one closes it.
                pressBack()
                pressBack()
                searchField.doesNotExist()
                videoCard(TestMediaProvider.VIDEO_TITLE).isDisplayed()
            }
        }
    }
}
