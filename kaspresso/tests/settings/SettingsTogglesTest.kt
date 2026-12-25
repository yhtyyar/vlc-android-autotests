package org.videolan.vlc.kaspresso.tests.settings

import android.app.Activity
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
import org.videolan.vlc.kaspresso.utils.setDrawingOverApps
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
@Feature("Settings")
class SettingsTogglesTest : KaspressoUITest() {

    override val startActivity: Class<out Activity>? = PreferencesActivity::class.java

    @Test
    @Story("Checkboxes of the main screen")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-013.1: Every checkbox: the default, a tap, the value is kept after leaving the settings")
    fun mainScreenTogglesAreSaved() = everyToggleIsSaved(SettingsSection.MAIN)

    @Test
    @Story("Checkboxes of the Interface screen")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-013.2: Every checkbox: the default, a tap, the value is kept after leaving the settings")
    fun interfaceTogglesAreSaved() = everyToggleIsSaved(SettingsSection.INTERFACE)

    @Test
    @Story("Checkboxes of the Video screen")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-013.3: Every checkbox: the default, a tap, the value is kept after leaving the settings")
    fun videoTogglesAreSaved() = everyToggleIsSaved(SettingsSection.VIDEO)

    @Test
    @Story("Checkboxes of the Subtitles screen")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-013.4: Every checkbox: the default, a tap, the value is kept after leaving the settings")
    fun subtitlesTogglesAreSaved() = everyToggleIsSaved(SettingsSection.SUBTITLES)

    @Test
    @Story("Checkboxes of the Audio screen")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-013.5: Every checkbox: the default, a tap, the value is kept after leaving the settings")
    fun audioTogglesAreSaved() = everyToggleIsSaved(SettingsSection.AUDIO)

    @Test
    @Story("Checkboxes of the Casting screen")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-013.6: Every checkbox: the default, a tap, the value is kept after leaving the settings")
    fun castingTogglesAreSaved() = everyToggleIsSaved(SettingsSection.CASTING)

    /**
     * "Use custom picture-in-picture popup" opens the system settings when VLC may not draw over other apps, so the
     * permission is given for the time of the test. The other settings do not look at it.
     */
    private fun everyToggleIsSaved(section: SettingsSection) = before {
        setDrawingOverApps(allowed = true)
        AppSettingsSnapshot.reset(context, section)
        // The first screen is already open with the old values.
        reopenStartActivity()
    }.after {
        setDrawingOverApps(allowed = false)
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
            reopenStartActivity()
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

    /** Read with the opposite value as the default: a key that was never written must not pass for the right value. */
    private fun assertStored(toggle: Toggle, expected: Boolean) = assertEquals(
        "stored value of ${toggle.key}", expected, Settings.getInstance(context).getBoolean(toggle.key, !expected)
    )
}
