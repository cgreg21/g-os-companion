package fr.gos.companion.ui

import android.os.SystemClock
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.gos.companion.Link
import fr.gos.companion.Media
import fr.gos.companion.PcState
import fr.gos.companion.R
import fr.gos.companion.Status
import fr.gos.companion.message
import kotlinx.coroutines.delay

/** How far the two arrows go, in seconds. */
private const val JUMP = 10

/** The music alone: the cover takes the room that is left. */
@Composable
fun MediaScreen(state: PcState, modifier: Modifier = Modifier) = BoxWithConstraints(modifier) {
    val beside = maxWidth > maxHeight * 1.1f
    val media = state.media
    if (beside) Row(Modifier.fillMaxSize(), Arrangement.spacedBy(gap)) {
        Cover(media, Modifier.weight(1f).fillMaxHeight(), CardShape, 72.dp)
        Box(Modifier.weight(1.1f).fillMaxHeight(), Alignment.Center) { Fit { Column(verticalArrangement = Arrangement.spacedBy(gap)) { Player(media); Sound(state) } } }
    } else Column(Modifier.fillMaxSize(), Arrangement.spacedBy(gap)) {
        Cover(media, Modifier.weight(1f).fillMaxWidth(), CardShape, 72.dp)
        Player(media)
        Sound(state)
    }
}

@Composable
private fun Player(media: Media?) = Card(Modifier.fillMaxWidth()) {
    if (media == null) return@Card NoMedia()
    Note(media.player, color = Accent)
    Text(media.title, Modifier.padding(vertical = 2.dp), fontSize = if (small) 19.sp else 24.sp, fontWeight = FontWeight.SemiBold, maxLines = if (small) 1 else 2, overflow = TextOverflow.Ellipsis)
    Text(media.artist, color = Quiet, fontSize = if (small) 14.sp else 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Position(media)
    Controls(media, if (small) 60.dp else 68.dp, true)
}

@Composable
private fun Sound(state: PcState) {
    val audio = state.audio ?: return
    Card(Modifier.fillMaxWidth()) { Volume(audio) }
}

@Composable
fun NoMedia() {
    Text("Aucune lecture", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    Hint("Lancez une musique ou une vidéo sur le PC.")
}

/** The cover the computer sends, or a note on the colours of the picture. */
@Composable
fun Cover(media: Media?, modifier: Modifier, shape: Shape, note: Dp) {
    val number = media?.cover ?: 0
    // Asked again once the link is back.
    val cover by produceState<ImageBitmap?>(null, number, Link.status == Status.ONLINE) {
        value = if (number == 0) null else Link.picture("cover", "n" to "$number") ?: value
    }
    Box(modifier.clip(shape).background(Brush.linearGradient(listOf(Accent, ControlColor))), Alignment.Center) {
        cover?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } ?: Glyph(R.drawable.ic_note, null, size = note)
    }
}

@Composable
fun Controls(media: Media, main: Dp, jumps: Boolean) {
    fun act(name: String): () -> Unit = { Link.send(message("media", "a" to name)) }
    fun jump(seconds: Int): () -> Unit = {
        media.at(SystemClock.elapsedRealtime())?.let { Link.send(message("seek", "s" to (it.toInt() + seconds).coerceIn(0, media.length))) }
    }
    val canJump = media.canSeek && media.position != null && media.length > 0
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(if (!small) 14.dp else if (jumps) 4.dp else 8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        if (jumps) RoundButton(R.drawable.ic_back, "Reculer de $JUMP secondes", enabled = canJump, onClick = jump(-JUMP))
        RoundButton(R.drawable.ic_skip_previous, "Piste précédente", enabled = media.canPrevious, onClick = act("previous"))
        RoundButton(if (media.playing) R.drawable.ic_pause else R.drawable.ic_play_arrow, if (media.playing) "Pause" else "Lecture", size = main, lit = true, onClick = act("playPause"))
        RoundButton(R.drawable.ic_skip_next, "Piste suivante", enabled = media.canNext, onClick = act("next"))
        if (jumps) RoundButton(R.drawable.ic_forward, "Avancer de $JUMP secondes", enabled = canJump, onClick = jump(JUMP))
    }
}

/** The computer only tells the position when something changes: in between, it is counted here. */
@Composable
fun Position(media: Media) {
    if (media.position == null || media.length <= 0) return
    var now by remember { mutableLongStateOf(media.heardAt) }
    LaunchedEffect(media) {
        now = media.heardAt
        while (media.playing) {
            now = SystemClock.elapsedRealtime()
            delay(500)
        }
    }
    val seconds = media.at(now) ?: 0f
    var wanted by remember(media) { mutableStateOf<Float?>(null) }
    FineSlider(
        wanted ?: seconds, { wanted = it }, Modifier.fillMaxWidth().height(if (small) 28.dp else 36.dp).semantics { contentDescription = "Position" },
        media.length.toFloat(), media.canSeek,
    ) { wanted?.let { Link.send(message("seek", "s" to it.toInt())) } }
    Row {
        Note(clock((wanted ?: seconds).toInt()))
        Spacer(Modifier.weight(1f))
        Note(clock(media.length))
    }
}

private fun clock(seconds: Int): String =
    if (seconds >= 3600) "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60) else "%d:%02d".format(seconds / 60, seconds % 60)
