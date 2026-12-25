package org.videolan.vlc.kaspresso.utils

import android.os.Handler
import android.os.Looper
import android.os.MessageQueue
import android.os.SystemClock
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
 * When the main thread has not been idle for [BUSY_MS], it asks [RedrawProbe] once per test which views keep it drawing.
 * Read-only; does not touch the app state. The CI script copies the lines to ci-artifacts.
 */
class MainLooperWatchdog(private val testName: String) {
    private val stopped = CountDownLatch(1)

    private val main = Handler(Looper.getMainLooper())

    @Volatile
    private var idleAt = SystemClock.uptimeMillis()

    private val idleMark = MessageQueue.IdleHandler { true.also { idleAt = SystemClock.uptimeMillis() } }

    fun start() {
        Looper.getMainLooper().queue.addIdleHandler(idleMark)
        thread(name = THREAD_NAME, isDaemon = true) {
            val startedAt = SystemClock.uptimeMillis()
            var dumps = 0
            var probed = false
            while (!stopped.await(CHECK_EVERY_MS, TimeUnit.MILLISECONDS)) {
                val now = SystemClock.uptimeMillis()
                if (!probed && now - idleAt > BUSY_MS) {
                    probed = true
                    main.post { probeRedraws() }
                }
                // Wakes a sleeping thread, so that the idle mark is as old as the last check and not as the last message.
                main.post { }
                if (dumps < MAX_DUMPS && now - startedAt > FIRST_DUMP_AFTER_MS + dumps * INTERVAL_MS) dump(++dumps)
            }
        }
    }

    fun stop() {
        stopped.countDown()
        Looper.getMainLooper().queue.removeIdleHandler(idleMark)
    }

    private fun probeRedraws() = RedrawProbe { lines ->
        Log.w(TAG, "===== $testName: the main thread has not been idle for ${BUSY_MS / 1000} s =====")
        lines.forEach { Log.w(TAG, "  $it") }
        Log.w(TAG, "===== end of the redraws =====")
    }.start()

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
        private const val CHECK_EVERY_MS = 2_000L
        private const val BUSY_MS = 15_000L
    }
}
