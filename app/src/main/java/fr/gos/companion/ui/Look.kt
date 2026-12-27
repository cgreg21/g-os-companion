package fr.gos.companion.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import fr.gos.companion.Backdrop
import fr.gos.companion.NIGHT
import fr.gos.companion.R
import kotlin.math.roundToInt

val Ink = Color(0xFFF5F3F7)
val Quiet = Color(0xFFBDB9C6)
val Night = Color(NIGHT)
/** What is empty in a gauge or a slider. */
val Track = Color(0x40F5F3F7)
private val Edge = Color(0xFF85818F)
val Accent: Color get() = Color(Backdrop.tones.accent)
val CardColor: Color get() = Color(Backdrop.tones.card)
val ControlColor: Color get() = Color(Backdrop.tones.control)
val Lit: Color get() = Color(Backdrop.tones.lit)
val CardShape = RoundedCornerShape(20.dp)
val ControlShape = RoundedCornerShape(14.dp)

/** A small screen: everything is tighter. It is the size of the window, which the keyboard does not change. */
val small: Boolean @Composable get() = LocalConfiguration.current.screenHeightDp < 700
/** A telephone lying down. */
val flat: Boolean @Composable get() = LocalConfiguration.current.screenHeightDp < 480
/** The space between the cards. */
val gap: Dp @Composable get() = if (small) 8.dp else 12.dp

@Composable
fun GosTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent, onPrimary = Night, secondary = Accent, onSecondary = Night, background = Night, onBackground = Ink,
            surface = CardColor, onSurface = Ink, onSurfaceVariant = Quiet, surfaceVariant = ControlColor,
            surfaceContainer = CardColor, surfaceContainerHigh = CardColor, surfaceContainerHighest = ControlColor,
            surfaceContainerLow = CardColor, secondaryContainer = Lit, onSecondaryContainer = Ink, outline = Edge, outlineVariant = ControlColor,
        ),
    ) { CompositionLocalProvider(LocalContentColor provides Ink, content = content) }
}

/** The picture of the computer, or the one that was chosen, under a dark veil. */
@Composable
fun Wallpaper(content: @Composable BoxScope.() -> Unit) = Box(Modifier.fillMaxSize().background(Night)) {
    Backdrop.picture?.let {
        Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = Backdrop.dim)))
    }
    content()
}

fun Modifier.card(shape: Shape = CardShape): Modifier = clip(shape).background(CardColor)

fun Modifier.control(shape: Shape = ControlShape, lit: Boolean = false): Modifier =
    clip(shape).background(if (lit) Lit else ControlColor).then(if (lit) Modifier.border(1.5.dp, Accent, shape) else Modifier)

/**
 * Shows everything without scrolling: what is too tall for the screen (a small telephone, large letters) is drawn smaller.
 * The content must know its height by itself: no list in it.
 */
@Composable
fun Fit(modifier: Modifier = Modifier, content: @Composable () -> Unit) = Layout({ Box { content() } }, modifier) { (child), room ->
    var scale = 1f
    if (room.hasBoundedHeight) repeat(4) {
        val need = child.minIntrinsicHeight((room.maxWidth / scale).toInt()) * scale
        if (need > room.maxHeight) scale *= room.maxHeight / need
    }
    val drawn = child.measure(Constraints.fixedWidth((room.maxWidth / scale).toInt()))
    layout(room.maxWidth, (drawn.height * scale).roundToInt().coerceIn(room.minHeight, room.maxHeight)) {
        drawn.placeWithLayer(0, 0) {
            scaleX = scale
            scaleY = scale
            transformOrigin = TransformOrigin(0f, 0f)
        }
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, title: String? = null, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.card().padding(horizontal = if (small) 14.dp else 16.dp, vertical = if (small) 10.dp else 16.dp)) {
        title?.let { Text(it, Modifier.padding(bottom = 4.dp), fontSize = 18.sp, fontWeight = FontWeight.SemiBold) }
        content()
    }

@Composable
fun Title(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, fontSize = if (small) 23.sp else 28.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.03).em, maxLines = 1, overflow = TextOverflow.Ellipsis)

/** A sentence under a title. */
@Composable
fun Hint(text: String, modifier: Modifier = Modifier, lines: Int = Int.MAX_VALUE) =
    Text(text, modifier, color = Quiet, fontSize = 14.sp, lineHeight = 19.sp, maxLines = lines, overflow = TextOverflow.Ellipsis)

@Composable
fun Note(text: String, modifier: Modifier = Modifier, color: Color = Quiet) =
    Text(text, modifier, color = color, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)

/** Narrower than usual, for two buttons side by side in a small card. */
private val ButtonRoom = PaddingValues(horizontal = 12.dp, vertical = 8.dp)

@Composable
fun MainButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    Button(onClick, modifier.heightIn(min = 48.dp), enabled, contentPadding = ButtonRoom) { Text(text, fontWeight = FontWeight.SemiBold, maxLines = 1) }

@Composable
fun OtherButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    OutlinedButton(onClick, modifier.heightIn(min = 48.dp), enabled, contentPadding = ButtonRoom) { Text(text, color = if (enabled) Ink else Quiet, fontWeight = FontWeight.SemiBold, maxLines = 1) }

@Composable
fun Glyph(@DrawableRes icon: Int, label: String?, modifier: Modifier = Modifier, size: Dp = 24.dp, tint: Color = LocalContentColor.current) =
    Icon(painterResource(icon), label, modifier.size(size), tint)

@Composable
fun RoundButton(@DrawableRes icon: Int, label: String, modifier: Modifier = Modifier, size: Dp = 48.dp, lit: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) =
    Box(
        modifier.size(size).clip(CircleShape).background(if (lit) Accent else ControlColor).clickable(enabled, label, Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Glyph(icon, label, size = size * 0.5f, tint = if (!enabled) Ink.copy(alpha = 0.3f) else if (lit) Night else Ink) }

/** A thin line and a round handle, as in g-os. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FineSlider(value: Float, onChange: (Float) -> Unit, modifier: Modifier = Modifier, max: Float = 1f, enabled: Boolean = true, onEnd: () -> Unit) {
    val state = remember(max) { SliderState(value, 0, 0f..max) }
    state.value = value
    Slider(
        state, onChange, modifier, enabled, onEnd,
        thumb = { Box(Modifier.size(18.dp).background(if (enabled) Accent else Quiet, CircleShape)) },
        track = {
            Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Track)) {
                Box(Modifier.fillMaxWidth((value / max).coerceIn(0f, 1f)).fillMaxHeight().background(if (enabled) Accent else Quiet))
            }
        },
    )
}
