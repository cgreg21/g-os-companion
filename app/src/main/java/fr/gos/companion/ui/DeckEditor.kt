package fr.gos.companion.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.gos.companion.AppDeck
import fr.gos.companion.DeckButton
import fr.gos.companion.Link
import fr.gos.companion.PcApp
import fr.gos.companion.message
import fr.gos.companion.readShortcut

private val TABS = listOf("Actions", "Applications", "Site", "Raccourci")

/** Makes a button. The applications and the actions are those of the computer. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeckEditor(onClose: () -> Unit, onAdd: (DeckButton) -> Unit) {
    LaunchedEffect(Unit) { Link.send(message("catalog")) }
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) { EditorContent(onAdd) }
}

@Composable
fun EditorContent(onAdd: (DeckButton) -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 20.dp).imePadding()) {
        Title("Nouveau bouton")
        PrimaryScrollableTabRow(tab, containerColor = Color.Transparent, edgePadding = 0.dp) {
            TABS.forEachIndexed { index, name -> Tab(tab == index, { tab = index }, text = { Text(name) }) }
        }
        val catalog = Link.catalog
        when (tab) {
            0 -> Choices(catalog?.actions, onAdd)
            1 -> Choices(catalog?.apps, onAdd)
            2 -> Form("url", "Adresse", "https://exemple.fr", KeyboardType.Uri, "Une adresse web, ouverte dans le navigateur du PC.", onAdd) { text ->
                val address = text.trim().let { if (it.startsWith("http://") || it.startsWith("https://")) it else "https://$it" }
                address.takeIf { Regex("https?://[^\\s/]+\\.[^\\s]+|https?://localhost.*").matches(it) }
            }
            else -> Form("keys", "Raccourci", "Ctrl+Maj+T", KeyboardType.Text, "Ctrl, Alt, Maj et Super, puis une lettre, un chiffre, F1 à F12, Échap, Entrée, Tab, Espace, Suppr ou une flèche (Gauche, Haut…).", onAdd, ::readShortcut)
        }
    }
}

@Composable
private fun Choices(choices: List<DeckButton>?, onAdd: (DeckButton) -> Unit) {
    var search by remember(choices) { mutableStateOf("") }
    if (choices == null) return Text("Le PC envoie sa liste…", Modifier.padding(vertical = 24.dp), color = Quiet)
    OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth().padding(vertical = 12.dp), label = { Text("Rechercher") }, singleLine = true)
    LazyColumn(Modifier.heightIn(max = 480.dp)) {
        items(choices.filter { it.title.contains(search.trim(), ignoreCase = true) }, key = DeckButton::value) { choice ->
            Row(Modifier.fillMaxWidth().clickable { onAdd(choice) }.padding(vertical = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                ButtonIcon(choice)
                Text(choice.title)
            }
        }
    }
}

@Composable
private fun Form(kind: String, label: String, example: String, type: KeyboardType, help: String, onAdd: (DeckButton) -> Unit, read: (String) -> String?) {
    var text by remember(kind) { mutableStateOf("") }
    var title by remember(kind) { mutableStateOf("") }
    val value = read(text)
    Column(Modifier.padding(top = 12.dp), Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text(label) }, placeholder = { Text(example) }, singleLine = true,
            supportingText = { Text(help) }, isError = text.isNotBlank() && value == null, keyboardOptions = KeyboardOptions(keyboardType = type, autoCorrectEnabled = false))
        OutlinedTextField(title, { title = it.take(40) }, Modifier.fillMaxWidth(), label = { Text("Nom du bouton") }, singleLine = true)
        Button({ value?.let { onAdd(DeckButton(kind, it, title.ifBlank { text }.trim().take(40))) } }, Modifier.align(Alignment.End), enabled = value != null) { Text("Ajouter") }
    }
}

@Composable
fun DeckMenu(button: DeckButton, onClose: () -> Unit, onRename: (String) -> Unit, onRemove: () -> Unit) {
    var title by remember(button.value) { mutableStateOf(button.title) }
    val close = {
        if (title.isNotBlank() && title != button.title) onRename(title.trim())
        onClose()
    }
    AlertDialog(
        close, confirmButton = { Button(close) { Text("Terminé") } },
        dismissButton = { TextButton(onRemove) { Text("Retirer du deck") } },
        text = { OutlinedTextField(title, { title = it.take(40) }, label = { Text("Nom du bouton") }, singleLine = true) },
    )
}

/** Which deck is shown: the one of the application in use, or always the same. A deck is made here for an application. */
@Composable
fun DeckChooser(tools: DeckTools, focus: PcApp?, decks: List<AppDeck>, onClose: () -> Unit) {
    var searching by remember { mutableStateOf(false) }
    LaunchedEffect(searching) { if (searching) Link.send(message("catalog")) }
    fun make(app: PcApp) {
        tools.make(app)
        onClose()
    }
    AlertDialog(
        onClose, title = { Text(if (searching) "Deck pour…" else "Deck affiché") },
        confirmButton = { TextButton(onClose) { Text("Fermer") } },
        text = {
            if (searching) Choices(Link.catalog?.apps?.filter { app -> decks.none { it.app.id == app.value } }) { make(PcApp(it.value, it.title)) }
            else Column(Modifier.verticalScroll(rememberScrollState())) {
                Choice("Suivre l’application active", focus?.let { "${it.title} en ce moment" } ?: "Aucune application au premier plan", tools.auto) { tools.follow(); onClose() }
                Choice("Général", "Toujours le même", !tools.auto && tools.fixed == null) { tools.stay(null); onClose() }
                for (deck in decks) Choice(deck.app.title, "Toujours celui-ci", !tools.auto && tools.fixed?.id == deck.app.id) { tools.stay(deck.app); onClose() }
                if (focus != null && decks.none { it.app.id == focus.id }) MainButton("Créer pour ${focus.title}", Modifier.fillMaxWidth().padding(top = 8.dp)) { make(focus) }
                OtherButton("Créer pour une autre application", Modifier.fillMaxWidth().padding(top = 8.dp)) { searching = true }
            }
        },
    )
}

@Composable
fun Choice(title: String, detail: String, chosen: Boolean, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).selectable(chosen, role = Role.RadioButton, onClick = onClick), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        RadioButton(chosen, null)
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp)
            Note(detail)
        }
    }
