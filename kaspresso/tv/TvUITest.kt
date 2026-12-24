package org.videolan.vlc.kaspresso.tv

import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.test.ext.junit.rules.ActivityScenarioRule
import org.videolan.television.ui.MainTvActivity
import org.videolan.vlc.kaspresso.KaspressoUITest

/**
 * Base class of the Android TV tests: the same app and the same preconditions, a different front door.
 *
 * VLC ships one APK. On a phone it opens `MainActivity`; on a television the launcher opens
 * `MainTvActivity`, the leanback UI of the `application/television` module, which the app module already
 * depends on. Nothing stops that activity from starting on a phone image, and the D-pad keys the tests send
 * are ordinary key events, so the suite runs on both; the TV emulator image is what makes the run realistic
 * (`.github/workflows/emulator-tv.yml`).
 */
abstract class TvUITest : KaspressoUITest() {

    override val activityRule: ActivityScenarioRule<out Activity> = ActivityScenarioRule(MainTvActivity::class.java)

    /**
     * Which image this was, written to logcat and never used to weaken an assertion: the report should not call
     * a run on a phone image an Android TV run (scripts/ci_emulator_tv_tests.sh writes the same into device.txt).
     */
    override fun beforeTest() {
        val leanback = context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
        Log.i("TvUITest", "leanback image: $leanback (API ${Build.VERSION.SDK_INT})")
    }
}
