package org.videolan.vlc.kaspresso.screens

import android.view.View
import android.widget.ProgressBar
import android.widget.TextView
import androidx.annotation.IdRes
import androidx.annotation.StringRes
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.withContentDescription
import androidx.test.espresso.matcher.ViewMatchers.withId
import org.videolan.vlc.R

/**
 * What the user sees on the expanded audio player. The buttons change their content description with the
 * state (the strings come from the app's resources, so the checks do not depend on the device language).
 * Each function checks once; wrap it in [org.videolan.vlc.kaspresso.utils.awaitUi] when the state may
 * still be settling.
 */

/** Play / pause button: [R.string.pause] while playing, [R.string.play] while paused. */
fun AudioPlayerScreen.assertPlayPause(@StringRes description: Int) {
    onView(withId(R.id.play_pause)).check(matches(withContentDescription(description)))
}

/** Shuffle button: [R.string.shuffle] when off, [R.string.shuffle_on] when on. */
fun AudioPlayerScreen.assertShuffle(@StringRes description: Int) {
    onView(withId(R.id.shuffle)).check(matches(withContentDescription(description)))
}

/** Repeat button: [R.string.repeat_none], [R.string.repeat_all] or [R.string.repeat_single]. */
fun AudioPlayerScreen.assertRepeat(@StringRes description: Int) {
    onView(withId(R.id.repeat)).check(matches(withContentDescription(description)))
}

/** The elapsed time text ("0:00", "0:07", ...). */
fun AudioPlayerScreen.readTime(): String = readView(R.id.time) { (it as TextView).text.toString() }

/** The total length text. */
fun AudioPlayerScreen.readLength(): String = readView(R.id.length) { (it as TextView).text.toString() }

/** The timeline position in milliseconds. */
fun AudioPlayerScreen.readTimelineProgress(): Int = readView(R.id.timeline) { (it as ProgressBar).progress }

private fun <T> readView(@IdRes id: Int, read: (View) -> T): T {
    var value: T? = null
    onView(withId(id)).check { view, noView ->
        if (view == null) throw noView
        value = read(view)
    }
    @Suppress("UNCHECKED_CAST")
    return value as T
}
