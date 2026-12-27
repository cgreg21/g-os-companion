package fr.gos.companion

import android.app.Application
import android.os.Looper
import java.io.IOException
import java.time.Duration
import kotlinx.coroutines.runBlocking
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The application against the real server of g-os, started by `scripts/essai-liaison.py`; skipped without it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class LinkTest {
    private fun until(what: String, ready: () -> Boolean) {
        repeat(200) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            if (ready()) return
            Thread.sleep(25)
        }
        throw AssertionError("$what : ${Link.status}")
    }

    private fun failure(code: PairCode): String = runBlocking { runCatching { Link.pair(code, "Essai") }.exceptionOrNull()?.message.orEmpty() }

    @After fun end() {
        // Without the server the link was never started.
        if (System.getenv("GOS_LINK").orEmpty().isNotEmpty()) Link.release("test")
    }

    @Test fun `pairs, follows, sends, and is refused once removed`() {
        val link = System.getenv("GOS_LINK").orEmpty()
        assumeTrue(link.isNotEmpty())
        val context = RuntimeEnvironment.getApplication()
        Link.start(context)
        val code = readPairCode(link)!!.let { it.copy(pc = it.pc.copy(host = "127.0.0.1")) }
        // Another computer that takes the address of the right one.
        assertTrue(failure(code.copy(pc = code.pc.copy(fingerprint = "0".repeat(64)))).contains("ne répond pas"))
        assertTrue(failure(code.copy(secret = "faux")).contains("expiré"))
        runBlocking { Link.pair(code, "Tablette d’essai") }
        assertTrue(failure(code).contains("expiré"))
        assertEquals(Link.pc, PcStore(context).read())

        Link.sendSoon(message("notif", "key" to "avant", "title" to "En attente"))
        Link.hold("test")
        until("connexion") { Link.status == Status.ONLINE && Link.deck.isNotEmpty() }
        assertEquals(0.4f, Link.state.audio!!.volume, 0.001f)
        assertEquals("Muet", Link.deck.single().title)
        assertNotNull(runBlocking { Link.picture("icon", "name" to "action:audio:mute") })

        Link.upload("photo d’été.jpg", ByteArray(3_000_000) { 7 }.toRequestBody())
        assertTrue(runCatching { Link.upload("x", ByteArray(1).toRequestBody()) }.isSuccess)
        var clip = ""
        Link.onClip = { clip = it }
        Link.send(message("clip"))
        until("presse-papiers") { clip == "du PC" }
        assertEquals("fond", Link.state.wallpaper)
        assertTrue(runBlocking { Link.read("wallpaper", "id" to "fond") }!!.size > 100)
        assertEquals("Firefox", Link.appDecks.single().app.title)

        // The server stops, then comes back: the screen keeps what it shows, and the link is there again by itself.
        Link.send(message("text", "s" to "coupe"))
        until("coupure") { Link.status == Status.RESUMING }
        assertEquals(0.4f, Link.state.audio!!.volume, 0.001f)
        until("reprise") { Link.status == Status.ONLINE }
        Link.send(message("text", "s" to "retire-moi"))
        until("refus") { Link.status == Status.REFUSED }
        assertTrue(runCatching { Link.upload("x", ByteArray(1).toRequestBody()) }.exceptionOrNull() is IOException)
    }
}
