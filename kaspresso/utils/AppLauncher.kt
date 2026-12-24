package org.videolan.vlc.kaspresso.utils

import android.os.SystemClock
import android.util.Log
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiSelector
import androidx.test.uiautomator.Until
import com.kaspersky.kaspresso.testcases.core.testcontext.BaseTestContext
import org.videolan.vlc.kaspresso.KaspressoUITest.Companion.VLC_APP_NAME
import org.videolan.vlc.kaspresso.KaspressoUITest.Companion.VLC_PACKAGE
import java.util.regex.Pattern

/*
 * Opening VLC the way a user does. Extensions of Kaspresso's BaseTestContext, so that test steps and scenarios
 * share them and wait with flakySafely.
 */

private const val TAG = "AppLauncher"

/** The main screen with the Video tab: opens it from the current state, launching the app when needed. */
fun BaseTestContext.ensureAppIsOpen() {
    val started = SystemClock.elapsedRealtime()
    try {
        val videoTab = device.uiDevice.findObject(UiSelector().text("Video").className("android.widget.TextView"))
        if (videoTab.exists()) {
            videoTab.click()
            device.uiDevice.waitForIdle(2000)
        } else {
            launchAppFromHomeScreen()
        }
        // On some runs VLC shows a modal "New external storage detected" dialog right as the grid becomes
        // interactive. Espresso does not know about that window, and a click aimed at the grid is absorbed by it.
        dismissTransientDialogsIfPresent()
    } finally {
        Log.i(TAG, "ensureAppIsOpen took ${SystemClock.elapsedRealtime() - started} ms")
    }
}

/** Home screen -> app list (swipe up) -> VLC icon -> main screen with the navigation tabs. */
private fun BaseTestContext.launchAppFromHomeScreen() = with(device.uiDevice) {
    pressHome()
    waitForIdle(3000)
    swipe(displayWidth / 2, displayHeight - 100, displayWidth / 2, displayHeight / 3, 20)
    waitForIdle(3000)

    val icon = findObject(UiSelector().text(VLC_APP_NAME))
    val iconByDescription = findObject(UiSelector().descriptionContains(VLC_APP_NAME).className("android.widget.TextView"))
    when {
        icon.exists() -> icon.click()
        iconByDescription.exists() -> iconByDescription.click()
        else -> executeShellCommand("am start -n $VLC_PACKAGE/org.videolan.vlc.gui.MainActivity")
    }

    val videoTab = UiSelector()
        .text("Video")
        .className("android.widget.TextView")
        .resourceIdMatches(".*navigation_bar_item_large_label_view")
    flakySafely(timeoutMs = 15_000, failureMessage = "The VLC main screen did not open") {
        if (!findObject(videoTab).exists()) throw AssertionError("the Video tab is not shown")
    }
    waitForIdle(2000)
}

/**
 * Closes the dialogs that can appear after a real launch from the launcher icon: the onboarding wizard, the
 * nightly "Auto update" question, "New external storage detected". The base class setup does not see them, it
 * runs before this launch.
 */
fun BaseTestContext.dismissTransientDialogsIfPresent(maxAttempts: Int = 5) {
    val dialogButton = By.clazz("android.widget.Button").text(Pattern.compile("SKIP|NO")).enabled(true)
    repeat(maxAttempts) {
        // A dialog can appear a moment after the screen is ready: wait for one briefly, none in time means none.
        val button = device.uiDevice.wait(Until.findObject(dialogButton), 1_500) ?: return
        button.click()
        device.uiDevice.waitForIdle(1500)
    }
}
