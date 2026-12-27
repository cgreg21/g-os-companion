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

enum class Status { OFFLINE, CONNECTING, ONLINE, REFUSED }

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
    var catalog by mutableStateOf<Catalog?>(null)
        private set
    /** Called with the text the computer has copied, once it is asked for. */
    var onClip: (String) -> Unit = {}
    /** Called when a notification of this device is closed on the computer. */
    var onDismiss: (String) -> Unit = {}

    private const val MAX_WAITING = 20
    private val DELAYS = listOf(500L, 1_000L, 2_000L, 5_000L)

    private lateinit var store: PcStore
    private lateinit var discovery: Discovery
    private val main = Handler(Looper.getMainLooper())
    private var client = OkHttpClient()
    private var socket: WebSocket? = null
    private var tries = 0
    /** Who needs the link now. Without anyone it is closed, and the battery is spared. */
    private val users = mutableSetOf<String>()
    private val waiting = ArrayDeque<JSONObject>()
    private val pictures = LruCache<String, ImageBitmap>(200)
    private val again = Runnable { connect() }

    fun start(context: Context) {
        store = PcStore(context)
        discovery = Discovery(context)
        use(store.read())
    }

    private fun use(next: Pc?) {
        if (next != null && next.fingerprint != pc?.fingerprint) client = pinnedClient(next.fingerprint)
        pc = next
    }

    fun hold(user: String) {
        if (users.add(user) && socket == null) {
            tries = 0
            connect()
        }
    }

    fun release(user: String) {
        users.remove(user)
        if (users.isEmpty()) close()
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
        code.pc.copy(token = token).let { store.write(it); use(it) }
        tries = 0
        if (users.isNotEmpty()) connect()
    }

    fun forget() {
        close()
        store.write(null)
        use(null)
        deck = emptyList()
        catalog = null
        pictures.evictAll()
    }

    fun retry() {
        tries = 0
        if (socket == null) connect()
    }

    fun saveDeck(buttons: List<DeckButton>) {
        deck = buttons
        send(message("deck", "buttons" to org.json.JSONArray(buttons.map(DeckButton::json))))
    }

    /** An icon (`icon?name=…`) or the cover of the music (`cover?n=…`); null when there is none. */
    suspend fun picture(path: String, query: Pair<String, String>): ImageBitmap? {
        val key = "$path ${query.second}"
        pictures[key]?.let { return it }
        val pc = pc ?: return null
        return withContext(Dispatchers.IO) {
            runCatching {
                client.newCall(request(pc, path, query).build()).execute().use { answer ->
                    if (!answer.isSuccessful) null else BitmapFactory.decodeStream(answer.body.byteStream())?.asImageBitmap()
                }
            }.getOrNull()
        }?.also { pictures.put(key, it) }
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
        val pc = pc ?: return
        if (users.isEmpty() || socket != null) return
        status = Status.CONNECTING
        val live = client.newBuilder().pingInterval(15, TimeUnit.SECONDS).readTimeout(0, TimeUnit.SECONDS).build()
        socket = try {
            live.newWebSocket(request(pc, "ws").build(), Listener())
        } catch (_: IllegalArgumentException) {
            null // The address in the code is not one.
        }
        if (socket == null) lost(null)
    }

    private fun close() {
        main.removeCallbacks(again)
        discovery.stop()
        socket?.close(1000, null)
        socket = null
        waiting.clear()
        status = Status.OFFLINE
        state = PcState()
    }

    private fun lost(answer: Response?) {
        socket = null
        state = PcState()
        // Removed in the preferences of g-os: trying again is useless.
        if (answer?.code == 401) {
            status = Status.REFUSED
            return
        }
        status = Status.OFFLINE
        if (users.isEmpty()) return
        // The computer may have a new address.
        pc?.let { known -> discovery.find(known.fingerprint) { host, port -> main.post { moved(host, port) } } }
        main.postDelayed(again, DELAYS[minOf(tries++, DELAYS.lastIndex)])
    }

    private fun moved(host: String, port: Int) {
        val known = pc ?: return
        discovery.stop()
        if (known.host == host && known.port == port) return
        known.copy(host = host, port = port).let { store.write(it); use(it) }
        if (status != Status.ONLINE) {
            socket?.cancel()
            socket = null
            tries = 0
            connect()
        }
    }

    private fun hear(message: JSONObject) {
        when (message.optString("t")) {
            "state" -> state = state.with(message, SystemClock.elapsedRealtime())
            "deck" -> deck = readButtons(message.optJSONArray("buttons"))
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
                status = Status.ONLINE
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
