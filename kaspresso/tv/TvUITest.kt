package org.videolan.vlc.kaspresso.tv

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.IdlingPolicies
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.rule.GrantPermissionRule
import androidx.test.runner.AndroidJUnit4
import androidx.test.uiautomator.Configurator
import com.kaspersky.kaspresso.testcases.api.testcase.TestCase
import java.util.concurrent.TimeUnit
import org.junit.Before
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.videolan.resources.util.startMedialibrary
import org.videolan.television.ui.MainTvActivity
import org.videolan.tools.KEY_SHOW_UPDATE
import org.videolan.tools.KEY_SHOW_WHATS_NEW
import org.videolan.tools.Settings
import org.videolan.tools.putSingle
import org.videolan.vlc.kaspresso.KaspressoConfig
import org.videolan.vlc.kaspresso.utils.MainLooperWatchdog
import org.videolan.vlc.util.TestCoroutineContextProvider

/**
 * Base class of the Android TV tests: the same app, a different front door.
 *
 * VLC ships one APK. On a phone it opens `MainActivity`; on a television the launcher opens
 * `MainTvActivity`, the leanback UI of the `application/television` module, which the app module already
 * depends on. Nothing stops that activity from starting on a phone image, and the D-pad keys the tests send
 * are ordinary key events, so the suite runs on both; the TV emulator image is what makes the run realistic
 * (`.github/workflows/emulator-tv.yml`), and [isTelevision] records which one it was.
 *
 * This is deliberately a second base class and not a subclass of
 * [org.videolan.vlc.kaspresso.KaspressoUITest]: that one hard-codes `ActivityScenarioRule(MainActivity)` as a
 * typed property, so there is nothing to override. The preconditions below are the same ones, and once the TV
 * suite has proven itself on CI the two should share a single base. Until then the duplication is honest and
 * small; see docs/ANDROID_TV.md.
 */
@RunWith(AndroidJUnit4::class)
abstract class TvUITest : TestCase(KaspressoConfig.builder) {

    companion object {
        const val VLC_PACKAGE = "org.videolan.vlc.debug"

        private const val UI_AUTOMATOR_IDLE_TIMEOUT_MS = 1_000L

        private const val LOG_TAG = "TvUITest"

        private fun buildPermissionList(): Array<String> {
            val permissions = mutableListOf("android.permission.READ_EXTERNAL_STORAGE")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                permissions.add("android.permission.READ_MEDIA_VIDEO")
                permissions.add("android.permission.READ_MEDIA_AUDIO")
                permissions.add("android.permission.POST_NOTIFICATIONS")
            }
            return permissions.toTypedArray()
        }
    }

    @get:Rule(order = -1)
    val hangWatchdog = object : ExternalResource() {
        override fun before() {
            watchdog = MainLooperWatchdog(this@TvUITest.javaClass.simpleName).also { it.start() }
        }

        override fun after() {
            watchdog?.stop()
        }
    }

    @get:Rule(order = 0)
    val storagePermissionGrant: GrantPermissionRule = GrantPermissionRule.grant(*buildPermissionList())

    /** Same preconditions as the phone suite: no update dialog, no "What's new", all-files access. */
    @get:Rule(order = 1)
    val appPreconditions = object : ExternalResource() {
        override fun before() {
            Settings.getInstance(context).putSingle(KEY_SHOW_UPDATE, false)
            Settings.getInstance(context).putSingle(KEY_SHOW_WHATS_NEW, false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                device.uiDevice.executeShellCommand("appops set --uid $VLC_PACKAGE MANAGE_EXTERNAL_STORAGE allow")
            }
        }
    }

    @get:Rule(order = 2)
    val activityRule = ActivityScenarioRule(MainTvActivity::class.java)

    protected val context: Context = ApplicationProvider.getApplicationContext()

    /**
     * True on a real leanback image. Written to logcat at the start of every test and never used to weaken an
     * assertion: the suite also runs on a phone image, and the report should say which one it was rather than
     * call a phone run an Android TV run (scripts/ci_emulator_tv_tests.sh writes the same into device.txt).
     */
    protected val isTelevision: Boolean
        get() = context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)

    private var watchdog: MainLooperWatchdog? = null

    @Before
    fun tvSetUp() {
        IdlingPolicies.setMasterPolicyTimeout(3, TimeUnit.MINUTES)
        IdlingPolicies.setIdlingResourceTimeout(3, TimeUnit.MINUTES)
        // The leanback UI animates its focus the whole time, so Espresso's idle wait is the wrong clock here;
        // the TV tests wait for the focus itself (see Remote), and UiAutomator must not add ten seconds a call.
        Configurator.getInstance().waitForIdleTimeout = UI_AUTOMATOR_IDLE_TIMEOUT_MS
        device.uiDevice.executeShellCommand("settings put system screen_off_timeout 1800000")
        context.startMedialibrary(coroutineContextProvider = TestCoroutineContextProvider())
        Log.i(LOG_TAG, "leanback image: $isTelevision (API ${Build.VERSION.SDK_INT})")
        beforeTest()
    }

    protected open fun beforeTest() {}
}
