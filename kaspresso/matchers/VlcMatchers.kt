package org.videolan.vlc.kaspresso.matchers

import android.view.View
import android.widget.ProgressBar
import androidx.annotation.IdRes
import androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withContentDescription
import androidx.test.espresso.matcher.ViewMatchers.withId
import org.hamcrest.Description
import org.hamcrest.Matcher
import org.hamcrest.Matchers.allOf
import org.hamcrest.Matchers.anyOf
import org.hamcrest.Matchers.startsWith
import org.hamcrest.TypeSafeMatcher
import org.videolan.vlc.R

/*
 * The only place in the suite that builds Hamcrest matchers by hand. Everything a Kakao ViewBuilder can
 * express (id, text, content description, ancestors, descendants) is written in the Page Objects with the
 * Kakao DSL; what lands here are the checks Kakao has no word for: a value that has to change over time, a
 * prefix match on a content description, "either of two parents", and a property of the view object itself.
 * The Page Objects then use them through Kakao's `withMatcher`.
 */

/**
 * Matches a [ProgressBar] (including [org.videolan.vlc.gui.view.AccessibleSeekBar], which
 * extends it) once its progress value differs from the value observed on the first check.
 * Intended to be polled from inside [com.kaspersky.kaspresso.flakysafety.FlakySafetyProvider.flakySafely],
 * since a single check can't tell "changing" from "not yet observed".
 */
fun isProgressChanging(): Matcher<View> {
    return object : TypeSafeMatcher<View>(ProgressBar::class.java) {
        private var initialProgress = -1

        override fun matchesSafely(view: View): Boolean {
            val progress = (view as ProgressBar).progress
            if (initialProgress == -1) {
                initialProgress = progress
                return false
            }
            return progress != initialProgress
        }

        override fun describeTo(description: Description) {
            description.appendText("a ProgressBar whose progress changes over time")
        }
    }
}

/**
 * Matches a bottom-navigation tab by its menu item id.
 *
 * `main.xml` inflates the same menu into a BottomNavigationView ([R.id.navigation], shown in portrait) and a
 * NavigationRailView ([R.id.navigation_rail], shown in landscape), so the item id alone matches two views and
 * Espresso fails with `AmbiguousViewMatcherException` (docs/FINDINGS.md). The container that is on screen tells
 * them apart. A Kakao ViewBuilder joins its own matchers with `allOf` and has no "or", hence the Hamcrest
 * `anyOf` here.
 */
fun isNavigationTab(@IdRes menuItemId: Int): Matcher<View> = allOf(
    withId(menuItemId),
    isDisplayed(),
    anyOf(isInsideShownContainer(R.id.navigation), isInsideShownContainer(R.id.navigation_rail))
)

private fun isInsideShownContainer(@IdRes containerId: Int): Matcher<View> =
    isDescendantOfA(allOf(withId(containerId), isDisplayed()))

/**
 * Matches a row of the TRACKS list by file name. The content description of a row is rich and unique
 * ("Audio track: sample_audio.mp3, Duration: ..."); the comma matters, "sample_audio_2.mp3" also starts
 * with "sample_audio". Kakao's `withContentDescription` only compares the whole string.
 */
fun isAudioTrackRow(fileName: String): Matcher<View> = withContentDescription(startsWith("Audio track: $fileName,"))

/**
 * Matches a view that cannot be scrolled any further in [direction], as in [View.canScrollVertically]:
 * 1 = down, -1 = up. That is what "the end of the list is reached" means for a list whose length the test
 * does not know.
 */
fun cannotScrollVertically(direction: Int): Matcher<View> {
    return object : TypeSafeMatcher<View>(View::class.java) {
        override fun matchesSafely(view: View): Boolean = !view.canScrollVertically(direction)

        override fun describeTo(description: Description) {
            description.appendText("a view that cannot scroll ${if (direction > 0) "down" else "up"} any further")
        }
    }
}
