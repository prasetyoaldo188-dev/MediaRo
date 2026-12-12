package id.my.mediaro.data.provider

import id.my.mediaro.domain.model.MediaFormat
import id.my.mediaro.domain.model.MediaResponse
import id.my.mediaro.domain.model.MediaStream
import id.my.mediaro.domain.model.MediaType
import id.my.mediaro.domain.model.PlatformType
import id.my.mediaro.domain.model.UrlPlatform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderMediaMapperTest {
    @Test
    fun mapsHdSdAndAudioLabelsWithoutInventingResolution() {
        val response = MediaResponse(
            platform = PlatformType.TIKTOK,
            title = "Demo",
            thumbnailUrl = "https://cdn.example.com/cover.jpg",
            media = listOf(
                MediaStream(
                    url = "https://tikcdn.io/ssstik/v/hd",
                    mediaType = MediaType.VIDEO,
                    format = MediaFormat.MP4,
                    label = "HD",
                ),
                MediaStream(
                    url = "https://tikcdn.io/ssstik/v/sd",
                    mediaType = MediaType.VIDEO,
                    format = MediaFormat.MP4,
                    label = "SD",
                ),
                MediaStream(
                    url = "https://tikcdn.io/ssstik/a/mp3",
                    mediaType = MediaType.AUDIO,
                    format = MediaFormat.MP3,
                    label = "Audio",
                ),
            ),
        )

        val result = ProviderMediaMapper().toScraperResult(
            pageUrl = "https://www.tiktok.com/@user/video/123",
            platform = UrlPlatform.TIKTOK,
            response = response,
        )

        assertTrue(result.isSuccess)
        val candidates = result.mediaExtraction?.candidates.orEmpty()
        assertEquals(listOf("HD", "SD", "Audio"), candidates.map { it.qualityLabel })
        assertEquals(
            listOf(MediaType.VIDEO, MediaType.VIDEO, MediaType.AUDIO),
            candidates.map { it.mediaType },
        )
        assertTrue(candidates.all { it.width == null && it.height == null })
    }

    @Test
    fun mapsRawSsstikClassesToUserFacingLabels() {
        val response = MediaResponse(
            platform = PlatformType.TIKTOK,
            media = listOf(
                MediaStream(
                    url = "https://tikcdn.io/ssstik/v/hd",
                    mediaType = MediaType.VIDEO,
                    format = MediaFormat.MP4,
                    label = "without_watermark_hd",
                ),
                MediaStream(
                    url = "https://tikcdn.io/ssstik/v/sd",
                    mediaType = MediaType.VIDEO,
                    format = MediaFormat.MP4,
                    label = "without_watermark",
                ),
                MediaStream(
                    url = "https://tikcdn.io/ssstik/a/mp3",
                    mediaType = MediaType.AUDIO,
                    format = MediaFormat.MP3,
                    label = "music",
                ),
            ),
        )

        val result = ProviderMediaMapper().toScraperResult(
            pageUrl = "https://www.tiktok.com/@user/video/123",
            platform = UrlPlatform.TIKTOK,
            response = response,
        )

        assertEquals(
            listOf("HD", "Tanpa Watermark", "Audio MP3"),
            result.mediaExtraction?.candidates?.map { it.qualityLabel },
        )
    }
}
