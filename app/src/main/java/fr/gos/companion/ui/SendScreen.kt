package fr.gos.companion.ui

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Patterns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import fr.gos.companion.Link
import fr.gos.companion.PhoneNotices
import fr.gos.companion.Sending
import fr.gos.companion.message

private fun clipboard(context: Context) = context.getSystemService(ClipboardManager::class.java)

/** The address a text holds, if it is nothing else. */
fun addressIn(text: String): String? = text.trim().takeIf { (it.startsWith("https://") || it.startsWith("http://")) && Patterns.WEB_URL.matcher(it).matches() }

/** The files, the clipboards and the notifications. */
@Composable
fun SendScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var said by remember { mutableStateOf<String?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { Sending.send(context.applicationContext.contentResolver, it) }
    DisposableEffect(Unit) {
        Link.onClip = { text ->
            if (text.isNotEmpty()) clipboard(context).setPrimaryClip(ClipData.newPlainText("G-OS", text))
            said = if (text.isEmpty()) "Le presse-papiers du PC ne contient pas de texte" else "Copié sur cet appareil : ${text.trim().take(80)}"
        }
        onDispose { Link.onClip = {} }
    }
    val files: @Composable (Modifier) -> Unit = { place ->
        Card(place, "Fichiers et photos") {
            Hint("Ils arrivent dans les Téléchargements du PC. Aussi depuis le menu Partager de toutes les applications.")
            SendingProgress()
            MainButton("Choisir des fichiers", Modifier.padding(top = 10.dp), Sending.progress == null) { pick.launch(arrayOf("*/*")) }
        }
    }
    val clips: @Composable (Modifier) -> Unit = { place ->
        Card(place, "Presse-papiers") {
            Hint(said ?: "D’un appareil à l’autre, quand vous le demandez.", lines = 3)
            Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp)) {
                MainButton("Vers le PC", Modifier.weight(1f)) { said = pushClip(context) }
                OtherButton("Depuis le PC", Modifier.weight(1f)) { if (!Link.send(message("clip"))) said = "Le PC n’est pas connecté" }
            }
        }
    }
    val space = gap
    BoxWithConstraints(modifier) {
        if (maxWidth >= 700.dp) Fit { Row(horizontalArrangement = Arrangement.spacedBy(space)) { files(Modifier.weight(1f)); clips(Modifier.weight(1f)); NoticesCard(Modifier.weight(1f)) } }
        else Fit { Column(verticalArrangement = Arrangement.spacedBy(space)) { files(Modifier.fillMaxWidth()); clips(Modifier.fillMaxWidth()); NoticesCard(Modifier.fillMaxWidth()) } }
    }
}

private fun pushClip(context: Context): String {
    val clip = clipboard(context).primaryClip
    val text = clip?.takeIf { it.itemCount > 0 && it.description.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) || it.description.hasMimeType(ClipDescription.MIMETYPE_TEXT_HTML) }
        ?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
    return when {
        text.isEmpty() -> "Aucun texte copié sur cet appareil"
        Link.send(message("copy", "s" to text)) -> "Copié sur le PC"
        else -> "Le PC n’est pas connecté"
    }
}

@Composable
fun SendingProgress() {
    val progress = Sending.progress
    if (progress == null) {
        Sending.result?.let { Text(it, Modifier.padding(top = 10.dp), color = Accent) }
        return
    }
    Text(if (progress.count > 1) "${progress.index + 1}/${progress.count} · ${progress.name}" else progress.name, Modifier.padding(top = 10.dp), maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
    val part = progress.part
    if (part == null) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp))
    else LinearProgressIndicator({ part }, Modifier.fillMaxWidth().padding(top = 6.dp))
}

@Composable
private fun NoticesCard(modifier: Modifier) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(PhoneNotices.allowed(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = PhoneNotices.allowed(context) }
    Card(modifier, "Notifications sur le PC") {
        Hint(
            if (allowed) "Celles de cet appareil s’affichent sur le PC, en Wi-Fi. Les fermer d’un côté les ferme de l’autre."
            else "Android demande votre accord dans ses réglages : activez « G-OS Compagnon » dans la liste.",
        )
        OtherButton(if (allowed) "Réglages d’Android" else "Autoriser", Modifier.padding(top = 10.dp)) { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
    }
}
