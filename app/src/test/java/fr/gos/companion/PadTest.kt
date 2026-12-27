package fr.gos.companion

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import fr.gos.companion.ui.GosTheme
import fr.gos.companion.ui.PadScreen
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What each gesture sends to the computer. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w411dp-h891dp-xhdpi")
class PadTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val sent = mutableListOf<JSONObject>()

    @Before fun show() = rule.setContent { GosTheme { PadScreen { sent += it } } }

    private val pad get() = rule.onNodeWithText("Un doigt", substring = true)
    private fun buttons() = sent.filter { it.getString("t") == "button" }.joinToString(" ") { (if (it.getBoolean("down")) "+" else "-") + it.getInt("b") }
    private fun sum(type: String, axis: String) = sent.filter { it.getString("t") == type }.sumOf { it.getDouble(axis) }
    private fun take() = rule.waitForIdle()

    @Test fun `a tap clicks, two fingers click on the right`() {
        pad.performTouchInput { down(center); advanceEventTime(40); up() }
        take()
        assertEquals("+1 -1", buttons())
        sent.clear()
        pad.performTouchInput { advanceEventTime(1000); down(0, center); down(1, center + Offset(120f, 0f)); advanceEventTime(40); up(0); up(1) }
        take()
        assertEquals("+3 -3", buttons())
    }

    @Test fun `one finger moves without a click`() {
        pad.performTouchInput { down(center); repeat(20) { moveBy(Offset(10f, 5f), 16) }; up() }
        take()
        assertEquals("", buttons())
        assertTrue(sum("move", "x") > 60 && sum("move", "y") > 30)
    }

    @Test fun `two fingers scroll the way of the content, and tell the end`() {
        pad.performTouchInput {
            down(0, center); down(1, center + Offset(120f, 0f))
            repeat(12) { updatePointerBy(0, Offset(0f, -10f)); updatePointerBy(1, Offset(0f, -10f)); move(16) }
            up(0); up(1)
        }
        take()
        assertEquals("", buttons())
        assertTrue(sum("scroll", "y") > 20)
        assertEquals(0.0, sum("move", "y"), 0.0)
        assertTrue(sent.last().getBoolean("end"))
    }

    @Test fun `a tap then a slide drags`() {
        pad.performTouchInput { down(center); advanceEventTime(40); up(); advanceEventTime(80); down(center); repeat(12) { moveBy(Offset(10f, 0f), 16) }; up() }
        take()
        assertEquals("+1 -1 +1 -1", buttons())
        val held = sent.map { it.getString("t") }.let { it.subList(it.withIndex().filter { (_, type) -> type == "button" }[2].index, it.size) }
        assertEquals("button", held.last())
        assertTrue("move" in held)
    }

    @Test fun `the left button stays down while it is held`() {
        rule.onNodeWithText("Clic gauche").performTouchInput { down(center) }
        take()
        assertEquals("+1", buttons())
        rule.onNodeWithText("Clic gauche").performTouchInput { up() }
        take()
        assertEquals("+1 -1", buttons())
    }

    @Test fun `the keyboard types, and a modifier makes a shortcut once`() {
        rule.onNodeWithContentDescription("Ouvrir le clavier").performClick()
        val field = rule.onNode(hasSetTextAction())
        field.performTextInput("é")
        rule.onNodeWithText("Ctrl").performClick()
        field.performTextInput("c")
        field.performTextInput("c")
        rule.onNodeWithText("Maj").performClick()
        rule.onNodeWithText("Tab").performClick()
        take()
        assertEquals(listOf("é", "<Primary>c", "c", "<Shift>Tab"), sent.map { it.getString("s") })
    }
}
