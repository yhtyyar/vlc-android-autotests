package org.videolan.vlc.kaspresso.screens

import androidx.annotation.StringRes
import com.kaspersky.kaspresso.screens.KScreen
import io.github.kakaocup.kakao.check.KCheckBox
import io.github.kakaocup.kakao.common.views.KView
import org.videolan.vlc.R

/**
 * The "Display settings" bottom sheet of a list: what it shows and how it is sorted (DisplaySettingsDialog).
 * The Espresso tests of VLC still look for these in the old toolbar menus and in the settings screen.
 */
object DisplaySettingsScreen : KScreen<DisplaySettingsScreen>() {
    override val layoutId: Int = R.layout.dialog_display_settings
    override val viewClass: Class<*>? = null

    val onlyMultimedia = KCheckBox { withId(R.id.show_all_files_checkbox) }
    val hiddenFiles = KCheckBox { withId(R.id.show_hidden_files_checkbox) }

    private val videoGrouping = KView { withId(R.id.video_group_spinner) }

    /** Picks how the Video tab groups its videos. The sheet closes by itself, because the orders to sort by change as well. */
    fun groupVideos(@StringRes how: Int) {
        videoGrouping.click()
        // The list drops down from the sheet, and Espresso only looks for the popups of the activity by itself.
        KView { withText(how) }.also { it.inRoot { isPlatformPopup() } }.click()
    }

    fun assertVideosAreGrouped(@StringRes how: Int) = videoGrouping.hasDescendant { withText(how) }

    fun ascending(@StringRes sort: Int) = direction(R.id.sort_asc, sort)

    fun descending(@StringRes sort: Int) = direction(R.id.sort_desc, sort)

    private fun direction(id: Int, @StringRes sort: Int) = KView {
        withId(id)
        withSibling {
            withId(R.id.sort_title)
            withText(sort)
        }
    }
}
