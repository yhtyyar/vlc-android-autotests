package org.videolan.vlc.kaspresso.tests

import io.github.kakaocup.kakao.common.views.KView
import io.qameta.allure.kotlin.Description
import io.qameta.allure.kotlin.Epic
import io.qameta.allure.kotlin.Feature
import io.qameta.allure.kotlin.Severity
import io.qameta.allure.kotlin.SeverityLevel
import io.qameta.allure.kotlin.Story
import org.junit.Test
import org.videolan.vlc.kaspresso.KaspressoUITest
import org.videolan.vlc.kaspresso.screens.MainBrowserScreen
import org.videolan.vlc.kaspresso.screens.MainScreen
import org.videolan.vlc.kaspresso.screens.MoreScreen
import org.videolan.vlc.kaspresso.screens.PlaylistsScreen
import org.videolan.vlc.kaspresso.suites.Smoke
import org.videolan.vlc.kaspresso.utils.TestMediaProvider
import org.videolan.vlc.kaspresso.utils.ensureAppIsOpen
import org.videolan.vlc.kaspresso.utils.stepForEach

/**
 * TC-002: every tab of the main screen opens its own content.
 *
 * All tabs draw into the same container, so "the container is visible" is true on any of them. Each tab is checked by
 * something only it has, and by the selection of its item in the navigation bar.
 */
@Epic("VLC Android")
@Feature("Navigation")
class NavigationTest : KaspressoUITest() {

    private class Tab(val name: String, val item: KView, val assertContent: () -> Unit)

    @Test
    @Story("Tabs of the main screen")
    @Severity(SeverityLevel.BLOCKER)
    @Description("TC-002: Each tab is selected by a tap and shows its own content, the way back to Video included")
    @Smoke
    fun switchingBetweenAllTabsWorksSmoothly() = prepare {
        // With an empty library VLC hides the video grid and the audio lists.
        TestMediaProvider.ensureVideo(this)
        TestMediaProvider.ensureAudio(this)
    }.run {
        val tabs = with(MainScreen) {
            val video = Tab("Video", videoTab) { videoGridList.isDisplayed() }
            listOf(
                Tab("Audio", audioTab) { tracksSubTab.isDisplayed() },
                Tab("Browse", directoriesTab) {
                    MainBrowserScreen {
                        favoritesEntry.isVisible()
                        localEntry.isDisplayed()
                    }
                },
                Tab("Playlists", playlistsTab) { PlaylistsScreen.assertIsOpen() },
                Tab("More", moreTab) {
                    MoreScreen {
                        settingsButton.isDisplayed()
                        aboutButton.isDisplayed()
                    }
                },
                video,
            )
        }

        step("Open the app on the Video tab") { ensureAppIsOpen() }

        stepForEach(tabs, { "${it.name}: selected, and shows its content" }) { tab ->
            tab.item {
                isNotSelected()
                click()
                isSelected()
            }
            tab.assertContent()
        }
    }
}
