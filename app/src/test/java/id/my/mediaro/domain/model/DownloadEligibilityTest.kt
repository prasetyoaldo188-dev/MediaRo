package id.my.mediaro.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadEligibilityTest {
    @Test
    fun acceptsDirectVideoCandidate() {
        val candidate = candidate()

        assertTrue(DownloadEligibility.isEligible(candidate))
        assertNull(DownloadEligibility.rejectionFor(candidate))
        val request = DownloadEligibility.requestFor(candidate)
        assertNotNull(request)
        assertEquals("https://cdn.example.com/video.mp4?token=abc", request?.sourceUrl)
        assertEquals("cdn.example.com", request?.sourceHost)
    }

    @Test
    fun rejectsManifestCandidates() {
        assertEquals(
            DownloadRejection.MANIFEST,
            DownloadEligibility.rejectionFor(
                candidate(format = MediaFormat.HLS, isManifest = true),
            ),
        )
    }

    @Test
    fun rejectsDrmProtectedCandidates() {
        assertEquals(
            DownloadRejection.DRM_PROTECTED,
            DownloadEligibility.rejectionFor(
                candidate(availabilityStatus = MediaAvailabilityStatus.DRM_PROTECTED),
            ),
        )
    }

    @Test
    fun rejectsPreviewOnlyCandidatesIncludingImages() {
        assertEquals(
            DownloadRejection.PREVIEW_ONLY,
            DownloadEligibility.rejectionFor(candidate(isPreview = true)),
        )
        assertEquals(
            DownloadRejection.PREVIEW_ONLY,
            DownloadEligibility.rejectionFor(
                candidate(
                    mediaType = MediaType.IMAGE,
                    format = MediaFormat.JPEG,
                    isPreview = true,
                ),
            ),
        )
        assertEquals(
            DownloadRejection.PREVIEW_ONLY,
            DownloadEligibility.rejectionFor(
                candidate(
                    mediaType = MediaType.IMAGE,
                    format = MediaFormat.JPEG,
                    availabilityStatus = MediaAvailabilityStatus.PREVIEW_ONLY,
                ),
            ),
        )
    }

    @Test
    fun rejectsUnsupportedTypesAndFormats() {
        assertEquals(
            DownloadRejection.UNSUPPORTED_TYPE,
            DownloadEligibility.rejectionFor(
                candidate(mediaType = MediaType.UNKNOWN, format = MediaFormat.UNKNOWN),
            ),
        )
        assertEquals(
            DownloadRejection.UNSUPPORTED_FORMAT,
            DownloadEligibility.rejectionFor(candidate(format = MediaFormat.UNKNOWN)),
        )
    }

    @Test
    fun rejectsUnsafeUrlStatus() {
        assertEquals(
            DownloadRejection.UNSAFE_URL,
            DownloadEligibility.rejectionFor(
                candidate(securityStatus = MediaUrlSecurityStatus.REJECTED_UNSAFE_URL),
            ),
        )
    }

    @Test
    fun acceptsExtensionlessVideoWithDetectedMimeType() {
        val candidate = candidate(
            url = "https://cdn.example.com/video/tos/abc/?mime_type=video_mp4&token=abc",
            mimeType = "video/mp4",
        )

        assertNull(DownloadEligibility.rejectionFor(candidate))
        assertTrue(DownloadEligibility.isEligible(candidate))
        assertEquals("video/mp4", DownloadEligibility.requestFor(candidate)?.mimeType)
    }

    @Test
    fun buildsDefaultDisplayNameWhenTitleMissing() {
        val request = DownloadEligibility.requestFor(candidate(title = null))

        assertEquals("MediaRo-video.mp4", request?.displayName)
    }

    @Test
    fun buildsDeterministicTikTokNameFromVideoIdAndQuality() {
        val candidate = candidate(
            title = null,
            platform = UrlPlatform.TIKTOK,
            pageUrl = "https://www.tiktok.com/@user/video/6718335390845095173?is_from_webapp=1",
            qualityLabel = "Tanpa Watermark",
        )

        val request = DownloadEligibility.requestFor(candidate)

        assertEquals(
            "tiktok-6718335390845095173-tanpa-watermark.mp4",
            request?.displayName,
        )
    }

    @Test
    fun passesDistinctFallbackUrlsWithoutDuplicatingThePrimary() {
        val request = DownloadEligibility.requestFor(
            candidate().copy(
                fallbackUrls = listOf(
                    "https://cdn.example.com/video-alt.mp4",
                    "https://cdn.example.com/video-alt.mp4",
                    "https://cdn.example.com/video.mp4?token=abc",
                    " ",
                ),
            ),
        )

        assertEquals(
            listOf("https://cdn.example.com/video-alt.mp4"),
            request?.fallbackUrls,
        )
    }

    @Test
    fun requestIsNullForIneligibleCandidate() {
        assertNull(DownloadEligibility.requestFor(candidate(format = MediaFormat.HLS, isManifest = true)))
    }

    private fun candidate(
        mediaType: MediaType = MediaType.VIDEO,
        format: MediaFormat = MediaFormat.MP4,
        title: String? = "Video Contoh",
        isPreview: Boolean = false,
        isManifest: Boolean = false,
        securityStatus: MediaUrlSecurityStatus = MediaUrlSecurityStatus.SYNTAX_VALID_UNVERIFIED_HOST,
        availabilityStatus: MediaAvailabilityStatus = MediaAvailabilityStatus.AVAILABLE_REFERENCE,
        url: String = "https://cdn.example.com/video.mp4?token=abc",
        mimeType: String? = null,
        platform: UrlPlatform = UrlPlatform.YOUTUBE,
        pageUrl: String? = null,
        qualityLabel: String? = null,
    ) = MediaCandidate(
        id = "candidate",
        url = url,
        mediaType = mediaType,
        format = format,
        mimeType = mimeType,
        platform = platform,
        source = MediaExtractionSource.OPEN_GRAPH,
        title = title,
        qualityLabel = qualityLabel,
        isPreview = isPreview,
        isManifest = isManifest,
        securityStatus = securityStatus,
        availabilityStatus = availabilityStatus,
        pageUrl = pageUrl,
    )
}
