package org.videolan.vlc.kaspresso.utils

import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Until
import com.kaspersky.kaspresso.device.exploit.Exploit
import com.kaspersky.kaspresso.testcases.core.testcontext.BaseTestContext
import org.videolan.vlc.kaspresso.KaspressoUITest.Companion.VLC_PACKAGE

/*
 * The few things the tests ask of the system and not of a view of VLC. They go past Kakao, and so past Kaspresso's
 * retries and interceptors, which is why they are kept here and scripts/lint_tests.sh does not let a test use UiDevice.
 */

/** Back as the system sends it. Espresso's own waits for an idle main thread, and a playing screen never has one. */
fun BaseTestContext.pressSystemBack() {
    device.uiDevice.pressBack()
}

/** The package of the app the user looks at. */
fun BaseTestContext.packageInFront(): String = device.uiDevice.currentPackageName

/** Whether a view of VLC with this id is on the screen, in whatever window; asks once and does not wait. */
fun BaseTestContext.isOnScreen(idName: String): Boolean = device.uiDevice.hasObject(By.res(VLC_PACKAGE, idName))

/** Waits until no window shows it. Espresso would only look at the window that has the focus. */
fun BaseTestContext.isGoneFromEveryWindow(selector: BySelector, timeoutMs: Long = 5_000): Boolean =
    device.uiDevice.wait(Until.gone(selector), timeoutMs)

/** Taps the middle of the screen when [selector] is not there, and says whether it came up. */
fun BaseTestContext.isShownAfterTap(selector: BySelector): Boolean {
    val ui = device.uiDevice
    val shown = Until.hasObject(selector)
    if (ui.wait(shown, 1_500)) return true
    ui.click(ui.displayWidth / 2, ui.displayHeight / 2)
    return ui.wait(shown, 1_500)
}

/**
 * Turns the screen. With the ADB server through Kaspresso's `device.exploit`, without it through UiAutomator; both set
 * the same `user_rotation`, which the system ignores while it turns the screen by the sensor.
 */
@Suppress("DEPRECATION") // UiDevice.setOrientationLeft/Natural: deprecated in UiAutomator 2.3, present in 2.2 too
fun BaseTestContext.turnScreen(toLandscape: Boolean) {
    if (AdbServerSupport.declared) {
        device.exploit.setAutoRotationEnabled(false)
        device.exploit.setOrientation(
            if (toLandscape) Exploit.DeviceOrientation.Landscape else Exploit.DeviceOrientation.Portrait
        )
    } else {
        if (toLandscape) device.uiDevice.setOrientationLeft() else device.uiDevice.setOrientationNatural()
    }
}

/** Portrait, and the rotation back under the control of the system. */
fun BaseTestContext.releaseRotation() {
    turnScreen(toLandscape = false)
    if (AdbServerSupport.declared) device.exploit.setAutoRotationEnabled(true) else device.uiDevice.unfreezeRotation()
}

/** The dark theme of the system (Android 10 and later). Off on the emulator image. */
fun BaseTestContext.setSystemDarkTheme(on: Boolean) {
    device.uiDevice.executeShellCommand("cmd uimode night ${if (on) "yes" else "no"}")
}

/** The "Display over other apps" permission. Not given on a fresh install. */
fun BaseTestContext.setDrawingOverApps(allowed: Boolean) {
    val mode = if (allowed) "allow" else "default"
    device.uiDevice.executeShellCommand("appops set --uid $VLC_PACKAGE SYSTEM_ALERT_WINDOW $mode")
}
