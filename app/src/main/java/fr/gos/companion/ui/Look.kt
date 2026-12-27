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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import fr.gos.companion.R

/** The colours of the G-OS tablet desktop. */
val Ink = Color(0xFFFAEEE4)
val Quiet = Color(0xFFD7C1BC)
val Accent = Color(0xFFFF8473)
val Lit = Color(0xFF714044)
private val Night = Color(0xFF161117)
private val Line = Color(0x2BFFEAE6)
private val Glass = Brush.linearGradient(listOf(Color(0xD43A2329), Color(0xC71B1318), Color(0xC71B1318)))
val CardShape = RoundedCornerShape(24.dp)

@Composable
fun GosTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent, onPrimary = Color(0xFF33100B), secondary = Accent, background = Night, onBackground = Ink,
            surface = Color(0xFF231A22), onSurface = Ink, onSurfaceVariant = Quiet, surfaceVariant = Color(0xFF3A2A33),
            surfaceContainer = Color(0xFF281C27), surfaceContainerHigh = Color(0xFF2C1F29), surfaceContainerHighest = Color(0xFF3A2A33),
            surfaceContainerLow = Color(0xFF231A22), secondaryContainer = Lit, onSecondaryContainer = Ink, outline = Color(0xFF8B6F70), outlineVariant = Color(0xFF4A3840),
        ),
    ) { CompositionLocalProvider(LocalContentColor provides Ink, content = content) }
}

/** The dragon, darkened where texts are read. */
@Composable
fun Wallpaper(content: @Composable BoxScope.() -> Unit) = Box(Modifier.fillMaxSize().background(Night)) {
    Image(painterResource(R.drawable.fond), null, Modifier.fillMaxSize(), alignment = BiasAlignment(0.2f, 0f), contentScale = ContentScale.Crop)
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xB30F0B0F), Color(0x660F0B0F), Color(0xCC0F0B0F)))))
    content()
}

fun Modifier.glass(shape: Shape = CardShape, lit: Boolean = false): Modifier =
    clip(shape).then(if (lit) Modifier.background(Lit) else Modifier.background(Glass)).border(1.dp, if (lit) Color(0x80EA9084) else Line, shape)

@Composable
fun Card(modifier: Modifier = Modifier, title: String? = null, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.glass().padding(16.dp)) {
        title?.let { Text(it, Modifier.padding(bottom = 10.dp), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Quiet) }
        content()
    }

@Composable
fun Title(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, fontSize = 30.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.04).em)

@Composable
fun Glyph(@DrawableRes icon: Int, label: String?, modifier: Modifier = Modifier, size: Dp = 24.dp, tint: Color = LocalContentColor.current) =
    Icon(painterResource(icon), label, modifier.size(size), tint)

@Composable
fun RoundButton(@DrawableRes icon: Int, label: String, modifier: Modifier = Modifier, size: Dp = 48.dp, lit: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) =
    Box(
        modifier.size(size).glass(CircleShape, lit).clickable(enabled, label, Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Glyph(icon, label, size = size * 0.5f, tint = if (enabled) Ink else Ink.copy(alpha = 0.3f)) }

/** A thin line and a round handle, as in g-os. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FineSlider(value: Float, onChange: (Float) -> Unit, modifier: Modifier = Modifier, max: Float = 1f, enabled: Boolean = true, onEnd: () -> Unit) {
    val state = remember(max) { SliderState(value, 0, 0f..max) }
    state.value = value
    Slider(
        state, onChange, modifier, enabled, onEnd,
        thumb = { Box(Modifier.size(20.dp).background(if (enabled) Ink else Quiet, CircleShape).border(5.dp, Accent, CircleShape)) },
        track = {
            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Color(0x33FFEAE6))) {
                Box(Modifier.fillMaxWidth((value / max).coerceIn(0f, 1f)).fillMaxHeight().background(Accent))
            }
        },
    )
}
