package fr.gos.companion

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.content.IntentCompat
import fr.gos.companion.ui.GosTheme
import fr.gos.companion.ui.SendingProgress
import fr.gos.companion.ui.addressIn

/** "Envoyer au PC" in the share menu of Android. */
class ShareActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val files = files()
        val text = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        // Turned, the screen is made again: the files are already on their way.
        if (savedInstanceState == null && Link.pc != null) Sending.send(applicationContext.contentResolver, files)
        setContent {
            GosTheme {
                AlertDialog(
                    ::finish, title = { Text("Envoyer au PC") },
                    confirmButton = { if (files.isNotEmpty() || Link.pc == null || text.isEmpty()) TextButton(::finish) { Text("Fermer") } else TextButtons(text) },
                    text = {
                        when {
                            Link.pc == null -> Text("Associez d’abord cet appareil dans G-OS Compagnon.")
                            files.isNotEmpty() -> androidx.compose.foundation.layout.Column { SendingProgress() }
                            text.isEmpty() -> Text("Il n’y a rien à envoyer.")
                            else -> Text(text, maxLines = 5, overflow = TextOverflow.Ellipsis)
                        }
                    },
                )
            }
        }
    }

    @Composable
    private fun TextButtons(text: String) {
        val address = addressIn(text)
        // The link is often still opening: the message leaves as soon as it is there.
        var sent by remember { mutableStateOf(false) }
        fun send(message: org.json.JSONObject) {
            sent = true
            Link.sendSoon(message)
        }
        Row {
            if (sent) TextButton(::finish) { Text(if (Link.status == Status.ONLINE) "Envoyé" else "Connexion au PC…") }
            else {
                TextButton({ send(message("copy", "s" to text)) }) { Text("Copier sur le PC") }
                if (address != null) TextButton({ send(message("open", "url" to address)) }) { Text("Ouvrir sur le PC") }
            }
        }
    }

    private fun files(): List<Uri> =
        if (intent.action == Intent.ACTION_SEND_MULTIPLE) IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        else listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))

    override fun onStart() {
        super.onStart()
        Link.hold("share")
    }

    override fun onStop() {
        super.onStop()
        Link.release("share")
    }
}
