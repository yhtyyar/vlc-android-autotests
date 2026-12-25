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
import org.videolan.vlc.kaspresso.scenarios.EveryChoiceIsSaved
import org.videolan.vlc.kaspresso.scenarios.OpenSettingsSection
import org.videolan.vlc.kaspresso.settings.SettingsSection
import org.videolan.vlc.kaspresso.utils.AppSettingsSnapshot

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
@Feature("Settings")
class SettingsChoicesTest : KaspressoUITest() {

    override val startActivity: Class<out Activity>? = PreferencesActivity::class.java

    @Test
    @Story("Lists of the main screen")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-014.1: Background mode, hardware acceleration, orientation: every option can be picked and is kept")
    fun mainScreenChoicesAreSaved() = everyChoiceIsSaved(SettingsSection.MAIN)

    @Test
    @Story("Lists of the Interface screen")
    @Severity(SeverityLevel.MINOR)
    @Description("TC-014.2: Ellipsis of long titles: every option can be picked and is kept")
    fun interfaceChoicesAreSaved() = everyChoiceIsSaved(SettingsSection.INTERFACE)

    @Test
    @Story("Lists of the Subtitles screen")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-014.3: Size and encoding of subtitles: every option can be picked and is kept")
    fun subtitlesChoicesAreSaved() = everyChoiceIsSaved(SettingsSection.SUBTITLES)

    @Test
    @Story("Lists of the Audio screen")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-014.4: Resuming of audio: every option can be picked and is kept")
    fun audioChoicesAreSaved() = everyChoiceIsSaved(SettingsSection.AUDIO)

    @Test
    @Story("Lists of the Casting screen")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-014.5: Conversion quality of casting: every option can be picked and is kept")
    fun castingChoicesAreSaved() = everyChoiceIsSaved(SettingsSection.CASTING)

    @Test
    @Story("Lists of the Video screen")
    @Severity(SeverityLevel.MINOR)
    @Description("TC-014.6: Preferred resolution of streams: every option can be picked and is kept")
    fun videoChoicesAreSaved() = everyChoiceIsSaved(SettingsSection.VIDEO)

    @Test
    @Story("Lists of the Advanced screen")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-014.7: OpenGL, audio output, deblocking: every option can be picked and is kept")
    fun advancedChoicesAreSaved() = everyChoiceIsSaved(SettingsSection.ADVANCED)

    private fun everyChoiceIsSaved(section: SettingsSection) = prepare {
        AppSettingsSnapshot.reset(context, section)
        reopenStartActivity()
    }.run {
        scenario(OpenSettingsSection(section))
        scenario(EveryChoiceIsSaved(section))
    }
}
