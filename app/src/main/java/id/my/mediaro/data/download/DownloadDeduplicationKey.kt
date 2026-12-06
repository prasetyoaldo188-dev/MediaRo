package id.my.mediaro.data.download

import id.my.mediaro.domain.model.DownloadRequest
import id.my.mediaro.domain.model.MediaFormat
import id.my.mediaro.domain.model.MediaType
import id.my.mediaro.domain.model.UrlPlatform
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

object DownloadDeduplicationKey {
    fun fromRequest(request: DownloadRequest): String = from(
        sourceUrl = stableUrl(request),
        format = request.format,
        mediaType = request.mediaType,
    )

    private fun stableUrl(request: DownloadRequest): String {
        val pageUrl = request.pageUrl?.trim()
        return if (request.platform == UrlPlatform.TIKTOK && !pageUrl.isNullOrEmpty()) {
            pageUrl
        } else {
            request.sourceUrl
        }
    }

    fun from(
        sourceUrl: String,
        format: MediaFormat,
        mediaType: MediaType,
    ): String {
        val canonical = sourceUrl
            .trim()
            .toHttpUrlOrNull()
            ?.newBuilder()
            ?.fragment(null)
            ?.build()
            ?.toString()
            ?: sourceUrl.trim()
        return sha256("${format.name}|${mediaType.name}|$canonical")
    }

    private fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(StandardCharsets.UTF_8))
            .joinToString(separator = "") { byte -> "%02x".format(byte.toInt() and 0xFF) }
}
