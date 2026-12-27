package fr.gos.companion

import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.toOffset
import androidx.compose.ui.unit.toSize

/** A button and its place holder: two buttons may be the same, so `id` tells them apart while they move. */
data class Slot(val id: Int, val button: DeckButton)

/** The order of the deck while a finger moves a button. */
class DeckOrder(buttons: List<DeckButton>, private val grid: LazyGridState) {
    private var last = 0
    var slots by mutableStateOf(buttons.map { Slot(++last, it) })
        private set
    /** The button under the finger. */
    var held by mutableStateOf<Int?>(null)
        private set
    private var before = emptyList<Slot>()
    private var place by mutableStateOf(Offset.Zero)

    val buttons get() = slots.map(Slot::button)

    /** Takes the deck of the computer, except while a button is held. */
    fun follow(next: List<DeckButton>) {
        if (held != null || next == buttons) return
        val left = slots.toMutableList()
        slots = next.map { button -> left.firstOrNull { it.button == button }?.also(left::remove) ?: Slot(++last, button) }
    }

    fun take(at: Offset): Boolean {
        val item = items().firstOrNull { it.holds(at) } ?: return false
        place = item.offset.toOffset()
        held = item.key as Int
        before = slots
        return true
    }

    fun move(by: Offset) {
        val id = held ?: return
        place += by
        val item = items().firstOrNull { it.key == id } ?: return
        val middle = place + Offset(item.size.width / 2f, item.size.height / 2f)
        val target = items().firstOrNull { it.key != id && it.holds(middle) } ?: return
        // Otherwise the grid scrolls to follow its first button when that one moves.
        grid.requestScrollToItem(grid.firstVisibleItemIndex, grid.firstVisibleItemScrollOffset)
        slots = slots.toMutableList().apply { add(target.index, removeAt(indexOfFirst { it.id == id })) }
    }

    /** Whether the order has changed. */
    fun drop(): Boolean {
        held = null
        return slots != before
    }

    /** How far the held button is drawn from its place in the grid. */
    fun shift(id: Int): Offset =
        if (id != held) Offset.Zero else items().firstOrNull { it.key == id }?.let { place - it.offset.toOffset() } ?: Offset.Zero

    private fun items() = grid.layoutInfo.visibleItemsInfo
    private fun LazyGridItemInfo.holds(point: Offset) = (offset.toOffset() to size.toSize()).let { (from, size) ->
        point.x >= from.x && point.y >= from.y && point.x < from.x + size.width && point.y < from.y + size.height
    }
}
