package org.videolan.vlc.kaspresso.tests

import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.videolan.vlc.kaspresso.utils.awaitThat
import org.videolan.vlc.kaspresso.utils.awaitUi
import org.videolan.vlc.kaspresso.utils.staysThat

/**
 * The wait helpers decide whether the player tests can fail at all, so they are tested on their own, without
 * the app: a condition that never holds must fail within its timeout and say what it waited for and what it saw.
 */
@RunWith(AndroidJUnit4::class)
class AwaitSelfTest {

    private fun expectAssertionError(block: () -> Unit): AssertionError {
        try {
            block()
        } catch (e: AssertionError) {
            return e
        }
        throw IllegalStateException("expected an AssertionError, none was thrown")
    }

    @Test
    fun awaitThatFailsInTimeWithWhatAndLastValue() {
        val start = SystemClock.uptimeMillis()
        val error = expectAssertionError { awaitThat<Int>("seven is eight", 600, 100, probe = { 7 }, ok = { it == 8 }) }
        val elapsed = SystemClock.uptimeMillis() - start
        assertTrue("took ${elapsed}ms for a 600ms timeout", elapsed in 600..1600)
        assertTrue(error.message, error.message!!.contains("seven is eight") && error.message!!.contains("last=7"))
    }

    @Test
    fun awaitThatReturnsTheValueThatSatisfiedIt() {
        var calls = 0
        val value = awaitThat("third call", 2_000, 10, probe = { ++calls }, ok = { it >= 3 })
        assertEquals(3, value)
    }

    @Test
    fun staysThatFailsWhenTheConditionBreaksMidway() {
        var calls = 0
        val error = expectAssertionError { staysThat<Int>("under three", 2_000, 10, probe = { ++calls }, ok = { it < 3 }) }
        assertTrue(error.message, error.message!!.contains("under three") && error.message!!.contains("value=3"))
    }

    @Test
    fun staysThatPassesWhenTheConditionHolds() {
        val start = SystemClock.uptimeMillis()
        staysThat("always true", 400, 100, probe = { 1 }, ok = { it == 1 })
        assertTrue(SystemClock.uptimeMillis() - start >= 400)
    }

    @Test
    fun awaitUiRethrowsTheLastFailureWithWhatAndCause() {
        val error = expectAssertionError { awaitUi("a check that never passes", 400, 100) { throw AssertionError("not yet") } }
        assertTrue(error.message, error.message!!.contains("a check that never passes") && error.message!!.contains("not yet"))
        assertEquals("not yet", error.cause?.message)
    }
}
