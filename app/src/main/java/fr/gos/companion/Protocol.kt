package fr.gos.companion

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder

/** The computer this device is paired with. `token` is empty until the pairing succeeds. */
data class Pc(val host: String, val port: Int, val fingerprint: String, val name: String, val token: String)

/** What the QR code of g-os says: see `pairLink` in g-os. */
data class PairCode(val pc: Pc, val secret: String)

fun readPairCode(text: String): PairCode? = runCatching {
    val uri = URI(text)
    if (uri.scheme != "gos" || uri.host != "pair") return null
    val values = uri.rawQuery.split("&").associate {
        val (key, value) = it.split("=", limit = 2)
        key to URLDecoder.decode(value.replace("+", "%2B"), "UTF-8")
    }
    val fingerprint = values.getValue("f")
    if (!Regex("[0-9a-f]{64}").matches(fingerprint)) return null
    PairCode(Pc(values.getValue("h"), values.getValue("p").toInt(), fingerprint, values["n"].orEmpty().ifBlank { "PC" }, ""), values.getValue("s"))
}.getOrNull()

data class Audio(val volume: Float, val muted: Boolean)
data class Power(val percent: Int, val charging: Boolean)
/** The measures of the computer. The sizes are in bytes, the rates in bytes a second; null is what it does not tell. */
data class Load(
    val cpu: Int?, val memory: Int, val used: Long = 0, val total: Long = 0, val load: Double = 0.0, val uptime: Int = 0,
    val temperature: Int? = null, val diskFree: Long? = null, val diskTotal: Long? = null, val down: Long? = null, val up: Long? = null,
    /** When it was heard, on the clock of this device. */
    val at: Long = 0,
)
/** An application of the computer: `id` is its desktop file. */
data class PcApp(val id: String, val title: String)
data class AppDeck(val app: PcApp, val buttons: List<DeckButton>)
/** How long the measures are kept for the curves, in ms. */
const val HISTORY = 120_000L
data class Media(
    val title: String, val artist: String, val player: String, val playing: Boolean,
    val canPrevious: Boolean, val canNext: Boolean, val canSeek: Boolean, val length: Int, val position: Int?, val cover: Int,
    /** When the computer said it, to follow the position in between. */
    val heardAt: Long,
) {
    /** The position at this moment, in seconds. */
    fun at(now: Long): Float? = position?.let { (it + if (playing) (now - heardAt).coerceAtLeast(0) / 1000f else 0f).coerceIn(0f, length.toFloat()) }
}

/** The state of the computer. A section that is null does not exist there: no battery, no music… */
data class PcState(
    val audio: Audio? = null, val brightness: Float? = null, val power: Power? = null, val load: Load? = null,
    val media: Media? = null, val active: Set<String> = emptySet(),
    /** Names the picture on the screen of the computer: empty without one, null when it does not say. */
    val wallpaper: String? = null,
    val focus: PcApp? = null, val history: List<Load> = emptyList(),
) {
    /** The state once a message is read: it only holds the sections that changed. */
    fun with(message: JSONObject, now: Long): PcState {
        var next = this
        for (section in message.keys()) {
            val value = message.optJSONObject(section)
            next = when (section) {
                "audio" -> next.copy(audio = value?.let { Audio(it.optDouble("volume", 0.0).toFloat(), it.optBoolean("muted")) })
                "screen" -> next.copy(brightness = value?.optDouble("brightness", 0.0)?.toFloat())
                "power" -> next.copy(power = value?.let { Power(it.optInt("percent"), it.optBoolean("charging")) })
                "system" -> value?.let { readLoad(it, now) }.let { load ->
                    next.copy(load = load, history = (next.history + listOfNotNull(load)).filter { now - it.at <= HISTORY })
                }
                "wallpaper" -> next.copy(wallpaper = value?.optString("id"))
                "focus" -> next.copy(focus = value?.let { PcApp(it.optString("id"), it.optString("title")) })
                "active" -> next.copy(active = message.optJSONArray(section).strings().toSet())
                "media" -> next.copy(media = value?.let {
                    Media(
                        it.optString("title"), it.optString("artist"), it.optString("player"), it.optBoolean("playing"), it.optBoolean("canPrevious"),
                        it.optBoolean("canNext"), it.optBoolean("canSeek"), it.optInt("length"), if (it.isNull("position")) null else it.optInt("position"),
                        it.optInt("cover"), now,
                    )
                })
                else -> next
            }
        }
        return next
    }
}

private fun readLoad(value: JSONObject, now: Long): Load {
    fun JSONObject.long(name: String): Long? = if (isNull(name)) null else optLong(name)
    val disk = value.optJSONObject("disk")
    return Load(
        value.long("cpu")?.toInt(), value.optInt("memory"), value.optLong("used"), value.optLong("total"), value.optDouble("load", 0.0), value.optInt("uptime"),
        value.long("temperature")?.toInt(), disk?.long("free"), disk?.long("total"), value.long("down"), value.long("up"), now,
    )
}

/** A button of the deck: `kind` is `app`, `action`, `url` or `keys`. */
data class DeckButton(val kind: String, val value: String, val title: String) {
    fun json(): JSONObject = JSONObject().put("kind", kind).put("value", value).put("title", title)
    val icon: String? get() = if (kind == "app" || kind == "action") "$kind:$value" else null
}

data class Catalog(val apps: List<DeckButton>, val actions: List<DeckButton>)

fun readButtons(list: JSONArray?, kind: String? = null): List<DeckButton> = list.objects().map {
    DeckButton(kind ?: it.optString("kind"), it.optString("value"), it.optString("title"))
}

fun readAppDecks(list: JSONArray?): List<AppDeck> = list.objects().map {
    AppDeck(PcApp(it.optString("app"), it.optString("title")), readButtons(it.optJSONArray("buttons")))
}

private fun JSONArray?.objects(): List<JSONObject> = this?.let { (0 until length()).mapNotNull(::optJSONObject) }.orEmpty()
private fun JSONArray?.strings(): List<String> = this?.let { (0 until length()).map(::optString) }.orEmpty()

fun message(type: String, vararg fields: Pair<String, Any>): JSONObject =
    JSONObject().put("t", type).apply { for ((name, value) in fields) put(name, value) }

private val MODIFIERS = mapOf("ctrl" to "Primary", "maj" to "Shift", "shift" to "Shift", "alt" to "Alt", "super" to "Super")
private val KEYS = mapOf(
    "échap" to "Escape", "echap" to "Escape", "esc" to "Escape", "entrée" to "Return", "entree" to "Return", "enter" to "Return", "tab" to "Tab",
    "espace" to "space", "space" to "space", "suppr" to "Delete", "delete" to "Delete", "retour" to "BackSpace", "gauche" to "Left", "droite" to "Right",
    "haut" to "Up", "bas" to "Down", "début" to "Home", "debut" to "Home", "fin" to "End", "impr" to "Print",
)

/** « Ctrl+Maj+T » as g-os writes it: `<Primary><Shift>t`. Null when it is not a shortcut. */
fun readShortcut(text: String): String? {
    val parts = text.split("+").map { it.trim().lowercase() }
    val key = parts.last()
    val modifiers = parts.dropLast(1).map { MODIFIERS[it] ?: return null }
    val name = KEYS[key] ?: key.takeIf { Regex("[a-z0-9]").matches(it) } ?: key.uppercase().takeIf { Regex("F([1-9]|1[0-2])").matches(it) } ?: return null
    return modifiers.distinct().joinToString("") { "<$it>" } + name
}

/** What to type so that `before` becomes `after`: the keyboard of the phone corrects words already written. */
fun keystrokes(before: String, after: String): String {
    var same = before.commonPrefixWith(after).length
    // Never half of an emoji.
    if (same > 0 && before[same - 1].isHighSurrogate()) same--
    val removed = before.substring(same)
    return "\b".repeat(removed.codePointCount(0, removed.length)) + after.substring(same)
}
