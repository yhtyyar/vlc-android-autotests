package org.videolan.vlc.kaspresso.utils

import android.content.res.Resources
import android.os.Build
import android.view.Choreographer
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.inspector.WindowInspector

/**
 * Answers "which view keeps the screen drawing": for [FRAMES] frames it notes the views that asked for a new layout
 * and the views marked for redraw, and reports how many of the frames each of them was in.
 *
 * Only the deepest views are counted: a request marks every parent up to the window. To be used on the main thread.
 * Reads flags and changes nothing, but it does ask for the frames it counts, so an idle screen is reported as frames
 * in which no view asked for anything.
 */
class RedrawProbe(private val report: (List<String>) -> Unit) {

    private val layouts = mutableMapOf<String, Int>()
    private val redraws = mutableMapOf<String, Int>()
    private val observed = mutableListOf<Pair<View, ViewTreeObserver.OnPreDrawListener>>()
    private var frames = 0

    fun start() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return report(listOf("needs Android 10"))
        WindowInspector.getGlobalWindowViews().forEach { window ->
            // After the layout and before the drawing: what is dirty now is what this frame is drawn for.
            val listener = ViewTreeObserver.OnPreDrawListener { true.also { count(window, redraws) { it.isDirty } } }
            window.viewTreeObserver.addOnPreDrawListener(listener)
            observed += window to listener
        }
        // Before the layout, which takes the requests off.
        Choreographer.getInstance().postFrameCallback(object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                observed.forEach { (window, _) -> count(window, layouts) { it.isLayoutRequested } }
                if (++frames < FRAMES) Choreographer.getInstance().postFrameCallback(this) else finish()
            }
        })
    }

    private fun finish() {
        observed.forEach { (window, listener) -> window.viewTreeObserver.removeOnPreDrawListener(listener) }
        report(lines("asked for a layout", layouts) + lines("redrawn", redraws))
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
    }
}
