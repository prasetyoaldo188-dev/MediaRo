package id.my.mediaro.domain.usecase

import id.my.mediaro.domain.model.MediaAvailabilityStatus
import id.my.mediaro.domain.model.MediaCandidate
import id.my.mediaro.domain.model.MediaExtractionSource
import id.my.mediaro.domain.model.MediaFormat
import id.my.mediaro.domain.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartQualitySelectorTest {
    @Test
    fun prefersHighestResolutionVideoOverImageAndAudio() {
        val candidates = listOf(
            candidate(id = "audio", type = MediaType.AUDIO, format = MediaFormat.MP3),
            candidate(id = "image", type = MediaType.IMAGE, format = MediaFormat.JPEG, width = 4000, height = 3000),
            candidate(id = "video-720", type = MediaType.VIDEO, format = MediaFormat.MP4, width = 1280, height = 720),
            candidate(id = "video-1080", type = MediaType.VIDEO, format = MediaFormat.MP4, width = 1920, height = 1080),
        )

        assertEquals("video-1080", SmartQualitySelector.bestCandidate(candidates)?.id)
    }

    @Test
    fun rejectsManifestPreviewAndDrmCandidates() {
        val candidates = listOf(
            candidate(
                id = "manifest",
                type = MediaType.VIDEO,
                format = MediaFormat.HLS,
                height = 2160,
                isManifest = true,
            ),
            candidate(
                id = "preview",
                type = MediaType.VIDEO,
                format = MediaFormat.MP4,
                height = 2160,
                availability = MediaAvailabilityStatus.PREVIEW_ONLY,
            ),
            candidate(
                id = "drm",
                type = MediaType.VIDEO,
                format = MediaFormat.MP4,
                height = 2160,
                availability = MediaAvailabilityStatus.DRM_PROTECTED,
            ),
        )

        assertNull(SmartQualitySelector.bestCandidate(candidates))
        assertTrue(SmartQualitySelector.bestCandidates(candidates).isEmpty())
    }

    @Test
    fun returnsOneCandidatePerMediaTypeWhenLimitAllows() {
        val candidates = listOf(
            candidate(id = "video", type = MediaType.VIDEO, format = MediaFormat.MP4, height = 1080),
            candidate(id = "audio", type = MediaType.AUDIO, format = MediaFormat.MP3),
            candidate(id = "image", type = MediaType.IMAGE, format = MediaFormat.JPEG, height = 1080),
        )

        val selected = SmartQualitySelector.bestCandidates(candidates, limit = 3)

        assertEquals(listOf("video", "image", "audio"), selected.map { it.id })
    }

    @Test
    fun qualitySummaryUsesResolutionThenLabel() {
        assertEquals(
            "1080p",
            SmartQualitySelector.qualitySummary(
                candidate(id = "video", type = MediaType.VIDEO, format = MediaFormat.MP4, height = 1080),
            ),
        )
        assertEquals(
            "HD",
            SmartQualitySelector.qualitySummary(
                candidate(
                    id = "video",
                    type = MediaType.VIDEO,
                    format = MediaFormat.MP4,
                    qualityLabel = "HD",
                ),
            ),
        )
    }

    private fun candidate(
        id: String,
        type: MediaType,
        format: MediaFormat,
        width: Int? = null,
        height: Int? = null,
        isManifest: Boolean = false,
        availability: MediaAvailabilityStatus = MediaAvailabilityStatus.AVAILABLE_REFERENCE,
        qualityLabel: String? = null,
    ) = MediaCandidate(
        id = id,
        url = "https://media.example/$id",
        mediaType = type,
        format = format,
        source = MediaExtractionSource.OPEN_GRAPH,
        width = width,
        height = height,
        qualityLabel = qualityLabel,
        isManifest = isManifest,
        availabilityStatus = availability,
    )
}
