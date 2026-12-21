package org.videolan.vlc.kaspresso.tests

import android.support.v4.media.session.PlaybackStateCompat
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withContentDescription
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import io.qameta.allure.kotlin.Description
import io.qameta.allure.kotlin.Epic
import io.qameta.allure.kotlin.Feature
import io.qameta.allure.kotlin.Severity
import io.qameta.allure.kotlin.SeverityLevel
import io.qameta.allure.kotlin.Story
import kotlin.math.abs
import org.hamcrest.Matchers.allOf
import org.hamcrest.Matchers.not
import org.hamcrest.Matchers.startsWith
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.videolan.vlc.R
import org.videolan.vlc.kaspresso.KaspressoUITest
import org.videolan.vlc.kaspresso.screens.AudioPlayerScreen
import org.videolan.vlc.kaspresso.screens.MainScreen
import org.videolan.vlc.kaspresso.screens.assertPlayPause
import org.videolan.vlc.kaspresso.screens.assertRepeat
import org.videolan.vlc.kaspresso.screens.assertShuffle
import org.videolan.vlc.kaspresso.screens.readLength
import org.videolan.vlc.kaspresso.screens.readTime
import org.videolan.vlc.kaspresso.screens.readTimelineProgress
import org.videolan.vlc.kaspresso.utils.PlaybackProbe
import org.videolan.vlc.kaspresso.utils.TestMediaProvider
import org.videolan.vlc.kaspresso.utils.awaitThat
import org.videolan.vlc.kaspresso.utils.awaitUi
import org.videolan.vlc.kaspresso.utils.staysThat

/**
 * TC-004: audio player controls.
 *
 * Every test is independent: it starts from a stopped player with shuffle and repeat off, opens the first sample
 * track from the Audio tab and expands the player. Every control is checked twice, on what the user sees
 * (content description, texts) and on what the playback service did ([PlaybackProbe]). A control that changes
 * its icon but does nothing fails the second check.
 */
@Epic("VLC Android")
@Feature("Audio playback")
class AudioPlaybackTest : KaspressoUITest() {

    private companion object {
        const val FIRST = "sample_audio.mp3"
        const val SECOND = "sample_audio_2.mp3"
        const val THIRD = "sample_audio_3.mp3"

        /** PlaylistManager.PREVIOUS_LIMIT_DELAY: Previous restarts the track when it played longer than this. */
        const val PREVIOUS_LIMIT_MS = 5_000L

        /** A track change under test must come from the control, not from the track running out (fixtures last 600 s). */
        const val FAR_FROM_END_MS = 30_000L
    }

    @Before
    fun prepare() {
        TestMediaProvider.ensureAudio()
        PlaybackProbe.reset()
    }

    /**
     * The playback service outlives the activity. A track left playing keeps the equalizer animators
     * of the playing row (MiniVisualizer, infinite ObjectAnimators) redrawing every frame, which on the
     * software-GL CI emulator starves the main thread of the tests that run after this one
     * (docs/FINDINGS.md, TC-004). Shuffle and repeat live in the service too.
     */
    @After
    fun stopPlayback() = PlaybackProbe.reset()

    /** App open, first sample track started from the Audio tab (queue of one), player expanded. */
    private fun openFirstTrack() {
        ensureAppIsOpen()
        MainScreen {
            audioTab.click()
            awaitUi("the audio list is shown") { audioList.isVisible() }
        }
        // "New external storage detected" can modally cover the list right before the click.
        dismissTransientDialogsIfPresent()
        // The Audio tab opens on ARTISTS (cards without file names); the tracks are on TRACKS.
        awaitUi("the TRACKS sub-tab can be opened") { onView(allOf(withText("TRACKS"), isDisplayed())).perform(click()) }
        // The row's content description is rich and unique ("Audio track: sample_audio.mp3, Duration: ...") and the
        // exact file name matters: "sample_audio_2.mp3" also contains "sample_audio". Clicking it directly avoids
        // the hasDescendant traversal that hung here before.
        val row = withContentDescription(startsWith("Audio track: $FIRST,"))
        awaitUi("the $FIRST row is listed") { onView(row).check(matches(isDisplayed())) }
        onView(row).perform(click())
        // A tap on a row starts playback and shows the collapsed mini player; the full controls live in the expanded one.
        awaitUi("the mini player can be expanded") { AudioPlayerScreen.expandPlayer() }
        awaitUi("the expanded player shows its controls") { AudioPlayerScreen.playPauseButton.isVisible() }
        val snap = PlaybackProbe.await("a queue of one track is playing") { it.playing }
        assertEquals("a tap on a row queues only that track", 1, snap.queue)
    }

    /** Appends fixtures after the first one until the queue holds [total] tracks. */
    private fun queueTracks(total: Int) {
        listOf(SECOND, THIRD).take(total - 1).forEach { PlaybackProbe.append(it) }
        PlaybackProbe.await("$total tracks are queued") { it.queue == total }
    }

    /** Fails when the current track is close to its end: VLC would then move on by itself and mask a dead Next. */
    /**
     * Right after next() the service briefly reports the new index with a stale or unknown length (-1), and a seek
     * sent then is dropped (runs 50786072807, 50799711115). A position past 1 s means the new track really plays.
     */
    private fun awaitSecondTrackPlaying(): PlaybackProbe.Snap =
        PlaybackProbe.await("the second track plays") { it.index == 1 && it.playing && it.lengthMs > 0 && it.timeMs >= 1_000 }

    private fun assertFarFromTrackEnd(snap: PlaybackProbe.Snap) {
        assertTrue(
            "the track must not end by itself during the test: ${snap.lengthMs - snap.timeMs} ms left at ${snap.timeMs} ms",
            snap.lengthMs - snap.timeMs > FAR_FROM_END_MS,
        )
    }

    @Test
    @Story("Playback starts")
    @Severity(SeverityLevel.CRITICAL)
    @Description("TC-004.1: a tapped track opens the player, plays, and the player shows its title, time and length.")
    fun playerShowsTrackAndStartsPlaying() = run {
        step("Open the first track") { openFirstTrack() }

        step("The service plays the track and the player shows it") {
            val snap = PlaybackProbe.await("the service plays from the start") { it.playing && it.timeMs > 0 }
            assertEquals(FIRST, snap.title)
            assertTrue("the service knows the track length", snap.lengthMs > 0)
            awaitUi("the title shows $FIRST") { AudioPlayerScreen.trackTitle.hasText(FIRST) }
            awaitUi("play/pause offers Pause") { AudioPlayerScreen.assertPlayPause(R.string.pause) }
            awaitThat("the time text leaves 0:00", probe = { AudioPlayerScreen.readTime() }, ok = { it != "0:00" })
            awaitThat("the timeline moves", probe = { AudioPlayerScreen.readTimelineProgress() }, ok = { it > 0 })
            awaitThat("the length text is set", probe = { AudioPlayerScreen.readLength() }, ok = { it != "0:00" })
            device.screenshots.take("audio_playing")
        }
    }

    @Test
    @Story("Pause and resume")
    @Severity(SeverityLevel.CRITICAL)
    @Description("TC-004.2: Pause stops the playback time and flips the button to Play; Play resumes it.")
    fun pauseStopsPlaybackAndPlayResumes() = run {
        step("Open the first track") { openFirstTrack() }

        step("Pause: the button offers Play, the service stops, the time stands still") {
            awaitUi("play/pause offers Pause while playing") { AudioPlayerScreen.assertPlayPause(R.string.pause) }
            AudioPlayerScreen.playPauseButton.click()
            awaitUi("play/pause offers Play") { AudioPlayerScreen.assertPlayPause(R.string.play) }
            val paused = PlaybackProbe.await("the service is paused") { !it.playing }
            staysThat(
                "the playback time does not advance while paused",
                probe = { PlaybackProbe.snapshot()!!.timeMs },
                ok = { abs(it - paused.timeMs) <= 300 },
            )
            device.screenshots.take("audio_paused")
        }

        step("Play: the button offers Pause, the service plays, the time advances") {
            val pausedAt = PlaybackProbe.snapshot()!!.timeMs
            AudioPlayerScreen.playPauseButton.click()
            awaitUi("play/pause offers Pause again") { AudioPlayerScreen.assertPlayPause(R.string.pause) }
            PlaybackProbe.await("the service plays again") { it.playing }
            awaitThat("the time advances after Play", probe = { PlaybackProbe.snapshot()!!.timeMs }, ok = { it > pausedAt + 500 })
            device.screenshots.take("audio_resumed")
        }
    }

    @Test
    @Story("Next track")
    @Severity(SeverityLevel.CRITICAL)
    @Description("TC-004.3: Next moves to the next queued track, which starts playing from the beginning.")
    fun nextSwitchesToNextTrack() = run {
        step("Open the first track and queue two more") {
            openFirstTrack()
            queueTracks(3)
        }

        step("Next: the service moves one track on and the player shows its title") {
            val before = PlaybackProbe.await("a next track is available") { it.hasNext }
            assertFarFromTrackEnd(before)
            AudioPlayerScreen.nextButton.click()
            val after = PlaybackProbe.await("the service moved to the next track") { it.index == before.index + 1 && it.playing }
            assertNotEquals("the title changed", before.title, after.title)
            assertTrue("the next track starts from the beginning", after.timeMs < PREVIOUS_LIMIT_MS)
            awaitUi("the title shows the new track") { AudioPlayerScreen.trackTitle.hasText(after.title!!) }
            device.screenshots.take("audio_next")
        }
    }

    @Test
    @Story("Previous track")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-004.4: Previous right after a track change goes back to the previous track.")
    fun previousSwitchesToPreviousTrack() = run {
        step("Open the first track, queue two more, go to the next one") {
            openFirstTrack()
            queueTracks(3)
            assertFarFromTrackEnd(PlaybackProbe.snapshot()!!)
            // The setup goes through the service, not the Next button: a broken Next must not mask the Previous check.
            PlaybackProbe.next()
            assertFarFromTrackEnd(awaitSecondTrackPlaying())
            // Previous goes back only within 5 s of the start; pausing keeps a slow emulator from outrunning that.
            PlaybackProbe.pause()
            PlaybackProbe.await("the service is paused") { !it.playing }
        }

        step("Previous: the service is back on the first track and the player shows its title") {
            AudioPlayerScreen.previousButton.click()
            val back = PlaybackProbe.await("the service moved back to the first track") { it.index == 0 }
            assertEquals(FIRST, back.title)
            awaitUi("the title shows $FIRST") { AudioPlayerScreen.trackTitle.hasText(FIRST) }
            device.screenshots.take("audio_previous")
        }
    }

    @Test
    @Story("Previous track")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-004.5: Previous after more than 5 s of playback restarts the current track instead of leaving it.")
    fun previousAfterFiveSecondsRestartsTrack() = run {
        step("Open the first track, queue a second, go to it and play past 5 s") {
            openFirstTrack()
            queueTracks(2)
            assertFarFromTrackEnd(PlaybackProbe.snapshot()!!)
            // Through the service, not the Next button: Previous must be the only control under test here.
            PlaybackProbe.next()
            assertFarFromTrackEnd(awaitSecondTrackPlaying())
            // Plain playback, no seek: a seek on the second mp3 left the reported position stuck at 9110 ms in
            // runs 50799711115 and 50812116248 (cause not established).
            PlaybackProbe.await("the service is past the Previous limit", 20_000) { it.timeMs >= PREVIOUS_LIMIT_MS + 1_000 }
        }

        step("Previous: same track, back at the start (not the first track)") {
            AudioPlayerScreen.previousButton.click()
            val after = PlaybackProbe.await("the track restarted") { it.timeMs < PREVIOUS_LIMIT_MS }
            assertEquals("Previous did not leave the second track", 1, after.index)
            assertEquals(SECOND, after.title)
            device.screenshots.take("audio_previous_restart")
        }
    }

    @Test
    @Story("Shuffle")
    @Severity(SeverityLevel.CRITICAL)
    @Description("TC-004.6: Shuffle switches on and off, in the button state and in the service.")
    fun shuffleTogglesOnAndOff() = run {
        step("Open the first track and queue two more (shuffle needs more than two tracks)") {
            openFirstTrack()
            queueTracks(3)
            val snap = PlaybackProbe.await("the service offers shuffle") { it.canShuffle }
            assertFalse("shuffle starts off", snap.shuffling)
            awaitUi("the shuffle button is shown") { AudioPlayerScreen.shuffleButton.isVisible() }
        }

        step("Shuffle on") {
            AudioPlayerScreen.shuffleButton.click()
            awaitUi("the button shows Shuffle On") { AudioPlayerScreen.assertShuffle(R.string.shuffle_on) }
            PlaybackProbe.await("the service shuffles") { it.shuffling }
            device.screenshots.take("audio_shuffle_on")
        }

        step("Shuffle off") {
            AudioPlayerScreen.shuffleButton.click()
            awaitUi("the button shows Shuffle Off") { AudioPlayerScreen.assertShuffle(R.string.shuffle) }
            PlaybackProbe.await("the service stops shuffling") { !it.shuffling }
            device.screenshots.take("audio_shuffle_off")
        }
    }

    @Test
    @Story("Shuffle")
    @Severity(SeverityLevel.NORMAL)
    @Description(
        "TC-004.7: with only two tracks queued the app offers no shuffle (PlaylistManager.canShuffle() is " +
            "size > 2). This is why the shuffle button was missing in the first version of TC-004."
    )
    fun shuffleIsNotOfferedForTwoTracks() = run {
        step("Open the first track and queue one more") {
            openFirstTrack()
            queueTracks(2)
        }

        step("The service does not offer shuffle and the button is not shown") {
            val snap = PlaybackProbe.await("the service has two tracks and is playing") { it.queue == 2 && it.playing }
            assertFalse("the service does not offer shuffle for two tracks", snap.canShuffle)
            awaitUi("the shuffle button is hidden") { onView(withId(R.id.shuffle)).check(matches(not(isDisplayed()))) }
            device.screenshots.take("audio_no_shuffle_for_two")
        }
    }

    @Test
    @Story("Repeat")
    @Severity(SeverityLevel.CRITICAL)
    @Description("TC-004.8: Repeat cycles none -> all -> single -> none, in the button state and in the service.")
    fun repeatCyclesThroughAllModes() = run {
        step("Open the first track: repeat is off") {
            openFirstTrack()
            awaitUi("the button shows Repeat none") { AudioPlayerScreen.assertRepeat(R.string.repeat_none) }
            assertEquals(PlaybackStateCompat.REPEAT_MODE_NONE, PlaybackProbe.snapshot()!!.repeat)
        }

        val cycle = listOf(
            Triple("all", R.string.repeat_all, PlaybackStateCompat.REPEAT_MODE_ALL),
            Triple("single", R.string.repeat_single, PlaybackStateCompat.REPEAT_MODE_ONE),
            Triple("none", R.string.repeat_none, PlaybackStateCompat.REPEAT_MODE_NONE),
        )
        for ((name, description, mode) in cycle) {
            step("Repeat click: $name") {
                AudioPlayerScreen.repeatButton.click()
                awaitUi("the button shows Repeat $name") { AudioPlayerScreen.assertRepeat(description) }
                PlaybackProbe.await("the service repeats: $name") { it.repeat == mode }
                device.screenshots.take("audio_repeat_$name")
            }
        }
    }

    @Test
    @Story("Navigation")
    @Severity(SeverityLevel.NORMAL)
    @Description("TC-004.9: Back collapses the player to the mini player and shows the audio list; playback goes on.")
    fun backCollapsesPlayerToTrackList() = run {
        step("Open the first track") { openFirstTrack() }

        step("Back: the full player is gone, the list is shown, the track keeps playing") {
            UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()).pressBack()
            awaitUi("the expanded controls are gone") { onView(withId(R.id.play_pause)).check(matches(not(isDisplayed()))) }
            MainScreen {
                awaitUi("the audio list is shown") { audioList.isVisible() }
                audioTab.isVisible()
            }
            assertTrue("the playback was not stopped by Back", PlaybackProbe.snapshot()!!.playing)
            device.screenshots.take("audio_back_to_list")
        }
    }
}
