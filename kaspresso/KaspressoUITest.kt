package org.videolan.vlc.kaspresso

import android.app.Activity
import android.os.Build
import android.os.PowerManager
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.IdlingPolicies
import androidx.test.rule.GrantPermissionRule
import androidx.test.runner.AndroidJUnit4
import com.kaspersky.kaspresso.testcases.api.testcase.TestCase
import com.kaspersky.kaspresso.testcases.core.testcontext.BaseTestContext
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.videolan.resources.util.startMedialibrary
import org.videolan.tools.KEY_SHOW_UPDATE
import org.videolan.tools.KEY_SHOW_WHATS_NEW
import org.videolan.tools.Settings
import org.videolan.tools.putSingle
import org.videolan.vlc.gui.MainActivity
import org.videolan.vlc.kaspresso.utils.AppSettingsSnapshot
import org.videolan.vlc.kaspresso.utils.EndlessRedraw
import org.videolan.vlc.kaspresso.utils.MainLooperWatchdog
import org.videolan.vlc.kaspresso.utils.TestMetrics
import org.videolan.vlc.util.TestCoroutineContextProvider

/**
 * Base class of every UI test: the state of the device and of the app before a test, and the cleanup after it.
 *
 *  - the permissions VLC asks for in its onboarding are granted, its update and "What's new" windows are off;
 *  - the settings of the app are saved before the test and put back after it, so the order of tests does not matter;
 *  - animations, touch marks and the long-press timeout are handled by [org.videolan.vlc.kaspresso.utils.DemoMode];
 *  - a hang is reported by [MainLooperWatchdog], the cost of the test by [TestMetrics];
 *  - a defect of VLC that keeps the main thread busy on a still screen is switched off, see [EndlessRedraw].
 *
 * A test starts on [startActivity].
 */
@RunWith(AndroidJUnit4::class)
abstract class KaspressoUITest : TestCase(KaspressoConfig.builder) {

    companion object {
        const val VLC_PACKAGE = "org.videolan.vlc.debug"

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

    /** ======== JUnit Rules ======== */

    /** Outermost rule: the cost of a test includes its preconditions and its teardown. */
    @get:Rule(order = -2)
    val metrics = TestMetrics()

    /**
     * Outside everything but the metrics: the watchdog covers the whole test, including @After and the activity
     * rule's teardown, where a run once stood still for 29 minutes with nothing in the logs.
     */
    @get:Rule(order = -1)
    val hangWatchdog = object : ExternalResource() {
        override fun before() {
            watchdog = MainLooperWatchdog(this@KaspressoUITest.javaClass.simpleName).also { it.start() }
        }

        override fun after() {
            watchdog?.stop()
        }
    }

    @get:Rule(order = 0)
    val storagePermissionGrant: GrantPermissionRule =
        GrantPermissionRule.grant(*buildPermissionList())

    /**
     * The state of the app before its activity starts:
     *  - the "Auto update" question of the debug build and the "What's new" sheet are off: on a clean install the sheet
     *    covered the main screen after a start from the launcher (seen on the CI emulator, AppLaunchTest);
     *  - on Android 11+ VLC works with access to all files (MANAGE_EXTERNAL_STORAGE), which its onboarding asks for.
     *    Without it the media library does not see the test files. The app-op is what the switch in the system settings
     *    sets.
     */
    @get:Rule(order = 1)
    val appPreconditions = object : ExternalResource() {
        private lateinit var settings: AppSettingsSnapshot

        override fun before() {
            Settings.getInstance(context).putSingle(KEY_SHOW_UPDATE, false)
            Settings.getInstance(context).putSingle(KEY_SHOW_WHATS_NEW, false)
            settings = AppSettingsSnapshot.take(context)
            EndlessRedraw.prevent()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                device.uiDevice.executeShellCommand("appops set --uid $VLC_PACKAGE MANAGE_EXTERNAL_STORAGE allow")
            }
        }

        /** The activity is closed by now (its rule is the inner one), so nothing on screen reacts to the restore. */
        override fun after() {
            EndlessRedraw.stopPreventing()
            settings.restore(context)
        }
    }

    /** The screen a test starts from; null when the test opens the app itself. */
    protected open val startActivity: Class<out Activity>? = MainActivity::class.java

    private var opened: ActivityScenario<out Activity>? = null

    @get:Rule(order = 2)
    val activityUnderTest = object : ExternalResource() {
        override fun before() = launchStartActivity()

        override fun after() {
            opened?.close()
            opened = null
        }
    }

    /** Closes the screen under test for good and opens a new one: what it shows now has been read from the storage. */
    protected fun reopenStartActivity() {
        opened?.close()
        launchStartActivity()
    }

    private fun launchStartActivity() {
        opened = startActivity?.let { ActivityScenario.launch(it) }
    }

    /** ======== Common properties ======== */

    protected val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    private var watchdog: MainLooperWatchdog? = null

    private val wakeLock: PowerManager.WakeLock by lazy {
        val pm = context.getSystemService(android.content.Context.POWER_SERVICE) as PowerManager
        pm.newWakeLock(
            PowerManager.SCREEN_DIM_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
            "vlc:kaspresso:keepScreenOn"
        ).apply { setReferenceCounted(false) }
    }

    /** ======== Lifecycle ======== */

    @Before
    fun baseSetUp() {
        // A minute, not more: an interaction that waits for idle is retried by Kaspresso, and with three minutes a dialog
        // that never stops drawing (DeleteDialogScreen) cost a test more than six.
        IdlingPolicies.setMasterPolicyTimeout(1, TimeUnit.MINUTES)
        IdlingPolicies.setIdlingResourceTimeout(1, TimeUnit.MINUTES)

        @Suppress("DEPRECATION")
        if (!wakeLock.isHeld) {
            wakeLock.acquire(15 * 60 * 1000L)
        }
        device.uiDevice.executeShellCommand("settings put system screen_off_timeout 1800000")

        // Scans the storage in the background; the fixtures wait for the result they need.
        context.startMedialibrary(coroutineContextProvider = TestCoroutineContextProvider())

        beforeTest()
        metrics.testBodyStarts()
    }

    @After
    fun baseTearDown() {
        // Closing the activity starts with Instrumentation.waitForIdleSync(), and a screen that keeps drawing never lets
        // it end: run 50681716548 stood there for 29 minutes. A hidden activity does not draw, so the app is left first.
        // The one redraw whose cause is known is off by now (EndlessRedraw); this is for the others.
        device.uiDevice.pressHome()
        @Suppress("DEPRECATION")
        if (wakeLock.isHeld) {
            wakeLock.release()
        }
    }

    /** For a base class of a group of tests: runs last in the setup, after the device and the app are ready. */
    protected open fun beforeTest() {}

    /**
     * `before { ... }` for a test that leaves nothing behind but settings, which the rules of this class put back.
     * Kaspresso wants an `after` with every `before`, and an empty one in each test would look like a forgotten one.
     */
    protected fun prepare(actions: BaseTestContext.() -> Unit) = before(actions = actions).after { }
}
