package org.videolan.vlc.kaspresso.utils

import android.os.SystemClock

/**
 * Condition waits for the tests. Nothing else in the suite sleeps: a test that waits states what it waits for,
 * and when the condition is not reached it fails with that statement and the last value it saw.
 */

/** Polls [condition] every [intervalMs] for up to [timeoutMs]; true as soon as it holds, false when time is up. */
fun waitFor(timeoutMs: Long, intervalMs: Long = 250, condition: () -> Boolean): Boolean {
    val end = SystemClock.uptimeMillis() + timeoutMs
    while (true) {
        if (condition()) return true
        val left = end - SystemClock.uptimeMillis()
        if (left <= 0) return false
        Thread.sleep(minOf(intervalMs, left))
    }
}

/**
 * Polls [probe] until [ok] accepts its value, and returns that value.
 * Throws [AssertionError] after [timeoutMs]; the message has [what], the time actually spent and the last observed
 * value (`last=`). An exception thrown by [probe] is not retried: it ends the wait at once.
 */
fun <T> awaitThat(
    what: String,
    timeoutMs: Long = 10_000,
    intervalMs: Long = 250,
    probe: () -> T,
    ok: (T) -> Boolean,
): T {
    var last: T? = null
    val start = SystemClock.uptimeMillis()
    val reached = waitFor(timeoutMs, intervalMs) {
        val value = probe()
        last = value
        ok(value)
    }
    if (!reached) {
        throw AssertionError("Not reached within ${SystemClock.uptimeMillis() - start}ms (limit ${timeoutMs}ms): $what; last=$last")
    }
    @Suppress("UNCHECKED_CAST")
    return last as T
}

/**
 * The opposite of [awaitThat]: [ok] must hold on every poll for [forMs] (for example, the playback time must not
 * grow while paused). Throws [AssertionError] with the first value that broke it.
 */
fun <T> staysThat(
    what: String,
    forMs: Long = 1_500,
    intervalMs: Long = 250,
    probe: () -> T,
    ok: (T) -> Boolean,
) {
    var value: T? = null
    val start = SystemClock.uptimeMillis()
    val broken = waitFor(forMs, intervalMs) {
        val current = probe()
        value = current
        !ok(current)
    }
    if (broken) {
        throw AssertionError("Did not hold for ${forMs}ms (broke after ${SystemClock.uptimeMillis() - start}ms): $what; value=$value")
    }
}

/**
 * Retries a UI check (an Espresso / Kakao assertion that throws) until it passes. Only assertion and
 * Espresso (runtime) failures are retried; the last one is the cause of the [AssertionError] thrown at the end.
 */
fun awaitUi(what: String, timeoutMs: Long = 10_000, intervalMs: Long = 250, check: () -> Unit) {
    var failure: Throwable? = null
    val start = SystemClock.uptimeMillis()
    val passed = waitFor(timeoutMs, intervalMs) {
        try {
            check()
            true
        } catch (e: AssertionError) {
            failure = e
            false
        } catch (e: RuntimeException) {
            failure = e
            false
        }
    }
    if (!passed) {
        val spent = SystemClock.uptimeMillis() - start
        throw AssertionError("Not reached within ${spent}ms (limit ${timeoutMs}ms): $what; last failure: ${failure?.message}", failure)
    }
}
