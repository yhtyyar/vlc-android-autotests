package org.videolan.vlc.kaspresso.tests.settings

import androidx.test.ext.junit.rules.ActivityScenarioRule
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
import org.videolan.vlc.gui.preferences.PreferencesActivity
import org.videolan.vlc.kaspresso.KaspressoUITest
import org.videolan.vlc.kaspresso.scenarios.OpenSettingsSection
import org.videolan.vlc.kaspresso.screens.ChoiceDialogScreen
import org.videolan.vlc.kaspresso.screens.SettingsScreen
import org.videolan.vlc.kaspresso.settings.Choice
import org.videolan.vlc.kaspresso.settings.SettingsSection
import org.videolan.vlc.kaspresso.utils.AppSettingsSnapshot
import org.videolan.vlc.kaspresso.utils.stepForEach

/**
 * TC-014. Every single-choice setting: each option can be picked, is stored, and is the selected one when the
 * dialog is opened again.
 *
 * Replaces the `checkModeChanged` tests of upstream's Preferences*UITest. Those list a part of the options by hand
 * (three of the five screen orientations; one map even misses a value its own test asks for) and never reopen the
 * dialog after the last choice. Here the options are the arrays of the app, all of them, and the count is checked,
 * because entries and values that differ in length make the app store the wrong value or crash.
 */
@Epic("VLC Android")
@Feature("Настройки")
class SettingsChoicesTest : KaspressoUITest() {

    override val activityRule = ActivityScenarioRule(PreferencesActivity::class.java)

    @Test
    @Story("Списки выбора главного экрана настроек")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-014.1: PiP, аппаратное ускорение, ориентация: каждый вариант выбирается и сохраняется")
    fun mainScreenChoicesAreSaved() = everyChoiceIsSaved(SettingsSection.MAIN)

    @Test
    @Story("Списки выбора экрана Interface")
    @Severity(SeverityLevel.MINOR)
    @Description("TC-014.2: Обрезка длинных названий: каждый вариант выбирается и сохраняется")
    fun interfaceChoicesAreSaved() = everyChoiceIsSaved(SettingsSection.INTERFACE)

    @Test
    @Story("Списки выбора экрана Subtitles")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-014.3: Размер и кодировка субтитров: каждый вариант выбирается и сохраняется")
    fun subtitlesChoicesAreSaved() = everyChoiceIsSaved(SettingsSection.SUBTITLES)

    @Test
    @Story("Списки выбора экрана Audio")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-014.4: Возобновление аудио: каждый вариант выбирается и сохраняется")
    fun audioChoicesAreSaved() = everyChoiceIsSaved(SettingsSection.AUDIO)

    @Test
    @Story("Списки выбора экрана Casting")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-014.5: Качество трансляции: каждый вариант выбирается и сохраняется")
    fun castingChoicesAreSaved() = everyChoiceIsSaved(SettingsSection.CASTING)

    private fun everyChoiceIsSaved(section: SettingsSection) = before {
        AppSettingsSnapshot.reset(context, section)
        activityRule.scenario.recreate()
    }.after {
    }.run {
        scenario(OpenSettingsSection(section))
        stepForEach(section.choices, { "Every option of ${it.key}" }) { everyOptionIsSaved(it) }
    }

    private fun TestContext<*>.everyOptionIsSaved(choice: Choice) {
        val names = context.resources.getStringArray(choice.entries)
        val values = context.resources.getStringArray(choice.values)
        assertEquals("options and values of ${choice.key}", names.size, values.size)

        var selected = values.indexOf(choice.default)
        // The default goes last, so the setting ends where it started and every option is really a change.
        val order = values.indices.filter { it != selected } + selected
        for (option in order) {
            SettingsScreen.row(choice.title).click()
            ChoiceDialogScreen {
                assertOptionCount(names.size)
                assertSelected(selected, names[selected])
                choose(option)
                assertClosed()
            }
            flakySafely {
                assertEquals(
                    "stored value of ${choice.key} after \"${names[option]}\"",
                    values[option], Settings.getInstance(context).getString(choice.key, null)
                )
            }
            selected = option
        }
        SettingsScreen.row(choice.title).click()
        ChoiceDialogScreen {
            assertSelected(selected, names[selected])
            pressBack()
            assertClosed()
        }
    }
}
