package fr.gos.companion

import android.app.Application
import android.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.core.graphics.ColorUtils
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The colours, the places and the decks: what needs no screen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class BackdropTest {
    @Test fun `every hue gives colours that can be read`() {
        val (ink, quiet) = 0xFFF5F3F7.toInt() to 0xFFBDB9C6.toInt()
        for (hue in 0 until 360 step 5) tonesOf(hue.toFloat()).run {
            for ((text, ground) in listOf(accent to control, accent to card, NIGHT to accent, ink to card, ink to control, ink to lit, quiet to card, quiet to control, quiet to lit))
                assertTrue("$hue : ${ColorUtils.calculateContrast(text, ground)}", ColorUtils.calculateContrast(text, ground) >= 4.5)
        }
    }

    @Test fun `the hue is the one that is seen most, not the greys`() {
        val picture = IntArray(100) { if (it < 70) Color.rgb(12, 12, 12) else if (it < 90) Color.rgb(40, 90, 200) else Color.rgb(200, 40, 40) }
        assertEquals(221f, hueOf(picture), 2f)
        assertEquals(255f, hueOf(IntArray(10) { Color.WHITE }), 0f)
    }

    @Test fun `a deck fits its screen, on several pages when it must`() {
        val one = deckGrid(379f, 700f, 12, 1f, false, 20f)
        assertEquals(3 to 4, one.columns to one.rows)
        assertEquals(1, one.pages(12))
        assertEquals("larger keys when few", 7 to 3, deckGrid(1150f, 700f, 18, 1f, false, 20f).let { it.columns to it.rows })
        val many = deckGrid(379f, 400f, 30, 1f, false, 20f)
        assertEquals(3, many.pages(30))
        assertTrue(many.place(many.perPage - 1).y + many.height <= 380f)
        for (index in listOf(0, 5, many.perPage + 2)) assertEquals(index, many.at(many.place(index) + Offset(5f, 5f), index / many.perPage))
        assertNull(many.at(Offset(-3f, 5f), 0))
        assertNull(many.at(Offset(5f, 399f), 0))
    }

    @Test fun `the application in use shows its deck if it has one`() {
        val (firefox, files) = PcApp("firefox.desktop", "Firefox") to PcApp("files.desktop", "Fichiers")
        val decks = listOf(AppDeck(firefox, emptyList()))
        assertEquals(firefox, shownDeck(true, null, firefox, decks))
        assertNull(shownDeck(true, null, files, decks))
        assertEquals(files, shownDeck(false, files, firefox, decks))
        assertNull(shownDeck(false, null, firefox, decks))
    }

    @Test fun `the measures are read, and the old ones forgotten`() {
        fun system(cpu: Int) = JSONObject("""{"t":"state","system":{"cpu":$cpu,"memory":60,"used":5,"total":9,"temperature":null,"disk":{"free":1,"total":4},"down":null}}""")
        val state = PcState().with(system(10), 1_000).with(system(20), 100_000).with(system(30), 130_000)
        assertEquals(listOf(20, 30), state.history.map { it.cpu })
        assertEquals(4L, state.load!!.diskTotal)
        assertNull(state.load.temperature)
        assertNull(state.load.down)
        val next = state.with(JSONObject("""{"t":"state","focus":{"id":"a.desktop","title":"A"},"wallpaper":{"id":"abc"}}"""), 0)
        assertEquals(PcApp("a.desktop", "A") to "abc", next.focus to next.wallpaper)
        assertNull(next.with(JSONObject("""{"t":"state","focus":null}"""), 0).focus)
    }
}
