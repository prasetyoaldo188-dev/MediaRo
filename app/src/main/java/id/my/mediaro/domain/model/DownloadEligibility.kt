package id.my.mediaro.domain.model

enum class DownloadRejection {
    UNSUPPORTED_TYPE,
    MANIFEST,
    PREVIEW_ONLY,
    DRM_PROTECTED,
    UNSAFE_URL,
    UNSUPPORTED_FORMAT,
}

object DownloadEligibility {
    fun rejectionFor(candidate: MediaCandidate): DownloadRejection? {
        if (candidate.url.isBlank()) return DownloadRejection.UNSAFE_URL
        if (candidate.mediaType != MediaType.VIDEO &&
            candidate.mediaType != MediaType.AUDIO &&
            candidate.mediaType != MediaType.IMAGE
        ) {
            return DownloadRejection.UNSUPPORTED_TYPE
        }
        if (candidate.isManifest ||
            candidate.format == MediaFormat.HLS ||
            candidate.format == MediaFormat.DASH ||
            candidate.availabilityStatus == MediaAvailabilityStatus.MANIFEST_REFERENCE
        ) {
            return DownloadRejection.MANIFEST
        }
        if (candidate.availabilityStatus == MediaAvailabilityStatus.DRM_PROTECTED) {
            return DownloadRejection.DRM_PROTECTED
        }
        if (candidate.securityStatus == MediaUrlSecurityStatus.REJECTED_UNSAFE_URL) {
            return DownloadRejection.UNSAFE_URL
        }
        if (candidate.isPreview ||
            candidate.availabilityStatus == MediaAvailabilityStatus.PREVIEW_ONLY
        ) {
            return DownloadRejection.PREVIEW_ONLY
        }
        if (candidate.format == MediaFormat.UNKNOWN ||
            candidate.format.mediaType != candidate.mediaType
        ) {
            return DownloadRejection.UNSUPPORTED_FORMAT
        }
        return null
    }

    fun isEligible(candidate: MediaCandidate): Boolean = rejectionFor(candidate) == null

    fun requestFor(candidate: MediaCandidate): DownloadRequest? {
        if (rejectionFor(candidate) != null) return null
        val host = runCatching {
            java.net.URI(candidate.url).host?.takeIf { it.isNotBlank() }
        }.getOrNull()
        return runCatching {
            DownloadRequest(
                sourceUrl = candidate.url,
                displayName = candidate.title
                    ?.takeIf { it.isNotBlank() }
                    ?: defaultName(candidate.mediaType, candidate.format),
                sourceHost = host,
                mediaType = candidate.mediaType,
                format = candidate.format,
                mimeType = candidate.mimeType?.takeIf { it.isNotBlank() },
                fallbackUrls = candidate.fallbackUrls
                    .asSequence()
                    .map(String::trim)
                    .filter { it.isNotEmpty() && it != candidate.url }
                    .filter { !it.contains('\n') && !it.contains('\r') }
                    .distinct()
                    .take(MAX_FALLBACK_URLS)
                    .toList(),
                platform = candidate.platform,
                pageUrl = candidate.pageUrl,
            )
        }.getOrNull()
    }

    private fun defaultName(mediaType: MediaType, format: MediaFormat): String {
        val type = when (mediaType) {
            MediaType.VIDEO -> "video"
            MediaType.AUDIO -> "audio"
            MediaType.IMAGE -> "gambar"
            else -> "media"
        }
        return "MediaRo-$type.${format.storageValue}"
    }

    private const val MAX_FALLBACK_URLS = 4
}
