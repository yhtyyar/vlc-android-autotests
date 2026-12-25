package org.videolan.vlc.kaspresso.utils

import android.content.res.Resources
import android.os.Build
import android.os.Debug
import android.os.Environment
import android.view.Choreographer
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.inspector.WindowInspector
import android.widget.ProgressBar
import java.io.File
import java.util.WeakHashMap

/**
 * Answers "which view keeps the screen drawing": for [FRAMES] frames it notes the views that asked for a new layout,
 * the views marked for redraw and the views that moved, and reports how many of the frames each of them was in.
 *
 * Of the first two only the deepest views are counted: a request marks every parent up to the window. A view that is
 * moved, scaled or faded is not marked itself, only its parents are, which is why the moves are counted separately. Views
 * that are not shown are left out of the redraws: nothing draws them, so their mark never goes away (run 51792532524
 * blamed the hidden progress bar of the media scan in 59 frames of 60). To be used on the main thread.
 *
 * The flags tell what is redrawn, not who asked for it: a view inside a hidden parent redraws the window just as well and
 * leaves no trace in the views on screen (run 51798241770). So the first probe of a run also records the methods called
 * during its frames, to Documents/redraw.trace among the artifacts; the callers of View.invalidate are in it.
 *
 * Reads flags and changes nothing, but it does ask for the frames it counts, so an idle screen is reported as frames
 * in which no view asked for anything.
 */
class RedrawProbe(private val report: (List<String>) -> Unit) {

    private val layouts = mutableMapOf<String, Int>()
    private val redraws = mutableMapOf<String, Int>()
    private val moves = mutableMapOf<String, Int>()
    private val places = WeakHashMap<View, List<Float>>()
    private val observed = mutableListOf<Pair<View, ViewTreeObserver.OnPreDrawListener>>()
    private var frames = 0
    private var tracing = false

    fun start() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return report(listOf("needs Android 10"))
        WindowInspector.getGlobalWindowViews().forEach { window ->
            // After the layout and before the drawing: what is dirty now is what this frame is drawn for.
            val listener = ViewTreeObserver.OnPreDrawListener {
                count(window, redraws) { it.isDirty && it.isShown }
                countMoves(window)
                true
            }
            window.viewTreeObserver.addOnPreDrawListener(listener)
            observed += window to listener
        }
        startTrace()
        // Before the layout, which takes the requests off.
        Choreographer.getInstance().postFrameCallback(object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                observed.forEach { (window, _) -> count(window, layouts) { it.isLayoutRequested } }
                if (++frames < FRAMES) Choreographer.getInstance().postFrameCallback(this) else finish()
            }
        })
    }

    private fun startTrace() {
        if (traced) return
        traced = true
        val folder = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
        // Without the trace the probe still has its counts, so a full or read-only storage must not fail the test.
        tracing = runCatching {
            folder.mkdirs()
            Debug.startMethodTracing(File(folder, TRACE_FILE).path, TRACE_BYTES)
        }.isSuccess
    }

    private fun finish() {
        if (tracing) Debug.stopMethodTracing()
        observed.forEach { (window, listener) -> window.viewTreeObserver.removeOnPreDrawListener(listener) }
        val spinning = observed.flatMap { (window, _) -> tree(window) }
            .filter { it is ProgressBar && it.isIndeterminate && it.visibility == View.VISIBLE }
            .map { "endless progress bar: ${describe(it)}" }
        report(lines("asked for a layout", layouts) + lines("redrawn", redraws) + lines("moved", moves) + spinning)
    }

    private fun tree(view: View): List<View> =
        listOf(view) + ((view as? ViewGroup)?.let { group -> (0 until group.childCount).flatMap { tree(group.getChildAt(it)) } }.orEmpty())

    private fun countMoves(window: View) = tree(window).forEach { view ->
        val place = with(view) {
            listOf(left.toFloat(), top.toFloat(), translationX, translationY, scaleX, scaleY, rotation, alpha, scrollX.toFloat(), scrollY.toFloat())
        }
        val before = places.put(view, place)
        if (before != null && before != place) moves.merge(describe(view), 1, Int::plus)
    }

    private fun lines(what: String, counts: Map<String, Int>) =
        counts.entries.sortedByDescending { it.value }.take(10).map { (view, count) -> "$what in $count of $frames frames: $view" }
            .ifEmpty { listOf("$what: no view in $frames frames") }

    private fun count(view: View, counts: MutableMap<String, Int>, marked: (View) -> Boolean) {
        if (!marked(view)) return
        val children = (view as? ViewGroup)?.let { group -> (0 until group.childCount).map(group::getChildAt).filter(marked) }
        if (children.isNullOrEmpty()) counts.merge(describe(view), 1, Int::plus)
        else children.forEach { count(it, counts, marked) }
    }

    /** The view and the parents with an id above it, the way to find it in the layouts of VLC. */
    private fun describe(view: View): String {
        val path = generateSequence(view) { it.parent as? View }.map(::nameOf).filterNotNull().take(4).joinToString(" < ")
        return "${view.javaClass.simpleName} ${if (view.isShown) "shown" else "not shown"}, ${view.width}x${view.height}: $path"
    }

    private fun nameOf(view: View): String? = if (view.id == View.NO_ID) null else try {
        view.resources.getResourceEntryName(view.id)
    } catch (e: Resources.NotFoundException) {
        null
    }

    private companion object {
        const val FRAMES = 60
        const val TRACE_FILE = "redraw.trace"
        const val TRACE_BYTES = 32 * 1024 * 1024
        var traced = false
    }
}
