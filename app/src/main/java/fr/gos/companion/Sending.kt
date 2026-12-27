package fr.gos.companion

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType
import okhttp3.RequestBody
import okio.BufferedSink
import java.io.IOException

/** The files on their way to the computer. It goes on when the user leaves the screen. */
object Sending {
    data class Progress(val name: String, val index: Int, val count: Int, val part: Float?)

    var progress by mutableStateOf<Progress?>(null)
        private set
    /** How the last files went. */
    var result by mutableStateOf<String?>(null)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun send(resolver: ContentResolver, files: List<Uri>) {
        if (progress != null || files.isEmpty()) return
        result = null
        progress = Progress("", 0, files.size, null)
        scope.launch {
            result = try {
                files.forEachIndexed { index, uri -> withContext(Dispatchers.IO) { sendOne(resolver, uri, index, files.size) } }
                if (files.size == 1) "Fichier envoyé" else "${files.size} fichiers envoyés"
            } catch (error: IOException) {
                "Envoi interrompu : ${error.message ?: "le PC ne répond pas"}"
            } catch (_: SecurityException) {
                "Android ne permet plus de lire ce fichier"
            }
            progress = null
        }
    }

    private fun sendOne(resolver: ContentResolver, uri: Uri, index: Int, count: Int) {
        var name = uri.lastPathSegment ?: "fichier"
        var size = -1L
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use {
            if (it.moveToFirst()) {
                it.getString(0)?.let { known -> name = known }
                if (!it.isNull(1)) size = it.getLong(1)
            }
        }
        progress = Progress(name, index, count, null)
        Link.upload(name, object : RequestBody() {
            override fun contentType(): MediaType? = null
            // The size given by an application may be wrong: it is only used to show the progress.
            override fun writeTo(sink: BufferedSink) {
                val input = resolver.openInputStream(uri) ?: throw IOException("fichier illisible")
                input.use {
                    val buffer = ByteArray(64 * 1024)
                    var sent = 0L
                    var shown = -1
                    while (true) {
                        val read = it.read(buffer)
                        if (read < 0) break
                        sink.write(buffer, 0, read)
                        sent += read
                        val percent = if (size > 0) (sent * 100 / size).toInt().coerceAtMost(100) else -1
                        if (percent != shown) {
                            shown = percent
                            progress = Progress(name, index, count, if (percent < 0) null else percent / 100f)
                        }
                    }
                }
            }
        })
    }
}
