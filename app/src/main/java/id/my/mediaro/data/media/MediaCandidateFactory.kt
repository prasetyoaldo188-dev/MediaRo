package id.my.mediaro.data.media

import id.my.mediaro.domain.model.MediaAvailabilityStatus
import id.my.mediaro.domain.model.MediaCandidate
import id.my.mediaro.domain.model.MediaFormat
import id.my.mediaro.domain.model.MediaType
import id.my.mediaro.domain.model.MediaUrlSecurityStatus
import id.my.mediaro.domain.model.UrlPlatform
import java.util.UUID
import okhttp3.HttpUrl

enum class MediaCandidateRejection {
    INVALID_URL,
    UNSAFE_URL,
    UNSUPPORTED_MEDIA,
}

sealed interface MediaCandidateCreation {
    data class Valid(val candidate: MediaCandidate) : MediaCandidateCreation
    data class Rejected(val reason: MediaCandidateRejection) : MediaCandidateCreation
}

class MediaCandidateFactory(
    private val urlValidator: MediaUrlValidator,
    private val formatDetector: MediaFormatDetector,
) {
    fun create(
        raw: RawMediaCandidate,
        baseUrl: HttpUrl,
        platform: UrlPlatform?,
        drmDetected: Boolean,
    ): MediaCandidateCreation {
        val validation = urlValidator.validate(raw.url, baseUrl)
        if (validation is MediaUrlValidation.Rejected) {
            return MediaCandidateCreation.Rejected(rejectionFor(validation.reason))
        }
        val url = (validation as MediaUrlValidation.Valid).url
        val detected = formatDetector.detect(
            mimeType = raw.mimeType,
            url = url,
            declaredFormat = raw.formatHint,
            mediaTypeHint = raw.mediaTypeHint,
        )
        if (detected.mediaType == MediaType.UNKNOWN || detected.mediaType == MediaType.OTHER) {
            return MediaCandidateCreation.Rejected(MediaCandidateRejection.UNSUPPORTED_MEDIA)
        }

        val isManifest = detected.isManifest || raw.isManifest
        val availability = when {
            drmDetected && detected.mediaType != MediaType.IMAGE ->
                MediaAvailabilityStatus.DRM_PROTECTED

            isManifest -> MediaAvailabilityStatus.MANIFEST_REFERENCE
            raw.isPreview -> MediaAvailabilityStatus.PREVIEW_ONLY
            else -> MediaAvailabilityStatus.AVAILABLE_REFERENCE
        }
        val qualityLabel = raw.qualityLabel
            ?: raw.height?.let { "${it}p" }
            ?: if (detected.mediaType == MediaType.AUDIO) {
                raw.bitrateKbps?.let { "${it} kbps" }
            } else {
                null
            }

        return MediaCandidateCreation.Valid(
            MediaCandidate(
                id = idFor(url, detected.mediaType, detected.format, isManifest),
                url = url,
                mediaType = detected.mediaType,
                format = detected.format,
                mimeType = detected.mimeType,
                platform = platform,
                source = raw.source,
                title = sanitizeText(raw.title, MAX_TITLE_LENGTH),
                width = raw.width?.takeIf { it in 1..MAX_DIMENSION },
                height = raw.height?.takeIf { it in 1..MAX_DIMENSION },
                durationSeconds = raw.durationSeconds?.takeIf { it in 1..MAX_DURATION_SECONDS },
                bitrateKbps = raw.bitrateKbps?.takeIf { it in 1..MAX_BITRATE_KBPS },
                fileSizeBytes = raw.fileSizeBytes?.takeIf { it in 1..MAX_FILE_SIZE_BYTES },
                qualityLabel = sanitizeText(qualityLabel, MAX_QUALITY_LENGTH),
                isPreview = raw.isPreview,
                isManifest = isManifest,
                confidence = raw.confidence,
                securityStatus = MediaUrlSecurityStatus.SYNTAX_VALID_UNVERIFIED_HOST,
                availabilityStatus = availability,
                pageUrl = baseUrl.toString(),
            ),
        )
    }

    private fun rejectionFor(reason: MediaUrlRejection): MediaCandidateRejection = when (reason) {
        MediaUrlRejection.MALFORMED,
        MediaUrlRejection.TOO_LONG,
        MediaUrlRejection.CONTROL_CHARACTER -> MediaCandidateRejection.INVALID_URL

        else -> MediaCandidateRejection.UNSAFE_URL
    }

    private fun idFor(
        url: String,
        mediaType: MediaType,
        format: MediaFormat,
        isManifest: Boolean,
    ): String = UUID.nameUUIDFromBytes(
        "$url|${mediaType.storageValue}|${format.storageValue}|$isManifest".toByteArray(),
    ).toString()

    private fun sanitizeText(value: String?, maxLength: Int): String? {
        val cleaned = value
            ?.replace(Regex("[\\u0000-\\u001F\\u007F]"), " ")
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: return null
        return cleaned.take(maxLength).trim().takeIf { it.isNotEmpty() }
    }

    private companion object {
        const val MAX_TITLE_LENGTH = 300
        const val MAX_QUALITY_LENGTH = 80
        const val MAX_DIMENSION = 16_384
        const val MAX_DURATION_SECONDS = 7 * 24 * 60 * 60L
        const val MAX_BITRATE_KBPS = 1_000_000
        const val MAX_FILE_SIZE_BYTES = 100L * 1024 * 1024 * 1024
    }
}
