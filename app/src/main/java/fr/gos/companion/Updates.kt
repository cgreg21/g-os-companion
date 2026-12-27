package fr.gos.companion

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.ConnectivityManager
import android.os.Build
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** A version published on GitHub. `sha256` is the fingerprint GitHub gives of its APK. */
data class Release(val version: String, val url: String, val sha256: String)

/** The answer of GitHub about the last release. Null when it holds no APK that can be checked. */
fun readRelease(text: String): Release? = runCatching {
    val json = JSONObject(text)
    val files = json.getJSONArray("assets")
    val apk = (0 until files.length()).map(files::getJSONObject).first { it.getString("name").endsWith(".apk") }
    val digest = apk.getString("digest")
    if (!digest.startsWith("sha256:")) return null
    Release(json.getString("tag_name").removePrefix("v"), apk.getString("browser_download_url"), digest.removePrefix("sha256:"))
}.getOrNull()

/** « 1.10 » is newer than « 1.9 ». */
fun isNewer(version: String, current: String): Boolean {
    fun parts(text: String) = text.split(".").map { it.toIntOrNull() ?: 0 }
    val (left, right) = parts(version) to parts(current)
    for (index in 0 until maxOf(left.size, right.size)) {
        val difference = left.getOrElse(index) { 0 } - right.getOrElse(index) { 0 }
        if (difference != 0) return difference > 0
    }
    return false
}

/** Keeps the application up to date with the releases of its repository. Android only accepts an APK signed with the same key. */
object Updates {
    private const val LATEST = "https://api.github.com/repos/cgreg21/g-os-companion/releases/latest"
    private const val PAUSE = 6 * 3_600_000L

    /** The newer version, if there is one. */
    var release by mutableStateOf<Release?>(null)
        internal set
    var busy by mutableStateOf(false)
        private set
    /** How the last search or installation went. */
    var said by mutableStateOf<String?>(null)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val client by lazy { OkHttpClient() }
    private var checkedAt: Long? = null

    /** Looks for a newer version, and downloads it when the network is free. Not `asked`, it stays quiet and rare. */
    fun check(context: Context, asked: Boolean = false) {
        val now = SystemClock.elapsedRealtime()
        if (busy || !asked && checkedAt?.let { now - it < PAUSE } == true) return
        checkedAt = now
        work(if (asked) "GitHub ne répond pas" else null) {
            val found = withContext(Dispatchers.IO) { latest() }?.takeIf { isNewer(it.version, BuildConfig.VERSION_NAME) }
            release = found
            said = if (found == null) "À jour" else null
            if (found != null && !context.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered) {
                withContext(Dispatchers.IO) { download(context, found) }
            }
        }
    }

    fun install(context: Context) {
        val wanted = release ?: return
        if (!busy) work("Mise à jour interrompue. Réessayez.") {
            withContext(Dispatchers.IO) { commit(context, download(context, wanted)) }
        }
    }

    private fun work(failure: String?, action: suspend () -> Unit) {
        busy = true
        said = null
        scope.launch {
            try {
                action()
            } catch (_: IOException) {
                said = failure
            } finally {
                busy = false
            }
        }
    }

    private fun get(url: String): Response = client.newCall(Request.Builder().url(url).build()).execute()

    private fun latest(): Release? = get(LATEST).use {
        if (!it.isSuccessful) throw IOException("${it.code}")
        readRelease(it.body.string())
    }

    /** The APK of this version, already there or downloaded now, once its fingerprint is checked. */
    private fun download(context: Context, release: Release): File {
        val folder = File(context.cacheDir, "update").apply { mkdirs() }
        val file = File(folder, "${release.sha256}.apk")
        if (file.exists() && fingerprint(file) == release.sha256) return file
        folder.listFiles()?.forEach(File::delete)
        get(release.url).use { answer ->
            if (!answer.isSuccessful) throw IOException("${answer.code}")
            file.outputStream().use { answer.body.byteStream().copyTo(it) }
        }
        if (fingerprint(file) != release.sha256) {
            file.delete()
            throw IOException("empreinte")
        }
        return file
    }

    private fun fingerprint(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun commit(context: Context, apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            // Android still asks the first time; then the application may update itself.
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                session.openWrite("base.apk", 0, apk.length()).use { output ->
                    apk.inputStream().use { it.copyTo(output) }
                    session.fsync(output)
                }
                // Android writes its answer in the intent.
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                session.commit(PendingIntent.getBroadcast(context, id, Intent(context, UpdateReceiver::class.java), flags).intentSender)
            }
        } catch (error: IOException) {
            runCatching { installer.abandonSession(id) }
            throw error
        }
    }
}

/** What Android says of an installation. When it succeeds, the application is already closed. */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION ->
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            PackageInstaller.STATUS_SUCCESS, PackageInstaller.STATUS_FAILURE_ABORTED -> Unit
            else -> Updates.said = "Android a refusé la mise à jour"
        }
    }
}
