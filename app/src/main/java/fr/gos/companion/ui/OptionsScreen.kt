package fr.gos.companion.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.gos.companion.Backdrop
import fr.gos.companion.BuildConfig
import fr.gos.companion.Ground
import fr.gos.companion.Link
import fr.gos.companion.Pc
import fr.gos.companion.Updates

/** The veil goes from here to there: under, the picture would hide the texts that are on it. */
private const val CLEAREST = 0.35f
private const val DARKEST = 0.85f

/** The only page that scrolls. */
@Composable
fun OptionsScreen(pc: Pc, modifier: Modifier = Modifier) = BoxWithConstraints(modifier) {
    val space = gap
    val scroll = Modifier.verticalScroll(rememberScrollState())
    if (maxWidth >= 700.dp) Row(scroll, Arrangement.spacedBy(space)) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(space)) { GroundCard(); DimCard() }
        Column(Modifier.weight(1f), Arrangement.spacedBy(space)) { PairedCard(pc); UpdateCard() }
    } else Column(scroll, Arrangement.spacedBy(space)) { GroundCard(); DimCard(); PairedCard(pc); UpdateCard() }
}

@Composable
private fun GroundCard() = Card(Modifier.fillMaxWidth(), "Fond d’écran") {
    val pcDetail = when (Backdrop.known) {
        null -> "Pas encore reçu : g-os doit être à jour sur le PC"
        "" -> "Le PC n’a pas d’image de fond"
        else -> "Change en même temps que lui"
    }
    Choice("Suivre le PC", pcDetail, Backdrop.ground == Ground.PC) { Backdrop.choose(Ground.PC) }
    Choice("Dragon d’origine", "L’image de l’application", Backdrop.ground == Ground.DRAGON) { Backdrop.choose(Ground.DRAGON) }
    Choice("Uni", "Le plus sobre", Backdrop.ground == Ground.PLAIN) { Backdrop.choose(Ground.PLAIN) }
}

@Composable
private fun DimCard() = Card(Modifier.fillMaxWidth()) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Assombrissement", Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text("${Math.round(Backdrop.dim * 100)} %", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
    FineSlider(
        (Backdrop.dim - CLEAREST) / (DARKEST - CLEAREST), { Backdrop.dim = CLEAREST + it * (DARKEST - CLEAREST) },
        Modifier.fillMaxWidth().semantics { contentDescription = "Assombrissement du fond" }, enabled = Backdrop.ground != Ground.PLAIN,
    ) { Backdrop.keepDim() }
}

@Composable
private fun PairedCard(pc: Pc) {
    var forgetting by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth(), "PC associé") {
        Hint("${pc.name} · ${pc.host}\nConnexion chiffrée (TLS 1.3), réservée à ce PC")
        OtherButton("Dissocier", Modifier.padding(top = 10.dp)) { forgetting = true }
    }
    if (forgetting) AlertDialog(
        { forgetting = false }, confirmButton = { Button({ forgetting = false; Link.forget() }) { Text("Dissocier") } },
        dismissButton = { TextButton({ forgetting = false }) { Text("Annuler") } }, title = { Text("Dissocier ${pc.name} ?") },
        text = { Text("Il faudra scanner un nouveau code. Retirez aussi cet appareil dans les préférences de G-OS, page Outils.") },
    )
}

@Composable
private fun UpdateCard() = Card(Modifier.fillMaxWidth(), "Mises à jour") {
    val context = LocalContext.current.applicationContext
    val release = Updates.release
    Hint("Version ${BuildConfig.VERSION_NAME} · " + (Updates.said ?: release?.let { "la ${it.version} est disponible" } ?: "cherchée à l’ouverture"))
    Row(Modifier.padding(top = 10.dp)) {
        if (release != null) MainButton(if (Updates.busy) "Un instant…" else "Installer", enabled = !Updates.busy) { Updates.install(context) }
        else OtherButton(if (Updates.busy) "Recherche…" else "Rechercher", enabled = !Updates.busy) { Updates.check(context, true) }
    }
}
