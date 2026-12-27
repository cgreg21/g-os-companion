package fr.gos.companion.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.gos.companion.Audio
import fr.gos.companion.Link
import fr.gos.companion.Media
import fr.gos.companion.PcState
import fr.gos.companion.R
import fr.gos.companion.message
import kotlinx.coroutines.delay

/** What is used most, on one screen. The music and the measures open their own page. */
@Composable
fun RemoteScreen(state: PcState, modifier: Modifier = Modifier, onMedia: () -> Unit, onSystem: () -> Unit) = BoxWithConstraints(modifier) {
    val space = gap
    if (maxHeight < 380.dp && maxWidth >= 540.dp) Fit {
        Row(horizontalArrangement = Arrangement.spacedBy(space)) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(space)) { MediaCard(state.media, onMedia); Actions(state) }
            Column(Modifier.weight(1f), Arrangement.spacedBy(space)) { Levels(state); Health(state, onSystem) }
        }
    } else Fit {
        Column(verticalArrangement = Arrangement.spacedBy(space)) {
            MediaCard(state.media, onMedia)
            Levels(state)
            Actions(state)
            Health(state, onSystem)
        }
    }
}

private fun run(action: String) = Link.send(message("run", "kind" to "action", "value" to action))

@Composable
private fun MediaCard(media: Media?, onOpen: () -> Unit) = Card(Modifier.fillMaxWidth()) {
    if (media == null) return@Card NoMedia()
    Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Ouvrir la page Média", onClick = onOpen), verticalAlignment = Alignment.CenterVertically) {
        val side = if (small) 48.dp else 64.dp
        Cover(media, Modifier.size(side), ControlShape, side / 2)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Note(media.player, color = Accent)
            Text(media.title, fontSize = if (small) 16.sp else 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(media.artist, color = Quiet, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    Position(media)
    Controls(media, 56.dp, false)
}

@Composable
private fun Levels(state: PcState) = Card(Modifier.fillMaxWidth()) {
    state.audio?.let { Volume(it) }
    state.brightness?.let { value -> Level("Luminosité", R.drawable.ic_light_mode, value, false, null) { Link.send(message("brightness", "v" to it)) } }
    if (state.audio == null && state.brightness == null) Hint("Aucun réglage disponible")
}

@Composable
fun Volume(audio: Audio) = Level("Volume", if (audio.muted) R.drawable.ic_volume_off else R.drawable.ic_volume_up, audio.volume, audio.muted, { Link.send(message("mute")) }) {
    Link.send(message("volume", "v" to it))
}

/** A slider that follows the computer, except while the finger holds it. */
@Composable
private fun Level(label: String, @DrawableRes icon: Int, value: Float, off: Boolean, onIcon: (() -> Unit)?, onChange: (Float) -> Unit) {
    var held by remember { mutableStateOf(false) }
    var shown by remember { mutableFloatStateOf(value) }
    LaunchedEffect(value, held) {
        if (held) return@LaunchedEffect
        // The last echoes of the computer are still on their way when the finger leaves.
        if (shown != value) delay(250)
        shown = value
    }
    Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onIcon != null) RoundButton(icon, if (off) "Rétablir le son" else "Couper le son", lit = off, onClick = onIcon)
        else Box(Modifier.size(48.dp), Alignment.Center) { Glyph(icon, null) }
        FineSlider(shown, { held = true; shown = it; onChange(it) }, Modifier.weight(1f).padding(horizontal = 12.dp).semantics { contentDescription = label }) { held = false }
        Text("${(shown * 100).toInt()} %", Modifier.width(44.dp), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End, maxLines = 1)
    }
}

@Composable
private fun Actions(state: PcState) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Toggle("Mode sombre", R.drawable.ic_dark_mode, "mode:dark" in state.active, Modifier.weight(1f)) { run("mode:dark") }
    Toggle("Concentration", R.drawable.ic_notifications_off, "mode:concentration" in state.active, Modifier.weight(1f)) { run("mode:concentration") }
    Toggle("Verrouiller", R.drawable.ic_lock, false, Modifier.weight(1f)) { run("session:lock") }
}

@Composable
private fun Toggle(label: String, @DrawableRes icon: Int, lit: Boolean, modifier: Modifier, onClick: () -> Unit) =
    Box(modifier.height(if (small) 54.dp else 64.dp).control(lit = lit).clickable(role = Role.Button, onClick = onClick), Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (small) 2.dp else 5.dp)) {
            Glyph(icon, null, size = 22.dp, tint = if (lit) Accent else Ink)
            Note(label, color = Ink)
        }
        if (lit) Glyph(R.drawable.ic_check, "Activé", Modifier.align(Alignment.TopEnd).padding(6.dp), 14.dp, Accent)
    }

@Composable
private fun Health(state: PcState, onOpen: () -> Unit) {
    val facts = listOfNotNull(state.power?.let { "Batterie" to it.percent }, state.load?.cpu?.let { "Processeur" to it }, state.load?.let { "Mémoire" to it.memory })
    if (facts.isEmpty()) return
    Row(Modifier.fillMaxWidth().card().clickable(onClickLabel = "Ouvrir la page Système", onClick = onOpen).padding(vertical = if (small) 8.dp else 14.dp), Arrangement.SpaceEvenly) {
        for ((label, percent) in facts) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Gauge(percent)
            Note(label)
        }
    }
}

@Composable
fun Gauge(percent: Int, modifier: Modifier = Modifier.size(52.dp), line: Dp = 4.dp, named: Boolean = true) = Box(modifier, Alignment.Center) {
    Canvas(Modifier.fillMaxSize()) {
        val stroke = Stroke(line.toPx(), cap = StrokeCap.Round)
        val corner = Offset(stroke.width / 2, stroke.width / 2)
        val inside = Size(size.width - stroke.width, size.height - stroke.width)
        drawArc(Track, 135f, 270f, false, corner, inside, style = stroke)
        if (percent > 0) drawArc(Accent, 135f, 270f * percent.coerceAtMost(100) / 100, false, corner, inside, style = stroke)
    }
    if (named) Text("$percent %", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
}
