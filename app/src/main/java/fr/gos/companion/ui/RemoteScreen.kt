package fr.gos.companion.ui

import android.os.SystemClock
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.gos.companion.Link
import fr.gos.companion.Media
import fr.gos.companion.PcState
import fr.gos.companion.R
import fr.gos.companion.message
import kotlinx.coroutines.delay

@Composable
fun RemoteScreen(state: PcState, modifier: Modifier = Modifier) =
    Column(modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
        MediaCard(state.media)
        Card {
            state.audio?.let { audio ->
                Level("Volume", if (audio.muted) R.drawable.ic_volume_off else R.drawable.ic_volume_up, audio.volume, audio.muted, { Link.send(message("mute")) }) {
                    Link.send(message("volume", "v" to it))
                }
            }
            state.brightness?.let { value ->
                Level("Luminosité", R.drawable.ic_light_mode, value, false, null) { Link.send(message("brightness", "v" to it)) }
            }
            if (state.audio == null && state.brightness == null) Text("Aucun réglage disponible", color = Quiet)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Toggle("Mode sombre", R.drawable.ic_dark_mode, "mode:dark" in state.active, Modifier.weight(1f)) { run("mode:dark") }
            Toggle("Concentration", R.drawable.ic_notifications_off, "mode:concentration" in state.active, Modifier.weight(1f)) { run("mode:concentration") }
            Toggle("Verrouiller", R.drawable.ic_lock, false, Modifier.weight(1f)) { run("session:lock") }
        }
        Health(state)
    }

private fun run(action: String) = Link.send(message("run", "kind" to "action", "value" to action))

@Composable
private fun MediaCard(media: Media?) = Card {
    // A tall screen has room for a larger cover.
    val side = if (LocalConfiguration.current.screenHeightDp >= 800) 124.dp else 92.dp
    if (media == null) {
        Text("Aucune lecture", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text("Lancez une musique ou une vidéo sur le PC.", color = Quiet, fontSize = 14.sp)
        return@Card
    }
    val cover by produceState<ImageBitmap?>(null, media.cover) {
        value = if (media.cover == 0) null else Link.picture("cover", "n" to "${media.cover}")
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(side).clip(RoundedCornerShape(16.dp)).background(Color(0x33FFFFFF)), Alignment.Center) {
            cover?.let { Image(it, null, Modifier.size(side), contentScale = ContentScale.Crop) } ?: Glyph(R.drawable.ic_play_arrow, null, size = 36.dp)
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(media.player, color = Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(media.title, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(media.artist, color = Quiet, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    if (media.position != null && media.length > 0) Position(media, media.position)
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        fun act(name: String): () -> Unit = { Link.send(message("media", "a" to name)) }
        RoundButton(R.drawable.ic_skip_previous, "Piste précédente", size = 52.dp, enabled = media.canPrevious, onClick = act("previous"))
        RoundButton(if (media.playing) R.drawable.ic_pause else R.drawable.ic_play_arrow, if (media.playing) "Pause" else "Lecture", size = 68.dp, lit = true, onClick = act("playPause"))
        RoundButton(R.drawable.ic_skip_next, "Piste suivante", size = 52.dp, enabled = media.canNext, onClick = act("next"))
    }
}

/** The computer only tells the position when something changes: in between, it is counted here. */
@Composable
private fun Position(media: Media, start: Int) {
    var now by remember { mutableLongStateOf(media.heardAt) }
    LaunchedEffect(media) {
        now = media.heardAt
        while (media.playing) {
            now = SystemClock.elapsedRealtime()
            delay(500)
        }
    }
    val seconds = (start + (now - media.heardAt).coerceAtLeast(0) / 1000f).coerceIn(0f, media.length.toFloat())
    var wanted by remember(media) { mutableStateOf<Float?>(null) }
    FineSlider(
        wanted ?: seconds, { wanted = it }, Modifier.fillMaxWidth().padding(top = 8.dp).height(32.dp).semantics { contentDescription = "Position" },
        media.length.toFloat(), media.canSeek,
    ) { wanted?.let { Link.send(message("seek", "s" to it.toInt())) } }
    Row {
        Text(clock((wanted ?: seconds).toInt()), color = Quiet, fontSize = 12.sp)
        Spacer(Modifier.weight(1f))
        Text(clock(media.length), color = Quiet, fontSize = 12.sp)
    }
}

private fun clock(seconds: Int): String =
    if (seconds >= 3600) "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60) else "%d:%02d".format(seconds / 60, seconds % 60)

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
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (onIcon != null) RoundButton(icon, if (off) "Rétablir le son" else "Couper le son", size = 44.dp, lit = off, onClick = onIcon)
        else Box(Modifier.size(44.dp), Alignment.Center) { Glyph(icon, null) }
        FineSlider(shown, { held = true; shown = it; onChange(it) }, Modifier.weight(1f).padding(horizontal = 12.dp).semantics { contentDescription = label }) { held = false }
        Text("${(shown * 100).toInt()} %", Modifier.width(48.dp), color = Quiet, fontSize = 13.sp, textAlign = TextAlign.End)
    }
}

@Composable
private fun Toggle(label: String, @DrawableRes icon: Int, lit: Boolean, modifier: Modifier, onClick: () -> Unit) =
    Column(
        modifier.glass(RoundedCornerShape(20.dp), lit).clickable(role = Role.Button, onClick = onClick).padding(vertical = 16.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Glyph(icon, null)
        Text(label, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }

@Composable
private fun Health(state: PcState) {
    val facts = listOfNotNull(
        state.power?.let { Triple(if (it.charging) R.drawable.ic_battery_charging_full else R.drawable.ic_battery_full, "Batterie", it.percent) },
        state.load?.cpu?.let { Triple(R.drawable.ic_developer_board, "Processeur", it) },
        state.load?.let { Triple(R.drawable.ic_memory, "Mémoire", it.memory) },
    )
    if (facts.isEmpty()) return
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
            for ((icon, label, percent) in facts) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Gauge(percent)
                Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                    Glyph(icon, null, size = 15.dp, tint = Accent)
                    Text(label, color = Quiet, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun Gauge(percent: Int) = Box(Modifier.size(76.dp), Alignment.Center) {
    Canvas(Modifier.size(76.dp)) {
        val stroke = Stroke(6.dp.toPx(), cap = StrokeCap.Round)
        val corner = Offset(stroke.width / 2, stroke.width / 2)
        val inside = Size(size.width - stroke.width, size.height - stroke.width)
        drawArc(Color(0x33FFEAE6), 135f, 270f, false, corner, inside, style = stroke)
        if (percent > 0) drawArc(Accent, 135f, 270f * percent.coerceAtMost(100) / 100, false, corner, inside, style = stroke)
    }
    Text("$percent %", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
}
