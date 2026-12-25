package org.videolan.vlc.kaspresso.tests.settings

import android.app.Activity
import io.qameta.allure.kotlin.Description
import io.qameta.allure.kotlin.Epic
import io.qameta.allure.kotlin.Feature
import io.qameta.allure.kotlin.Severity
import io.qameta.allure.kotlin.SeverityLevel
import io.qameta.allure.kotlin.Story
import org.junit.Test
import org.videolan.vlc.gui.preferences.PreferencesActivity
import org.videolan.vlc.kaspresso.KaspressoUITest
import org.videolan.vlc.kaspresso.scenarios.EveryToggleIsSaved
import org.videolan.vlc.kaspresso.scenarios.OpenSettingsSection
import org.videolan.vlc.kaspresso.settings.SettingsSection
import org.videolan.vlc.kaspresso.utils.AppSettingsSnapshot
import org.videolan.vlc.kaspresso.utils.setDrawingOverApps

/**
 * TC-013. Every checkbox of the settings, one test per screen; those of the players are in PlayerControlSettingsTest.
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

    @Test
    @Story("Checkboxes of the Advanced screen")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-013.7: Every checkbox: the default, a tap, the value is kept after leaving the settings")
    fun advancedTogglesAreSaved() = everyToggleIsSaved(SettingsSection.ADVANCED)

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
        scenario(EveryToggleIsSaved(section) {
            step("Leave the settings and come back") { reopenStartActivity() }
            scenario(OpenSettingsSection(section))
        })
    }
}
