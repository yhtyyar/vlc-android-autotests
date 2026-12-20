package org.videolan.vlc.kaspresso.utils

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice

/**
 * Visual demo mode: animations on, touches and pointer trail shown, full brightness.
 * It is for watching a run on a screen and is OFF by default. Enable with the instrumentation argument
 *   -Pandroid.testInstrumentationRunnerArguments.demoMode=true   (Gradle)
 *   -e demoMode true                                               (adb shell am instrument)
 *
 * In CI it must stay off: the TC-004 hang was first seen with all three animation scales at 1.0 (see
 * docs/FINDINGS.md). The default mode pins the scales to 0 so a run does not depend on how the emulator
 * or the device was configured.
 *
 * The values found on the device are read once per process and put back by [restore], so a run does not
 * leave a developer's device changed.
 */
object DemoMode {

    val enabled: Boolean
        get() = InstrumentationRegistry.getArguments().getString("demoMode") == "true"

    private data class Key(val namespace: String, val name: String)

    private val animations = listOf("window_animation_scale", "transition_animation_scale", "animator_duration_scale")
        .map { Key("global", it) }
    private val longPress = Key("secure", "long_press_timeout")
    private val touches = Key("system", "show_touches")
    private val pointer = Key("system", "pointer_location")
    private val brightness = Key("system", "screen_brightness")

    /** Espresso turns a tap into a long press when the main thread oversleeps this timeout. */
    private const val LONG_PRESS_TIMEOUT_MS = 2000

    /** Device values before the first [apply] of this process; null = the key was not set. */
    private var original: Map<Key, String?>? = null

    /** Animations 1.0 in demo mode, 0 otherwise; touches, pointer and brightness only in demo mode. */
    fun apply(device: UiDevice) {
        if (original == null) {
            original = (animations + longPress + touches + pointer + brightness).associateWith { read(device, it) }
        }
        val scale = if (enabled) "1.0" else "0"
        animations.forEach { put(device, it, scale) }
        if (enabled) {
            put(device, brightness, "255")
            put(device, touches, "1")
            put(device, pointer, "1")
        } else {
            // "MotionEvents: Overslept and turned a tap into a long press" was seen on a loaded CI emulator:
            // a card tap entered selection mode instead of opening the folder.
            put(device, longPress, LONG_PRESS_TIMEOUT_MS.toString())
        }
    }

    fun restore(device: UiDevice) {
        original?.forEach { (key, value) ->
            if (value == null) {
                device.executeShellCommand("settings delete ${key.namespace} ${key.name}")
            } else {
                put(device, key, value)
            }
        }
    }

    private fun read(device: UiDevice, key: Key): String? =
        device.executeShellCommand("settings get ${key.namespace} ${key.name}").trim().takeUnless { it.isEmpty() || it == "null" }

    private fun put(device: UiDevice, key: Key, value: String) {
        device.executeShellCommand("settings put ${key.namespace} ${key.name} $value")
    }
}
