package org.videolan.vlc.kaspresso.utils

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import org.videolan.tools.Settings
import org.videolan.vlc.kaspresso.settings.SettingsSection

/**
 * The user-visible settings of VLC as they were before a test. The suite runs in one process and one installation, so
 * a setting left changed by one test is a precondition of the next one; with the snapshot the order does not matter.
 *
 * Only the settings the tests change are covered, not the whole file: VLC keeps its own state there too (first run,
 * the last play queue), and rolling that back would bring the onboarding up again before every test.
 */
class AppSettingsSnapshot private constructor(private val values: Map<String, Any?>) {

    fun restore(context: Context) {
        Settings.getInstance(context).edit(commit = true) {
            values.forEach { (key, value) -> if (value == null) remove(key) else putAny(key, value) }
        }
        // Settings keeps copies of some values in fields it reads once, when the app starts.
        Settings.init(context)
    }

    private fun SharedPreferences.Editor.putAny(key: String, value: Any) {
        when (value) {
            is Boolean -> putBoolean(key, value)
            is Int -> putInt(key, value)
            is Long -> putLong(key, value)
            is Float -> putFloat(key, value)
            is String -> putString(key, value)
            else -> error("Unexpected type of the setting $key: ${value.javaClass}")
        }
    }

    companion object {
        /** Changed by the tests, but not in [SettingsSection]: set directly, or covered by a test of their own. */
        private val OTHER_KEYS = listOf(
            "playback_history", "video_resume_playback", "audio_resume_playback", "app_theme", "set_locale", "tv_ui",
            "key_tv_onboarding_done",
            "video_hud_timeout_in_s",
            "browser_show_only_multimedia", "browser_show_hidden_files", "BrowserModel", "BrowserModel_desc",
            "PlaylistsProvider", "PlaylistsProvider_desc", "video_min_group_length",
        )

        fun take(context: Context): AppSettingsSnapshot {
            val all = Settings.getInstance(context).all
            return AppSettingsSnapshot((SettingsSection.values().flatMap { it.keys } + OTHER_KEYS).associateWith { all[it] })
        }

        /** Back to a fresh install for the settings of [section]: every value is the default of the app again. */
        fun reset(context: Context, section: SettingsSection) = reset(context, *section.keys.toTypedArray())

        /** The same for single settings. A key has to be in this snapshot, or the change outlives the test. */
        fun reset(context: Context, vararg keys: String) =
            Settings.getInstance(context).edit(commit = true) { keys.forEach { remove(it) } }
    }
}
