package fr.gos.companion

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class ProtocolTest {
    private val print = "ab".repeat(32)

    @Test fun `the code of g-os is read, another one is refused`() {
        val code = readPairCode("gos://pair?h=192.168.1.4&p=47820&f=$print&s=cd&n=Mon%20PC%20%26%20moi+")!!
        assertEquals(Pc("192.168.1.4", 47820, print, "Mon PC & moi+", ""), code.pc)
        assertEquals("cd", code.secret)
        for (text in listOf("https://exemple.fr", "gos://pair?h=a", "gos://pair?h=a&p=1&f=court&s=x", "", "gos://pair")) assertNull(text, readPairCode(text))
    }

    @Test fun `a message only changes its sections`() {
        val first = PcState().with(JSONObject("""{"t":"state","audio":{"volume":0.5,"muted":true},"power":{"percent":80,"charging":true},"active":["audio:mute"],"system":{"cpu":null,"memory":40}}"""), 5)
        val load = Load(null, 40, at = 5)
        assertEquals(PcState(Audio(0.5f, true), null, Power(80, true), load, null, setOf("audio:mute"), history = listOf(load)), first)
        val next = first.with(JSONObject("""{"t":"state","power":null,"media":{"title":"A","position":null,"length":10}}"""), 9)
        assertNull(next.power)
        assertEquals(first.audio, next.audio)
        assertEquals(null, next.media!!.position)
        assertEquals(9L, next.media!!.heardAt)
    }

    @Test fun `shortcuts are written as g-os reads them`() {
        assertEquals("<Primary><Shift>t", readShortcut("Ctrl+Maj+T"))
        assertEquals("<Super>Left", readShortcut(" super + gauche "))
        assertEquals("F5", readShortcut("f5"))
        for (text in listOf("", "Ctrl+", "Ctrl+Machin", "Truc+A", "F13")) assertNull(text, readShortcut(text))
    }

    @Test fun `what the keyboard corrects is typed again`() {
        assertEquals("a", keystrokes("", "a"))
        assertEquals("\b", keystrokes("ab", "a"))
        assertEquals("\b\balut ", keystrokes("bon slt", "bon salut "))
        assertEquals("\b", keystrokes("a😀", "a"))
        assertEquals("\b😁", keystrokes("😀", "😁"))
    }
}
