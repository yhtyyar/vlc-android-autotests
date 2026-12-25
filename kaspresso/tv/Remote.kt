package org.videolan.vlc.kaspresso.tv

import android.view.KeyEvent
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiObject2
import com.kaspersky.kaspresso.testcases.core.testcontext.BaseTestContext
import org.videolan.vlc.kaspresso.KaspressoUITest

/**
 * The remote control, and the one question a TV test keeps asking: what is focused now?
 *
 * Why this is UiAutomator and not Kakao. On a phone the test says "click this view"; on a TV the user cannot
 * point at anything. Every interaction is a key event sent to whatever holds focus, so the subject of a TV test
 * is the focus itself: where it is, where the next key press takes it, and whether it is visible. Focus belongs
 * to the window, not to a view a matcher can pick out, and `By.focused(true)` is the only honest way to ask the
 * device about it — a Kakao matcher would have to name the view it expects, which is exactly the thing under
 * test. The Page Objects of the TV screens (screens/tv) name the containers; this file names the keys.
 */
object Remote {

    /**
     * The node of VLC that has focus right now, or null while none has it (a window change, a dialog opening). Of VLC
     * only: any window can hold a focused node, the navigation bar of a phone always does, and "something is focused"
     * would be true with the focus of the app lost.
     */
    fun focused(test: BaseTestContext): UiObject2? =
        test.device.uiDevice.findObject(By.pkg(KaspressoUITest.VLC_PACKAGE).focused(true))

    /**
     * Waits until something is focused and returns a short description of it: the text of the node or of its
     * first descendant that has one, else its content description, else its resource id. That is what the
     * focus-order tests compare, because a leanback card has no id of its own.
     */
    fun awaitFocusLabel(test: BaseTestContext, timeoutMs: Long = 5_000): String =
        test.flakySafely(timeoutMs = timeoutMs) {
            val node = focused(test) ?: throw AssertionError("nothing on screen has focus")
            label(node) ?: throw AssertionError("the focused node has no text, description or id: $node")
        }

    /** The same label for a node that is already in hand. */
    fun label(node: UiObject2): String? {
        node.text?.takeIf { it.isNotBlank() }?.let { return it }
        node.contentDescription?.takeIf { it.isNotBlank() }?.let { return it }
        node.findObjects(By.clazz("android.widget.TextView"))
            .firstOrNull { !it.text.isNullOrBlank() }?.let { return it.text }
        return node.resourceName
    }

    /** Presses a key and waits for the window to settle; returns the label that has focus afterwards. */
    fun press(test: BaseTestContext, key: Key): String {
        pressOnly(test, key)
        return awaitFocusLabel(test)
    }

    /**
     * Presses a key and asserts nothing. For the screens where focus is not the subject: the video player
     * takes the key and shows its own overlay, and there may legitimately be no focused node at all.
     */
    fun pressOnly(test: BaseTestContext, key: Key) {
        when (key) {
            Key.UP -> test.device.uiDevice.pressDPadUp()
            Key.DOWN -> test.device.uiDevice.pressDPadDown()
            Key.LEFT -> test.device.uiDevice.pressDPadLeft()
            Key.RIGHT -> test.device.uiDevice.pressDPadRight()
            Key.CENTER -> test.device.uiDevice.pressDPadCenter()
            Key.BACK -> test.device.uiDevice.pressBack()
            Key.PLAY_PAUSE -> test.device.uiDevice.pressKeyCode(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        }
    }

    /** Presses [key] [times] times and returns the label focused after each press, in order. */
    fun pressRepeatedly(test: BaseTestContext, key: Key, times: Int): List<String> =
        (1..times).map { press(test, key) }

    enum class Key { UP, DOWN, LEFT, RIGHT, CENTER, BACK, PLAY_PAUSE }
}
