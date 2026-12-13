package id.my.mediaro.data.provider

import id.my.mediaro.data.media.MediaCandidateCreation
import id.my.mediaro.data.media.MediaCandidateDeduplicator
import id.my.mediaro.data.media.MediaCandidateFactory
import id.my.mediaro.data.media.MediaFormatDetector
import id.my.mediaro.data.media.MediaUrlValidator
import id.my.mediaro.data.media.RawMediaCandidate
import id.my.mediaro.data.url.PlatformCatalog
import id.my.mediaro.domain.model.MediaExtractionConfidence
import id.my.mediaro.domain.model.MediaExtractionResult
import id.my.mediaro.domain.model.MediaExtractionSource
import id.my.mediaro.domain.model.MediaExtractionStatus
import id.my.mediaro.domain.model.MediaResponse
import id.my.mediaro.domain.model.MediaStream
import id.my.mediaro.domain.model.ScraperMetadata
import id.my.mediaro.domain.model.ScraperResult
import id.my.mediaro.domain.model.ScraperStatus
import id.my.mediaro.domain.model.UrlPlatform
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

class ProviderMediaMapper(
    private val candidateFactory: MediaCandidateFactory = MediaCandidateFactory(
        urlValidator = MediaUrlValidator(),
        formatDetector = MediaFormatDetector(),
    ),
    private val deduplicator: MediaCandidateDeduplicator = MediaCandidateDeduplicator(),
) {
    fun toScraperResult(
        pageUrl: String,
        platform: UrlPlatform,
        response: MediaResponse,
    ): ScraperResult {
        val baseUrl = pageUrl.toHttpUrlOrNull()
            ?: return ScraperResult.failure(
                status = ScraperStatus.INVALID_URL,
                requestUrl = pageUrl,
                platform = platform,
            )

        val rawCandidates = response.media.map { stream ->
            RawMediaCandidate(
                url = stream.url,
                mediaTypeHint = stream.mediaType,
                formatHint = stream.format.storageValue,
                source = MediaExtractionSource.PLATFORM_METADATA,
                title = response.title,
                qualityLabel = qualityLabelFor(stream),
                confidence = MediaExtractionConfidence.HIGH,
            )
        }

        var rejected = 0
        val coverUrl = response.thumbnailUrl?.trim()?.takeIf { it.isNotEmpty() }
        val candidates = rawCandidates.mapNotNull { raw ->
            when (
                val creation = candidateFactory.create(
                    raw = raw,
                    baseUrl = baseUrl,
                    platform = platform,
                    drmDetected = false,
                )
            ) {
                is MediaCandidateCreation.Valid -> creation.candidate.copy(
                    coverUrl = coverUrl ?: creation.candidate.coverUrl,
                )

                is MediaCandidateCreation.Rejected -> {
                    rejected++
                    null
                }
            }
        }
        val deduplicated = deduplicator.deduplicate(candidates)
        if (deduplicated.candidates.isEmpty()) {
            return ScraperResult.failure(
                status = ScraperStatus.PARSE_ERROR,
                requestUrl = pageUrl,
                platform = platform,
            )
        }

        val extraction = MediaExtractionResult(
            status = MediaExtractionStatus.SUCCESS,
            sourceUrl = pageUrl,
            platform = platform,
            candidates = deduplicated.candidates,
            duplicateCount = deduplicated.duplicateCount,
            unsupportedCount = rejected,
        )
        return ScraperResult(
            status = ScraperStatus.SUCCESS,
            requestUrl = pageUrl,
            resolvedUrl = pageUrl,
            platform = platform,
            contentKind = PlatformCatalog.classify(platform, baseUrl),
            metadata = ScraperMetadata(
                title = response.title,
                previewImageUrl = response.thumbnailUrl,
            ),
            mediaExtraction = extraction,
            httpStatus = 200,
            fetchedAtEpochMillis = System.currentTimeMillis(),
        )
    }

    private fun qualityLabelFor(stream: MediaStream): String? = when (
        stream.label?.trim()?.lowercase()
    ) {
        "without_watermark" -> "Tanpa Watermark"
        "without_watermark_hd" -> "HD"
        "music" -> "Audio MP3"
        else -> stream.label
    }
}
