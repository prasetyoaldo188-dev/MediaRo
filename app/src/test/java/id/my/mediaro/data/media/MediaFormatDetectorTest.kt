package id.my.mediaro.data.media

import id.my.mediaro.domain.model.MediaFormat
import id.my.mediaro.domain.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaFormatDetectorTest {
    private val detector = MediaFormatDetector()

    @Test
    fun detectsFormatsFromMimeAndExtension() {
        val mime = detector.detect("video/mp4", "https://cdn.example.com/video")
        val extension = detector.detect(null, "https://cdn.example.com/audio.mp3?token=abc")

        assertEquals(MediaFormat.MP4, mime.format)
        assertEquals(MediaType.VIDEO, mime.mediaType)
        assertEquals(MediaFormat.MP3, extension.format)
        assertEquals(MediaType.AUDIO, extension.mediaType)
    }

    @Test
    fun detectsManifestFormats() {
        val hls = detector.detect(
            "application/vnd.apple.mpegurl",
            "https://cdn.example.com/live.m3u8",
        )
        val dash = detector.detect(null, "https://cdn.example.com/video.mpd")

        assertEquals(MediaFormat.HLS, hls.format)
        assertTrue(hls.isManifest)
        assertEquals(MediaFormat.DASH, dash.format)
        assertTrue(dash.isManifest)
    }

    @Test
    fun resolvesConflictingFormatSignalsConservatively() {
        val sameType = detector.detect("video/mp4", "https://cdn.example.com/video.webm")
        val differentType = detector.detect("video/mp4", "https://cdn.example.com/audio.mp3")

        assertEquals(MediaFormat.UNKNOWN, sameType.format)
        assertEquals(MediaType.VIDEO, sameType.mediaType)
        assertEquals(MediaFormat.UNKNOWN, differentType.format)
        assertEquals(MediaType.UNKNOWN, differentType.mediaType)
        assertFalse(sameType.isManifest)
    }

    @Test
    fun usesTypeHintOnlyWhenFormatIsUnknown() {
        val detected = detector.detect(
            mimeType = null,
            url = "https://cdn.example.com/media",
            mediaTypeHint = MediaType.AUDIO,
        )

        assertEquals(MediaType.AUDIO, detected.mediaType)
        assertEquals(MediaFormat.UNKNOWN, detected.format)
    }

    @Test
    fun detectsMimeTypeQueryForExtensionlessUrl() {
        val detected = detector.detect(
            mimeType = null,
            url = "https://v16-webapp.tiktok.com/video/tos/abc/?mime_type=video_mp4&token=abc",
        )

        assertEquals(MediaFormat.MP4, detected.format)
        assertEquals(MediaType.VIDEO, detected.mediaType)
        assertEquals("video/mp4", detected.mimeType)
    }

    @Test
    fun detectsStandardMimeQueryWithoutExtension() {
        val detected = detector.detect(
            mimeType = null,
            url = "https://cdn.example.com/media?mime=audio%2Fmpeg",
        )

        assertEquals(MediaFormat.MP3, detected.format)
        assertEquals(MediaType.AUDIO, detected.mediaType)
        assertEquals("audio/mpeg", detected.mimeType)
    }

    @Test
    fun ignoresUnknownMimeTypeQuery() {
        val detected = detector.detect(
            mimeType = null,
            url = "https://cdn.example.com/media?mime_type=application%2Foctet-stream",
        )

        assertEquals(MediaFormat.UNKNOWN, detected.format)
        assertEquals(MediaType.UNKNOWN, detected.mediaType)
        assertFalse(detected.isManifest)
    }

    @Test
    fun explicitMimeTypeTakesPrecedenceOverQuery() {
        val detected = detector.detect(
            mimeType = "video/mp4",
            url = "https://cdn.example.com/media?mime_type=video_webm",
        )

        assertEquals(MediaFormat.MP4, detected.format)
        assertEquals(MediaType.VIDEO, detected.mediaType)
    }
}
