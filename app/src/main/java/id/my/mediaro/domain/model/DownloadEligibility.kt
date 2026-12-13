package id.my.mediaro.domain.model

import java.util.Locale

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
                displayName = displayNameFor(candidate),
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
                coverUrl = candidate.coverUrl?.takeIf { it.isNotBlank() },
                qualityLabel = candidate.qualityLabel?.takeIf { it.isNotBlank() },
            )
        }.getOrNull()
    }

    private fun displayNameFor(candidate: MediaCandidate): String {
        val title = candidate.title?.takeIf { it.isNotBlank() }
        val stableId = stableMediaId(candidate)
        if (stableId == null) {
            return title ?: defaultName(candidate.mediaType, candidate.format)
        }
        val quality = candidate.qualityLabel
            ?.takeIf { it.isNotBlank() }
            ?.let(::slug)
        val base = "tiktok-$stableId"
        val withQuality = if (quality != null) "$base-$quality" else base
        return "$withQuality.${candidate.format.storageValue}"
    }

    private fun stableMediaId(candidate: MediaCandidate): String? {
        if (candidate.platform != UrlPlatform.TIKTOK) return null
        val pageUrl = candidate.pageUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        TIKTOK_VIDEO_ID.find(pageUrl)?.groupValues?.getOrNull(1)?.let { return it }
        return "u${Integer.toHexString(pageUrl.hashCode())}"
    }

    private fun slug(value: String): String = value
        .lowercase(Locale.ROOT)
        .replace(NON_SLUG_CHARACTERS, "-")
        .trim('-')
        .ifBlank { "media" }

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
    private val TIKTOK_VIDEO_ID = Regex("""/(?:video|photo)/(\d{5,})""")
    private val NON_SLUG_CHARACTERS = Regex("""[^a-z0-9]+""")
}
