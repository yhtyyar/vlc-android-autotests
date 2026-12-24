package org.videolan.vlc.kaspresso.tests.settings

import androidx.annotation.StringRes
import androidx.test.ext.junit.rules.ActivityScenarioRule
import io.qameta.allure.kotlin.Description
import io.qameta.allure.kotlin.Epic
import io.qameta.allure.kotlin.Feature
import io.qameta.allure.kotlin.Severity
import io.qameta.allure.kotlin.SeverityLevel
import io.qameta.allure.kotlin.Story
import org.junit.Test
import org.videolan.vlc.R
import org.videolan.vlc.gui.preferences.PreferencesActivity
import org.videolan.vlc.kaspresso.KaspressoUITest
import org.videolan.vlc.kaspresso.scenarios.OpenSettingsSection
import org.videolan.vlc.kaspresso.screens.ConfirmDialogScreen
import org.videolan.vlc.kaspresso.screens.SettingsScreen
import org.videolan.vlc.kaspresso.settings.SettingsSection
import org.videolan.vlc.kaspresso.utils.AppSettingsSnapshot

/**
 * TC-015. Settings that switch other settings off, and the ones that ask first because the user loses data.
 *
 * Upstream covers one such pair (casting and its passthrough); its history test expects a plain toggle and does not
 * know about the confirmation the app shows now.
 */
@Epic("VLC Android")
@Feature("Настройки")
class SettingsDependenciesTest : KaspressoUITest() {

    override val activityRule = ActivityScenarioRule(PreferencesActivity::class.java)

    @Test
    @Story("Зависимые настройки трансляции")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-015.1: Выключенная трансляция делает недоступными все настройки, которые без неё не имеют смысла")
    fun castingOffDisablesItsSettings() = before {
        AppSettingsSnapshot.reset(context, SettingsSection.CASTING)
    }.after {
    }.run {
        val dependants = listOf(
            R.string.casting_audio_only, R.string.casting_passthrough_title, R.string.casting_conversion_quality_title
        )
        scenario(OpenSettingsSection(SettingsSection.CASTING))
        step("Casting is on: its settings are available") { dependants.forEach(::assertRowEnabled) }
        step("Casting off: its settings are not available") {
            SettingsScreen.row(R.string.casting_switch_title).click()
            dependants.forEach(::assertRowDisabled)
        }
        step("Casting on again: they come back") {
            SettingsScreen.row(R.string.casting_switch_title).click()
            dependants.forEach(::assertRowEnabled)
        }
    }

    @Test
    @Story("Отключение истории с подтверждением")
    @Severity(SeverityLevel.CRITICAL)
    @Description("TC-015.2: История выключается только после подтверждения; отмена ничего не меняет")
    fun historyIsSwitchedOffOnlyAfterConfirmation() = run {
        val queues = listOf(R.string.video_resume_playback_title, R.string.audio_resume_playback_title)

        step("Tap Playback history: VLC warns, the setting is still on behind the warning") {
            SettingsScreen.row(R.string.playback_history_title) {
                assertChecked(true)
                click()
            }
            ConfirmDialogScreen.message.hasText(R.string.playback_history_warning)
        }
        step("Cancel: nothing has changed") {
            ConfirmDialogScreen {
                cancel.click()
                message.doesNotExist()
            }
            SettingsScreen.row(R.string.playback_history_title).assertChecked(true)
            queues.forEach(::assertRowEnabled)
        }
        step("Tap again and accept: the history is off and the play queue settings are not available") {
            SettingsScreen.row(R.string.playback_history_title).click()
            ConfirmDialogScreen {
                accept.click()
                message.doesNotExist()
            }
            SettingsScreen.row(R.string.playback_history_title).assertChecked(false)
            queues.forEach(::assertRowDisabled)
        }
        step("On again: no question this time, and both play queue settings are back on") {
            SettingsScreen.row(R.string.playback_history_title).click()
            SettingsScreen.row(R.string.playback_history_title).assertChecked(true)
            queues.forEach { title ->
                assertRowEnabled(title)
                SettingsScreen.row(title).assertChecked(true)
            }
        }
    }

    @Test
    @Story("Настройки фона субтитров")
    @Severity(SeverityLevel.MINOR)
    @Description("TC-015.3: Цвет и прозрачность фона субтитров показаны только при включённом фоне")
    fun subtitleBackgroundShowsItsColourAndOpacity() = before {
        AppSettingsSnapshot.reset(context, SettingsSection.SUBTITLES)
    }.after {
    }.run {
        scenario(OpenSettingsSection(SettingsSection.SUBTITLES))
        // The rows are called "Color" and "Opacity", like those of the text, the shadow and the outline, so there is
        // no title to look for: what tells is that exactly two rows appear and go away again.
        var rows = 0
        step("Background is off by default") {
            SettingsScreen.row(R.string.subtitles_background_title).assertChecked(false)
            rows = SettingsScreen.preferencesList.getSize()
        }
        step("Background on: two more rows, its colour and opacity") {
            SettingsScreen.row(R.string.subtitles_background_title).click()
            SettingsScreen.preferencesList.hasSize(rows + 2)
        }
        step("Background off: they are gone") {
            SettingsScreen.row(R.string.subtitles_background_title).click()
            SettingsScreen.preferencesList.hasSize(rows)
        }
    }

    private fun assertRowEnabled(@StringRes title: Int) = SettingsScreen.row(title).title.isEnabled()

    private fun assertRowDisabled(@StringRes title: Int) = SettingsScreen.row(title).title.isDisabled()
}
