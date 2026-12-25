package org.videolan.vlc.kaspresso.tests.localization

import com.kaspersky.kaspresso.testcases.core.testcontext.TestContext
import io.qameta.allure.kotlin.Description
import io.qameta.allure.kotlin.Epic
import io.qameta.allure.kotlin.Feature
import io.qameta.allure.kotlin.Severity
import io.qameta.allure.kotlin.SeverityLevel
import io.qameta.allure.kotlin.Story
import java.util.IllegalFormatException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.videolan.vlc.BuildConfig
import org.videolan.vlc.R
import org.videolan.vlc.kaspresso.KaspressoUITest
import org.videolan.vlc.kaspresso.matchers.isNotCutOff
import org.videolan.vlc.kaspresso.screens.MainScreen
import org.videolan.vlc.kaspresso.screens.MoreScreen
import org.videolan.vlc.kaspresso.screens.SettingsScreen
import org.videolan.vlc.kaspresso.utils.AppLanguage
import org.videolan.vlc.kaspresso.utils.dismissTransientDialogsIfPresent
import org.videolan.vlc.kaspresso.utils.inLanguage
import org.videolan.vlc.kaspresso.utils.knownDefect
import org.videolan.vlc.kaspresso.utils.stepForEach

/**
 * TC-022: VLC in other languages. Upstream has no such tests.
 *
 * What a script can see in the files of the translations, scripts/l10n_check.py checks (docs/LOCALIZATION.md). Here is
 * what only a device shows: that the screens really switch, that they are mirrored for a language read from right to
 * left, that a translation fits in its place, and what Android makes of a plural.
 */
@Epic("VLC Android")
@Feature("Localization")
class LocalizationTest : KaspressoUITest() {

    private val language by lazy { AppLanguage(context) }

    private fun localizationTest() = before { }.after { language.restore() }

    private fun openAppIn(tag: String) {
        language.switchTo(tag)
        reopenStartActivity()
    }

    @Test
    @Story("Language of the screens")
    @Severity(SeverityLevel.CRITICAL)
    @Description("TC-022.1: The tabs and the settings are in the language of the app, word for word as translated")
    fun screensSpeakTheLanguageOfTheApp() = localizationTest().run {
        val english = tabTitles("en")
        stepForEach(listOf("ru", "de", "ar", "ja"), { "The app in \"$it\"" }) { tag ->
            val translated = tabTitles(tag)
            assertNotEquals("no translation, the check would pass in English", english, translated)

            openAppIn(tag)
            dismissTransientDialogsIfPresent(appearsWithinMs = 0)
            translated.forEach { (tab, title) -> MainScreen.tabTitle(tab).hasText(title) }

            MainScreen.moreTab.click()
            MoreScreen.settingsButton.click()
            SettingsScreen {
                assertTitle(context.inLanguage(tag).getString(R.string.preferences))
                pressBack()
            }
        }
    }

    @Test
    @Story("Right to left")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-022.2: The tabs go from left to right in English and from right to left in Arabic and Hebrew")
    fun tabsAreMirroredForRightToLeftLanguages() = localizationTest().run {
        val languages = listOf("en" to false, "ar" to true, "he" to true)
        stepForEach(languages, { "The tabs in \"${it.first}\"" }) { (tag, mirrored) ->
            openAppIn(tag)
            dismissTransientDialogsIfPresent(appearsWithinMs = 0)
            MainScreen.assertTabsFollowEachOther(rightToLeft = mirrored)
        }
    }

    @Test
    @Story("Length of the translations")
    @Severity(SeverityLevel.MINOR)
    @Description("TC-022.3: The titles of the tabs are not cut off in any complete translation and in Russian")
    fun tabTitlesFit() = localizationTest().run {
        assertTabTitlesFit(COMPLETE_TRANSLATIONS + "ru" - CUT_OFF_TRANSLATIONS)
        knownDefect("Tab titles are cut off in seven translations") { assertTabTitlesFit(CUT_OFF_TRANSLATIONS) }
    }

    private fun TestContext<Unit>.assertTabTitlesFit(tags: List<String>) =
        stepForEach(tags, { "The titles of the tabs in \"$it\"" }) { tag ->
            openAppIn(tag)
            dismissTransientDialogsIfPresent(appearsWithinMs = 0)
            MainScreen.tabs.keys.forEach { tab ->
                MainScreen.tabTitle(tab).matches { withMatcher(isNotCutOff()) }
            }
        }

    /**
     * The same call as in `SavePlaylistDialog`, without the dialog: there the exception ends the process, and the test
     * with it. VLC passes the number of tracks and the name of the playlist, but for one track only the name.
     */
    @Test
    @Story("Numbers in the translations")
    @Severity(SeverityLevel.CRITICAL)
    @Description("TC-022.4: \"Some of the tracks are already in the playlist\" can be put together in every language")
    fun questionAboutDuplicatesInEveryLanguage() = run {
        step("The question for one and for two tracks in ${BuildConfig.TRANSLATION_ARRAY.size} translations") {
            knownDefect("Crash when a selection is saved to a playlist that already has one of the tracks") {
                val broken = BuildConfig.TRANSLATION_ARRAY.filterNot { tag ->
                    canBePutTogether(tag, 1, PLAYLIST) && canBePutTogether(tag, 2, 2, PLAYLIST)
                }
                assertEquals("languages in which the question throws", emptyList<String>(), broken)
            }
        }
    }

    private fun canBePutTogether(tag: String, tracks: Int, vararg arguments: Any): Boolean = try {
        context.inLanguage(tag).resources
            .getQuantityString(R.plurals.duplicate_three_options_secondary, tracks, *arguments)
        true
    } catch (e: IllegalFormatException) {
        false
    }

    private fun tabTitles(tag: String): Map<Int, String> =
        MainScreen.tabs.mapValues { (_, title) -> context.inLanguage(tag).getString(title) }

    private companion object {
        const val PLAYLIST = "Road trip"

        /** 100 % translated in the pinned version of VLC, see docs/LOCALIZATION.md. */
        val COMPLETE_TRANSLATIONS = listOf(
            "ca", "cs", "de", "en-GB", "et", "fi", "fr", "he", "hu", "it", "ja", "ko", "ro", "sc", "sk", "sv"
        )

        /** On a screen 392 dp wide, the Pixel the tests run on in CI. */
        val CUT_OFF_TRANSLATIONS = listOf("ca", "cs", "de", "fr", "he", "hu", "ro")
    }
}
