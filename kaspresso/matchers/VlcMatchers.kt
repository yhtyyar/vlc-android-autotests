package org.videolan.vlc.kaspresso.matchers

import android.view.View
import android.widget.TextView
import androidx.annotation.IdRes
import androidx.core.graphics.ColorUtils
import androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withContentDescription
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.platform.app.InstrumentationRegistry
import org.hamcrest.Description
import org.hamcrest.Matcher
import org.hamcrest.Matchers.allOf
import org.hamcrest.Matchers.anyOf
import org.hamcrest.Matchers.startsWith
import org.hamcrest.TypeSafeMatcher
import org.videolan.vlc.R
import org.videolan.vlc.gui.helpers.ThreeStatesCheckbox

/*
 * The only place in the suite that builds Hamcrest matchers by hand. Everything a Kakao ViewBuilder can
 * express (id, text, content description, ancestors, descendants) is written in the Page Objects with the
 * Kakao DSL; what lands here are the checks Kakao has no word for: a prefix match on a content description,
 * "either of two parents", and a property of the view object itself.
 * The Page Objects then use them through Kakao's `withMatcher`.
 */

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

/** Matches a view with one of these ids: the same thing on screen can be one of two views, depending on the content. */
fun hasAnyId(@IdRes vararg ids: Int): Matcher<View> = anyOf(ids.map { withId(it) })

/**
 * Matches a row of the TRACKS list by file name. The content description of a row is rich and unique
 * ("Audio track: sample_audio.mp3, Duration: ..."); the comma matters, "sample_audio_2.mp3" also starts
 * with "sample_audio". Kakao's `withContentDescription` only compares the whole string.
 */
fun isAudioTrackRow(fileName: String): Matcher<View> {
    val spoken = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.talkback_audio_track, fileName)
    return withContentDescription(startsWith("$spoken,"))
}

/**
 * Matches the tick of a folder in one of its states: [ThreeStatesCheckbox.STATE_CHECKED], `STATE_PARTIAL` (something
 * inside is scanned) or `STATE_UNCHECKED`. The view keeps the state apart from `isChecked`, which can say the opposite.
 */
fun hasTickState(state: Int): Matcher<View> = object : TypeSafeMatcher<View>(View::class.java) {
    override fun matchesSafely(view: View): Boolean = (view as? ThreeStatesCheckbox)?.state == state

    override fun describeTo(description: Description) {
        description.appendText("a ThreeStatesCheckbox in the state $state")
    }
}

/** Matches a text drawn in a light colour, which is what a dark theme comes down to on the screen. */
fun hasLightText(): Matcher<View> = textViewWith("a text in a light colour") {
    ColorUtils.calculateLuminance(it.currentTextColor or OPAQUE) > 0.5
}

/** Matches a text that is shown whole, without "…" in place of what did not fit. */
fun isNotCutOff(): Matcher<View> = textViewWith("a text without an ellipsis") { view ->
    view.layout?.let { layout -> (0 until layout.lineCount).all { layout.getEllipsisCount(it) == 0 } } ?: false
}

private const val OPAQUE = 0xFF000000.toInt()

private fun textViewWith(what: String, check: (TextView) -> Boolean): Matcher<View> =
    object : TypeSafeMatcher<View>(View::class.java) {
        override fun matchesSafely(view: View): Boolean = view is TextView && check(view)

        override fun describeTo(description: Description) {
            description.appendText(what)
        }
    }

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
