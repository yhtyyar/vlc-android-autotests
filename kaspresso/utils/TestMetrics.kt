package org.videolan.vlc.kaspresso.utils

import android.app.Instrumentation
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.AssumptionViolatedException
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/**
 * What one test cost: time, CPU, memory, garbage collection, threads, file descriptors and frames. One JSON line
 * per test under the logcat tag [TAG]; `scripts/run_report.py` collects them from the logcat of the run.
 *
 * The instrumentation runs inside the process of the app, so the numbers cover VLC together with the test code
 * that drives it. They are for comparing a test with itself between runs and for spotting growth from test to test,
 * not for telling how much memory VLC needs on a phone. The frame times come from an emulator that renders in
 * software, so they too are only comparable with other runs of the same emulator.
 *
 * Outermost rule: teardown counts, and so does a failure in it.
 */
class TestMetrics : TestWatcher() {

    private lateinit var start: ResourceSample
    private var setUpMs: Long? = null
    private var result = "failed"

    /** Called by the base class when the preconditions are met and the test itself is about to run. */
    fun testBodyStarts() {
        setUpMs = SystemClock.elapsedRealtime() - start.atMs
    }

    override fun starting(description: Description) {
        shell("dumpsys gfxinfo $packageName reset")
        start = ResourceSample.take()
    }

    override fun succeeded(description: Description) {
        result = "passed"
    }

    override fun skipped(e: AssumptionViolatedException, description: Description) {
        result = "skipped"
    }

    override fun finished(description: Description) {
        val end = ResourceSample.take()
        val json = JSONObject()
            .put("test", "${description.testClass?.simpleName}.${description.methodName}")
            .put("result", result)
            .put("wall_ms", end.atMs - start.atMs)
            .putOpt("setup_ms", setUpMs)
            .put("cpu_ms", end.cpuMs - start.cpuMs)
            .put("pss_before_kb", start.pssKb)
            .put("pss_after_kb", end.pssKb)
            .put("java_heap_kb", end.javaHeapKb)
            .put("native_heap_kb", end.nativeHeapKb)
            .put("threads", end.threads)
            .put("fds", end.fileDescriptors)
            .put("gc_count", end.gcCount - start.gcCount)
            .put("gc_time_ms", end.gcTimeMs - start.gcTimeMs)
        frames(shell("dumpsys gfxinfo $packageName")).forEach { (key, value) -> json.put(key, value) }
        Log.i(TAG, json.toString())
    }

    companion object {
        const val TAG = "TestMetrics"

        private val instrumentation: Instrumentation get() = InstrumentationRegistry.getInstrumentation()
        private val packageName: String get() = instrumentation.targetContext.packageName

        /** The lines of the first summary in the dump: it covers the whole process, the per-window ones follow it. */
        private val FRAME_LINES = linkedMapOf(
            "frames" to Regex("Total frames rendered: (\\d+)"),
            "janky_frames" to Regex("Janky frames: (\\d+)"),
            "frame_p50_ms" to Regex("50th percentile: (\\d+)ms"),
            "frame_p90_ms" to Regex("90th percentile: (\\d+)ms"),
            "frame_p99_ms" to Regex("99th percentile: (\\d+)ms")
        )

        /** Since the test began; 0 when the app has drawn nothing. */
        fun framesDrawn(): Long = frames(shell("dumpsys gfxinfo $packageName"))["frames"] ?: 0

        /** Empty when nothing was drawn: a percentile of no frames is a made-up number (the dump says 4950ms). */
        private fun frames(gfxinfo: String): Map<String, Long> {
            val found = FRAME_LINES.mapNotNull { (key, line) ->
                line.find(gfxinfo)?.let { key to it.groupValues[1].toLong() }
            }.toMap()
            return if (found["frames"] == 0L) mapOf("frames" to 0L) else found
        }

        private fun shell(command: String): String =
            ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
                .bufferedReader().use { it.readText() }
    }
}
