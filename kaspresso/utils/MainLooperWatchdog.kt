package org.videolan.vlc.kaspresso.utils

import android.os.Looper
import android.util.Log
import android.util.LogPrinter

/**
 * Evidence collector for "Espresso never gets an idle main thread" hangs (TC-004).
 *
 * While a test runs longer than [firstDumpAfterMs], every [intervalMs] it writes to logcat (tag [TAG]):
 *  - the pending message queue of the main looper (target handler, callback, due time of each message):
 *    this names whatever keeps posting work and prevents the idle state;
 *  - the main thread stack and the stacks of all other threads (instrumentation thread: where
 *    Espresso is blocked).
 * Read-only; does not touch the app state. The CI script copies the lines to ci-artifacts.
 */
class MainLooperWatchdog(
    private val testName: String,
    private val firstDumpAfterMs: Long = 90_000,
    private val intervalMs: Long = 60_000,
    private val maxDumps: Int = 6,
) {
    @Volatile private var running = false
    private var thread: Thread? = null

    fun start() {
        running = true
        thread = Thread({
            var dumps = 0
            var wait = firstDumpAfterMs
            while (running && dumps < maxDumps) {
                try {
                    Thread.sleep(wait)
                } catch (e: InterruptedException) {
                    return@Thread
                }
                if (!running) return@Thread
                dump(++dumps)
                wait = intervalMs
            }
        }, "MainLooperWatchdog").apply { isDaemon = true; start() }
    }

    fun stop() {
        running = false
        thread?.interrupt()
    }

    private fun dump(n: Int) {
        Log.w(TAG, "===== $testName: test still running, dump #$n =====")
        Log.w(TAG, "--- main looper queue ---")
        Looper.getMainLooper().dump(LogPrinter(Log.WARN, TAG), "  ")
        Log.w(TAG, "--- main thread stack ---")
        Looper.getMainLooper().thread.stackTrace.forEach { Log.w(TAG, "  at $it") }
        Log.w(TAG, "--- other threads ---")
        Thread.getAllStackTraces().forEach { (t, stack) ->
            if (t !== Looper.getMainLooper().thread && t.name != "MainLooperWatchdog") {
                Log.w(TAG, "  [${t.name}] state=${t.state}")
                stack.take(12).forEach { Log.w(TAG, "    at $it") }
            }
        }
        Log.w(TAG, "===== end dump #$n =====")
    }

    companion object {
        const val TAG = "MainLooperWatchdog"
    }
}
