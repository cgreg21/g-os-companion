package fr.gos.companion.ui

import android.content.res.Configuration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.gos.companion.Link
import fr.gos.companion.R
import fr.gos.companion.keystrokes
import fr.gos.companion.message
import org.json.JSONObject

private const val LEFT = 1
private const val RIGHT = 3
private const val TAP_TIME = 220L

private val NAMES = mapOf(
    "Échap" to "Escape", "Tab" to "Tab", "←" to "Left", "↑" to "Up", "↓" to "Down", "→" to "Right", "Suppr" to "Delete",
    "Début" to "Home", "Fin" to "End", "Page ↑" to "Page_Up", "Page ↓" to "Page_Down",
)
private val MODIFIERS = mapOf("Ctrl" to "Primary", "Alt" to "Alt", "Maj" to "Shift", "Super" to "Super")

/** Under the touchpad. */
private val ROWS = listOf(
    listOf("Échap", "Tab", "Ctrl", "Alt", "Maj", "Super"),
    listOf("Début", "Fin", "Page ↑", "Page ↓", "Suppr"),
    listOf("←", "↑", "↓", "→"),
)
/** Beside it, when the screen is wide. */
private val BLOCK = listOf(
    listOf("Échap", "Tab", "Suppr"),
    listOf("Ctrl", "Alt", "Maj", "Super"),
    listOf("Début", "↑", "Fin"),
    listOf("←", "↓", "→"),
    listOf("Page ↑", "Page ↓"),
)

/** Where the orders go: to the computer, or to a test. */
private typealias Send = (JSONObject) -> Unit

private fun Send.button(button: Int, down: Boolean) = this(message("button", "b" to button, "down" to down))

/** A touchpad and a keyboard for the computer. */
@Composable
fun PadScreen(modifier: Modifier = Modifier, send: (JSONObject) -> Unit = { Link.send(it) }) {
    var modifiers by remember { mutableStateOf(emptySet<String>()) }
    fun press(key: String) {
        send(message("keys", "s" to MODIFIERS.values.filter { it in modifiers }.joinToString("") { "<$it>" } + key))
        modifiers = emptySet()
    }
    // The way the device is held, not the room left: opening the keyboard must not move everything.
    val beside = LocalConfiguration.current.run { orientation == Configuration.ORIENTATION_LANDSCAPE && screenWidthDp >= 600 }
    val keys: @Composable (List<List<String>>, Modifier) -> Unit = { rows, place ->
        Column(place, Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
            for (row in rows) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (label in row) {
                    val held = MODIFIERS[label]
                    if (held == null) Key(label, false, Modifier.weight(1f)) { press(NAMES.getValue(label)) }
                    else Key(label, held in modifiers, Modifier.weight(1f)) { modifiers = if (held in modifiers) modifiers - held else modifiers + held }
                }
            }
        }
    }
    Row(modifier, Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f).fillMaxWidth().glass().pointerInput(Unit) { touchpad(send) }, Alignment.Center) {
                Text(
                    "Un doigt : pointeur · toucher : clic\nDeux doigts : défilement · toucher : clic droit\nToucher puis glisser : déplacer",
                    Modifier.alpha(0.55f).padding(20.dp), color = Quiet, fontSize = 13.sp, lineHeight = 20.sp, textAlign = TextAlign.Center,
                )
            }
            Row(Modifier.height(52.dp), Arrangement.spacedBy(10.dp)) {
                for ((which, label) in listOf(LEFT to "Clic gauche", RIGHT to "Clic droit")) Box(
                    Modifier.weight(1f).height(52.dp).glass(RoundedCornerShape(16.dp)).pointerInput(which) {
                        // Held, it can drag while another finger moves the pointer.
                        awaitEachGesture {
                            awaitFirstDown()
                            send.button(which, true)
                            try {
                                do { val event = awaitPointerEvent() } while (event.changes.any { it.pressed })
                            } finally {
                                send.button(which, false)
                            }
                        }
                    }, Alignment.Center,
                ) { Text(label, color = Quiet, fontSize = 13.sp) }
                TypingButton { text ->
                    val key = text.singleOrNull()?.lowercaseChar()?.takeIf { it in 'a'..'z' || it in '0'..'9' }
                    if (modifiers.isNotEmpty() && key != null) press(key.toString()) else send(message("text", "s" to text))
                }
            }
            if (!beside) keys(ROWS, Modifier)
        }
        if (beside) keys(BLOCK, Modifier.width(280.dp).fillMaxHeight().verticalScroll(rememberScrollState()))
    }
}

@Composable
private fun Key(label: String, lit: Boolean, modifier: Modifier, onClick: () -> Unit) = Box(
    modifier.height(44.dp).glass(RoundedCornerShape(12.dp), lit).clickable(role = Role.Button, onClick = onClick), Alignment.Center,
) { Text(label, fontSize = if (label.length == 1) 19.sp else 13.sp, maxLines = 1, softWrap = false) }

/** Something is always written in the hidden field: Android says nothing of a deletion in an empty one. */
private const val FILLER = "\u00A0\u00A0\u00A0\u00A0"
private const val LONG = 400
private fun filler() = TextFieldValue(FILLER, TextRange(FILLER.length))

/** Opens the keyboard of the device. What it writes in a hidden field is typed on the computer. */
@Composable
private fun TypingButton(onText: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    val manager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var typing by remember { mutableStateOf(false) }
    var field by remember { mutableStateOf(filler()) }
    Box {
        BasicTextField(
            field,
            { next ->
                val typed = keystrokes(field.text, next.text)
                val worn = next.composition == null && (next.text.length < FILLER.length || next.text.length > LONG)
                field = if (worn) filler() else next.copy(selection = TextRange(next.text.length))
                if (typed.isNotEmpty()) onText(typed)
            },
            Modifier.size(1.dp).alpha(0f).focusRequester(focus).onFocusChanged {
                typing = it.isFocused
                field = filler()
            },
        )
        RoundButton(R.drawable.ic_keyboard, if (typing) "Fermer le clavier" else "Ouvrir le clavier", size = 52.dp, lit = typing) {
            if (typing) manager.clearFocus() else {
                focus.requestFocus()
                keyboard?.show()
            }
        }
    }
}

private suspend fun PointerInputScope.touchpad(send: Send) {
    var tappedAt = -TAP_TIME
    awaitEachGesture {
        val first = awaitFirstDown()
        val slop = viewConfiguration.touchSlop
        val again = first.uptimeMillis - tappedAt < TAP_TIME
        var fingers = 1
        var moved = false
        var way = Offset.Zero
        var dragging = false
        var scrolling = false
        var end = first.uptimeMillis
        try {
            while (true) {
                val event = awaitPointerEvent()
                val changes = event.changes
                val pressed = changes.filter { it.pressed }
                end = changes.first().uptimeMillis
                fingers = maxOf(fingers, pressed.size)
                // A finger that lands or leaves must not make the pointer jump.
                if (changes.none { it.changedToUp() } && pressed.isNotEmpty()) {
                    val step = pressed.fold(Offset.Zero) { sum, change -> sum + change.positionChange() } / pressed.size.toFloat()
                    way += step
                    val time = (end - pressed.first().previousUptimeMillis).coerceAtLeast(1)
                    if (!moved && way.getDistance() > slop) {
                        moved = true
                        if (again && fingers == 1) {
                            dragging = true
                            send.button(LEFT, true)
                        }
                    }
                    if (moved && step != Offset.Zero) {
                        if (fingers >= 2) {
                            scrolling = true
                            send(message("scroll", "x" to -(step.x / density).toDouble(), "y" to -(step.y / density).toDouble()))
                        } else {
                            val go = step / density * gain(step.getDistance() / density / time)
                            send(message("move", "x" to go.x.toDouble(), "y" to go.y.toDouble()))
                        }
                    }
                }
                changes.forEach { it.consume() }
                if (pressed.isEmpty()) break
            }
        } finally {
            if (dragging) send.button(LEFT, false)
            if (scrolling) send(message("scroll", "x" to 0, "y" to 0, "end" to true))
        }
        if (!moved && end - first.uptimeMillis < TAP_TIME) {
            val which = if (fingers >= 2) RIGHT else LEFT
            send.button(which, true)
            send.button(which, false)
            tappedAt = if (fingers == 1) end else -TAP_TIME
        }
    }
}

/** Precise when slow, fast when quick. `speed` is in dp a millisecond. */
private fun gain(speed: Float): Float = (1.1f + speed * 1.6f).coerceAtMost(4f)
