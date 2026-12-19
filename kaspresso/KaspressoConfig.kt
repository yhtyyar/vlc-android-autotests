package org.videolan.vlc.kaspresso

import com.kaspersky.components.alluresupport.withAllureSupport
import com.kaspersky.kaspresso.kaspresso.Kaspresso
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
        beforeEachTest {
            DemoMode.apply(device.uiDevice)
        }

        afterEachTest {
            try {
                DemoMode.restore(device.uiDevice)
            } catch (e: Exception) {
                // the device may have gone away
            }
        }
    }
}
