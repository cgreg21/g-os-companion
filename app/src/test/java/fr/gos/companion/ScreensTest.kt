package fr.gos.companion

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import fr.gos.companion.ui.AppContent
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.sin

private const val PHONE = "w411dp-h891dp-xhdpi"
private const val SMALL = "w360dp-h640dp-xhdpi"
private const val TINY = "w320dp-h568dp-xhdpi"
private const val FLAT = "w891dp-h411dp-land-xhdpi"
private const val TABLET = "w1280dp-h800dp-land-hdpi"
private const val TABLET_LOW = "w960dp-h600dp-land-xhdpi"
private const val TABLET_UP = "w800dp-h1280dp-hdpi"
private const val OPTIONS = 6
private val PAGES = listOf("bureau", "media", "deck", "pave", "envoyer", "systeme", "options")

/** Draws the screens in `build/ecrans`, and checks that only the options scroll. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = Application::class, qualifiers = PHONE)
abstract class Screens {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    protected val pc = Pc("192.168.1.20", 47820, "", "fedora", "x")
    private val history = (0..24).map { Load(20 + (12 * sin(it * 0.9)).toInt(), 62 + it % 3, at = it * 5000L, temperature = 54 + it % 5, down = (900_000 * (1.2 + sin(it * 0.7))).toLong()) }
    protected val state = PcState(
        Audio(0.62f, false), 0.45f, Power(83, true),
        Load(17, 62, 6_800_000_000, 11_000_000_000, 0.8, 22_320, 54, 138_000_000_000, 480_000_000_000, 2_400_000, 180_000, 120_000),
        Media("Au fil de l’eau", "Les Marées", "Lecteur", false, true, true, true, 215, 95, 0, 0), setOf("mode:dark"),
        focus = PcApp("firefox.desktop", "Firefox"), history = history,
    )
    protected val deck = listOf(
        "app" to "Firefox", "media:previous" to "Précédent", "media:playPause" to "Lecture", "media:next" to "Suivant", "audio:mute" to "Muet", "mode:dark" to "Mode sombre",
        "desktop:show" to "Bureau", "url" to "Un site au nom plutôt long", "keys" to "Nouvel onglet", "session:lock" to "Verrouiller", "timer:25" to "Minuteur", "screen:color" to "Couleur",
        "screen:shot" to "Capture", "audio:up" to "Son +", "desktop:search" to "Recherche", "desktop:overview" to "Vue d’ensemble", "layout:a" to "Travail", "screen:text" to "Copier un texte",
    ).map { (value, title) -> DeckButton(if (value in setOf("app", "url", "keys")) value else "action", value, title) }

    @Before fun setUp() {
        Link.start(RuntimeEnvironment.getApplication())
        Backdrop.start(RuntimeEnvironment.getApplication())
        repeat(400) {
            shadowOf(Looper.getMainLooper()).idle()
            if (Backdrop.picture != null) return
            Thread.sleep(25)
        }
        throw AssertionError("fond")
    }

    protected fun show(page: Int, name: String, status: Status = Status.ONLINE, pc: Pc? = this.pc, buttons: List<DeckButton> = deck, decks: List<AppDeck> = emptyList()) {
        rule.setContent { AppContent(pc, status, state, buttons, {}, page, decks) }
        shot(name)
        if (page != OPTIONS) rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).assertCountEquals(0)
    }

    /** Each page, one after the other, by its button. */
    protected fun all(prefix: String) {
        show(0, "$prefix-bureau")
        for ((index, label) in listOf("Média", "Deck", "Pavé", "Envoyer", "Système").withIndex()) {
            val button = SemanticsMatcher.expectValue(SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Tab)
            rule.onAllNodes(button)[index + 1].performClick()
            shot("$prefix-${PAGES[index + 1]}")
            rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).assertCountEquals(0)
            if (label == "Envoyer") rule.onNodeWithText("Choisir des fichiers").assertIsDisplayed()
        }
    }

    protected fun shot(name: String) {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val picture = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(Canvas(picture)) }
        File("build/ecrans").apply { mkdirs() }.resolve("$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

class PhoneScreensTest : Screens() {
    @Test fun pages() = all("tel")
    @Test fun options() { show(OPTIONS, "tel-options"); rule.onNodeWithText("Suivre le PC").assertIsDisplayed() }
    @Test @Config(qualifiers = SMALL) fun small() = all("petit")
    @Test @Config(qualifiers = TINY) fun tiny() = all("mini")
    @Test fun pair() { show(0, "tel-associer", pc = null); rule.onNodeWithText("Scanner le code").assertIsDisplayed() }
    @Test fun away() { show(0, "tel-injoignable", Status.OFFLINE); rule.onNodeWithText("Réessayer").assertIsDisplayed() }
    @Test fun resuming() { show(0, "tel-reprise", Status.RESUMING); rule.onNodeWithText("Au fil de l’eau").assertIsDisplayed(); rule.onNodeWithText("Reprise…").assertIsDisplayed() }
    @Test fun emptyDeck() { show(2, "tel-deck-vide", buttons = emptyList()); rule.onNodeWithText("Deck proposé").performClick() }

    @Test fun update() {
        Updates.release = Release("9.9", "", "")
        show(0, "tel-mise-a-jour")
        rule.onNodeWithText("Version 9.9 disponible").assertIsDisplayed()
        Updates.release = null
    }

    @Test fun `a held button takes the place of another`() {
        Link.saveDeck(deck)
        rule.setContent { AppContent(pc, Status.ONLINE, state, Link.deck, {}, 2) }
        rule.waitForIdle()
        val keys = rule.onNodeWithTag("deck")
        keys.performTouchInput { down(Offset(width / 6f, 60f)); advanceEventTime(800); repeat(10) { moveBy(Offset(width / 30f, 0f), 16) } }
        shot("tel-deck-glisse")
        keys.performTouchInput { up() }
        rule.waitForIdle()
        assertEquals(listOf("Précédent", "Firefox", "Lecture"), Link.deck.take(3).map { it.title })
        assertEquals(deck.size, Link.deck.size)
    }

    @Test fun `the deck follows the application, except while it is changed`() {
        val firefox = AppDeck(PcApp("firefox.desktop", "Firefox"), listOf(DeckButton("keys", "<Primary>t", "Onglet privé")))
        val focus = mutableStateOf<PcApp?>(null)
        rule.setContent { AppContent(pc, Status.ONLINE, state.copy(focus = focus.value), deck, {}, 2, listOf(firefox)) }
        rule.onNodeWithText("Deck général · auto").assertIsDisplayed()
        focus.value = firefox.app
        rule.onNodeWithText("Deck Firefox · auto").assertIsDisplayed()
        rule.onNodeWithText("Onglet privé").assertIsDisplayed()
        shot("tel-deck-appli")
        rule.onNodeWithContentDescription("Modifier le deck").performClick()
        focus.value = null
        rule.onNodeWithText("Onglet privé").assertIsDisplayed()
        rule.onNodeWithContentDescription("Terminer").performClick()
        rule.onNodeWithText("Deck général · auto").performClick()
        rule.onNodeWithText("Suivre l’application active").assertIsDisplayed()
        shot("tel-deck-choix")
    }
}

class TabletScreensTest : Screens() {
    @Test @Config(qualifiers = TABLET) fun lying() { all("tab"); rule.onNodeWithText("Mémoire").assertIsDisplayed() }
    @Test @Config(qualifiers = TABLET) fun options() = show(OPTIONS, "tab-options")
    @Test @Config(qualifiers = TABLET_LOW) fun low() = all("tabm")
    @Test @Config(qualifiers = TABLET_UP) fun upright() = all("tabp")
    @Test @Config(qualifiers = FLAT) fun flat() = all("plat")
}
