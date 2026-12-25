package org.videolan.vlc.kaspresso.screens

import com.kaspersky.components.kautomator.component.text.UiButton
import com.kaspersky.components.kautomator.component.text.UiTextView
import com.kaspersky.components.kautomator.screen.UiScreen
import org.videolan.vlc.R
import org.videolan.vlc.kaspresso.KaspressoUITest.Companion.VLC_PACKAGE

/**
 * The bottom sheet that asks before a file, a folder or a playlist is deleted (ConfirmDeleteDialog).
 *
 * Kautomator and not Kakao: the picture of the dialog starts its animation again each time it ends, so the main thread
 * is never idle while the dialog is open, and Espresso gives up with AppNotIdleException (run 51729086687). UiAutomator
 * does not wait for that. For the same reason the tap that opens the dialog has to be a Kautomator one: Espresso also
 * waits after a tap.
 */
object DeleteDialogScreen : UiScreen<DeleteDialogScreen>() {
    override val packageName: String = VLC_PACKAGE

    val delete = UiButton { withId(R.id.delete_button) }
    val cancel = UiButton { withId(R.id.cancel_button) }

    /** Looked up by its text: the rows of the list behind the dialog have a view with the same id. */
    fun assertAsksAbout(text: String) = UiTextView {
        withId(R.id.title)
        containsText(text)
    }.isDisplayed()
}
