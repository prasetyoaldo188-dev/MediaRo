package id.my.mediaro.domain.usecase

import id.my.mediaro.domain.model.MediaAvailabilityStatus
import id.my.mediaro.domain.model.MediaCandidate
import id.my.mediaro.domain.model.MediaExtractionResult
import id.my.mediaro.domain.model.MediaExtractionSource
import id.my.mediaro.domain.model.MediaExtractionStatus
import id.my.mediaro.domain.model.MediaFormat
import id.my.mediaro.domain.model.MediaType
import id.my.mediaro.domain.model.ScraperMetadata
import id.my.mediaro.domain.model.ScraperResult
import id.my.mediaro.domain.model.ScraperStatus
import id.my.mediaro.domain.model.UrlPlatform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HeroMediaSelectorTest {
    @Test
    fun filtersVideosBelow720pAndDeduplicatesResolution() {
        val result = successResult(
            candidates = listOf(
                video("video-480", height = 480, url = "https://media.example/480"),
                video("video-720-a", height = 720, url = "https://media.example/720-a"),
                video("video-720-b", height = 720, url = "https://media.example/720-b"),
                video("video-1080", height = 1080, url = "https://media.example/1080"),
            ),
        )

        val hero = HeroMediaSelector.select(result)

        assertEquals(listOf("1080p", "720p"), hero?.qualities?.map { it.label })
        assertEquals("https://media.example/1080", hero?.previewCandidate?.url)
        assertTrue(hero?.qualities?.none { it.label == "480p" } == true)
    }

    @Test
    fun keepsUnknownVideoHeightAndAddsAudioOnly() {
        val result = successResult(
            candidates = listOf(
                video("video-hd", height = null, qualityLabel = "HD"),
                audio("audio"),
            ),
        )

        val hero = HeroMediaSelector.select(result)

        assertEquals(listOf("HD", null), hero?.qualities?.map { it.label })
        assertEquals(HeroQualityKind.AUDIO, hero?.qualities?.last()?.kind)
    }

    @Test
    fun returnsNullWhenOnlySub720VideoExists() {
        val result = successResult(
            candidates = listOf(video("video-360", height = 360)),
        )

        assertNull(HeroMediaSelector.select(result))
    }

    @Test
    fun usesImageWhenNoVideoOrAudioExists() {
        val result = successResult(
            candidates = listOf(
                image("image", height = 1080),
            ),
        )

        val hero = HeroMediaSelector.select(result)

        assertEquals(listOf(HeroQualityKind.IMAGE), hero?.qualities?.map { it.kind })
        assertEquals("https://media.example/thumb.jpg", hero?.thumbnailUrl)
        assertNull(hero?.previewCandidate)
    }

    @Test
    fun ignoresFailedResult() {
        val result = ScraperResult.failure(
            status = ScraperStatus.NETWORK_ERROR,
            requestUrl = "https://www.tiktok.com/@mediaro/video/1",
        )

        assertNull(HeroMediaSelector.select(result))
    }

    private fun successResult(candidates: List<MediaCandidate>): ScraperResult = ScraperResult(
        status = ScraperStatus.SUCCESS,
        requestUrl = "https://www.tiktok.com/@mediaro/video/1",
        platform = UrlPlatform.TIKTOK,
        metadata = ScraperMetadata(
            title = "Judul media",
            previewImageUrl = "https://media.example/thumb.jpg",
        ),
        mediaExtraction = MediaExtractionResult(
            status = MediaExtractionStatus.SUCCESS,
            sourceUrl = "https://www.tiktok.com/@mediaro/video/1",
            platform = UrlPlatform.TIKTOK,
            candidates = candidates,
        ),
    )

    private fun video(
        id: String,
        height: Int?,
        qualityLabel: String? = null,
        url: String = "https://media.example/$id",
    ) = MediaCandidate(
        id = id,
        url = url,
        mediaType = MediaType.VIDEO,
        format = MediaFormat.MP4,
        source = MediaExtractionSource.OPEN_GRAPH,
        height = height,
        qualityLabel = qualityLabel,
    )

    private fun audio(id: String) = MediaCandidate(
        id = id,
        url = "https://media.example/$id",
        mediaType = MediaType.AUDIO,
        format = MediaFormat.MP3,
        source = MediaExtractionSource.OPEN_GRAPH,
    )

    private fun image(
        id: String,
        height: Int?,
    ) = MediaCandidate(
        id = id,
        url = "https://media.example/$id",
        mediaType = MediaType.IMAGE,
        format = MediaFormat.JPEG,
        source = MediaExtractionSource.OPEN_GRAPH,
        height = height,
        width = 1080,
        availabilityStatus = MediaAvailabilityStatus.AVAILABLE_REFERENCE,
    )
}
