package fr.gos.companion

import android.content.Context
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/** `RESUMING`: the link was just cut and is coming back; what was on the screen stays there meanwhile. */
enum class Status { OFFLINE, CONNECTING, RESUMING, ONLINE, REFUSED }

/** The link with the computer, shared by the screens, the notifications and the share menu. Used on the main thread. */
object Link {
    var pc by mutableStateOf<Pc?>(null)
        private set
    var status by mutableStateOf(Status.OFFLINE)
        private set
    var state by mutableStateOf(PcState())
        private set
    var deck by mutableStateOf<List<DeckButton>>(emptyList())
        private set
    var appDecks by mutableStateOf<List<AppDeck>>(emptyList())
        private set
    var catalog by mutableStateOf<Catalog?>(null)
        private set
    /** Called with the text the computer has copied, once it is asked for. */
    var onClip: (String) -> Unit = {}
    /** Called when a notification of this device is closed on the computer. */
    var onDismiss: (String) -> Unit = {}

    private const val MAX_WAITING = 20
    /** How long the screen waits for a link that was cut before it says so. */
    private const val GRACE = 8_000L
    /** The search is started again once in this many tries: a computer may have been missed. */
    private const val SEARCH_EVERY = 3
    private val DELAYS = listOf(500L, 1_000L, 2_000L, 5_000L)

    private lateinit var store: PcStore
    private lateinit var discovery: Discovery
    private lateinit var network: HomeNetwork
    private val main = Handler(Looper.getMainLooper())
    private var client = OkHttpClient()
    private var socket: WebSocket? = null
    private var tries = 0
    /** The computer at the address that was just found: it replaces the known one once it has answered. */
    private var trial: Pc? = null
    /** Whether `state` is worth showing while the link comes back. */
    private var fresh = false
    /** Who needs the link now. Without anyone it is closed, and the battery is spared. */
    private val users = mutableSetOf<String>()
    private val waiting = ArrayDeque<JSONObject>()
    private val pictures = LruCache<String, ImageBitmap>(200)
    private val again = Runnable { connect() }
    private val giveUp = Runnable {
        fresh = false
        state = PcState()
        if (status == Status.RESUMING) status = if (socket != null) Status.CONNECTING else Status.OFFLINE
    }

    fun start(context: Context) {
        store = PcStore(context)
        discovery = Discovery(context)
        network = HomeNetwork(context, ::networkChanged)
        use(store.read())
    }

    private fun use(next: Pc?) {
        if (next != null && next.fingerprint != pc?.fingerprint) client = pinnedClient(next.fingerprint)
        pc = next
    }

    fun hold(user: String) {
        if (!users.add(user)) return
        network.watch()
        if (socket == null) {
            tries = 0
            connect()
        }
    }

    fun release(user: String) {
        users.remove(user)
        if (users.isEmpty()) {
            close()
            network.rest()
        }
    }

    fun send(message: JSONObject): Boolean = status == Status.ONLINE && socket?.send(message.toString()) == true

    /** Sends now, or as soon as the link is there if someone holds it. */
    fun sendSoon(message: JSONObject) {
        if (send(message)) return
        if (waiting.size >= MAX_WAITING) waiting.removeFirst()
        waiting.addLast(message)
    }

    /** Pairs with the computer that shows this code. Throws with a message for the user. */
    suspend fun pair(code: PairCode, name: String) {
        val body = JSONObject().put("secret", code.secret).put("name", name).toString().toRequestBody("application/json".toMediaType())
        val token = withContext(Dispatchers.IO) {
            val answer = try {
                pinnedClient(code.pc.fingerprint).newCall(Request.Builder().url(url(code.pc, "pair")).post(body).build()).execute()
            } catch (_: IOException) {
                throw IOException("Le PC ne répond pas. Vérifiez que les deux appareils sont sur le même Wi-Fi.")
            }
            answer.use {
                if (it.code == 403) throw IOException("Ce code a expiré ou a déjà servi. Affichez-en un nouveau sur le PC.")
                if (!it.isSuccessful) throw IOException("Le PC a refusé (${it.code}).")
                JSONObject(it.body.string()).getString("token")
            }
        }
        close()
        // Nothing of the former computer stays on the screen.
        giveUp.run()
        code.pc.copy(token = token).let { store.write(it); use(it) }
        tries = 0
        if (users.isNotEmpty()) connect()
    }

    fun forget() {
        close()
        store.write(null)
        use(null)
        main.removeCallbacks(giveUp)
        giveUp.run()
        deck = emptyList()
        appDecks = emptyList()
        catalog = null
        pictures.evictAll()
        Backdrop.forget()
    }

    fun retry() {
        tries = 0
        if (socket == null) connect()
    }

    /** The deck of an application, or the general one. Without a button, the application has no deck any more. */
    fun saveDeck(buttons: List<DeckButton>, app: PcApp? = null) {
        val list = org.json.JSONArray(buttons.map(DeckButton::json))
        if (app == null) {
            deck = buttons
            send(message("deck", "buttons" to list))
        } else {
            appDecks = appDecks.filter { it.app.id != app.id } + if (buttons.isEmpty()) emptyList() else listOf(AppDeck(app, buttons))
            send(message("app-deck", "app" to app.id, "title" to app.title, "buttons" to list))
        }
    }

    /** An icon (`icon?name=…`) or the cover of the music (`cover?n=…`); null when there is none. */
    suspend fun picture(path: String, query: Pair<String, String>): ImageBitmap? {
        val key = "$path ${query.second}"
        pictures[key]?.let { return it }
        val bytes = read(path, query) ?: return null
        return withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }?.also { pictures.put(key, it) }
    }

    /** What the computer answers to this question; null when it has nothing, or cannot be reached. */
    suspend fun read(path: String, query: Pair<String, String>): ByteArray? {
        val pc = pc ?: return null
        return withContext(Dispatchers.IO) {
            runCatching { client.newCall(request(pc, path, query).build()).execute().use { if (it.isSuccessful) it.body.bytes() else null } }.getOrNull()
        }
    }

    /** Sends a file, from any thread. */
    @Throws(IOException::class)
    fun upload(name: String, body: RequestBody) {
        val pc = pc ?: throw IOException("Aucun PC associé")
        // The computer answers once the file is written: a large one takes a while.
        val patient = client.newBuilder().readTimeout(2, TimeUnit.MINUTES).build()
        patient.newCall(request(pc, "files", "name" to name).post(body).build()).execute().use {
            if (!it.isSuccessful) throw IOException(if (it.code == 507) "Le disque du PC est plein" else "Le PC a refusé (${it.code})")
        }
    }

    private fun url(pc: Pc, path: String, query: Pair<String, String>? = null): HttpUrl =
        HttpUrl.Builder().scheme("https").host(pc.host).port(pc.port).addPathSegment(path).apply { query?.let { addQueryParameter(it.first, it.second) } }.build()

    private fun request(pc: Pc, path: String, query: Pair<String, String>? = null): Request.Builder =
        Request.Builder().url(url(pc, path, query)).header("Authorization", "Bearer ${pc.token}")

    private fun connect() {
        main.removeCallbacks(again)
        val pc = trial ?: pc ?: return
        if (users.isEmpty() || socket != null) return
        resume()
        val live = client.newBuilder().pingInterval(10, TimeUnit.SECONDS).readTimeout(0, TimeUnit.SECONDS).build()
        socket = try {
            live.newWebSocket(request(pc, "ws").build(), Listener())
        } catch (_: IllegalArgumentException) {
            null // The address in the code is not one.
        }
        if (socket == null) lost(null)
    }

    private fun close() {
        main.removeCallbacks(again)
        main.removeCallbacks(giveUp)
        discovery.stop()
        socket?.close(1000, null)
        socket = null
        trial = null
        waiting.clear()
        // The state stays: it is shown again for a moment when the user comes back.
        status = Status.OFFLINE
    }

    /** What the screens are told while the link opens. */
    private fun resume() {
        if (!fresh) {
            status = Status.CONNECTING
        } else if (status != Status.RESUMING) {
            status = Status.RESUMING
            main.postDelayed(giveUp, GRACE)
        }
    }

    /** The Wi-Fi is back: no need to wait for the next try. Or it is gone, and Android would only tell the socket much later. */
    private fun networkChanged(there: Boolean) {
        val old = socket
        if (there && status == Status.ONLINE) return
        socket = null
        old?.cancel()
        tries = 0
        if (there) connect() else if (old != null) lost(null)
    }

    private fun lost(answer: Response?) {
        socket = null
        trial = null
        // Removed in the preferences of g-os: trying again is useless.
        if (answer?.code == 401) {
            main.removeCallbacks(giveUp)
            giveUp.run()
            status = Status.REFUSED
            return
        }
        if (fresh) resume() else status = Status.OFFLINE
        if (users.isEmpty()) return
        if (tries % SEARCH_EVERY == SEARCH_EVERY - 1) discovery.stop()
        // The computer may have a new address.
        pc?.let { known -> discovery.find(known.fingerprint) { host, port -> main.post { moved(host, port) } } }
        main.postDelayed(again, DELAYS[minOf(tries++, DELAYS.lastIndex)])
    }

    private fun moved(host: String, port: Int) {
        val known = pc ?: return
        discovery.stop()
        if (status == Status.ONLINE) return
        if (known.host == host && known.port == port) {
            // It is there again: now, not at the next try.
            if (socket == null) connect()
            return
        }
        // A computer has several addresses, and some lead nowhere: this one is only kept once it has answered.
        val old = socket
        socket = null
        old?.cancel()
        trial = known.copy(host = host, port = port)
        connect()
    }

    private fun hear(message: JSONObject) {
        when (message.optString("t")) {
            "state" -> state = state.with(message, SystemClock.elapsedRealtime())
            "deck" -> deck = readButtons(message.optJSONArray("buttons"))
            "app-decks" -> appDecks = readAppDecks(message.optJSONArray("decks"))
            "catalog" -> catalog = Catalog(readButtons(message.optJSONArray("apps"), "app"), readButtons(message.optJSONArray("actions"), "action"))
            "clip" -> onClip(message.optString("text"))
            "notif-dismiss" -> onDismiss(message.optString("key"))
        }
    }

    /** Its calls come from another thread, and may come from a link that was replaced since. */
    private class Listener : WebSocketListener() {
        private fun post(from: WebSocket, action: () -> Unit) = main.post { if (from === socket) action() }

        override fun onOpen(webSocket: WebSocket, response: Response) {
            post(webSocket) {
                tries = 0
                main.removeCallbacks(giveUp)
                trial?.let { store.write(it); use(it) }
                trial = null
                status = Status.ONLINE
                fresh = true
                discovery.stop()
                while (waiting.isNotEmpty()) send(waiting.removeFirst())
            }
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            val message = runCatching { JSONObject(text) }.getOrNull() ?: return
            post(webSocket) { hear(message) }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(1000, null)
            post(webSocket) { lost(null) }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            post(webSocket) { lost(response) }
        }
    }
}
