package org.videolan.vlc.kaspresso

import com.kaspersky.components.alluresupport.withAllureSupport
import com.kaspersky.kaspresso.device.viewhierarchy.ViewHierarchyDumper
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

    val builder: Kaspresso.Builder = Kaspresso.Builder.withAllureSupport {
        // By default Kaspresso takes the keyboard for a system dialog and presses Back, which would close the search.
        systemDialogsSafetyParams = SystemDialogsSafetyParams.default().copy(shouldIgnoreKeyboard = true)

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
        // Allure support already screenshots every step, failed ones included (ScreenshotStepInterceptor), and
        // dumps the view hierarchy when a whole test section fails (DumpViewsTestInterceptor). What is missing is
        // the hierarchy at the moment a single step failed, which is what tells a wrong matcher ("no view with id
        // X") apart from a screen that genuinely looks wrong. ci_emulator_tests.sh pulls both from /sdcard/Documents.
        stepWatcherInterceptors.add(DumpViewHierarchyOnStepFailure(viewHierarchyDumper, libLogger))
    }
}

/**
 * Writes the view hierarchy of whatever is on screen when a step fails, next to the screenshot Kaspresso
 * takes of the same step (same name stem: `<test class>_step_<n>_failure_<exception>`).
 */
private class DumpViewHierarchyOnStepFailure(
    private val viewHierarchyDumper: ViewHierarchyDumper,
    private val logger: UiTestLogger,
) : StepWatcherInterceptor {

    override fun interceptAfterWithError(stepInfo: StepInfo, error: Throwable) {
        val tag = "ViewHierarchy_${stepInfo.testClassName}_step_${stepInfo.ordinal}" +
            "_failure_${error.javaClass.simpleName}"
        try {
            viewHierarchyDumper.dump(tag)
        } catch (dumpFailure: Throwable) {
            // An artifact must never replace the failure it documents. Writing to the artifacts directory does fail
            // on the API 30 CI emulator (docs/FINDINGS.md, Allure results), and that exception, thrown from here,
            // would be the one the report shows instead of [error].
            logger.e("Could not dump the view hierarchy for $tag: $dumpFailure")
        }
    }
}
