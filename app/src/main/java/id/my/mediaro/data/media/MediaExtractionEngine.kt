package id.my.mediaro.data.media

import id.my.mediaro.domain.model.MediaAvailabilityStatus
import id.my.mediaro.domain.model.MediaCandidate
import id.my.mediaro.domain.model.MediaExtractionError
import id.my.mediaro.domain.model.MediaExtractionResult
import id.my.mediaro.domain.model.MediaExtractionStatus
import id.my.mediaro.domain.model.MediaUrlSecurityStatus
import id.my.mediaro.domain.model.UrlPlatform
import okhttp3.HttpUrl
import org.jsoup.nodes.Document

class MediaExtractionEngine(
    private val genericParser: HtmlMediaMetadataParser,
    private val extractorRegistry: PlatformMediaExtractorRegistry,
    private val candidateFactory: MediaCandidateFactory,
    private val deduplicator: MediaCandidateDeduplicator,
    private val drmDetector: DrmDetector,
) {
    fun extract(
        document: Document,
        baseUrl: HttpUrl,
        platform: UrlPlatform?,
        sourceUrl: String,
    ): MediaExtractionResult {
        val drm = drmDetector.detect(document)
        val generic = try {
            genericParser.parse(document, baseUrl)
        } catch (exception: Exception) {
            return MediaExtractionResult.empty(
                status = MediaExtractionStatus.PARSE_ERROR,
                sourceUrl = sourceUrl,
                platform = platform,
                error = MediaExtractionError.PARSE_ERROR,
            )
        }
        var platformParseFailed = false
        val platformCandidates = try {
            extractorRegistry.extractorFor(platform)?.extract(document, baseUrl).orEmpty()
        } catch (exception: Exception) {
            platformParseFailed = true
            emptyList()
        }
        val rawCandidates = generic.candidates + platformCandidates
        if (rawCandidates.isEmpty()) {
            if (platformParseFailed) {
                return MediaExtractionResult.empty(
                    status = MediaExtractionStatus.PARSE_ERROR,
                    sourceUrl = sourceUrl,
                    platform = platform,
                    error = MediaExtractionError.PARSE_ERROR,
                )
            }
            return MediaExtractionResult.empty(
                status = if (generic.accessRestricted) {
                    MediaExtractionStatus.ACCESS_RESTRICTED
                } else {
                    MediaExtractionStatus.NO_MEDIA_FOUND
                },
                sourceUrl = sourceUrl,
                platform = platform,
            )
        }

        var invalidCount = 0
        var unsafeCount = 0
        var unsupportedCount = 0
        val candidates = mutableListOf<MediaCandidate>()
        for (raw in rawCandidates) {
            if (candidates.size >= MAX_CANDIDATES) {
                unsupportedCount++
                continue
            }
            when (
                val creation = candidateFactory.create(
                    raw = raw,
                    baseUrl = baseUrl,
                    platform = platform,
                    drmDetected = drm.detected,
                )
            ) {
                is MediaCandidateCreation.Valid -> candidates += creation.candidate
                is MediaCandidateCreation.Rejected -> when (creation.reason) {
                    MediaCandidateRejection.INVALID_URL -> invalidCount++
                    MediaCandidateRejection.UNSAFE_URL -> unsafeCount++
                    MediaCandidateRejection.UNSUPPORTED_MEDIA -> unsupportedCount++
                }
            }
        }

        val deduplicated = deduplicator.deduplicate(candidates)
        val linkedCandidates = linkFallbackUrls(deduplicated.candidates)
        val hasDrmProtectedCandidate = linkedCandidates.any {
            it.availabilityStatus == MediaAvailabilityStatus.DRM_PROTECTED
        }
        val status = when {
            linkedCandidates.isEmpty() && unsafeCount > 0 -> MediaExtractionStatus.UNSAFE_MEDIA_URL
            linkedCandidates.isEmpty() && invalidCount > 0 -> MediaExtractionStatus.INVALID_MEDIA_URL
            linkedCandidates.isEmpty() -> MediaExtractionStatus.UNSUPPORTED_MEDIA
            hasDrmProtectedCandidate -> MediaExtractionStatus.DRM_PROTECTED
            linkedCandidates.all {
                it.isPreview || it.isManifest ||
                    it.availabilityStatus == MediaAvailabilityStatus.MANIFEST_REFERENCE
            } -> MediaExtractionStatus.PARTIAL_SUCCESS

            else -> MediaExtractionStatus.SUCCESS
        }

        return MediaExtractionResult(
            status = status,
            sourceUrl = sourceUrl,
            platform = platform,
            candidates = linkedCandidates,
            duplicateCount = deduplicated.duplicateCount,
            unsupportedCount = invalidCount + unsafeCount + unsupportedCount,
        )
    }

    private fun linkFallbackUrls(candidates: List<MediaCandidate>): List<MediaCandidate> {
        if (candidates.size < 2) return candidates
        return candidates.map { candidate ->
            val fallbacks = candidates.asSequence()
                .filter { other -> other.url != candidate.url }
                .filter { other -> sameMediaItem(candidate, other) }
                .filter { other -> !other.isManifest && !other.isPreview }
                .filter {
                    it.availabilityStatus == MediaAvailabilityStatus.AVAILABLE_REFERENCE
                }
                .filter { it.securityStatus != MediaUrlSecurityStatus.REJECTED_UNSAFE_URL }
                .map { it.url }
                .distinct()
                .take(MAX_FALLBACK_URLS)
                .toList()
            if (fallbacks.isEmpty()) candidate else candidate.copy(fallbackUrls = fallbacks)
        }
    }

    private fun sameMediaItem(left: MediaCandidate, right: MediaCandidate): Boolean {
        if (left.mediaType != right.mediaType) return false
        if (left.format != right.format) return false
        if (left.platform != right.platform) return false
        val leftTitle = left.title?.trim().orEmpty()
        if (leftTitle.isEmpty() || !leftTitle.equals(right.title?.trim().orEmpty(), ignoreCase = true)) {
            return false
        }
        return left.durationSeconds == right.durationSeconds
    }

    private companion object {
        const val MAX_CANDIDATES = 50
        const val MAX_FALLBACK_URLS = 4
    }
}
