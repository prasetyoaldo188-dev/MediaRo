package id.my.mediaro.domain.model

import java.net.URI
import java.net.URISyntaxException

data class DownloadedMedia(
    val id: String,
    val displayName: String,
    val sourceHost: String?,
    val mediaType: MediaType,
    val mimeType: String?,
    val contentUri: String,
    val sizeBytes: Long?,
    val createdAtEpochMillis: Long,
    val coverUrl: String? = null,
) {
    init {
        require(id.isNotBlank()) { "ID media tidak boleh kosong." }
        require(displayName.isNotBlank()) { "Nama media tidak boleh kosong." }
        require(
            sourceHost == null ||
                (sourceHost.isNotBlank() && !sourceHost.contains("://") && !sourceHost.contains('/')),
        ) { "Source host harus berupa host tanpa skema atau path." }
        require(mimeType == null || mimeType.isNotBlank()) { "MIME type tidak boleh kosong." }
        require(contentUri.isNotBlank()) { "Content URI tidak boleh kosong." }
        validateContentUri(contentUri)
        require(sizeBytes == null || sizeBytes >= 0) { "Ukuran media tidak boleh negatif." }
        require(createdAtEpochMillis >= 0) { "Waktu pembuatan tidak boleh negatif." }
    }
}

private fun validateContentUri(value: String) {
    val uri = try {
        URI(value)
    } catch (error: URISyntaxException) {
        throw IllegalArgumentException("Content URI tidak valid.", error)
    }
    require(uri.scheme?.equals("content", ignoreCase = true) == true) {
        "Content URI harus memakai skema content."
    }
    require(!uri.authority.isNullOrBlank()) {
        "Content URI harus memiliki authority."
    }
}
