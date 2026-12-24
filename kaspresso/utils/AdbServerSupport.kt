package org.videolan.vlc.kaspresso.utils

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assume.assumeTrue

/**
 * Switch for the Kaspresso features that are driven from the host, not from the device.
 *
 * `device.phone` (`emu gsm call`) and `device.network` (`svc wifi|data`) send their commands through
 * Kaspresso's own ADB server: `adbserver-desktop.jar`, a daemon that runs on the machine the device is
 * attached to. Nothing inside the device can reach the emulator console, so for `device.phone` there is no
 * way around it; `device.network` falls back to driving the system Settings UI, which is slow and depends on
 * the Settings app of the image. Neither is started by this repository's pipelines, so the tests that need
 * the daemon are opt-in, the same way the visual [DemoMode] is:
 *
 *     java -jar adbserver-desktop.jar &                               (on the host, once)
 *     -Pandroid.testInstrumentationRunnerArguments.adbServer=true     (Gradle)
 *     -e adbServer true                                               (adb shell am instrument)
 *
 * Without the argument those tests are skipped with the reason in the report, instead of failing on a
 * missing daemon. [org.videolan.vlc.kaspresso.tests.ScreenRotationTest] needs no switch: it asks
 * `device.exploit` for the rotation when the daemon is declared and UiAutomator when it is not, and both
 * set the same `user_rotation`.
 */
object AdbServerSupport {

    /** True when the run was told that `adbserver-desktop.jar` is up on the host. */
    val declared: Boolean
        get() = InstrumentationRegistry.getArguments().getString("adbServer") == "true"

    /** Skips the running test when the daemon was not declared. [feature] names what asked for it. */
    fun require(feature: String) = assumeTrue(
        "$feature goes through Kaspresso's ADB server: start adbserver-desktop.jar on the host and run the " +
            "suite with -e adbServer true (see AdbServerSupport)",
        declared
    )
}
