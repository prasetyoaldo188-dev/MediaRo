package id.my.mediaro.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClipboardUrlDetectorTest {
    @Test
    fun detectsTikTokUrlInsideClipboardText() {
        val text = "Lihat ini https://www.tiktok.com/@mediaro/video/1234567890"

        assertEquals(
            "https://www.tiktok.com/@mediaro/video/1234567890",
            ClipboardUrlDetector.detect(text),
        )
    }

    @Test
    fun detectsShortTikTokLink() {
        assertEquals(
            "https://vt.tiktok.com/ZS12345/",
            ClipboardUrlDetector.detect("Cek https://vt.tiktok.com/ZS12345/"),
        )
    }

    @Test
    fun ignoresUnsupportedDomain() {
        assertNull(ClipboardUrlDetector.detect("https://example.com/video/123"))
    }

    @Test
    fun ignoresTextWithoutUrl() {
        assertNull(ClipboardUrlDetector.detect("tidak ada tautan di sini"))
        assertNull(ClipboardUrlDetector.detect(null))
    }
}
