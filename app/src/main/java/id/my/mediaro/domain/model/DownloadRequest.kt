package id.my.mediaro.domain.model

data class DownloadRequest(
    val sourceUrl: String,
    val displayName: String,
    val sourceHost: String?,
    val mediaType: MediaType,
    val format: MediaFormat,
    val mimeType: String?,
    val fallbackUrls: List<String> = emptyList(),
    val platform: UrlPlatform? = null,
    val pageUrl: String? = null,
    val coverUrl: String? = null,
    val qualityLabel: String? = null,
) {
    init {
        require(sourceUrl.isNotBlank()) { "URL sumber tidak boleh kosong." }
        require(displayName.isNotBlank()) { "Nama unduhan tidak boleh kosong." }
        require(mediaType == MediaType.VIDEO || mediaType == MediaType.AUDIO || mediaType == MediaType.IMAGE) {
            "Jenis media tidak didukung untuk unduhan."
        }
        require(format != MediaFormat.HLS && format != MediaFormat.DASH) {
            "Manifest HLS/DASH tidak didukung untuk unduhan."
        }
    }

    override fun toString(): String =
        "DownloadRequest(displayName=$displayName, mediaType=$mediaType, format=$format)"
}
