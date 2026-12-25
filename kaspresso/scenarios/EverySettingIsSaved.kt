package org.videolan.vlc.kaspresso.scenarios

import com.kaspersky.kaspresso.testcases.api.scenario.Scenario
import com.kaspersky.kaspresso.testcases.core.testcontext.TestContext
import org.junit.Assert.assertEquals
import org.videolan.tools.Settings
import org.videolan.vlc.kaspresso.screens.ChoiceDialogScreen
import org.videolan.vlc.kaspresso.screens.PreferenceRow
import org.videolan.vlc.kaspresso.screens.RestartDialogScreen
import org.videolan.vlc.kaspresso.screens.SettingsScreen
import org.videolan.vlc.kaspresso.settings.Choice
import org.videolan.vlc.kaspresso.settings.SettingsSection
import org.videolan.vlc.kaspresso.settings.Toggle
import org.videolan.vlc.kaspresso.utils.stepForEach

/**
 * With [section] on the screen and its settings as after a fresh install: every checkbox shows its default, a tap changes
 * it on the screen and in the storage, and the change is still there after [reopen], which closes the section and opens it
 * again. Then the same way back.
 */
class EveryToggleIsSaved(
    private val section: SettingsSection,
    private val reopen: TestContext<Unit>.() -> Unit,
) : Scenario() {

    override val steps: TestContext<Unit>.() -> Unit = {
        stepForEach(section.toggles, { "Default of ${it.key} is ${it.default}, a tap changes it" }) { toggle ->
            SettingsScreen.row(toggle.title).flip(toggle, from = toggle.default)
            flakySafely { assertStored(toggle, !toggle.default) }
        }
        reopen()
        // From the last to the first, see the order of the settings in SettingsSection.
        stepForEach(section.toggles.reversed(), { "${it.key} is still ${!it.default}, a second tap restores it" }) { toggle ->
            SettingsScreen.row(toggle.title).flip(toggle, from = !toggle.default)
            flakySafely { assertStored(toggle, toggle.default) }
        }
    }

    private fun PreferenceRow.flip(toggle: Toggle, from: Boolean) {
        assertChecked(from)
        click()
        if (toggle.asksToRestart) RestartDialogScreen.later.click()
        assertChecked(!from)
    }

    /** Read with the opposite value as the default: a key that was never written must not pass for the right value. */
    private fun TestContext<Unit>.assertStored(toggle: Toggle, expected: Boolean) = assertEquals(
        "stored value of ${toggle.key}",
        expected, Settings.getInstance(device.targetContext).getBoolean(toggle.key, !expected)
    )
}

/** With [section] on the screen: every option of every list can be picked, is stored, and is the selected one next time. */
class EveryChoiceIsSaved(private val section: SettingsSection) : Scenario() {

    override val steps: TestContext<Unit>.() -> Unit = {
        stepForEach(section.choices, { "Every option of ${it.key}" }) { everyOptionIsSaved(it) }
    }

    private fun TestContext<Unit>.everyOptionIsSaved(choice: Choice) {
        val resources = device.targetContext.resources
        val names = resources.getStringArray(choice.entries)
        val values = resources.getStringArray(choice.values)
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
                    values[option], Settings.getInstance(device.targetContext).getString(choice.key, null)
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
