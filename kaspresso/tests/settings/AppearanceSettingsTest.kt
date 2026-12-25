package org.videolan.vlc.kaspresso.tests.settings

import android.app.Activity
import com.kaspersky.kaspresso.testcases.core.testcontext.TestContext
import io.qameta.allure.kotlin.Description
import io.qameta.allure.kotlin.Epic
import io.qameta.allure.kotlin.Feature
import io.qameta.allure.kotlin.Severity
import io.qameta.allure.kotlin.SeverityLevel
import io.qameta.allure.kotlin.Story
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test
import org.videolan.tools.LocaleUtils
import org.videolan.tools.Settings
import org.videolan.vlc.BuildConfig
import org.videolan.vlc.R
import org.videolan.vlc.gui.preferences.PreferencesActivity
import org.videolan.vlc.kaspresso.KaspressoUITest
import org.videolan.vlc.kaspresso.matchers.hasLightText
import org.videolan.vlc.kaspresso.scenarios.OpenSettingsSection
import org.videolan.vlc.kaspresso.screens.ChoiceDialogScreen
import org.videolan.vlc.kaspresso.screens.RestartDialogScreen
import org.videolan.vlc.kaspresso.screens.SettingsScreen
import org.videolan.vlc.kaspresso.settings.SettingsSection
import org.videolan.vlc.kaspresso.utils.AppLanguage
import org.videolan.vlc.kaspresso.utils.AppSettingsSnapshot
import org.videolan.vlc.kaspresso.utils.inLanguage
import org.videolan.vlc.kaspresso.utils.setSystemDarkTheme

/**
 * TC-016.1 and TC-016.2: the theme and the language, the two choices that ask for a restart.
 *
 * Replaces four `checkDayNightSetting_*` tests of upstream's PreferencesUIUITest and its `checkLocaleSetting`. They
 * compare the stored value and stop there: one of the four picks the option that is already chosen, another asks for
 * a mode Android has not offered since version 10. Here the screen is opened again and has to be dark, or in Russian.
 */
@Epic("VLC Android")
@Feature("Settings")
class AppearanceSettingsTest : KaspressoUITest() {

    override val startActivity: Class<out Activity>? = PreferencesActivity::class.java

    private val language by lazy { AppLanguage(context) }

    @Test
    @Story("Theme")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-016.1: Dark and light hold whatever the theme of the system is; \"Follow system mode\" follows it")
    fun everyThemeIsAppliedAndKept() = before {
        AppSettingsSnapshot.reset(context, THEME)
        reopenStartActivity()
    }.after {
        setSystemDarkTheme(on = false)
    }.run {
        chooseTheme(DARK)
        settingsAreDrawn(dark = true, systemIsDark = false)

        chooseTheme(LIGHT)
        settingsAreDrawn(dark = false, systemIsDark = true)

        chooseTheme(AS_THE_SYSTEM)
        settingsAreDrawn(dark = true, systemIsDark = true)
        settingsAreDrawn(dark = false, systemIsDark = false)

        scenario(OpenSettingsSection(SettingsSection.INTERFACE))
        step("The last choice is the selected one") {
            SettingsScreen.row(R.string.daynight_title).click()
            ChoiceDialogScreen {
                assertSelected(0, themeName(AS_THE_SYSTEM))
                pressBack()
                assertClosed()
            }
        }
    }

    @Test
    @Story("Language")
    @Severity(SeverityLevel.CRITICAL)
    @Description("TC-016.2: Every translation is in the list once; Russian is kept, applied, and can be taken back")
    fun languageIsKeptAndApplied() = before {
        AppSettingsSnapshot.reset(context, LANGUAGE)
        reopenStartActivity()
    }.after {
        language.restore()
    }.run {
        scenario(OpenSettingsSection(SettingsSection.INTERFACE))
        step("The list: the language of the device, then every translation") {
            SettingsScreen.row(R.string.set_locale).click()
            // "iw" is the old code of "he": a link to the same translation, so the two are one language and one row.
            val languages = BuildConfig.TRANSLATION_ARRAY.map { Locale.forLanguageTag(it) }.distinct()
            ChoiceDialogScreen {
                assertOptionCount(languages.size + 1)
                assertSelected(0, context.getString(R.string.device_default))
            }
        }
        step("Choose Russian and put the restart off: stored, the screen is still in English") {
            ChoiceDialogScreen {
                choose(positionOf("ru"))
                assertClosed()
            }
            RestartDialogScreen.later.click()
            assertStored(LANGUAGE, "ru")
            SettingsScreen.assertTitle(context.getString(R.string.interface_prefs_screen))
        }

        step("Start VLC with the stored language") {
            language.switchTo(Settings.getInstance(context).getString(LANGUAGE, "").orEmpty())
            reopenStartActivity()
        }
        scenario(OpenSettingsSection(SettingsSection.INTERFACE))
        val translation = context.inLanguage("ru")
        step("The settings are in Russian, and Russian is the selected language") {
            SettingsScreen.assertTitle(translation.getString(R.string.interface_prefs_screen))
            SettingsScreen.row(R.string.set_locale).click()
            ChoiceDialogScreen { assertSelected(positionOf("ru"), "Русский") }
        }
        step("Back to the language of the device: the question about the restart is in Russian too") {
            ChoiceDialogScreen {
                choose(0)
                assertClosed()
            }
            RestartDialogScreen.message.hasText(translation.getString(R.string.restart_message))
            RestartDialogScreen.later.click()
            assertStored(LANGUAGE, "")
        }
    }

    /**
     * The row of a language, in the order of VLC. To be asked for again after the language has changed: the list is
     * sorted by name, and a language Android has no name for in itself (Sardinian) is named in the one VLC runs in.
     */
    private fun positionOf(tag: String): Int = LocaleUtils
        .getLocalesUsedInProject(BuildConfig.TRANSLATION_ARRAY, defaultLocaleText = "").localeEntryValues.indexOf(tag)

    private fun TestContext<Unit>.chooseTheme(value: String) {
        scenario(OpenSettingsSection(SettingsSection.INTERFACE))
        step("Choose \"${themeName(value)}\" and put the restart off") {
            SettingsScreen.row(R.string.daynight_title).click()
            ChoiceDialogScreen {
                choose(themeValues.indexOf(value))
                assertClosed()
            }
            RestartDialogScreen.later.click()
            assertStored(THEME, value)
        }
    }

    /** Leaves the first screen of the settings open, where [chooseTheme] starts. */
    private fun TestContext<*>.settingsAreDrawn(dark: Boolean, systemIsDark: Boolean) =
        step("The system is ${name(systemIsDark)}, the settings are ${name(dark)}") {
            setSystemDarkTheme(on = systemIsDark)
            reopenStartActivity()
            SettingsScreen.row(R.string.interface_prefs_screen).title {
                if (dark) matches { withMatcher(hasLightText()) } else notMatches { withMatcher(hasLightText()) }
            }
        }

    private fun name(dark: Boolean) = if (dark) "dark" else "light"

    private val themeValues by lazy { context.resources.getStringArray(R.array.daynight_mode_values) }

    private fun themeName(value: String) =
        context.resources.getStringArray(R.array.daynight_mode_entries)[themeValues.indexOf(value)]

    private fun TestContext<*>.assertStored(key: String, expected: String) = flakySafely {
        assertEquals("stored value of $key", expected, Settings.getInstance(context).getString(key, null))
    }

    private companion object {
        const val THEME = "app_theme"
        const val AS_THE_SYSTEM = "-1"
        const val LIGHT = "1"
        const val DARK = "2"
        const val LANGUAGE = "set_locale"
    }
}
