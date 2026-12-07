package id.my.mediaro.data.download

import id.my.mediaro.domain.model.MediaFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadFileNameSanitizerTest {
    @Test
    fun removesPathTraversalAndKeepsVerifiedExtension() {
        val name = DownloadFileNameSanitizer.sanitize(
            rawName = "../../private/video.mp4",
            fallbackBase = "fallback",
            format = MediaFormat.MP4,
        )

        assertEquals("video.mp4", name)
        assertFalse(name.contains("/"))
        assertFalse(name.contains(".."))
    }

    @Test
    fun replacesIllegalCharacters() {
        val name = DownloadFileNameSanitizer.sanitize(
            rawName = "clip:one*two?.mp4",
            fallbackBase = "fallback",
            format = MediaFormat.MP4,
        )

        assertEquals("clip one two.mp4", name)
    }

    @Test
    fun avoidsWindowsReservedNames() {
        val name = DownloadFileNameSanitizer.sanitize(
            rawName = "CON",
            fallbackBase = "fallback",
            format = MediaFormat.MP4,
        )

        assertEquals("mediaro-CON.mp4", name)
    }

    @Test
    fun usesFallbackWhenNameIsBlank() {
        val name = DownloadFileNameSanitizer.sanitize(
            rawName = "   ",
            fallbackBase = "???",
            format = MediaFormat.JPEG,
        )

        assertEquals("mediaro-media.jpg", name)
    }

    @Test
    fun limitsBaseNameLength() {
        val name = DownloadFileNameSanitizer.sanitize(
            rawName = "a".repeat(500) + ".mp4",
            fallbackBase = "fallback",
            format = MediaFormat.MP4,
        )

        assertTrue(name.length <= 85)
        assertTrue(name.endsWith(".mp4"))
    }

    @Test
    fun removesProviderDomainPrefix() {
        val name = DownloadFileNameSanitizer.sanitize(
            rawName = "ssstik.io_179652.mp4",
            fallbackBase = "fallback",
            format = MediaFormat.MP4,
        )

        assertEquals("179652.mp4", name)
    }

    @Test
    fun keepsTitleWithoutDomainPrefix() {
        val name = DownloadFileNameSanitizer.sanitize(
            rawName = "Judul Video",
            fallbackBase = "fallback",
            format = MediaFormat.MP4,
        )

        assertEquals("Judul Video.mp4", name)
    }

    @Test
    fun removesKnownExtensionBeforeAddingVerifiedExtension() {
        val name = DownloadFileNameSanitizer.sanitize(
            rawName = "clip.MP4",
            fallbackBase = "fallback",
            format = MediaFormat.MP4,
        )

        assertEquals("clip.mp4", name)
    }

    @Test
    fun parsesQuotedContentDisposition() {
        val name = DownloadFileNameSanitizer.parseContentDisposition(
            "attachment; filename=\"clip one.mp4\"",
        )

        assertEquals("clip one.mp4", name)
    }

    @Test
    fun parsesExtendedContentDisposition() {
        val name = DownloadFileNameSanitizer.parseContentDisposition(
            "attachment; filename*=UTF-8''clip%20one.mp4",
        )

        assertEquals("clip one.mp4", name)
    }

    @Test
    fun returnsNullForMissingContentDisposition() {
        assertEquals(null, DownloadFileNameSanitizer.parseContentDisposition(null))
        assertEquals(null, DownloadFileNameSanitizer.parseContentDisposition("attachment"))
    }
}
