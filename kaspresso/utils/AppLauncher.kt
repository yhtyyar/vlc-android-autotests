package org.videolan.vlc.kaspresso.utils

import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import com.kaspersky.kaspresso.testcases.core.testcontext.BaseTestContext
import java.util.regex.Pattern
import org.videolan.resources.AppContextProvider
import org.videolan.vlc.R
import org.videolan.vlc.kaspresso.KaspressoUITest.Companion.VLC_PACKAGE
import org.videolan.vlc.kaspresso.screens.MainScreen

/*
 * Getting to the main screen of VLC. Extensions of Kaspresso's BaseTestContext, so that test steps and scenarios share
 * them and wait with flakySafely. UiAutomator is used for what Espresso cannot see: the launcher and foreign windows.
 */

/** The Video tab of the main screen, with nothing in front of it. The base class has already opened the app. */
fun BaseTestContext.ensureAppIsOpen() {
    dismissTransientDialogsIfPresent(appearsWithinMs = 0)
    MainScreen.videoTab {
        click()
        isSelected()
    }
    // "New external storage detected" can come up right as the grid becomes interactive. Espresso does not know about
    // that window, and a click aimed at the grid is absorbed by it.
    dismissTransientDialogsIfPresent()
}

/**
 * Home, the app list (swipe up), a tap on the icon: how a user starts the app. There is no way around a missing icon,
 * a start by command would hide exactly the failure this is for.
 */
fun BaseTestContext.openAppFromLauncher() {
    val ui = device.uiDevice
    ui.pressHome()
    val label = with(device.targetContext) { applicationInfo.loadLabel(packageManager).toString() }
    flakySafely(timeoutMs = 30_000, failureMessage = "No icon \"$label\" in the launcher") {
        val icon = ui.wait(Until.findObject(By.text(label)), 3_000)
        if (icon == null) {
            with(ui) { swipe(displayWidth / 2, displayHeight - 100, displayWidth / 2, displayHeight / 3, 20) }
            throw AssertionError("not on this page: ${ui.currentPackageName}")
        }
        icon.click()
    }
    flakySafely(timeoutMs = 30_000, failureMessage = "VLC did not come to the front") {
        if (ui.currentPackageName != VLC_PACKAGE) throw AssertionError("in front: ${ui.currentPackageName}")
    }
}

/**
 * Closes the questions VLC can ask over the main screen: its onboarding ("Skip"), the nightly "Auto update" and "New
 * external storage detected" ("No"). The texts are taken in the language the app runs in and ignore the case, because
 * the theme shows buttons in capitals.
 *
 * A dialog can appear a moment after the screen is ready: wait [appearsWithinMs] for each, none in time means none.
 */
fun BaseTestContext.dismissTransientDialogsIfPresent(appearsWithinMs: Long = 1_500) {
    val decline = listOf(R.string.skip, R.string.no, R.string.ml_external_storage_decline)
        .joinToString("|") { Pattern.quote(AppContextProvider.appContext.getString(it)) }
    val button = By.pkg(VLC_PACKAGE).clazz("android.widget.Button").enabled(true)
        .text(Pattern.compile(decline, Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE))
    repeat(5) {
        val found = device.uiDevice.wait(Until.findObject(button), appearsWithinMs) ?: return
        found.click()
        device.uiDevice.wait(Until.gone(button), 1_500)
    }
}
