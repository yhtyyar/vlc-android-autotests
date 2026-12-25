package org.videolan.vlc.kaspresso.tests.perf

import io.qameta.allure.kotlin.Description
import io.qameta.allure.kotlin.Epic
import io.qameta.allure.kotlin.Feature
import io.qameta.allure.kotlin.Severity
import io.qameta.allure.kotlin.SeverityLevel
import io.qameta.allure.kotlin.Story
import org.junit.Assert.assertTrue
import org.junit.Test
import org.videolan.vlc.kaspresso.KaspressoUITest
import org.videolan.vlc.kaspresso.scenarios.PlayAudioTrack
import org.videolan.vlc.kaspresso.scenarios.PlayVideo
import org.videolan.vlc.kaspresso.screens.MainScreen
import org.videolan.vlc.kaspresso.suites.Perf
import org.videolan.vlc.kaspresso.utils.EndlessRedraw
import org.videolan.vlc.kaspresso.utils.PlaybackProbe
import org.videolan.vlc.kaspresso.utils.ResourceProbe
import org.videolan.vlc.kaspresso.utils.ResourceSample
import org.videolan.vlc.kaspresso.utils.TestMediaProvider
import org.videolan.vlc.kaspresso.utils.ensureAppIsOpen
import org.videolan.vlc.kaspresso.utils.pressSystemBack

/**
 * TC-026: what VLC costs at rest, while it plays, and after it was used for a while (docs/REPORT.md, "The perf suite").
 *
 * The numbers are reported, not judged: they come from an emulator that draws in software. The one limit is on memory that
 * stays behind after each use of the player, because growth means the same on every device.
 */
@Perf
@Epic("VLC Android")
@Feature("Resources")
class ResourcesTest : KaspressoUITest() {

    private companion object {
        const val REST_S = 20
        const val PLAYBACK_S = 60

        const val WARM_UP_CYCLES = 2
        const val CYCLES = 10
        const val MAX_GROWTH_KB = 4 * 1024
    }

    @Test
    @Story("At rest")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-026.1: The cost of the video grid while nothing happens")
    fun videoGridAtRest() = prepare {
        TestMediaProvider.ensureVideo(this)
    }.run {
        step("Open the Video tab") { ensureAppIsOpen() }
        step("Leave it alone") {
            ResourceProbe.measure("video grid at rest", REST_S) { MainScreen.videoTab.isSelected() }
        }
    }

    @Test
    @Story("At rest")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-026.2: The cost of the main screen after the player was stopped, as VLC ships it and without the endless redraw")
    fun mainScreenAfterThePlayer() = prepare {
        TestMediaProvider.ensureAudio(this)
        PlaybackProbe.reset()
    }.run {
        scenario(PlayAudioTrack("sample_audio.mp3"))
        step("Stop the player and open VLC again, as it is shipped") {
            PlaybackProbe.reset()
            EndlessRedraw.stopPreventing()
            reopenStartActivity()
        }
        step("Leave it alone") {
            ResourceProbe.measure("main screen after the player, as shipped", REST_S) { }
        }
        step("The same without the endless redraw") {
            EndlessRedraw.switch(on = false)
            ResourceProbe.measure("main screen after the player, no endless redraw", REST_S) { MainScreen.videoTab.isVisible() }
        }
    }

    @Test
    @Story("Playback")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-026.3: The cost of playing a video")
    fun videoPlayback() = prepare {
        TestMediaProvider.ensureVideo(this)
        PlaybackProbe.reset()
    }.run {
        scenario(PlayVideo(TestMediaProvider.VIDEO_TITLE))
        step("Let it play") { ResourceProbe.measure("video plays", PLAYBACK_S, playsOn()) }
    }

    @Test
    @Story("Playback")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-026.4: The cost of playing a track with the player on the screen")
    fun audioPlayback() = prepare {
        TestMediaProvider.ensureAudio(this)
        PlaybackProbe.reset()
    }.run {
        scenario(PlayAudioTrack("sample_audio.mp3"))
        step("Let it play") { ResourceProbe.measure("audio plays, player open", PLAYBACK_S, playsOn()) }
    }

    @Test
    @Story("Memory")
    @Severity(SeverityLevel.CRITICAL)
    @Description("TC-026.5: Opening and closing a video ten times does not leave memory behind")
    fun memoryAfterTenVideos() = prepare {
        TestMediaProvider.ensureVideo(this)
        PlaybackProbe.reset()
    }.run {
        val samples = mutableListOf<ResourceSample>()
        repeat(WARM_UP_CYCLES + CYCLES) { cycle ->
            scenario(PlayVideo(TestMediaProvider.VIDEO_TITLE))
            step("Close the video, round ${cycle + 1}") {
                pressSystemBack()
                MainScreen.videoGridList.isVisible()
                PlaybackProbe.reset()
                if (cycle >= WARM_UP_CYCLES) samples += ResourceSample.takeWithoutGarbage()
            }
        }
        step("What stays behind each time is below ${MAX_GROWTH_KB / 1024} MB") {
            val growth = ResourceProbe.growthPerCycle("open and close a video", samples)
            assertTrue("${growth.toInt()} KB more after each video: ${samples.map { it.pssKb }}", growth < MAX_GROWTH_KB)
        }
    }

    /** Fails when the player stopped or stood still during the last window: more than half of it must have been played. */
    private fun playsOn(): () -> Unit {
        var last = checkNotNull(PlaybackProbe.snapshot()).timeMs
        return {
            val now = checkNotNull(PlaybackProbe.snapshot()) { "the player is gone" }
            assertTrue("plays on from $last ms: $now", now.playing && now.timeMs > last + PLAYBACK_S * 1_000L / 2)
            last = now.timeMs
        }
    }
}
