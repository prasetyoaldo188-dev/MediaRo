package id.my.mediaro.data.download

import id.my.mediaro.domain.model.MediaFormat
import id.my.mediaro.domain.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class DownloadDeduplicationKeyTest {
    @Test
    fun ignoresFragmentButKeepsQueryForSignedUrls() {
        val first = key("https://cdn.example.com/video.mp4?token=abc#bagian")
        val second = key("https://cdn.example.com/video.mp4?token=abc")

        assertEquals(first, second)
        assertNotEquals(first, key("https://cdn.example.com/video.mp4?token=lain"))
    }

    @Test
    fun includesQualityLabel() {
        val video = "https://cdn.example.com/media"
        val hd = DownloadDeduplicationKey.from(video, MediaFormat.MP4, MediaType.VIDEO, "1080p")
        val sd = DownloadDeduplicationKey.from(video, MediaFormat.MP4, MediaType.VIDEO, "720p")

        assertNotEquals(hd, sd)
        assertEquals(
            hd,
            DownloadDeduplicationKey.from(video, MediaFormat.MP4, MediaType.VIDEO, " 1080P "),
        )
    }

    @Test
    fun includesFormatAndMediaType() {
        assertNotEquals(
            DownloadDeduplicationKey.from(
                "https://cdn.example.com/media",
                MediaFormat.MP4,
                MediaType.VIDEO,
            ),
            DownloadDeduplicationKey.from(
                "https://cdn.example.com/media",
                MediaFormat.MP3,
                MediaType.AUDIO,
            ),
        )
    }

    private fun key(url: String): String =
        DownloadDeduplicationKey.from(url, MediaFormat.MP4, MediaType.VIDEO)
}
