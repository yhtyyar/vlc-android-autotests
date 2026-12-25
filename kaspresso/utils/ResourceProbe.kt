package org.videolan.vlc.kaspresso.utils

import android.os.Handler
import android.os.Looper
import android.util.Log
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.json.JSONArray
import org.json.JSONObject

/**
 * What VLC costs while it stays in one state (SUITE=perf). One JSON line per measurement goes to logcat under [TAG];
 * scripts/run_report.py makes the tables, with the median and the spread, see docs/REPORT.md.
 */
object ResourceProbe {

    private const val TAG = "PerfSample"
    private const val WINDOWS = 3
    private const val STUCK_AFTER_S = 20L

    /**
     * Measures [WINDOWS] windows of [seconds] each. [stillThere] is called after every one and has to fail when the app has
     * left the state, otherwise a stopped player would be reported as a cheap one.
     */
    fun measure(state: String, seconds: Int, stillThere: () -> Unit) = repeat(WINDOWS) {
        val framesBefore = TestMetrics.framesDrawn()
        val start = ResourceSample.take()
        letItRun(seconds)
        val end = ResourceSample.take()
        val frames = TestMetrics.framesDrawn() - framesBefore
        stillThere()
        log(
            JSONObject()
                .put("state", state)
                .put("wall_ms", end.atMs - start.atMs)
                .put("cpu_ms", end.cpuMs - start.cpuMs)
                .put("pss_kb", end.pssKb)
                .put("java_heap_kb", end.javaHeapKb)
                .put("native_heap_kb", end.nativeHeapKb)
                .put("frames", frames)
        )
    }

    /**
     * How much memory (PSS) stays behind each time something is done, in KB: the slope of the line through [samples], one
     * taken after every cycle. A cache that fills once bends the start of the line, a leak keeps it going up.
     */
    fun growthPerCycle(action: String, samples: List<ResourceSample>): Double {
        val middle = (samples.size - 1) / 2.0
        val average = samples.map { it.pssKb }.average()
        val growth = samples.withIndex().sumOf { (i, sample) -> (i - middle) * (sample.pssKb - average) } /
            samples.indices.sumOf { (it - middle) * (it - middle) }
        log(
            JSONObject()
                .put("cycle_of", action)
                .put("pss_kb", JSONArray(samples.map { it.pssKb }))
                .put("java_heap_kb", JSONArray(samples.map { it.javaHeapKb }))
                .put("native_heap_kb", JSONArray(samples.map { it.nativeHeapKb }))
                .put("growth_kb", growth)
        )
        return growth
    }

    private fun log(json: JSONObject) = Log.i(TAG, json.toString())

    /** Nothing to wait for here: a stretch of time is what is being measured. */
    private fun letItRun(seconds: Int) {
        val over = CountDownLatch(1)
        Handler(Looper.getMainLooper()).postDelayed({ over.countDown() }, seconds * 1_000L)
        check(over.await(seconds + STUCK_AFTER_S, TimeUnit.SECONDS)) { "the main thread did not answer in $STUCK_AFTER_S s" }
    }
}
