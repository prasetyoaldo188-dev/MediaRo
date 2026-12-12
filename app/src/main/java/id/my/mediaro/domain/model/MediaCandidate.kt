package id.my.mediaro.domain.model

data class MediaCandidate(
    val id: String,
    val url: String,
    val mediaType: MediaType,
    val format: MediaFormat,
    val mimeType: String? = null,
    val platform: UrlPlatform? = null,
    val source: MediaExtractionSource,
    val title: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val durationSeconds: Long? = null,
    val bitrateKbps: Int? = null,
    val fileSizeBytes: Long? = null,
    val qualityLabel: String? = null,
    val isPreview: Boolean = false,
    val isManifest: Boolean = false,
    val confidence: MediaExtractionConfidence = MediaExtractionConfidence.MEDIUM,
    val securityStatus: MediaUrlSecurityStatus =
        MediaUrlSecurityStatus.SYNTAX_VALID_UNVERIFIED_HOST,
    val availabilityStatus: MediaAvailabilityStatus = MediaAvailabilityStatus.AVAILABLE_REFERENCE,
    val fallbackUrls: List<String> = emptyList(),
    val pageUrl: String? = null,
    val coverUrl: String? = null,
)
