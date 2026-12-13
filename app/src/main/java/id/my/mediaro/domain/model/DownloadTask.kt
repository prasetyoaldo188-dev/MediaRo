package id.my.mediaro.domain.model

data class DownloadTask(
    val id: String,
    val displayName: String,
    val sourceHost: String?,
    val mediaType: MediaType,
    val format: MediaFormat,
    val mimeType: String?,
    val sourceUrl: String,
    val status: DownloadStatus,
    val totalBytes: Long?,
    val downloadedBytes: Long,
    val destinationUri: String?,
    val partialPath: String?,
    val etag: String?,
    val lastModified: String?,
    val contentType: String?,
    val error: DownloadError?,
    val retryCount: Int,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
    val completedAtEpochMillis: Long?,
    val fallbackUrls: List<String> = emptyList(),
    val coverUrl: String? = null,
    val pageUrl: String? = null,
) {
    init {
        require(id.isNotBlank()) { "ID unduhan tidak boleh kosong." }
        require(displayName.isNotBlank()) { "Nama unduhan tidak boleh kosong." }
        require(sourceHost == null || !sourceHost.contains("://")) {
            "Source host tidak boleh memuat skema."
        }
        require(totalBytes == null || totalBytes >= 0) { "Ukuran total tidak boleh negatif." }
        require(downloadedBytes >= 0) { "Ukuran terunduh tidak boleh negatif." }
        require(retryCount >= 0) { "Jumlah percobaan ulang tidak boleh negatif." }
        require(createdAtEpochMillis >= 0) { "Waktu pembuatan tidak boleh negatif." }
        require(updatedAtEpochMillis >= 0) { "Waktu pembaruan tidak boleh negatif." }
        require(completedAtEpochMillis == null || completedAtEpochMillis >= 0) {
            "Waktu selesai tidak boleh negatif."
        }
    }

    val progressFraction: Float?
        get() {
            val total = totalBytes ?: return null
            if (total <= 0L) return null
            return (downloadedBytes.toDouble() / total.toDouble())
                .coerceIn(0.0, 1.0)
                .toFloat()
        }

    val isSourceUrlAvailable: Boolean
        get() = sourceUrl.isNotBlank()

    override fun toString(): String =
        "DownloadTask(id=$id, displayName=$displayName, mediaType=$mediaType, " +
            "status=$status, downloadedBytes=$downloadedBytes, totalBytes=$totalBytes)"
}
