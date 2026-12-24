package org.videolan.vlc.kaspresso

import com.kaspersky.components.alluresupport.withAllureSupport
import com.kaspersky.kaspresso.kaspresso.Kaspresso
import com.kaspersky.kaspresso.params.SystemDialogsSafetyParams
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
    }
}
