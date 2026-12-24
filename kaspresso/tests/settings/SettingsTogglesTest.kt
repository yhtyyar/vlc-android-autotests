package org.videolan.vlc.kaspresso.tests.settings

import androidx.test.ext.junit.rules.ActivityScenarioRule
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
import org.videolan.vlc.kaspresso.screens.SettingsScreen
import org.videolan.vlc.kaspresso.settings.SettingsSection
import org.videolan.vlc.kaspresso.settings.Toggle
import org.videolan.vlc.kaspresso.utils.AppSettingsSnapshot
import org.videolan.vlc.kaspresso.utils.stepForEach

/**
 * TC-013. Every checkbox of the settings, one test per screen.
 *
 * Replaces the 30-odd `check...Setting` toggle tests of upstream's Preferences*UITest. What is different:
 *  - they compare SharedPreferences before and after a click; here the checkbox on the screen is checked as well,
 *    and once more after the screen was closed and opened again, which is what "saved" means to a user;
 *  - they accept whatever value was there first; here the value of a fresh install is asserted;
 *  - they leave the setting changed for the next test; KaspressoUITest puts it back.
 */
@Epic("VLC Android")
@Feature("Настройки")
class SettingsTogglesTest : KaspressoUITest() {

    override val activityRule = ActivityScenarioRule(PreferencesActivity::class.java)

    @Test
    @Story("Переключатели главного экрана настроек")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-013.1: Каждый переключатель: значение по умолчанию, нажатие, сохранение после выхода с экрана")
    fun mainScreenTogglesAreSaved() = everyToggleIsSaved(SettingsSection.MAIN)

    @Test
    @Story("Переключатели экрана Interface")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-013.2: Каждый переключатель: значение по умолчанию, нажатие, сохранение после выхода с экрана")
    fun interfaceTogglesAreSaved() = everyToggleIsSaved(SettingsSection.INTERFACE)

    @Test
    @Story("Переключатели экрана Video")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-013.3: Каждый переключатель: значение по умолчанию, нажатие, сохранение после выхода с экрана")
    fun videoTogglesAreSaved() = everyToggleIsSaved(SettingsSection.VIDEO)

    @Test
    @Story("Переключатели экрана Subtitles")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-013.4: Каждый переключатель: значение по умолчанию, нажатие, сохранение после выхода с экрана")
    fun subtitlesTogglesAreSaved() = everyToggleIsSaved(SettingsSection.SUBTITLES)

    @Test
    @Story("Переключатели экрана Audio")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-013.5: Каждый переключатель: значение по умолчанию, нажатие, сохранение после выхода с экрана")
    fun audioTogglesAreSaved() = everyToggleIsSaved(SettingsSection.AUDIO)

    @Test
    @Story("Переключатели экрана Casting")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-013.6: Каждый переключатель: значение по умолчанию, нажатие, сохранение после выхода с экрана")
    fun castingTogglesAreSaved() = everyToggleIsSaved(SettingsSection.CASTING)

    private fun everyToggleIsSaved(section: SettingsSection) = before {
        AppSettingsSnapshot.reset(context, section)
        // The first screen is already open with the old values.
        activityRule.scenario.recreate()
    }.after {
    }.run {
        scenario(OpenSettingsSection(section))

        stepForEach(section.toggles, { "Default of ${it.key} is ${it.default}, a tap changes it" }) { toggle ->
            SettingsScreen.row(toggle.title) {
                assertChecked(toggle.default)
                click()
                assertChecked(!toggle.default)
            }
            flakySafely { assertStored(toggle, !toggle.default) }
        }

        step("Leave the settings and come back") {
            activityRule.scenario.recreate()
            if (section.row != null) SettingsScreen.pressBack()
        }
        scenario(OpenSettingsSection(section))

        // From the last to the first: a parent that is off disables its dependants, so it has to go back on first.
        stepForEach(section.toggles.reversed(), { "${it.key} is still ${!it.default}, a second tap restores it" }) { toggle ->
            SettingsScreen.row(toggle.title) {
                assertChecked(!toggle.default)
                click()
                assertChecked(toggle.default)
            }
            flakySafely { assertStored(toggle, toggle.default) }
        }
    }

    private fun assertStored(toggle: Toggle, expected: Boolean) = assertEquals(
        "stored value of ${toggle.key}", expected, Settings.getInstance(context).getBoolean(toggle.key, toggle.default)
    )
}
