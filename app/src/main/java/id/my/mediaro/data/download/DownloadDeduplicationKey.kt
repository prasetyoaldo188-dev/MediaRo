package id.my.mediaro.data.download

import id.my.mediaro.domain.model.DownloadRequest
import id.my.mediaro.domain.model.MediaFormat
import id.my.mediaro.domain.model.MediaType
import id.my.mediaro.domain.model.UrlPlatform
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

object DownloadDeduplicationKey {
    fun fromRequest(request: DownloadRequest): String = from(
        sourceUrl = stableUrl(request),
        format = request.format,
        mediaType = request.mediaType,
        qualityLabel = request.qualityLabel,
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
        qualityLabel: String? = null,
    ): String {
        val canonical = sourceUrl
            .trim()
            .toHttpUrlOrNull()
            ?.newBuilder()
            ?.fragment(null)
            ?.build()
            ?.toString()
            ?: sourceUrl.trim()
        val quality = qualityLabel
            ?.trim()
            ?.lowercase(Locale.ROOT)
            ?.replace(QUALITY_SEPARATOR, "-")
            ?.trim('-')
            ?.takeIf { it.isNotEmpty() }
        val payload = if (quality == null) {
            "${format.name}|${mediaType.name}|$canonical"
        } else {
            "${format.name}|${mediaType.name}|$quality|$canonical"
        }
        return sha256(payload)
    }

    private fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(StandardCharsets.UTF_8))
            .joinToString(separator = "") { byte -> "%02x".format(byte.toInt() and 0xFF) }

    private val QUALITY_SEPARATOR = Regex("""[^a-z0-9]+""")
}
