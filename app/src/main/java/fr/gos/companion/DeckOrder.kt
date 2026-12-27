package fr.gos.companion

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset

/** The deck shown: the one of the application in use if it has one, or the one that was chosen. Null is the general one. */
fun shownDeck(auto: Boolean, fixed: PcApp?, focus: PcApp?, decks: List<AppDeck>): PcApp? =
    if (!auto) fixed else focus?.takeIf { used -> decks.any { it.app.id == used.id } }

/** A page of keys that fits the screen, in pixels. What does not fit goes on the next page: the deck never scrolls. */
data class DeckGrid(val columns: Int, val rows: Int, val width: Float, val height: Float, val gap: Float) {
    val perPage get() = columns * rows

    fun pages(count: Int): Int = maxOf(1, (count + perPage - 1) / perPage)

    /** Where a key is on its page. */
    fun place(index: Int): Offset {
        val at = index % perPage
        return Offset(at % columns * (width + gap), at / columns * (height + gap))
    }

    /** The key at this point of a page; null outside. */
    fun at(point: Offset, page: Int): Int? {
        val (column, row) = (point.x / (width + gap)).toInt() to (point.y / (height + gap)).toInt()
        return if (point.x < 0 || point.y < 0 || column >= columns || row >= rows) null else page * perPage + row * columns + column
    }
}

/** `unit` is the size of a dp; `dots` is the height kept under the keys to tell the pages, once there are several. */
fun deckGrid(width: Float, height: Float, count: Int, unit: Float, large: Boolean, dots: Float): DeckGrid {
    val gap = 8 * unit
    var columns = maxOf(1, ((width + gap) / ((if (large) 120 else 92) * unit + gap)).toInt())
    // Few buttons: larger keys, as long as they all stay on the page.
    while (columns > 1) {
        val rows = (count + columns - 2) / (columns - 1)
        if ((width + gap) / (columns - 1) - gap > 168 * unit || (height + gap) / maxOf(1, rows) - gap < 104 * unit) break
        columns--
    }
    fun fit(room: Float): DeckGrid {
        val most = maxOf(1, ((room + gap) / (76 * unit + gap)).toInt())
        val rows = minOf(most, maxOf(1, (count + columns - 1) / columns))
        val side = (width - gap * (columns - 1)) / columns
        return DeckGrid(columns, rows, side, ((room - gap * (rows - 1)) / rows).coerceIn(1f, 132 * unit), gap)
    }
    val whole = fit(height)
    return if (count <= whole.perPage) whole else fit(height - dots)
}

/** A button and its place holder: two buttons may be the same, so `id` tells them apart while they move. */
data class Slot(val id: Int, val button: DeckButton)

/** The order of the deck while a finger moves a button. */
class DeckOrder(buttons: List<DeckButton>) {
    private var last = 0
    var slots by mutableStateOf(buttons.map { Slot(++last, it) })
        private set
    /** The button under the finger, and where it is drawn. */
    var held by mutableStateOf<Slot?>(null)
        private set
    var place by mutableStateOf(Offset.Zero)
        private set
    private var before = emptyList<Slot>()

    val buttons get() = slots.map(Slot::button)

    /** Takes the deck of the computer, except while a button is held. */
    fun follow(next: List<DeckButton>) {
        if (held != null || next == buttons) return
        val left = slots.toMutableList()
        slots = next.map { button -> left.firstOrNull { it.button == button }?.also(left::remove) ?: Slot(++last, button) }
    }

    fun take(index: Int, at: Offset): Boolean {
        held = slots.getOrNull(index) ?: return false
        place = at
        before = slots
        return true
    }

    /** `target` tells which key is under the middle of the held one. */
    fun move(by: Offset, target: (Offset) -> Int?) {
        val slot = held ?: return
        place += by
        val index = target(place)?.coerceAtMost(slots.lastIndex) ?: return
        if (slots[index].id != slot.id) slots = slots.toMutableList().apply { remove(slot); add(index, slot) }
    }

    /** Whether the order has changed. */
    fun drop(): Boolean {
        held = null
        return slots != before
    }
}
