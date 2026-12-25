package org.videolan.vlc.kaspresso.utils

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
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

    /**
     * How many times the screen in front was drawn in the quietest of [SECONDS] seconds: 0 for a screen that comes to rest.
     * The quietest one, because a list that is still loading its pictures is drawn for a reason.
     */
    fun framesInTheQuietestSecond(): Int {
        val main = Handler(Looper.getMainLooper())
        val perSecond = LinkedBlockingQueue<Int>()
        lateinit var window: View
        var frames = 0
        val onDraw = ViewTreeObserver.OnDrawListener { frames++ }
        val everySecond = object : Runnable {
            override fun run() {
                perSecond += frames
                frames = 0
                main.postDelayed(this, 1_000)
            }
        }
        onMainThread { activity ->
            window = activity.window.decorView
            window.viewTreeObserver.addOnDrawListener(onDraw)
            main.postDelayed(everySecond, 1_000)
        }
        try {
            return (1..SECONDS).minOf {
                checkNotNull(perSecond.poll(STUCK_AFTER_S, TimeUnit.SECONDS)) { "the main thread did not answer in $STUCK_AFTER_S s" }
            }
        } finally {
            main.post {
                main.removeCallbacks(everySecond)
                window.viewTreeObserver.removeOnDrawListener(onDraw)
            }
        }
    }

    /** Where the button is and what it is tied to: the part of the screen the two rules argue about. */
    fun describeTheButton(): String {
        var text = "no button"
        onMainThread { activity ->
            val button = activity.findViewById<View>(R.id.fab) ?: return@onMainThread
            val place = button.layoutParams as? CoordinatorLayout.LayoutParams ?: return@onMainThread
            text = "button ${boundsOf(button)} tied to " + listOf(place.anchorId, R.id.navigation, R.id.audio_player_container)
                .mapNotNull { activity.findViewById<View>(it) }
                .joinToString { "${activity.resources.getResourceEntryName(it.id)} ${boundsOf(it)}" }
        }
        return text
    }

    private fun boundsOf(view: View) =
        "${view.top}..${view.bottom} ${if (view.visibility == View.VISIBLE) "visible" else "not visible"}"

    private fun keepClearOfTheBar(activity: Activity, on: Boolean) {
        val place = activity.findViewById<View>(R.id.fab)?.layoutParams as? CoordinatorLayout.LayoutParams ?: return
        place.dodgeInsetEdges = if (on) Gravity.BOTTOM else Gravity.NO_GRAVITY
    }

    private fun onMainThread(action: (Activity) -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync {
        action(monitor.getActivitiesInStage(Stage.RESUMED).single())
    }
}
