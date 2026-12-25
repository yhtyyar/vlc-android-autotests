package org.videolan.vlc.kaspresso.tests

import android.net.ConnectivityManager
import androidx.test.platform.app.InstrumentationRegistry
import com.kaspersky.kaspresso.testcases.core.testcontext.BaseTestContext
import com.kaspersky.kaspresso.testcases.core.testcontext.TestContext
import io.qameta.allure.kotlin.Description
import io.qameta.allure.kotlin.Epic
import io.qameta.allure.kotlin.Feature
import io.qameta.allure.kotlin.Severity
import io.qameta.allure.kotlin.SeverityLevel
import io.qameta.allure.kotlin.Story
import org.junit.Test
import org.videolan.vlc.kaspresso.KaspressoUITest
import org.videolan.vlc.kaspresso.screens.MainScreen
import org.videolan.vlc.kaspresso.screens.MoreScreen
import org.videolan.vlc.kaspresso.screens.NetworkStreamScreen
import org.videolan.vlc.kaspresso.utils.AdbServerSupport
import org.videolan.vlc.kaspresso.utils.PlaybackProbe
import org.videolan.vlc.kaspresso.utils.awaitPlayback
import org.videolan.vlc.kaspresso.utils.ensureAppIsOpen
import org.videolan.vlc.kaspresso.utils.isOnScreen
import org.videolan.vlc.kaspresso.utils.pressSystemBack

/**
 * TC-011: a live stream loses the network while it plays, and is played again once the network is back.
 *
 * `device.network` switches Wi-Fi and mobile data of the device, so the app meets a real loss of connectivity and not a
 * mocked one. The command goes through Kaspresso's ADB server on the host ([AdbServerSupport]): an app that targets
 * API 29 or later cannot switch Wi-Fi itself.
 *
 * The stream comes from the host too (scripts/live_stream.py): it is sent at the speed it is played, like a radio
 * station, because a plain file would be in the buffer of the player before the network goes away.
 */
@Epic("VLC Android")
@Feature("Network streams")
class NetworkLossTest : KaspressoUITest() {

    private companion object {
        /** 10.0.2.2 is the host as the emulator sees it. Another stream: `-e streamUrl <url>`. */
        const val DEFAULT_STREAM = "http://10.0.2.2:8089/live.mp3"

        /** Opening a stream over the network is slower than opening a local file. */
        const val STREAM_START_TIMEOUT_MS = 90_000L

        /** How long the stream may still move after the network is gone (what libvlc had buffered). */
        const val STALL_TIMEOUT_MS = 60_000L
        const val STALL_POLL_MS = 2_000L
    }

    private val streamUrl: String
        get() = InstrumentationRegistry.getArguments().getString("streamUrl") ?: DEFAULT_STREAM

    /** Whatever happens, the device is left online and the player stopped for the tests that come after. */
    private fun streamTest(steps: TestContext<Unit>.() -> Unit) = before {
        PlaybackProbe.reset()
    }.after {
        device.network.enable()
        PlaybackProbe.reset()
    }.run(steps)

    @Test
    @Story("Network loss")
    @Severity(SeverityLevel.CRITICAL)
    @Description(
        "TC-011: a stream that is playing stops moving when Wi-Fi and mobile data go away, the app stays " +
            "usable, and the same stream plays again once the network is back."
    )
    fun aStreamStopsWithoutNetworkAndPlaysAgainAfterwards() {
        AdbServerSupport.require("device.network (switching Wi-Fi and mobile data)")
        streamTest {
            step("Start the stream $streamUrl") {
                openStreamsScreen()
                playStream(streamUrl)
                awaitPlayback("the stream plays", STREAM_START_TIMEOUT_MS) { it.playing && it.playerTimeMs > 0 }
            }

            step("Lose the network: the stream stops moving") {
                device.network.disable()
                awaitStalledPlayback()
            }

            step("Get the network back and play the stream again") {
                device.network.enable()
                awaitNetwork()
                openStreamsScreen()
                playStream(streamUrl)
                awaitPlayback("the stream plays again", STREAM_START_TIMEOUT_MS) { it.playing && it.playerTimeMs > 0 }
            }
        }
    }

    /**
     * Back out of what the stream opened: a video stream is played by VideoPlayerActivity, over the main
     * screen and its navigation bar, and a stream that died can leave an error dialog on the way out. Both go
     * away with Back, and the Video tab of the navigation bar is the sign that the main screen is there again.
     * Before the first stream there is nothing to leave and no Back is pressed.
     */
    private fun BaseTestContext.leaveWhateverIsOverTheMainScreen() {
        flakySafely(timeoutMs = 30_000, intervalMs = 2_000, failureMessage = "The main screen did not come back") {
            if (!isOnScreen("nav_video")) {
                pressSystemBack()
                throw AssertionError("the navigation bar is not shown yet")
            }
        }
    }

    /** `svc wifi enable` returns at once, the device is online some seconds later. */
    private fun BaseTestContext.awaitNetwork() {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        flakySafely(timeoutMs = 60_000, intervalMs = 1_000, failureMessage = "The device did not get back online") {
            if (connectivity.activeNetwork == null) throw AssertionError("no active network")
        }
    }

    /** From any state: the Streams screen of the More tab, with its URL field ready. */
    private fun BaseTestContext.openStreamsScreen() {
        leaveWhateverIsOverTheMainScreen()
        ensureAppIsOpen()
        MainScreen.moreTab.click()
        MoreScreen.streamsActionButton.click()
        NetworkStreamScreen { flakySafely { urlInputLayout.isVisible() } }
    }

    private fun BaseTestContext.playStream(url: String) {
        NetworkStreamScreen {
            // The field can already hold a URL from the stream history, and typeText appends to what is there.
            urlInputLayout.edit.clearText()
            urlInputLayout.edit.typeText(url)
            flakySafely { urlInputLayout.edit.hasText(url) }
        }
        // The keyboard is over the Play button while the field has the focus.
        MainScreen.closeSoftKeyboard()
        NetworkStreamScreen.playButton.click()
    }

    /**
     * Waits until the playback position stops changing. A single reading cannot tell a stalled stream from a
     * playing one, so each attempt compares with the one before it. The position can also
     * drop to 0 when libvlc gives the stream up: that is one change, and the next attempt sees it
     * standing still.
     */
    private fun BaseTestContext.awaitStalledPlayback() {
        var previous: Long? = null
        flakySafely(timeoutMs = STALL_TIMEOUT_MS, intervalMs = STALL_POLL_MS) {
            // No service is not "standing still": the app must survive the loss of the network, not fall over.
            val now = checkNotNull(PlaybackProbe.snapshot()) { "the playback service is gone" }.playerTimeMs
            val stalled = now == previous
            previous = now
            if (!stalled) throw AssertionError("The stream still moves without a network, now at $now ms")
        }
    }
}
