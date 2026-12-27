package fr.gos.companion.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import fr.gos.companion.DeckButton
import fr.gos.companion.DeckOrder
import fr.gos.companion.Link
import fr.gos.companion.R
import fr.gos.companion.Slot

/** What an empty deck is offered. */
private val FIRST = listOf(
    "media:previous" to "Précédent", "media:playPause" to "Lecture", "media:next" to "Suivant", "audio:mute" to "Muet", "audio:down" to "Son −", "audio:up" to "Son +",
    "desktop:show" to "Bureau", "desktop:overview" to "Vue d’ensemble", "screen:shot" to "Capture", "mode:concentration" to "Concentration", "timer:25" to "25 minutes", "session:lock" to "Verrouiller",
).map { (action, title) -> DeckButton("action", action, title) }

/** What the buttons above the deck change. */
class DeckTools {
    var editing by mutableStateOf(false)
    var adding by mutableStateOf(false)
}

@Composable
fun DeckActions(filled: Boolean, tools: DeckTools, full: Boolean, onFull: () -> Unit) {
    val editing = tools.editing
    if (editing) RoundButton(R.drawable.ic_add, "Ajouter un bouton", size = 42.dp) { tools.adding = true }
    if (filled) RoundButton(if (editing) R.drawable.ic_check else R.drawable.ic_edit, if (editing) "Terminer" else "Modifier le deck", size = 42.dp, lit = editing) { tools.editing = !editing }
    if (!editing) RoundButton(if (full) R.drawable.ic_fullscreen_exit else R.drawable.ic_fullscreen, if (full) "Quitter le plein écran" else "Plein écran", size = 42.dp, onClick = onFull)
}

/** Buttons that act on the computer. They are kept there: the phone and the tablet show the same ones. A long press picks one up. */
@Composable
fun DeckScreen(buttons: List<DeckButton>, active: Set<String>, tools: DeckTools, modifier: Modifier = Modifier, full: Boolean = false) {
    val grid = rememberLazyGridState()
    val order = remember { DeckOrder(buttons, grid) }
    LaunchedEffect(buttons, order.held) { order.follow(buttons) }
    // The button whose menu is open.
    var chosen by remember { mutableStateOf<Int?>(null) }
    val haptics = LocalHapticFeedback.current
    val view = LocalView.current
    DisposableEffect(full) {
        // Laid next to the keyboard, the deck stays on.
        view.keepScreenOn = full
        onDispose { view.keepScreenOn = false }
    }
    fun drop() {
        if (order.drop()) Link.saveDeck(order.buttons)
    }
    Column(modifier, Arrangement.spacedBy(12.dp)) {
        if (buttons.isEmpty()) Card(Modifier.fillMaxWidth()) {
            Text("Composez votre deck", fontSize = 20.sp)
            Text("Applications, actions de G-OS, sites et raccourcis clavier, à portée de doigt.", Modifier.padding(vertical = 8.dp), color = Quiet)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ Link.saveDeck(FIRST) }) { Text("Deck proposé") }
                TextButton({ tools.adding = true }) { Text("Partir de zéro") }
            }
        }
        if (tools.editing) Text("Glissez un bouton pour le déplacer, touchez-le pour le modifier.", color = Quiet, fontSize = 13.sp)
        LazyVerticalGrid(
            GridCells.Adaptive(if (full) 116.dp else 96.dp),
            Modifier.fillMaxSize().pointerInput(order) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { at ->
                        if (order.take(at)) {
                            tools.editing = true
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                    },
                    onDragEnd = ::drop, onDragCancel = ::drop,
                ) { change, by ->
                    change.consume()
                    order.move(by)
                }
            },
            grid, userScrollEnabled = order.held == null,
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(order.slots, key = Slot::id) { (id, button) ->
                val place = if (id != order.held) Modifier.animateItem() else Modifier.zIndex(1f).graphicsLayer {
                    val shift = order.shift(id)
                    translationX = shift.x
                    translationY = shift.y
                    scaleX = 1.06f
                    scaleY = 1.06f
                }
                DeckKey(button, button.value in active, tools.editing, place) { if (tools.editing) chosen = id else press(button) }
            }
        }
    }
    if (tools.adding) DeckEditor({ tools.adding = false }) { tools.adding = false; tools.editing = true; Link.saveDeck(buttons + it) }
    order.slots.firstOrNull { it.id == chosen }?.let { slot ->
        DeckMenu(
            slot.button, { chosen = null },
            onRename = { title -> Link.saveDeck(order.slots.map { if (it.id == slot.id) it.button.copy(title = title) else it.button }) },
            onRemove = { chosen = null; Link.saveDeck(order.slots.filter { it.id != slot.id }.map(Slot::button)) },
        )
    }
}

private fun press(button: DeckButton) = Link.send(button.json().put("t", "run"))

@Composable
private fun DeckKey(button: DeckButton, lit: Boolean, editing: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    Box(
        modifier.fillMaxWidth().aspectRatio(1f).glass(RoundedCornerShape(22.dp), lit)
            .clickable(role = Role.Button) { haptics.performHapticFeedback(HapticFeedbackType.ContextClick); onClick() },
    ) {
        Column(Modifier.fillMaxSize().padding(8.dp), Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            ButtonIcon(button)
            Text(button.title, fontSize = 12.sp, lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
        if (editing) Glyph(R.drawable.ic_edit, null, Modifier.align(Alignment.TopEnd).padding(8.dp), 16.dp, Accent)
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
fun ButtonIcon(button: DeckButton, modifier: Modifier = Modifier) {
    val picture by produceState<ImageBitmap?>(null, button.icon, Link.status) {
        value = button.icon?.let { Link.picture("icon", "name" to it) }
    }
    val image = picture
    val size = if (button.kind == "app") 44.dp else 30.dp
    Box(modifier.size(44.dp), Alignment.Center) {
        when {
            image != null -> Image(image, null, Modifier.size(size), colorFilter = if (button.kind == "app") null else ColorFilter.tint(Ink))
            button.kind == "url" -> Glyph(R.drawable.ic_language, null, size = size)
            button.kind == "keys" -> Glyph(R.drawable.ic_keyboard, null, size = size)
            button.kind == "app" -> Box(Modifier.size(size).background(Lit, RoundedCornerShape(12.dp)), Alignment.Center) {
                Text(button.title.take(1).uppercase(), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            }
            else -> Glyph(ICONS[button.value] ?: ICONS[button.value.substringBefore(":")] ?: R.drawable.ic_apps, null, size = size)
        }
    }
}
