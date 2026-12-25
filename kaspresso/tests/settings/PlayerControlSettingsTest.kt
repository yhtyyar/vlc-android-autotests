package org.videolan.vlc.kaspresso.tests.settings

import com.kaspersky.kaspresso.testcases.core.testcontext.TestContext
import io.qameta.allure.kotlin.Description
import io.qameta.allure.kotlin.Epic
import io.qameta.allure.kotlin.Feature
import io.qameta.allure.kotlin.Severity
import io.qameta.allure.kotlin.SeverityLevel
import io.qameta.allure.kotlin.Story
import org.junit.Test
import org.videolan.tools.Settings
import org.videolan.tools.VIDEO_HUD_TIMEOUT
import org.videolan.tools.putSingle
import org.videolan.vlc.R
import org.videolan.vlc.kaspresso.KaspressoUITest
import org.videolan.vlc.kaspresso.scenarios.EveryChoiceIsSaved
import org.videolan.vlc.kaspresso.scenarios.EveryToggleIsSaved
import org.videolan.vlc.kaspresso.scenarios.PlayAudioTrack
import org.videolan.vlc.kaspresso.scenarios.PlayVideo
import org.videolan.vlc.kaspresso.scenarios.ShowVideoControls
import org.videolan.vlc.kaspresso.screens.PlayerControlSettingsScreen
import org.videolan.vlc.kaspresso.screens.PlayerOptionsScreen
import org.videolan.vlc.kaspresso.settings.SettingsSection
import org.videolan.vlc.kaspresso.utils.AppSettingsSnapshot
import org.videolan.vlc.kaspresso.utils.PlaybackProbe
import org.videolan.vlc.kaspresso.utils.TestMediaProvider
import org.videolan.vlc.kaspresso.utils.awaitPlayback

/**
 * TC-023: the settings that only a player leads to, its menu → Control settings. `PreferencesVideoUITest` of VLC looks for
 * some of them on the Video screen of the settings, where they were before, and fails there.
 */
@Epic("VLC Android")
@Feature("Settings")
class PlayerControlSettingsTest : KaspressoUITest() {

    @Test
    @Story("Control settings of the audio player")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-023.1: Every checkbox: the default, a tap, the value is kept after the sheet was closed")
    fun audioPlayerSettingsAreSaved() = before {
        TestMediaProvider.ensureAudio(this)
        PlaybackProbe.reset()
        AppSettingsSnapshot.reset(context, SettingsSection.AUDIO_PLAYER)
    }.after {
        PlaybackProbe.reset()
    }.run {
        scenario(PlayAudioTrack("sample_audio.mp3"))
        pausePlayer()
        openFromAudioPlayer()
        scenario(EveryToggleIsSaved(SettingsSection.AUDIO_PLAYER) {
            closeControlSettings()
            openFromAudioPlayer()
        })
    }

    @Test
    @Story("Control settings of the video player")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-023.2: Every checkbox and every option of every list are kept after the sheet was closed")
    fun videoPlayerSettingsAreSaved() = before {
        TestMediaProvider.ensureVideo(this)
        PlaybackProbe.reset()
        AppSettingsSnapshot.reset(context, SettingsSection.VIDEO_PLAYER)
        // The controls stay on the screen, see VideoPlaybackTest.
        Settings.getInstance(context).putSingle(VIDEO_HUD_TIMEOUT, -1)
        Settings.videoHudDelay = -1
    }.after {
        PlaybackProbe.reset()
    }.run {
        scenario(PlayVideo("sample_video"))
        pausePlayer()
        openFromVideoPlayer()
        scenario(EveryToggleIsSaved(SettingsSection.VIDEO_PLAYER) {
            closeControlSettings()
            openFromVideoPlayer()
        })
        scenario(EveryChoiceIsSaved(SettingsSection.VIDEO_PLAYER))
    }

    /** The settings do not depend on it, and a player that stands still does not redraw the screen under the sheet. */
    private fun TestContext<Unit>.pausePlayer() = step("Pause") {
        PlaybackProbe.pause()
        awaitPlayback("the player is paused") { !it.playing }
    }

    private fun TestContext<Unit>.openFromAudioPlayer() = step("Open Control settings from the menu of the audio player") {
        PlayerOptionsScreen.openInAudioPlayer.click()
        chooseControlSettings()
    }

    private fun TestContext<Unit>.openFromVideoPlayer() {
        scenario(ShowVideoControls())
        step("Open Control settings from the menu of the video player") {
            PlayerOptionsScreen.openInVideoPlayer.click()
            chooseControlSettings()
        }
    }

    private fun chooseControlSettings() {
        PlayerOptionsScreen.choose(R.string.control_setting)
        PlayerControlSettingsScreen.title.hasText(R.string.controls_setting)
    }

    private fun TestContext<Unit>.closeControlSettings() = step("Close Control settings") {
        PlayerControlSettingsScreen {
            pressBack()
            title.doesNotExist()
        }
    }
}
