package fr.gos.companion

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.edit
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.scale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** What is behind the screens. */
enum class Ground { PC, DRAGON, PLAIN }

/** The colours that follow the picture. The cards take a little of its accent. */
data class Tones(val accent: Int, val card: Int, val control: Int, val lit: Int)

const val NIGHT = 0xFF101014.toInt()
private const val CARD = 0xFF1B1B22.toInt()
private const val CONTROL = 0xFF25252E.toInt()
/** The contrast asked by WCAG AA for a text. */
private const val READABLE = 4.5

/** Opaque: the rounding of `blendARGB` may lose a little of it. */
private fun mix(ground: Int, accent: Int, part: Float): Int = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(ground, accent, part), 255)

/** The tones of this hue, in degrees: the accent is lightened until it can be read on a control and under a dark text. */
fun tonesOf(hue: Float): Tones {
    var light = 0.65f
    while (true) {
        val accent = ColorUtils.HSLToColor(floatArrayOf(hue, 0.52f, light))
        val control = mix(CONTROL, accent, 0.12f)
        if (light >= 0.95f || ColorUtils.calculateContrast(accent, control) >= READABLE && ColorUtils.calculateContrast(NIGHT, accent) >= READABLE)
            return Tones(accent, mix(CARD, accent, 0.09f), control, mix(CARD, accent, 0.22f))
        light += 0.01f
    }
}

private const val NEUTRAL_HUE = 255f

/** The main hue among these pixels: the greys, the blacks and the whites do not count. */
fun hueOf(pixels: IntArray): Float {
    val sectors = Array(12) { mutableListOf<Float>() }
    val hsl = FloatArray(3)
    for (pixel in pixels) {
        ColorUtils.colorToHSL(pixel, hsl)
        if (hsl[1] >= 0.25f && hsl[2] in 0.15f..0.85f) sectors[(hsl[0] / 30).toInt() % 12] += hsl[0]
    }
    return sectors.maxBy { it.size }.takeIf { it.isNotEmpty() }?.average()?.toFloat() ?: NEUTRAL_HUE
}

/** The picture behind the screens and its colours. The one of the computer is kept, so it is there before the link. */
object Backdrop {
    /** The longest side that is drawn: the picture is darkened, more would not show. */
    private const val SIDE = 1280
    private const val SAMPLE = 32

    var ground by mutableStateOf(Ground.PC)
        private set
    /** How dark the veil over the picture is. */
    var dim by mutableFloatStateOf(0.6f)
    var picture by mutableStateOf<ImageBitmap?>(null)
        private set
    var tones by mutableStateOf(tonesOf(NEUTRAL_HUE))
        private set
    /** The picture of the computer that is kept: empty when it has none, null before it says. */
    var known by mutableStateOf<String?>(null)
        private set

    private lateinit var context: Context
    private val values by lazy { context.getSharedPreferences("backdrop", Context.MODE_PRIVATE) }
    private val file get() = File(context.filesDir, "wallpaper")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var work: Job? = null

    fun start(context: Context) {
        this.context = context
        ground = Ground.entries.firstOrNull { it.name == values.getString("ground", null) } ?: Ground.PC
        dim = values.getFloat("dim", 0.6f)
        known = values.getString("known", null)
        // The right colours at once; the picture takes a moment.
        if (ground != Ground.PLAIN) tones = tonesOf(values.getFloat("hue", 0f))
        show()
    }

    fun choose(next: Ground) {
        ground = next
        values.edit { putString("ground", next.name) }
        show()
    }

    fun keepDim() = values.edit { putFloat("dim", dim) }

    /** Takes the picture the computer shows now, unless it is already here. */
    suspend fun follow(id: String, read: suspend () -> ByteArray?) {
        if (id == known) return
        if (id.isEmpty()) withContext(Dispatchers.IO) { file.delete() }
        else {
            val bytes = read() ?: return
            withContext(Dispatchers.IO) { file.writeBytes(bytes) }
        }
        keep(id)
    }

    /** The picture belongs to the computer: it goes with it. */
    fun forget() {
        file.delete()
        keep(null)
    }

    private fun keep(id: String?) {
        known = id
        values.edit { putString("known", id) }
        if (ground == Ground.PC) show()
    }

    private fun show() {
        work?.cancel()
        if (ground == Ground.PLAIN || ground == Ground.PC && known == "") {
            picture = null
            tones = tonesOf(NEUTRAL_HUE)
            return
        }
        val own = ground == Ground.PC && known != null
        work = scope.launch {
            val (bitmap, hue) = withContext(Dispatchers.Default) { read(own)?.let { it to hue(it) } } ?: return@launch
            picture = bitmap.asImageBitmap()
            tones = tonesOf(hue)
            values.edit { putFloat("hue", hue) }
        }
    }

    private fun read(own: Boolean): Bitmap? {
        val whole = (if (own) BitmapFactory.decodeFile(file.path) else null)
            ?: BitmapFactory.decodeResource(context.resources, R.drawable.fond) ?: return null
        val ratio = SIDE.toFloat() / maxOf(whole.width, whole.height)
        return if (ratio >= 1) whole else whole.scale((whole.width * ratio).toInt().coerceAtLeast(1), (whole.height * ratio).toInt().coerceAtLeast(1))
    }

    private fun hue(bitmap: Bitmap): Float {
        val small = bitmap.scale(SAMPLE, SAMPLE)
        return hueOf(IntArray(SAMPLE * SAMPLE).also { small.getPixels(it, 0, SAMPLE, 0, 0, SAMPLE, SAMPLE) })
    }
}
