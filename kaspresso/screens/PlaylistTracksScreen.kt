package org.videolan.vlc.kaspresso.screens

import android.view.View
import androidx.recyclerview.widget.RecyclerView
import androidx.test.espresso.action.CoordinatesProvider
import androidx.test.espresso.action.GeneralLocation
import androidx.test.espresso.action.GeneralSwipeAction
import androidx.test.espresso.action.Press
import androidx.test.espresso.action.Swipe
import com.kaspersky.kaspresso.screens.KScreen
import io.github.kakaocup.kakao.common.views.KView
import io.github.kakaocup.kakao.recycler.KRecyclerItem
import io.github.kakaocup.kakao.recycler.KRecyclerView
import io.github.kakaocup.kakao.text.KButton
import io.github.kakaocup.kakao.text.KTextView
import org.hamcrest.Matcher
import org.videolan.vlc.R

/** What is inside a playlist (HeaderMediaListActivity): its name, Play and the tracks, which can be dragged. */
object PlaylistTracksScreen : KScreen<PlaylistTracksScreen>() {
    override val layoutId: Int = R.layout.header_media_list_activity
    override val viewClass: Class<*>? = null

    val name = KTextView { withId(R.id.header_list_title) }
    val play = KButton { withId(R.id.play_btn) }

    private val tracks = KRecyclerView(
        builder = { withId(R.id.songs) },
        itemTypeBuilder = { itemType(::PlaylistTrackRow) }
    )

    /** The whole list: these tracks, in this order, and nothing else. */
    fun assertTracks(titles: List<String>) {
        tracks.hasSize(titles.size)
        titles.forEachIndexed { position, title -> tracks.childAt<PlaylistTrackRow>(position) { this.title.hasText(title) } }
    }

    /** Drags the row at [position] by its handle over the next [rows] rows. */
    fun dragDown(position: Int, rows: Int) {
        val drag = dragOver(rows)
        tracks.childAt<PlaylistTrackRow>(position) { handle.act { drag } }
    }

    /**
     * Almost a row past the last of the [rows]. A row gives way when the dragged one goes below its lower edge, and
     * RecyclerView skips the movements that come while it lays out the previous swap, so a drag that ends right behind
     * the edge can lose the last one.
     */
    private fun dragOver(rows: Int) = GeneralSwipeAction(
        Swipe.SLOW,
        GeneralLocation.CENTER,
        CoordinatesProvider { handle ->
            val (x, y) = GeneralLocation.CENTER.calculateCoordinates(handle)
            // The whole row, with its paddings: the child of the list the handle is in.
            val row = generateSequence(handle) { it.parent as? View }.first { it.parent is RecyclerView }
            floatArrayOf(x, y + (rows + 0.9f) * row.height)
        },
        Press.FINGER
    )
}

class PlaylistTrackRow(parent: Matcher<View>) : KRecyclerItem<PlaylistTrackRow>(parent) {
    val title = KTextView(parent) { withId(R.id.title) }
    val handle = KView(parent) { withId(R.id.item_move) }
}
