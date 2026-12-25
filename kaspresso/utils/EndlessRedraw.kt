package org.videolan.vlc.kaspresso.utils

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleCallback
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import org.videolan.vlc.R

/**
 * The main screen of VLC draws itself in every frame while the round button (`fab`) is shown above the bottom bar, though
 * nothing on it changes (docs/FINDINGS.md, "The main screen is redrawn without end").
 *
 * `main.xml` ties the button to the top of the bar (`layout_anchor`) and also tells it to keep clear of the bar with its
 * margin (`layout_dodgeInsetEdges`). Before each frame CoordinatorLayout puts the button on the bar and then lifts it off
 * again; each of the two moves asks for the next frame.
 *
 * Where a frame takes the emulator longer than the 16 ms it has, the main thread is never idle, and Espresso waits for an
 * idle one before every action. So the suite takes the second rule away from the button in every activity ([prevent]): it
 * sits 16 dp lower and nothing else changes. One test puts the rule back and counts the frames, StillScreenTest.
 */
object EndlessRedraw {

    private const val SECONDS = 10
    private const val STUCK_AFTER_S = 20L

    private val monitor get() = ActivityLifecycleMonitorRegistry.getInstance()

    private val withoutTheRule = ActivityLifecycleCallback { activity, stage ->
        if (stage == Stage.CREATED) keepClearOfTheBar(activity, false)
    }

    /** From now on every activity is opened without the rule. */
    fun prevent() = monitor.addLifecycleCallback(withoutTheRule)

    fun stopPreventing() = monitor.removeLifecycleCallback(withoutTheRule)

    /** The screen in front as VLC ships it ([on]) or without the rule. */
    fun switch(on: Boolean) = onMainThread { activity ->
        keepClearOfTheBar(activity, on)
        activity.window.decorView.invalidate()
    }

    /** One second of a screen: how many times it was drawn, and what stood on the lower half of it at the end. */
    data class Second(val frames: Int, val shown: String)

    /**
     * How many times the screen in front was drawn in the quietest of [SECONDS] seconds: 0 for a screen that comes to rest.
     * The quietest one, because a list that is still loading its pictures is drawn for a reason.
     */
    fun framesInTheQuietestSecond(): Int {
        val counter = Counter(SECONDS)
        onMainThread { counter.start(it) }
        return counter.seconds().minOf { it.frames }
    }

    /**
     * Counts from the moment the next screen is in front. To be called before that screen is opened: ActivityScenario
     * returns from launch() only when the main thread is idle, so what kept it busy is over by then (run 51853378029).
     */
    fun watchTheNextScreen(seconds: Int): Counter = Counter(seconds).also { counter ->
        counter.onOpened = ActivityLifecycleCallback { activity, stage ->
            if (stage == Stage.RESUMED) counter.start(activity)
        }.also { monitor.addLifecycleCallback(it) }
    }

    class Counter(private val seconds: Int) {
        /** The monitor keeps only a weak reference to its callbacks. */
        internal var onOpened: ActivityLifecycleCallback? = null

        private val main = Handler(Looper.getMainLooper())
        private val counted = LinkedBlockingQueue<Second>()
        private var frames = 0
        private var started = false

        /** On the main thread. */
        internal fun start(activity: Activity) {
            if (started) return
            started = true
            val window = activity.window.decorView
            val onDraw = ViewTreeObserver.OnDrawListener { frames++ }
            window.viewTreeObserver.addOnDrawListener(onDraw)
            main.postDelayed(object : Runnable {
                private var left = seconds

                override fun run() {
                    counted += Second(frames, lowerHalfOf(activity))
                    frames = 0
                    if (--left > 0) main.postDelayed(this, 1_000) else window.viewTreeObserver.removeOnDrawListener(onDraw)
                }
            }, 1_000)
        }

        /** Waits for the rest of the seconds. */
        fun seconds(): List<Second> = try {
            List(seconds) {
                checkNotNull(counted.poll(STUCK_AFTER_S, TimeUnit.SECONDS)) { "the main thread did not answer in $STUCK_AFTER_S s" }
            }
        } finally {
            onOpened?.let { monitor.removeLifecycleCallback(it) }
        }
    }

    /** The parts of the main screen that the round button has to make room for, and the button itself. */
    private fun lowerHalfOf(activity: Activity): String {
        val screen = activity.findViewById<ViewGroup>(R.id.coordinator) ?: return "no coordinator"
        return (0 until screen.childCount).map { screen.getChildAt(it) }
            .filter { it.isShown && it.height > 0 && it.top > screen.height / 2 }
            .joinToString { view ->
                val name = if (view.id == View.NO_ID) view.javaClass.simpleName else activity.resources.getResourceEntryName(view.id)
                "$name ${view.top}..${view.bottom}"
            }
    }

    private fun keepClearOfTheBar(activity: Activity, on: Boolean) {
        val place = activity.findViewById<View>(R.id.fab)?.layoutParams as? CoordinatorLayout.LayoutParams ?: return
        place.dodgeInsetEdges = if (on) Gravity.BOTTOM else Gravity.NO_GRAVITY
    }

    private fun onMainThread(action: (Activity) -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync {
        action(monitor.getActivitiesInStage(Stage.RESUMED).single())
    }
}
