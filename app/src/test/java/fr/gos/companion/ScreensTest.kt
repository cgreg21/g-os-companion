package fr.gos.companion

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import fr.gos.companion.ui.AppContent
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val PHONE = "w411dp-h891dp-xhdpi"
private const val SMALL = "w320dp-h568dp-xhdpi"
private const val TABLET = "w1280dp-h800dp-land-hdpi"
private const val TABLET_UP = "w800dp-h1280dp-hdpi"

/** Draws every screen, on a phone and on a tablet, in `build/ecrans`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = Application::class, qualifiers = PHONE)
class ScreensTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val pc = Pc("192.168.1.20", 47820, "", "fedora", "x")
    private val state = PcState(
        Audio(0.62f, false), 0.45f, Power(83, true), Load(17, 62),
        Media("Au fil de l’eau", "Les Marées", "Lecteur", false, true, true, true, 215, 95, 0, 0), setOf("mode:dark"),
    )
    private val deck = listOf(
        "app" to "Firefox", "media:previous" to "Précédent", "media:playPause" to "Lecture", "media:next" to "Suivant", "audio:mute" to "Muet", "mode:dark" to "Mode sombre",
        "desktop:show" to "Bureau", "url" to "Un site au nom plutôt long", "keys" to "Nouvel onglet", "session:lock" to "Verrouiller",
    ).map { (value, title) -> DeckButton(if (value in setOf("app", "url", "keys")) value else "action", value, title) }

    @Before fun setUp() = Link.start(RuntimeEnvironment.getApplication())

    private fun show(page: Int, name: String, status: Status = Status.ONLINE, pc: Pc? = this.pc, buttons: List<DeckButton> = deck) {
        rule.setContent { AppContent(pc, status, state, buttons, {}, page) }
        shot(name)
    }

    private fun shot(name: String) {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val picture = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(Canvas(picture)) }
        File("build/ecrans").apply { mkdirs() }.resolve("$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun remote() { show(0, "tel-bureau"); rule.onNodeWithText("Au fil de l’eau").assertIsDisplayed(); rule.onNodeWithText("Verrouiller").assertIsDisplayed() }
    @Test @Config(qualifiers = SMALL) fun remoteSmall() = show(0, "petit-bureau")
    @Test fun deck() { show(1, "tel-deck"); rule.onNodeWithText("Firefox").assertIsDisplayed() }
    @Test fun deckMoves() {
        Link.saveDeck(deck)
        rule.setContent { AppContent(pc, Status.ONLINE, state, Link.deck, {}, 1) }
        val step = rule.onNodeWithText("Précédent").getBoundsInRoot().left - rule.onNodeWithText("Firefox").getBoundsInRoot().left
        rule.onNodeWithText("Firefox").performTouchInput { down(center); advanceEventTime(800); repeat(10) { moveBy(Offset(step.toPx() / 10, 0f), 16) } }
        shot("tel-deck-glisse")
        rule.onNodeWithText("Firefox").performTouchInput { up() }
        rule.waitForIdle()
        assertEquals(listOf("Précédent", "Firefox", "Lecture"), Link.deck.take(3).map { it.title })
        assertEquals(deck.size, Link.deck.size)
    }
    @Test fun update() {
        Updates.release = Release("1.2", "", "")
        show(0, "tel-mise-a-jour")
        rule.onNodeWithText("Version 1.2 disponible").assertIsDisplayed()
        Updates.release = null
    }
    @Test fun emptyDeck() { show(1, "tel-deck-vide", buttons = emptyList()); rule.onNodeWithText("Deck proposé").performClick() }
    @Test fun pad() { show(2, "tel-pave"); rule.onNodeWithText("Clic droit").assertIsDisplayed() }
    @Test fun send() { show(3, "tel-envoyer"); rule.onNodeWithText("Choisir des fichiers").assertIsDisplayed() }
    @Test fun pair() { show(0, "tel-associer", pc = null); rule.onNodeWithText("Scanner le code").assertIsDisplayed() }
    @Test fun away() { show(0, "tel-injoignable", Status.OFFLINE); rule.onNodeWithText("Réessayer").assertIsDisplayed() }
    @Test @Config(qualifiers = TABLET) fun remoteTablet() { show(0, "tab-bureau"); rule.onNodeWithText("Firefox").assertIsDisplayed(); rule.onNodeWithText("Au fil de l’eau").assertIsDisplayed() }
    @Test @Config(qualifiers = TABLET) fun padTablet() = show(2, "tab-pave")
    @Test @Config(qualifiers = TABLET_UP) fun remoteTabletUp() { show(0, "tab-bureau-portrait"); rule.onNodeWithText("Firefox").assertIsDisplayed() }
    @Test @Config(qualifiers = TABLET_UP) fun deckTabletUp() = show(1, "tab-deck-portrait")
}
