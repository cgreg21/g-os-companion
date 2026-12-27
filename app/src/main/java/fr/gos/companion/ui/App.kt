package fr.gos.companion.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import fr.gos.companion.AppDeck
import fr.gos.companion.Backdrop
import fr.gos.companion.DeckButton
import fr.gos.companion.Ground
import fr.gos.companion.Link
import fr.gos.companion.Pc
import fr.gos.companion.PcState
import fr.gos.companion.R
import fr.gos.companion.Status
import fr.gos.companion.Updates

private enum class Page(val label: String, @param:DrawableRes val icon: Int) {
    REMOTE("Bureau", R.drawable.ic_home), MEDIA("Média", R.drawable.ic_note), DECK("Deck", R.drawable.ic_grid_view), PAD("Pavé", R.drawable.ic_touch_app),
    SEND("Envoyer", R.drawable.ic_send), SYSTEM("Système", R.drawable.ic_pulse), OPTIONS("Options", R.drawable.ic_tune)
}

/** From here, the pages are chosen on the side. */
private val WIDE = 600.dp
/** From here, the desktop shows the deck next to the remote control. */
private val TWO_PANES = 840.dp
/** From here, a tablet held upright shows it under. */
private val STACKED = 900.dp

@Composable
fun App(onFull: (Boolean) -> Unit) {
    val wallpaper = Link.state.wallpaper
    LaunchedEffect(wallpaper, Backdrop.ground) {
        if (wallpaper != null && Backdrop.ground == Ground.PC) Backdrop.follow(wallpaper) { Link.read("wallpaper", "id" to wallpaper) }
    }
    AppContent(Link.pc, Link.status, Link.state, Link.deck, onFull, appDecks = Link.appDecks)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppContent(pc: Pc?, status: Status, state: PcState, general: List<DeckButton>, onFull: (Boolean) -> Unit, first: Int = 0, appDecks: List<AppDeck> = emptyList()) = GosTheme {
    var index by rememberSaveable { mutableIntStateOf(first) }
    var full by rememberSaveable { mutableStateOf(false) }
    val page = Page.entries[index]
    val tools = remember { DeckTools() }
    // The window, not the room left: the keyboard must not change the layout.
    val window = LocalConfiguration.current
    val height = window.screenHeightDp.dp
    val wide = window.screenWidthDp.dp >= WIDE
    val panes = window.screenWidthDp.dp >= TWO_PANES
    val stacked = wide && !panes && height >= STACKED
    val edge = if (small) 10.dp else 16.dp
    // The link that comes back keeps what is on the screen.
    val live = status == Status.ONLINE || status == Status.RESUMING
    val app = tools.shown(state.focus, appDecks)
    val deck = if (app == null) general else appDecks.firstOrNull { it.app.id == app.id }?.buttons.orEmpty()
    fun setFull(on: Boolean) {
        full = on
        onFull(on)
    }
    BackHandler(full) { setFull(false) }
    BackHandler(!full && page == Page.OPTIONS && !wide) { index = 0 }
    Wallpaper {
        if (pc == null || status == Status.REFUSED) return@Wallpaper PairScreen(pc != null, Modifier.safeDrawingPadding().padding(16.dp))
        val keys: @Composable (Modifier) -> Unit = { DeckScreen(app, deck, general, state.active, tools, it, full) }
        if (full) return@Wallpaper Column(Modifier.fillMaxSize().safeDrawingPadding().padding(edge), Arrangement.spacedBy(gap)) {
            Header("Deck", deckName(app, tools), { tools.choosing = true }, pc, status) { DeckActions(app, deck.isNotEmpty(), tools, true) { setFull(false) } }
            keys(Modifier.weight(1f).fillMaxWidth())
        }
        Row(Modifier.fillMaxSize().safeDrawingPadding().padding(edge), Arrangement.spacedBy(gap)) {
            if (wide) Rail(page, height) { index = it.ordinal }
            Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(gap)) {
                val withDeck = live && (page == Page.DECK || page == Page.REMOTE && (panes || stacked))
                Header(page.label, if (withDeck) deckName(app, tools) else null, { tools.choosing = true }, pc, status) {
                    if (withDeck) DeckActions(app, deck.isNotEmpty(), tools, false) { setFull(true) }
                    if (!wide) RoundButton(R.drawable.ic_tune, "Options", size = 42.dp, lit = page == Page.OPTIONS) { index = if (page == Page.OPTIONS) 0 else Page.OPTIONS.ordinal }
                }
                UpdateBar()
                Box(Modifier.weight(1f).fillMaxWidth(), Alignment.TopCenter) {
                    val all = Modifier.fillMaxSize()
                    val remote: @Composable (Modifier) -> Unit = { RemoteScreen(state, it, { index = Page.MEDIA.ordinal }) { index = Page.SYSTEM.ordinal } }
                    when {
                        // The files and the options stay in reach without the computer.
                        page == Page.SEND -> SendScreen(all)
                        page == Page.OPTIONS -> OptionsScreen(pc, all)
                        !live -> Away(status)
                        page == Page.MEDIA -> MediaScreen(state, all)
                        page == Page.DECK -> keys(all)
                        page == Page.PAD -> PadScreen(all)
                        page == Page.SYSTEM -> SystemScreen(state, all)
                        panes -> Row(all, Arrangement.spacedBy(gap)) { remote(Modifier.weight(1f)); keys(Modifier.weight(1f).fillMaxHeight()) }
                        stacked -> Column(all, Arrangement.spacedBy(gap)) { remote(Modifier.fillMaxWidth()); keys(Modifier.weight(1f).fillMaxWidth()) }
                        else -> remote(all)
                    }
                }
                // The keyboard needs the room.
                if (!wide && !WindowInsets.isImeVisible) Row(Modifier.fillMaxWidth().height(if (small) 56.dp else 64.dp).card().padding(if (small) 4.dp else 6.dp)) {
                    for (one in Page.entries) if (one != Page.OPTIONS) PageButton(one, one == page, Modifier.weight(1f).fillMaxHeight(), true) { index = one.ordinal }
                }
            }
        }
        if (tools.choosing) DeckChooser(tools, state.focus, appDecks) { tools.choosing = false }
    }
}

@Composable
private fun Rail(page: Page, height: Dp, onPage: (Page) -> Unit) = Column(
    Modifier.width(if (height < 480.dp) 60.dp else 88.dp).fillMaxHeight().card().padding(horizontal = 8.dp, vertical = if (small) 6.dp else 16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    if (height >= 560.dp) Text(
        buildAnnotatedString { append("G"); withStyle(SpanStyle(Accent)) { append("–") }; append("OS") },
        fontSize = 19.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.05).em,
    )
    Column(Modifier.weight(1f), Arrangement.spacedBy(if (small) 2.dp else 6.dp, Alignment.CenterVertically)) {
        for (one in Page.entries) PageButton(one, one == page, Modifier.weight(1f, false).height(60.dp).fillMaxWidth(), height >= 480.dp) { onPage(one) }
    }
}

/** The same on every page: its name, what it offers, and the computer. The deck adds its own name, to choose another. */
@Composable
private fun Header(title: String, deck: String?, onDeck: () -> Unit, pc: Pc, status: Status, actions: @Composable () -> Unit) =
    Row(Modifier.fillMaxWidth().height(if (small) 48.dp else 56.dp).card().padding(start = 16.dp, end = 7.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        if (deck == null) Title(title, Modifier.weight(1f))
        else Column(Modifier.weight(1f).fillMaxHeight().clickable(onClickLabel = "Choisir le deck", role = Role.Button, onClick = onDeck), Arrangement.Center) {
            Text(title, fontSize = if (small) 18.sp else 20.sp, lineHeight = if (small) 21.sp else 24.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Note(deck, color = Accent)
        }
        Box(Modifier.size(8.dp).background(if (status == Status.ONLINE) Accent else Quiet.copy(alpha = 0.5f), CircleShape))
        // Beside the deck tools of a narrow screen, the dot alone tells that all is well.
        if (deck == null || status != Status.ONLINE || LocalConfiguration.current.screenWidthDp >= 390) Text(
            when (status) { Status.ONLINE -> pc.name; Status.RESUMING -> "Reprise…"; Status.CONNECTING -> "Connexion…"; else -> "Hors ligne" },
            Modifier.widthIn(max = if (deck == null) 130.dp else 76.dp).padding(end = 6.dp), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        actions()
    }

/** Only there when a newer version is. */
@Composable
private fun UpdateBar() {
    val release = Updates.release ?: return
    val context = LocalContext.current.applicationContext
    Row(Modifier.fillMaxWidth().control(CardShape, true).padding(start = 16.dp, end = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Text(Updates.said ?: "Version ${release.version} disponible", Modifier.weight(1f), fontSize = 14.sp)
        MainButton(if (Updates.busy) "Un instant…" else "Installer", enabled = !Updates.busy) { Updates.install(context) }
    }
}

@Composable
private fun PageButton(page: Page, chosen: Boolean, modifier: Modifier, named: Boolean, onClick: () -> Unit) = Column(
    modifier.clip(ControlShape).background(if (chosen) Lit else Color.Transparent).selectable(chosen, role = Role.Tab, onClick = onClick),
    Arrangement.spacedBy(1.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
) {
    Glyph(page.icon, if (named) null else page.label, size = if (small) 22.dp else 24.dp, tint = if (chosen) Accent else Quiet)
    if (named) Text(page.label, color = if (chosen) Ink else Quiet, fontSize = if (small) 10.5.sp else 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
}

@Composable
private fun Away(status: Status) = Box(Modifier.fillMaxSize(), Alignment.Center) {
    Fit(Modifier.widthIn(max = 440.dp)) {
        Card(Modifier.fillMaxWidth()) {
            Glyph(R.drawable.ic_wifi_off, null, size = 34.dp, tint = Accent)
            Title(if (status == Status.CONNECTING) "Connexion…" else "PC injoignable", Modifier.padding(vertical = 8.dp))
            Hint("Vérifiez que le PC est allumé et déverrouillé, sur le même Wi-Fi. Verrouillé, il n’accepte aucune commande.")
            MainButton("Réessayer", Modifier.padding(top = 14.dp)) { Link.retry() }
        }
    }
}
