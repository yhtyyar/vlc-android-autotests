package org.videolan.vlc.kaspresso.utils

import android.os.Looper
import android.util.Log
import android.util.LogPrinter
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Evidence collector for "Espresso never gets an idle main thread" hangs (TC-004).
 *
 * While a test runs longer than [FIRST_DUMP_AFTER_MS], every [INTERVAL_MS] it writes to logcat (tag [TAG]):
 *  - the pending message queue of the main looper (target handler, callback, due time of each message):
 *    this names whatever keeps posting work and prevents the idle state;
 *  - the main thread stack and the stacks of all other threads (instrumentation thread: where
 *    Espresso is blocked).
 * Read-only; does not touch the app state. The CI script copies the lines to ci-artifacts.
 */
class MainLooperWatchdog(private val testName: String) {
    private val stopped = CountDownLatch(1)

    fun start() {
        thread(name = THREAD_NAME, isDaemon = true) {
            var wait = FIRST_DUMP_AFTER_MS
            for (n in 1..MAX_DUMPS) {
                if (stopped.await(wait, TimeUnit.MILLISECONDS)) break
                dump(n)
                wait = INTERVAL_MS
            }
        }
    }

    fun stop() = stopped.countDown()

    private fun dump(n: Int) {
        Log.w(TAG, "===== $testName: test still running, dump #$n =====")
        Log.w(TAG, "--- main looper queue ---")
        Looper.getMainLooper().dump(LogPrinter(Log.WARN, TAG), "  ")
        Log.w(TAG, "--- main thread stack ---")
        Looper.getMainLooper().thread.stackTrace.forEach { Log.w(TAG, "  at $it") }
        Log.w(TAG, "--- other threads ---")
        Thread.getAllStackTraces().forEach { (t, stack) ->
            if (t !== Looper.getMainLooper().thread && t.name != THREAD_NAME) {
                Log.w(TAG, "  [${t.name}] state=${t.state}")
                stack.take(12).forEach { Log.w(TAG, "    at $it") }
            }
        }
        Log.w(TAG, "===== end dump #$n =====")
    }

    companion object {
        const val TAG = "MainLooperWatchdog"
        private const val THREAD_NAME = TAG
        private const val FIRST_DUMP_AFTER_MS = 90_000L
        private const val INTERVAL_MS = 60_000L
        private const val MAX_DUMPS = 6
    }
}
