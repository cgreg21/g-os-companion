package fr.gos.companion.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import fr.gos.companion.DeckButton
import fr.gos.companion.Link
import fr.gos.companion.Pc
import fr.gos.companion.PcState
import fr.gos.companion.R
import fr.gos.companion.Status
import fr.gos.companion.Updates

private enum class Page(val label: String, @param:DrawableRes val icon: Int) {
    REMOTE("Bureau", R.drawable.ic_home), DECK("Deck", R.drawable.ic_grid_view), PAD("Pavé", R.drawable.ic_touch_app), SEND("Envoyer", R.drawable.ic_send)
}

/** From here, a tablet: the pages are chosen on the side. */
private val WIDE = 600.dp
/** From here, the desktop shows the deck next to the remote control. */
private val TWO_PANES = 840.dp

@Composable
fun App(onFull: (Boolean) -> Unit) = AppContent(Link.pc, Link.status, Link.state, Link.deck, onFull)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppContent(pc: Pc?, status: Status, state: PcState, deck: List<DeckButton>, onFull: (Boolean) -> Unit, first: Int = 0) = GosTheme {
    var index by rememberSaveable { mutableIntStateOf(first) }
    var full by rememberSaveable { mutableStateOf(false) }
    val page = Page.entries[index]
    val tools = remember { DeckTools() }
    // The window, not the room left: the keyboard must not change the layout.
    val height = LocalConfiguration.current.screenHeightDp.dp
    fun setFull(on: Boolean) {
        full = on
        onFull(on)
    }
    BackHandler(full) { setFull(false) }
    Wallpaper {
        if (pc == null || status == Status.REFUSED) return@Wallpaper PairScreen(pc != null, Modifier.safeDrawingPadding().padding(16.dp))
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val wide = maxWidth >= WIDE
            val panes = maxWidth >= TWO_PANES
            // A tablet held upright: the deck goes under the remote control.
            val stacked = wide && !panes && height >= 900.dp
            val withDeck = status == Status.ONLINE && (page == Page.DECK || page == Page.REMOTE && (panes || stacked))
            if (full) return@BoxWithConstraints Column(Modifier.fillMaxSize().padding(16.dp)) {
                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Title("Deck", Modifier.weight(1f))
                    DeckActions(deck.isNotEmpty(), tools, true) { setFull(false) }
                }
                DeckScreen(deck, state.active, tools, Modifier.fillMaxSize(), true)
            }
            Row(Modifier.fillMaxSize()) {
                if (wide) Column(Modifier.fillMaxHeight().padding(start = 16.dp, top = 16.dp, bottom = 16.dp).glass(RoundedCornerShape(25.dp)).padding(8.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                    if (height >= 500.dp) Brand(Modifier.padding(top = 10.dp))
                    Spacer(Modifier.weight(1f))
                    for (one in Page.entries) PageButton(one, one == page, Modifier.width(74.dp)) { index = one.ordinal }
                    Spacer(Modifier.weight(1f))
                }
                Column(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 16.dp)) {
                    Header(page.label, pc, status) { if (withDeck) DeckActions(deck.isNotEmpty(), tools, false) { setFull(true) } }
                    UpdateBar()
                    Box(Modifier.weight(1f).fillMaxWidth().padding(bottom = 12.dp), Alignment.TopCenter) {
                        when {
                            // The files, the pairing… stay in reach without the computer.
                            page == Page.SEND -> SendScreen(pc, Modifier.widthIn(max = 640.dp).fillMaxWidth())
                            status != Status.ONLINE -> Away(status)
                            page == Page.DECK -> DeckScreen(deck, state.active, tools, Modifier.fillMaxSize())
                            page == Page.PAD -> PadScreen(Modifier.fillMaxSize())
                            panes -> Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                                RemoteScreen(state, Modifier.weight(1f))
                                DeckScreen(deck, state.active, tools, Modifier.weight(1.1f))
                            }
                            stacked -> Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                RemoteScreen(state, Modifier.fillMaxWidth())
                                DeckScreen(deck, state.active, tools, Modifier.weight(1f))
                            }
                            else -> RemoteScreen(state, Modifier.widthIn(max = 640.dp).fillMaxWidth())
                        }
                    }
                    // The keyboard needs the room.
                    if (!wide && !WindowInsets.isImeVisible) Row(Modifier.fillMaxWidth().padding(bottom = 10.dp).glass(RoundedCornerShape(25.dp)).padding(6.dp)) {
                        for (one in Page.entries) PageButton(one, one == page, Modifier.weight(1f)) { index = one.ordinal }
                    }
                }
            }
        }
    }
}

@Composable
private fun Brand(modifier: Modifier = Modifier) =
    Text(buildAnnotatedString { append("G"); withStyle(SpanStyle(Accent)) { append("–") }; append("OS") }, modifier, fontSize = 19.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.05).em)

/** The same on every page: its name, what it offers, and the computer. */
@Composable
private fun Header(title: String, pc: Pc, status: Status, actions: @Composable () -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = 66.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Title(title, Modifier.weight(1f))
        actions()
        Box(Modifier.padding(start = 4.dp).size(7.dp).background(if (status == Status.ONLINE) Accent else Color(0xFF7A6A6C), CircleShape))
        Text(pc.name, Modifier.widthIn(max = 110.dp), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }

/** Only there when a newer version is. */
@Composable
private fun UpdateBar() {
    val release = Updates.release ?: return
    val context = LocalContext.current.applicationContext
    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp).glass(RoundedCornerShape(20.dp), true).padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Text(Updates.said ?: "Version ${release.version} disponible", Modifier.weight(1f), fontSize = 14.sp)
        Button({ Updates.install(context) }, enabled = !Updates.busy) { Text(if (Updates.busy) "Un instant…" else "Installer") }
    }
}

@Composable
private fun PageButton(page: Page, chosen: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) = Column(
    modifier.clip(RoundedCornerShape(19.dp)).background(if (chosen) Lit else Color.Transparent).selectable(chosen, role = Role.Tab, onClick = onClick).padding(vertical = 9.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    Glyph(page.icon, null)
    Text(page.label, fontSize = 11.sp)
}

@Composable
private fun Away(status: Status) = Box(Modifier.fillMaxSize(), Alignment.Center) {
    Card(Modifier.widthIn(max = 440.dp).fillMaxWidth()) {
        Glyph(R.drawable.ic_wifi_off, null, size = 34.dp, tint = Accent)
        Title(if (status == Status.CONNECTING) "Connexion…" else "PC injoignable", Modifier.padding(vertical = 8.dp))
        Text("Vérifiez que le PC est allumé et déverrouillé, sur le même Wi-Fi. Verrouillé, il n’accepte aucune commande.", color = Quiet)
        Button({ Link.retry() }, Modifier.padding(top = 14.dp)) { Text("Réessayer") }
    }
}
