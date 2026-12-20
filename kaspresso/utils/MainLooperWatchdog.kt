package org.videolan.vlc.kaspresso.utils

import android.os.Looper
import android.util.Log
import android.util.LogPrinter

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
    @Volatile private var running = false
    private var thread: Thread? = null

    fun start() {
        running = true
        thread = Thread({
            var dumps = 0
            var wait = FIRST_DUMP_AFTER_MS
            while (running && dumps < MAX_DUMPS) {
                try {
                    Thread.sleep(wait)
                } catch (e: InterruptedException) {
                    return@Thread
                }
                if (!running) return@Thread
                dump(++dumps)
                wait = INTERVAL_MS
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
        private const val FIRST_DUMP_AFTER_MS = 90_000L
        private const val INTERVAL_MS = 60_000L
        private const val MAX_DUMPS = 6
    }
}
