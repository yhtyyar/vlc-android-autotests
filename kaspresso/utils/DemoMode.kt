package org.videolan.vlc.kaspresso.utils

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice

/**
 * Visual demo mode: animations on, touches and pointer trail shown, full brightness.
 * It is for watching a run on a screen and is OFF by default. Enable with the instrumentation argument
 *   -Pandroid.testInstrumentationRunnerArguments.demoMode=true   (Gradle)
 *   -e demoMode true                                               (adb shell am instrument)
 *
 * It must not be on in CI: window / transition / animator scales > 0 add endless animators (progress
 * bars, marquee, the mini player) that keep the main looper from idling, and Espresso then times out
 * waiting for idle. The default mode pins all three scales to 0 so a run does not depend on how the
 * emulator or the device was configured.
 */
object DemoMode {

    val enabled: Boolean
        get() = InstrumentationRegistry.getArguments().getString("demoMode") == "true"

    private val settings = listOf("window_animation_scale", "transition_animation_scale", "animator_duration_scale")

    /** Animations: 1.0 in demo mode, 0 otherwise. Touches and pointer trail only in demo mode. */
    fun apply(device: UiDevice) {
        val scale = if (enabled) "1.0" else "0"
        settings.forEach { device.executeShellCommand("settings put global $it $scale") }
        if (enabled) {
            device.executeShellCommand("settings put system screen_brightness 255")
            device.executeShellCommand("settings put system show_touches 1")
            device.executeShellCommand("settings put system pointer_location 1")
        }
    }

    fun restore(device: UiDevice) {
        if (!enabled) return
        device.executeShellCommand("settings put system show_touches 0")
        device.executeShellCommand("settings put system pointer_location 0")
    }
}
