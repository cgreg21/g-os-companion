package fr.gos.companion

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class UpdatesTest {
    @Test fun `versions are compared as numbers`() {
        assertTrue(isNewer("1.10", "1.9"))
        assertTrue(isNewer("1.1.1", "1.1"))
        assertFalse(isNewer("1.1", "1.1.0"))
        assertFalse(isNewer("1.0", "1.1"))
    }

    @Test fun `a release is its APK and its fingerprint`() {
        fun answer(digest: String) = """{"tag_name":"v1.2","assets":[{"name":"notes.txt","browser_download_url":"https://x/n"},{"name":"a.apk","browser_download_url":"https://x/a.apk","digest":$digest}]}"""
        assertEquals(Release("1.2", "https://x/a.apk", "ab"), readRelease(answer("\"sha256:ab\"")))
        assertNull(readRelease(answer("null")))
        assertNull(readRelease("""{"tag_name":"v1.2","assets":[]}"""))
    }
}
