package fr.gos.companion.ui

import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.unit.sp
import fr.gos.companion.AppDeck
import fr.gos.companion.DeckButton
import fr.gos.companion.DeckOrder
import fr.gos.companion.Link
import fr.gos.companion.PcApp
import fr.gos.companion.R
import fr.gos.companion.Slot
import fr.gos.companion.deckGrid
import fr.gos.companion.shownDeck
import kotlinx.coroutines.launch

/** What an empty deck is offered. */
private val FIRST = listOf(
    "media:previous" to "Précédent", "media:playPause" to "Lecture", "media:next" to "Suivant", "audio:mute" to "Muet", "audio:down" to "Son −", "audio:up" to "Son +",
    "desktop:show" to "Bureau", "desktop:overview" to "Vue d’ensemble", "screen:shot" to "Capture", "mode:concentration" to "Concentration", "timer:25" to "25 minutes", "session:lock" to "Verrouiller",
).map { (action, title) -> DeckButton("action", action, title) }

/** What the user is doing with the decks. */
class DeckTools {
    /** The deck follows the application in use on the computer, or stays on `fixed` (null is the general one). */
    var auto by mutableStateOf(true)
        private set
    var fixed by mutableStateOf<PcApp?>(null)
        private set
    var choosing by mutableStateOf(false)
    var editing by mutableStateOf(false)
        private set
    var adding by mutableStateOf(false)
        private set
    /** The deck being changed: another window on the computer must not take it away. */
    private var target by mutableStateOf<PcApp?>(null)
    /** A deck was made for an application: once it is done, the decks follow the applications again. */
    private var made = false

    fun shown(focus: PcApp?, decks: List<AppDeck>): PcApp? = if (editing || adding) target else shownDeck(auto, fixed, focus, decks)

    fun follow() { auto = true; made = false }
    fun stay(app: PcApp?) { auto = false; fixed = app; made = false }
    fun make(app: PcApp) { stay(app); made = true }

    fun edit(app: PcApp?) { target = app; editing = true }
    fun add(app: PcApp?) { target = app; adding = true }
    fun added() { adding = false; editing = true }
    fun cancel() { adding = false }
    fun done() {
        editing = false
        if (made) follow()
    }
}

@Composable
fun DeckActions(app: PcApp?, filled: Boolean, tools: DeckTools, full: Boolean, onFull: () -> Unit) {
    val editing = tools.editing
    if (editing) RoundButton(R.drawable.ic_add, "Ajouter un bouton", size = 42.dp) { tools.add(app) }
    if (filled || editing) RoundButton(if (editing) R.drawable.ic_check else R.drawable.ic_edit, if (editing) "Terminer" else "Modifier le deck", size = 42.dp, lit = editing) { if (editing) tools.done() else tools.edit(app) }
    if (!editing) RoundButton(if (full) R.drawable.ic_fullscreen_exit else R.drawable.ic_fullscreen, if (full) "Quitter le plein écran" else "Plein écran", size = 42.dp, onClick = onFull)
}

/** The name of the deck under the title of the page: « Firefox · auto ». */
fun deckName(app: PcApp?, tools: DeckTools): String = "Deck ${app?.title ?: "général"}${if (tools.auto) " · auto" else ""}"

/** At the edge of a page, a held button goes to the next one. */
private val EDGE = 28.dp
private const val TURN = 700L
private const val SHIFT = 160

/**
 * Buttons that act on the computer. They are kept there: the phone and the tablet show the same ones. A long press picks
 * one up. What does not fit is on the next page.
 */
@Composable
fun DeckScreen(app: PcApp?, buttons: List<DeckButton>, general: List<DeckButton>, active: Set<String>, tools: DeckTools, modifier: Modifier = Modifier, full: Boolean = false) {
    val view = LocalView.current
    DisposableEffect(full) {
        // Laid next to the keyboard, the deck stays on.
        view.keepScreenOn = full
        onDispose { view.keepScreenOn = false }
    }
    Box(modifier) {
        if (buttons.isEmpty()) EmptyDeck(app, general, tools) else key(app?.id) { Keys(app, buttons, active, tools, full) }
    }
    if (tools.adding) DeckEditor(tools::cancel) { tools.added(); Link.saveDeck(buttons + it, app) }
}

@Composable
private fun EmptyDeck(app: PcApp?, general: List<DeckButton>, tools: DeckTools) = Card(Modifier.fillMaxWidth(), if (app == null) "Composez votre deck" else "Deck de ${app.title}") {
    Hint(
        if (app == null) "Applications, actions de G-OS, sites et raccourcis clavier, à portée de doigt."
        else "Il s’affichera quand ${app.title} est au premier plan sur le PC.",
        Modifier.padding(bottom = 10.dp),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (app == null) MainButton("Deck proposé") { Link.saveDeck(FIRST) }
        else if (general.isNotEmpty()) MainButton("Copier le général") { tools.edit(app); Link.saveDeck(general, app) }
        OtherButton("Partir de zéro") { tools.add(app) }
    }
}

@Composable
private fun Keys(app: PcApp?, buttons: List<DeckButton>, active: Set<String>, tools: DeckTools, full: Boolean) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val order = remember { DeckOrder(buttons) }
    LaunchedEffect(buttons, order.held) { order.follow(buttons) }
    // The button whose menu is open.
    var chosen by remember { mutableStateOf<Int?>(null) }
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dots = with(density) { 20.dp.toPx() }
    val grid = with(density) { deckGrid(maxWidth.toPx(), maxHeight.toPx(), order.slots.size, density.density, full, dots) }
    val pages = grid.pages(order.slots.size)
    val pager = rememberPagerState { pages }
    val side = with(density) { DpSize(grid.width.toDp(), grid.height.toDp()) }
    val latest by rememberUpdatedState(grid)
    val press = { slot: Slot -> if (tools.editing) chosen = slot.id else press(slot.button) }
    var turned by remember { mutableLongStateOf(0L) }
    fun drop() {
        if (order.drop()) Link.saveDeck(order.buttons, app)
    }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth().testTag("deck").pointerInput(order) {
            detectDragGesturesAfterLongPress(
                onDragStart = { at ->
                    val index = latest.at(at, pager.currentPage)
                    if (index != null && order.take(index, latest.place(index))) {
                        if (!tools.editing) tools.edit(app)
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                },
                onDragEnd = ::drop, onDragCancel = ::drop,
            ) { change, by ->
                change.consume()
                order.move(by) { latest.at(it + Offset(latest.width / 2, latest.height / 2), pager.currentPage) }
                val next = if (change.position.x > size.width - EDGE.toPx()) 1 else if (change.position.x < EDGE.toPx()) -1 else 0
                if (order.held != null && next != 0 && pager.currentPage + next in 0 until pager.pageCount && change.uptimeMillis - turned > TURN) {
                    turned = change.uptimeMillis
                    scope.launch { pager.animateScrollToPage(pager.currentPage + next) }
                }
            }
        }) {
            HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = order.held == null, pageSpacing = 16.dp) { page ->
                Box(Modifier.fillMaxSize()) {
                    for (index in page * grid.perPage until minOf(order.slots.size, (page + 1) * grid.perPage)) {
                        val slot = order.slots[index]
                        key(slot.id) {
                            val place by animateIntOffsetAsState(grid.place(index).round(), tween(SHIFT), label = "place")
                            if (slot != order.held) DeckKey(slot.button, slot.button.value in active, tools.editing, Modifier.offset { place }.size(side)) { press(slot) }
                        }
                    }
                }
            }
            order.held?.let { slot -> DeckKey(slot.button, slot.button.value in active, true, Modifier.offset { order.place.round() }.size(side).scale(1.06f)) {} }
        }
        if (pages > 1) Row(Modifier.fillMaxWidth().height(20.dp), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.Bottom) {
            repeat(pages) { Box(Modifier.size(if (it == pager.currentPage) 22.dp else 8.dp, 8.dp).background(if (it == pager.currentPage) Accent else Quiet, CircleShape)) }
        }
    }
    order.slots.firstOrNull { it.id == chosen }?.let { slot ->
        DeckMenu(
            slot.button, { chosen = null },
            onRename = { title -> Link.saveDeck(order.slots.map { if (it.id == slot.id) it.button.copy(title = title) else it.button }, app) },
            onRemove = { chosen = null; Link.saveDeck(order.slots.filter { it.id != slot.id }.map(Slot::button), app) },
        )
    }
}

private fun press(button: DeckButton) = Link.send(button.json().put("t", "run"))

@Composable
private fun DeckKey(button: DeckButton, lit: Boolean, editing: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    Box(
        modifier.control(lit = lit)
            .clickable(role = Role.Button) { haptics.performHapticFeedback(HapticFeedbackType.ContextClick); onClick() },
    ) {
        Column(Modifier.fillMaxSize().padding(6.dp), Arrangement.spacedBy(5.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            ButtonIcon(button, tint = if (lit) Accent else Ink)
            Text(button.title, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
        if (editing || lit) Glyph(if (editing) R.drawable.ic_edit else R.drawable.ic_check, null, Modifier.align(Alignment.TopEnd).padding(7.dp), 14.dp, Accent)
    }
}

/** Drawn until the computer sends its own icon, or when it has none. */
private val ICONS = mapOf(
    "media:previous" to R.drawable.ic_skip_previous, "media:playPause" to R.drawable.ic_play_arrow, "media:next" to R.drawable.ic_skip_next,
    "audio:mute" to R.drawable.ic_volume_off, "audio:down" to R.drawable.ic_volume_down, "audio:up" to R.drawable.ic_volume_up,
    "mode:dark" to R.drawable.ic_dark_mode, "mode:concentration" to R.drawable.ic_notifications_off,
    "desktop:show" to R.drawable.ic_desktop, "desktop:overview" to R.drawable.ic_grid_view, "desktop:search" to R.drawable.ic_search,
    "screen:shot" to R.drawable.ic_camera, "screen:color" to R.drawable.ic_color, "screen:text" to R.drawable.ic_copy,
    "timer" to R.drawable.ic_timer, "layout" to R.drawable.ic_grid_view, "session:lock" to R.drawable.ic_lock, "session:suspend" to R.drawable.ic_pause,
)

/** The icon comes from the computer, in its own icon theme. Those of the actions are drawn in one colour. */
@Composable
fun ButtonIcon(button: DeckButton, modifier: Modifier = Modifier, tint: Color = Ink) {
    val picture by produceState<ImageBitmap?>(null, button.icon, Link.status) {
        value = button.icon?.let { Link.picture("icon", "name" to it) }
    }
    val image = picture
    val size = if (button.kind == "app") 40.dp else 28.dp
    Box(modifier.size(40.dp), Alignment.Center) {
        when {
            image != null -> Image(image, null, Modifier.size(size), colorFilter = if (button.kind == "app") null else ColorFilter.tint(tint))
            button.kind == "url" -> Glyph(R.drawable.ic_language, null, size = size, tint = tint)
            button.kind == "keys" -> Glyph(R.drawable.ic_keyboard, null, size = size, tint = tint)
            button.kind == "app" -> Box(Modifier.size(size).background(Lit, RoundedCornerShape(12.dp)), Alignment.Center) {
                Text(button.title.take(1).uppercase(), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            }
            else -> Glyph(ICONS[button.value] ?: ICONS[button.value.substringBefore(":")] ?: R.drawable.ic_apps, null, size = size, tint = tint)
        }
    }
}
