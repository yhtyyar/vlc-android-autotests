package org.videolan.vlc.kaspresso.settings

import androidx.annotation.ArrayRes
import androidx.annotation.StringRes
import org.videolan.vlc.R

/**
 * A checkbox of the settings: what the user reads, what the app stores and what a fresh install shows.
 * [asksToRestart]: every tap brings up the question whether to restart VLC.
 */
data class Toggle(
    val key: String,
    @StringRes val title: Int,
    val default: Boolean,
    val asksToRestart: Boolean = false,
)

/** A single-choice setting. [entries] and [values] are the arrays the app itself builds the dialog from. */
data class Choice(
    val key: String,
    @StringRes val title: Int,
    @ArrayRes val entries: Int,
    @ArrayRes val values: Int,
    val default: String,
)

/**
 * The settings screens and what is on them, written down by hand from the requirements of each screen and not read
 * from the app at run time: a test that asks the app which default is right can only agree with it.
 *
 * The keys are spelled out for the same reason. A key renamed in the app without a migration silently resets the
 * setting for every user, and a constant imported from the app would follow the rename and stay green.
 *
 * The tests change the checkboxes from the first to the last and put them back in the reverse order, and a row is
 * disabled while the setting it depends on is off (SettingsDependenciesTest). So a setting that is on by default stands
 * after the ones that depend on it, and a setting that is off by default stands before them.
 *
 * Not listed: numbers and texts (cache, delays, sleep timer), the lists of languages, the parental control and the remote
 * access, "Auto update" (KaspressoUITest keeps it off) and the replay gain mode, which is disabled by default.
 */
enum class SettingsSection(@StringRes val row: Int?, val toggles: List<Toggle>, val choices: List<Choice>) {

    /** The first screen. Playback history and the two play queues depend on each other, see SettingsDependenciesTest. */
    MAIN(
        row = null,
        toggles = listOf(
            Toggle("auto_rescan", R.string.auto_rescan, default = true),
        ),
        choices = listOf(
            Choice(
                "video_action_switch", R.string.video_app_switch_title,
                R.array.video_app_switch_action_titles, R.array.video_app_switch_action_values, default = "0"
            ),
            Choice(
                "hardware_acceleration", R.string.hardware_acceleration,
                R.array.hardware_acceleration_list, R.array.hardware_acceleration_values, default = "-1"
            ),
            Choice(
                "screen_orientation", R.string.screen_orientation,
                R.array.screen_orientation_list, R.array.screen_orientation_values, default = "99"
            ),
        ),
    ),

    INTERFACE(
        row = R.string.interface_prefs_screen,
        toggles = listOf(
            Toggle("show_headers", R.string.show_headers, default = true),
            Toggle("include_missing", R.string.browser_show_missing_media, default = true),
            Toggle("incognito_mode", R.string.incognito_mode, default = false),
            Toggle("persistent_incognito", R.string.persistent_incognito_mode, default = true),
            Toggle("media_seen", R.string.media_seen, default = true),
            Toggle("playlist_mode_video", R.string.force_play_all_title, default = false),
            Toggle("show_video_thumbnails", R.string.show_video_thumbnails, default = true),
            Toggle("audio_resume_card", R.string.audio_resume_card_title, default = true),
            Toggle("playlist_mode_audio", R.string.force_play_all_audio_title, default = false),
            Toggle("lockscreen_cover", R.string.lockscreen_cover_title, default = true),
            Toggle("show_seek_in_compact_notification", R.string.show_seek_in_compact_notif_title, default = false),
        ),
        choices = listOf(
            Choice(
                "list_title_ellipsize", R.string.list_title_ellipsize,
                R.array.list_title_ellipsize_list, R.array.list_title_ellipsize_values, default = "0"
            ),
        ),
    ),

    VIDEO(
        row = R.string.video_prefs_category,
        toggles = listOf(
            Toggle("always_fast_seek", R.string.always_fast_seek, default = false),
            Toggle("popup_force_legacy", R.string.popup_force_legacy_title, default = false),
            Toggle("restore_background_video", R.string.restore_background_video_title, default = false),
            Toggle("video_match_frame_rate", R.string.video_match_frame_rate_title, default = false),
            Toggle("enable_clone_mode", R.string.enable_clone_mode, default = false),
        ),
        choices = listOf(
            Choice(
                "preferred_resolution", R.string.preferred_resolution,
                R.array.preferred_resolution, R.array.preferred_resolution_values, default = "-1"
            ),
        ),
    ),

    SUBTITLES(
        row = R.string.subtitles_prefs_category,
        toggles = listOf(
            Toggle("subtitles_autoload", R.string.subtitles_autoload_title, default = true),
            Toggle("subtitles_bold", R.string.subtitles_bold_title, default = false),
            Toggle("subtitles_background", R.string.subtitles_background_title, default = false),
            Toggle("subtitles_shadow", R.string.subtitles_shadow_title, default = true),
            Toggle("subtitles_outline", R.string.subtitles_outline_title, default = true),
        ),
        choices = listOf(
            Choice(
                "subtitles_size", R.string.subtitles_size_title,
                R.array.subtitles_size_entries, R.array.subtitles_size_values, default = "16"
            ),
            Choice(
                "subtitle_text_encoding", R.string.subtitle_text_encoding,
                R.array.subtitles_encoding_list, R.array.subtitles_encoding_values, default = ""
            ),
        ),
    ),

    AUDIO(
        row = R.string.audio_prefs_category,
        toggles = listOf(
            Toggle("resume_playback", R.string.resume_playback_title, default = true),
            Toggle("audio_task_removed", R.string.audio_task_cleared_title, default = false),
            Toggle("audio_digital_output", R.string.audio_digital_title, default = false),
            Toggle("enable_play_on_headset_insertion", R.string.enable_play_on_headset_insertion, default = false),
            Toggle("enable_headset_detection", R.string.enable_headset_detection, default = true),
            Toggle("ignore_headset_media_button_presses", R.string.ignore_headset_media_button_presses, default = false),
            Toggle("audio-replay-gain-enable", R.string.replaygain_enable, default = false),
            Toggle("audio-replay-gain-peak-protection", R.string.replaygain_peak_protection, default = true),
            Toggle("audio_ducking", R.string.audio_ducking_title, default = true),
        ),
        choices = listOf(
            Choice(
                "audio_confirm_resume", R.string.confirm_resume_audio_title,
                R.array.ask_confirmation_entries, R.array.ask_confirmation_values, default = "0"
            ),
        ),
    ),

    CASTING(
        row = R.string.casting_category,
        toggles = listOf(
            Toggle("casting_audio_only", R.string.casting_audio_only, default = false),
            Toggle("casting_passthrough", R.string.casting_passthrough_title, default = false),
            Toggle("enable_casting", R.string.casting_switch_title, default = true),
        ),
        choices = listOf(
            Choice(
                "casting_quality", R.string.casting_conversion_quality_title,
                R.array.casting_quality, R.array.casting_quality_values, default = "2"
            ),
        ),
    ),

    ADVANCED(
        row = R.string.advanced_prefs_category,
        toggles = listOf(
            Toggle("prefer_smbv1", R.string.prefersmbv1, default = true, asksToRestart = true),
            Toggle("enable_time_stretching_audio", R.string.enable_time_stretching_audio, default = true),
            Toggle("enable_frame_skip", R.string.enable_frame_skip, default = false),
            Toggle("quick_play", R.string.browser_quick_play, default = false),
            Toggle("quick_play_default", R.string.browser_quick_play_default, default = false),
            Toggle("enable_verbose_mode", R.string.enable_verbose_mode, default = true),
        ),
        choices = listOf(
            Choice("opengl", R.string.opengl_title, R.array.opengl_list, R.array.opengl_values, default = "-1"),
            Choice("aout", R.string.aout, R.array.aouts, R.array.aouts_values, default = "0"),
            Choice("deblocking", R.string.deblocking, R.array.deblocking_list, R.array.deblocking_values, default = "-1"),
        ),
    ),

    /**
     * "Control settings" in the menu of the video player. There is no way to them from the settings themselves, hence no
     * [row]. "Keep screen on in popup" is not listed: it is shown up to Android 7.1 only.
     */
    VIDEO_PLAYER(
        row = null,
        toggles = listOf(
            Toggle("audio_boost", R.string.audio_boost_title, default = true),
            Toggle("save_individual_audio_delay", R.string.save_audiodelay_title, default = true),
            Toggle("enable_volume_gesture", R.string.enable_volume_gesture_title, default = true),
            Toggle("enable_brightness_gesture", R.string.enable_brightness_gesture_title, default = true),
            Toggle("save_brightness", R.string.save_brightness_title, default = false),
            Toggle("enable_swipe_seek", R.string.enable_swipe_seek_title, default = true),
            Toggle("enable_scale_gesture", R.string.enable_scale_gesture_title, default = true),
            Toggle("enable_double_tap_seek", R.string.enable_double_tap_seek_title, default = true),
            Toggle("enable_double_tap_play", R.string.enable_double_tap_play_title, default = true),
            Toggle("enable_fastplay", R.string.enable_tap_and_hold_fastplay_title, default = false),
            Toggle("enable_seek_buttons", R.string.enable_seek_buttons, default = false),
            Toggle("video_transition_show", R.string.video_transition_title, default = true),
            Toggle("lock_use_sensor", R.string.lock_use_sensor_title, default = true),
        ),
        choices = listOf(
            Choice(
                "video_confirm_resume", R.string.confirm_resume_title,
                R.array.ask_confirmation_entries, R.array.ask_confirmation_values, default = "0"
            ),
            Choice(
                "screenshot_mode", R.string.enable_video_screenshot,
                R.array.video_screenshot, R.array.video_screenshot_values, default = "0"
            ),
        ),
    ),

    /** "Control settings" in the menu of the audio player, see [VIDEO_PLAYER]. */
    AUDIO_PLAYER(
        row = null,
        toggles = listOf(
            Toggle("audio_force_shuffle", R.string.force_shuffle_title, default = false),
            Toggle("blurred_cover_background", R.string.blurred_cover_background_title, default = true),
            Toggle("audio_show_track_numbers", R.string.albums_show_track_numbers, default = false),
            Toggle("audio_show_chapter_buttons", R.string.show_chapter_buttons, default = true),
            Toggle("audio_show_bookmark_markers", R.string.show_bookmark_markers, default = true),
            Toggle("audio_show_bookmark_buttons", R.string.show_bookmark_buttons, default = true),
        ),
        choices = emptyList(),
    );

    val keys: List<String> get() = toggles.map { it.key } + choices.map { it.key }
}
