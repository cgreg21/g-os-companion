package fr.gos.companion.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.gos.companion.HISTORY
import fr.gos.companion.Load
import fr.gos.companion.PcState
import fr.gos.companion.Power
import fr.gos.companion.R
import java.util.Locale

/** The network curve is not drawn full height for a few bytes. */
private const val QUIET_NETWORK = 100_000f

/** The measures of the computer. The curves start when the device connects. */
@Composable
fun SystemScreen(state: PcState, modifier: Modifier = Modifier) {
    val load = state.load
    if (load == null) return Box(modifier, Alignment.Center) { Card { Hint("Le PC envoie ses mesures…") } }
    BoxWithConstraints(modifier) {
        val columns = if (maxWidth >= 540.dp) 3 else 2
        val short = maxHeight < 420.dp
        val tiles = tiles(load, state.power, state.history, short, columns == 3)
        Column(Modifier.fillMaxSize(), Arrangement.spacedBy(gap)) {
            for (row in tiles.chunked(columns)) {
                // A row without a curve only takes the height it needs.
                val tall = columns == 3 || row.any { it.curve }
                Row(if (tall) Modifier.weight(1f) else Modifier, Arrangement.spacedBy(gap)) {
                    for (tile in row) Tile(tile, if (tall) Modifier.weight(1f).fillMaxHeight() else Modifier.weight(1f))
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            if (!short && load.uptime > 0) Note("Allumé depuis ${duration(load.uptime)}", Modifier.fillMaxWidth().card().padding(horizontal = 16.dp, vertical = 9.dp))
        }
    }
}

private class Measure(val name: String, @param:DrawableRes val icon: Int, val value: String, val detail: String, val curve: Boolean, val content: @Composable ColumnScope.() -> Unit)

@Composable
private fun tiles(load: Load, power: Power?, history: List<Load>, short: Boolean, wide: Boolean): List<Measure> {
    fun curve(name: String, @DrawableRes icon: Int, value: String, detail: String, most: Float, least: Float = 0f, read: (Load) -> Number?) =
        Measure(name, icon, value, detail, true) { Curve(history.mapNotNull { one -> read(one)?.let { one.at to it.toFloat() } }, least, most, !short) }
    fun part(name: String, @DrawableRes icon: Int, percent: Int, detail: String) = Measure(name, icon, "$percent %", detail, false) {
        // A ring where the tile is tall; otherwise a bar under the text.
        if (wide && !short) Box(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp), Alignment.Center) {
            Gauge(percent, Modifier.sizeIn(maxWidth = 150.dp, maxHeight = 150.dp).fillMaxSize().aspectRatio(1f), 12.dp, false)
        } else Part(percent / 100f)
    }
    val peak = history.maxOfOrNull { it.down ?: 0 } ?: 0
    return listOfNotNull(
        load.cpu?.let { curve("Processeur", R.drawable.ic_developer_board, "$it %", "Charge ${decimal(load.load)}", 100f) { one -> one.cpu } },
        curve("Mémoire", R.drawable.ic_memory, "${load.memory} %", if (load.total > 0) "${size(load.used)} sur ${size(load.total)}" else "", 100f) { it.memory },
        load.down?.let { curve("Réception", R.drawable.ic_network, "${size(it)}/s", "Envoi ${size(load.up ?: 0)}/s" + if (wide) " · pic ${size(peak)}/s" else "", maxOf(peak * 1.1f, QUIET_NETWORK)) { one -> one.down } },
        load.temperature?.let { curve("Température", R.drawable.ic_temperature, "$it °C", "Processeur", 100f, 20f) { one -> one.temperature } },
        if (load.diskFree != null && load.diskTotal != null && load.diskTotal > 0)
            part("Disque", R.drawable.ic_disk, 100 - (load.diskFree * 100 / load.diskTotal).toInt(), "${size(load.diskFree)} libres") else null,
        power?.let { part("Batterie", if (it.charging) R.drawable.ic_battery_charging_full else R.drawable.ic_battery_full, it.percent, if (it.charging) "En charge" else "Sur batterie") },
    )
}

@Composable
private fun Tile(tile: Measure, modifier: Modifier) = Column(modifier.card().padding(horizontal = 14.dp, vertical = if (small) 9.dp else 13.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Glyph(tile.icon, null, size = 16.dp, tint = Quiet)
        Note(tile.name)
    }
    Text(tile.value, fontSize = if (small) 20.sp else 26.sp, lineHeight = if (small) 24.sp else 32.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    Note(tile.detail)
    tile.content(this)
}

@Composable
private fun Part(part: Float) = Box(Modifier.padding(top = 10.dp, bottom = 2.dp).fillMaxWidth().height(8.dp).clip(CircleShape).background(Track)) {
    Box(Modifier.fillMaxWidth(part.coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(Accent))
}

/** The last two minutes, the present on the right. */
@Composable
private fun ColumnScope.Curve(points: List<Pair<Long, Float>>, least: Float, most: Float, legend: Boolean) {
    Canvas(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp, bottom = 4.dp)) {
        val dot = 4.dp.toPx()
        val (width, height) = size.width - dot to size.height
        drawLine(Track, Offset(0f, height), Offset(width, height), 1.dp.toPx())
        val now = points.lastOrNull()?.first ?: return@Canvas
        val places = points.map { (at, value) -> Offset(width * (1 - (now - at).toFloat() / HISTORY), height * (1 - ((value - least) / (most - least)).coerceIn(0f, 1f))) }
        val line = Path().apply { places.forEachIndexed { index, place -> if (index == 0) moveTo(place.x, place.y) else lineTo(place.x, place.y) } }
        val area = Path().apply {
            addPath(line)
            lineTo(places.last().x, height)
            lineTo(places.first().x, height)
            close()
        }
        drawPath(area, Accent, 0.12f)
        drawPath(line, Accent, style = Stroke(2.dp.toPx(), join = StrokeJoin.Round))
        drawCircle(CardColor, dot + 2.dp.toPx(), places.last())
        drawCircle(Accent, dot, places.last())
    }
    if (legend) Row {
        Note("−2 min")
        Spacer(Modifier.weight(1f))
        Note("maintenant")
    }
}

private fun decimal(value: Double): String = String.format(Locale.FRENCH, "%.1f", value)

/** In the units of the French desktop: « 2,4 Mo ». */
fun size(bytes: Long): String {
    var value = bytes.toDouble()
    val units = listOf("o", "Ko", "Mo", "Go", "To")
    var unit = 0
    while (value >= 1000 && unit < units.lastIndex) {
        value /= 1000
        unit++
    }
    return if (unit < 2 || value >= 10) "${Math.round(value)} ${units[unit]}" else "${decimal(value)} ${units[unit]}"
}

fun duration(seconds: Int): String {
    val (days, hours, minutes) = Triple(seconds / 86_400, seconds / 3600 % 24, seconds / 60 % 60)
    return if (days > 0) "$days j $hours h" else if (hours > 0) "$hours h %02d".format(minutes) else "$minutes min"
}
