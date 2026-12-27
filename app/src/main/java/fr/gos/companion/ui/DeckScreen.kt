package fr.gos.companion.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.gos.companion.DeckButton
import fr.gos.companion.Link
import fr.gos.companion.R

/** What an empty deck is offered. */
private val FIRST = listOf(
    "media:previous" to "Précédent", "media:playPause" to "Lecture", "media:next" to "Suivant", "audio:mute" to "Muet", "audio:down" to "Son −", "audio:up" to "Son +",
    "desktop:show" to "Bureau", "desktop:overview" to "Vue d’ensemble", "screen:shot" to "Capture", "mode:concentration" to "Concentration", "timer:25" to "25 minutes", "session:lock" to "Verrouiller",
).map { (action, title) -> DeckButton("action", action, title) }

/** Buttons that act on the computer. They are kept there: the phone and the tablet show the same ones. */
@Composable
fun DeckScreen(buttons: List<DeckButton>, active: Set<String>, modifier: Modifier = Modifier, full: Boolean = false, onFull: (() -> Unit)? = null) {
    var editing by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    // The index of the button whose menu is open.
    var chosen by rememberSaveable { mutableStateOf<Int?>(null) }
    val view = LocalView.current
    DisposableEffect(full) {
        // Laid next to the keyboard, the deck stays on.
        view.keepScreenOn = full
        onDispose { view.keepScreenOn = false }
    }
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Title(if (editing) "Modifier le deck" else "Deck")
            Spacer(Modifier.weight(1f))
            if (editing) RoundButton(R.drawable.ic_add, "Ajouter un bouton", size = 42.dp) { adding = true }
            if (buttons.isNotEmpty()) RoundButton(if (editing) R.drawable.ic_check else R.drawable.ic_edit, if (editing) "Terminer" else "Modifier le deck", size = 42.dp, lit = editing) { editing = !editing }
            if (onFull != null && !editing) RoundButton(if (full) R.drawable.ic_fullscreen_exit else R.drawable.ic_fullscreen, if (full) "Quitter le plein écran" else "Plein écran", size = 42.dp, onClick = onFull)
        }
        if (buttons.isEmpty()) Card(Modifier.fillMaxWidth()) {
            Text("Composez votre deck", fontSize = 20.sp)
            Text("Applications, actions de G-OS, sites et raccourcis clavier, à portée de doigt.", Modifier.padding(vertical = 8.dp), color = Quiet)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ Link.saveDeck(FIRST) }) { Text("Deck proposé") }
                TextButton({ adding = true }) { Text("Partir de zéro") }
            }
        }
        LazyVerticalGrid(
            GridCells.Adaptive(if (full) 116.dp else 96.dp), Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(buttons) { index, button ->
                DeckKey(button, button.value in active, editing, onLong = { editing = true; chosen = index }) { if (editing) chosen = index else press(button) }
            }
        }
    }
    if (adding) DeckEditor({ adding = false }) { adding = false; editing = true; Link.saveDeck(buttons + it) }
    chosen?.let { index ->
        val button = buttons.getOrNull(index)
        if (button == null) chosen = null
        else DeckMenu(
            button, index > 0, index < buttons.lastIndex, { chosen = null },
            onMove = { step ->
                Link.saveDeck(buttons.toMutableList().apply { add(index + step, removeAt(index)) })
                chosen = index + step
            },
            onRename = { title -> Link.saveDeck(buttons.mapIndexed { at, other -> if (at == index) other.copy(title = title) else other }) },
            onRemove = { chosen = null; Link.saveDeck(buttons.filterIndexed { at, _ -> at != index }) },
        )
    }
}

private fun press(button: DeckButton) = Link.send(button.json().put("t", "run"))

@Composable
private fun DeckKey(button: DeckButton, lit: Boolean, editing: Boolean, onLong: () -> Unit, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    Box(
        Modifier.fillMaxWidth().aspectRatio(1f).glass(RoundedCornerShape(22.dp), lit)
            .combinedClickable(onLongClick = onLong) { haptics.performHapticFeedback(HapticFeedbackType.ContextClick); onClick() },
    ) {
        Column(Modifier.fillMaxSize().padding(8.dp), Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            ButtonIcon(button)
            Text(button.title, fontSize = 12.sp, lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
        if (editing) Glyph(R.drawable.ic_edit, null, Modifier.align(Alignment.TopEnd).padding(8.dp), 16.dp, Accent)
    }
}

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
            else -> Glyph(R.drawable.ic_apps, null, size = size, tint = Quiet)
        }
    }
}
