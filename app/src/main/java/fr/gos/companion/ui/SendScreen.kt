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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import fr.gos.companion.BuildConfig
import fr.gos.companion.Link
import fr.gos.companion.Pc
import fr.gos.companion.PhoneNotices
import fr.gos.companion.Sending
import fr.gos.companion.Updates
import fr.gos.companion.message

private fun clipboard(context: Context) = context.getSystemService(ClipboardManager::class.java)

/** The address a text holds, if it is nothing else. */
fun addressIn(text: String): String? = text.trim().takeIf { (it.startsWith("https://") || it.startsWith("http://")) && Patterns.WEB_URL.matcher(it).matches() }

/** The files, the clipboards, the notifications and the pairing. */
@Composable
fun SendScreen(pc: Pc, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var said by remember { mutableStateOf<String?>(null) }
    var forgetting by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { Sending.send(context.applicationContext.contentResolver, it) }
    DisposableEffect(Unit) {
        Link.onClip = { text ->
            if (text.isNotEmpty()) clipboard(context).setPrimaryClip(ClipData.newPlainText("G-OS", text))
            said = if (text.isEmpty()) "Le presse-papiers du PC ne contient pas de texte" else "Copié sur cet appareil : ${text.trim().take(80)}"
        }
        onDispose { Link.onClip = {} }
    }
    Column(modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
        Card(Modifier.fillMaxWidth(), "Fichiers et photos") {
            Text("Ils arrivent dans les Téléchargements du PC. Aussi depuis le menu Partager de toutes les applications.", color = Quiet)
            SendingProgress()
            Button({ pick.launch(arrayOf("*/*")) }, Modifier.padding(top = 10.dp), enabled = Sending.progress == null) { Text("Choisir des fichiers") }
        }
        Card(Modifier.fillMaxWidth(), "Presse-papiers") {
            Text(said ?: "D’un appareil à l’autre, quand vous le demandez.", color = Quiet, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp)) {
                Button({ said = pushClip(context) }, Modifier.weight(1f)) { Text("Vers le PC") }
                OutlinedButton({ if (!Link.send(message("clip"))) said = "Le PC n’est pas connecté" }, Modifier.weight(1f)) { Text("Depuis le PC") }
            }
        }
        NoticesCard()
        Card(Modifier.fillMaxWidth(), "PC associé") {
            Text(pc.name)
            Text("${pc.host} · connexion chiffrée", color = Quiet)
            TextButton({ forgetting = true }) { Text("Dissocier") }
        }
        Card(Modifier.fillMaxWidth(), "Application") {
            Text("Version ${BuildConfig.VERSION_NAME}")
            Text(Updates.release?.let { "La version ${it.version} est disponible." } ?: Updates.said ?: "Les nouvelles versions sont cherchées à l’ouverture.", color = Quiet)
            OutlinedButton({ Updates.check(context.applicationContext, true) }, Modifier.padding(top = 10.dp), enabled = !Updates.busy) {
                Text(if (Updates.busy) "Recherche…" else "Rechercher une mise à jour")
            }
        }
    }
    if (forgetting) AlertDialog(
        { forgetting = false }, confirmButton = { Button({ forgetting = false; Link.forget() }) { Text("Dissocier") } },
        dismissButton = { TextButton({ forgetting = false }) { Text("Annuler") } }, title = { Text("Dissocier ${pc.name} ?") },
        text = { Text("Il faudra scanner un nouveau code. Retirez aussi cet appareil dans les préférences de G-OS, page Outils.") },
    )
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
private fun NoticesCard() {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(PhoneNotices.allowed(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = PhoneNotices.allowed(context) }
    Card(Modifier.fillMaxWidth(), "Notifications sur le PC") {
        Text(
            if (allowed) "Celles de cet appareil s’affichent sur le PC, en Wi-Fi. Les fermer d’un côté les ferme de l’autre."
            else "Android demande votre accord dans ses réglages : activez « G-OS Compagnon » dans la liste.",
            color = Quiet,
        )
        OutlinedButton({ context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }, Modifier.padding(top = 10.dp)) {
            Text(if (allowed) "Réglages d’Android" else "Autoriser")
        }
    }
}
