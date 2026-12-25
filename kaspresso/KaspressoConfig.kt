package org.videolan.vlc.kaspresso

import com.kaspersky.components.alluresupport.files.attachViewHierarchyToAllureReport
import com.kaspersky.components.alluresupport.withForcedAllureSupport
import com.kaspersky.kaspresso.device.viewhierarchy.ViewHierarchyDumper
import com.kaspersky.kaspresso.idlewaiting.KautomatorWaitForIdleSettings
import com.kaspersky.kaspresso.interceptors.watcher.testcase.StepWatcherInterceptor
import com.kaspersky.kaspresso.kaspresso.Kaspresso
import com.kaspersky.kaspresso.logger.UiTestLogger
import com.kaspersky.kaspresso.params.SystemDialogsSafetyParams
import com.kaspersky.kaspresso.testcases.models.info.StepInfo
import org.videolan.vlc.kaspresso.utils.DemoMode

/**
 * Kaspresso configuration for the VLC Android UI tests.
 *
 * Show touches, pointer trail and animations are a visual demo and are OFF unless the instrumentation
 * argument `demoMode=true` is passed (see [DemoMode]). By default every animation scale is pinned to 0:
 * with animations on, endless animators on the playback screen keep the main looper busy and Espresso
 * times out waiting for idle (TC-004, docs/FINDINGS.md).
 */
object KaspressoConfig {

    /**
     * The "forced" Allure support: it registers the Allure listener itself, through KaspressoRunner (see
     * patches/build.gradle.patch), and copies the results to /sdcard/Documents/allure-results when the run is over.
     * The older `withAllureSupport` needs a runner with an Allure listener and reported "no test case running" here.
     */
    val builder: Kaspresso.Builder = Kaspresso.Builder.withForcedAllureSupport {
        // By default Kaspresso takes the keyboard for a system dialog and presses Back, which would close the search.
        systemDialogsSafetyParams = SystemDialogsSafetyParams.default().copy(shouldIgnoreKeyboard = true)

        // UiAutomator waits up to 10 s for an idle accessibility stream before every find and click. After a player
        // session VLC keeps sending events, and each call ran into the full 10 s (run 50688121654: ~99 s in the first
        // step of every audio test but the first). Espresso does the real synchronisation.
        kautomatorWaitForIdleSettings =
            KautomatorWaitForIdleSettings(waitForSelectorTimeout = 10_000, waitForIdleTimeout = 1_000)

        beforeEachTest {
            DemoMode.apply(device.uiDevice)
        }

        afterEachTest {
            DemoMode.restore(device.uiDevice)
        }
    }.apply {
        // Added here and not inside the lambda above: the interceptor lists and the dumper are filled in by the
        // factory, and only the builder it returns is guaranteed to have them.
        //
        // Allure support takes a screenshot after every step, failed ones included, and dumps the view hierarchy when a
        // whole test section fails. What is missing is the hierarchy at the moment a single step failed, which is what
        // tells a wrong matcher ("no view with id X") apart from a screen that genuinely looks wrong.
        stepWatcherInterceptors.add(DumpViewHierarchyOnStepFailure(viewHierarchyDumper, libLogger))
    }
}

/** Attaches the view hierarchy of whatever is on screen when a step fails to that step of the report. */
private class DumpViewHierarchyOnStepFailure(
    private val viewHierarchyDumper: ViewHierarchyDumper,
    private val logger: UiTestLogger,
) : StepWatcherInterceptor {

    override fun interceptAfterWithError(stepInfo: StepInfo, error: Throwable) {
        val tag = "ViewHierarchy_${stepInfo.testClassName}_step_${stepInfo.ordinal}" +
            "_failure_${error.javaClass.simpleName}"
        try {
            viewHierarchyDumper.dumpAndApply(tag) { attachViewHierarchyToAllureReport() }
        } catch (dumpFailure: Throwable) {
            // An artifact must never replace the failure it documents: thrown from here, this exception would be the
            // one the report shows instead of [error].
            logger.e("Could not dump the view hierarchy for $tag: $dumpFailure")
        }
    }
}
