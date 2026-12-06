package id.my.mediaro.data.media

import id.my.mediaro.domain.model.MediaFormat
import id.my.mediaro.domain.model.MediaType
import java.util.Locale
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

data class DetectedMediaFormat(
    val mediaType: MediaType,
    val format: MediaFormat,
    val mimeType: String?,
    val isManifest: Boolean,
)

class MediaFormatDetector {
    fun detect(
        mimeType: String?,
        url: String?,
        declaredFormat: String? = null,
        mediaTypeHint: MediaType? = null,
    ): DetectedMediaFormat {
        val explicitMime = normalizeMime(mimeType)
        val queryMime = mimeTypeFromQuery(url)
        val normalizedMime = when {
            explicitMime != null && formatForToken(explicitMime) != MediaFormat.UNKNOWN ->
                explicitMime

            queryMime != null -> queryMime
            else -> explicitMime
        }
        val mimeFormat = formatForToken(normalizedMime)
        val declared = formatForToken(declaredFormat)
        val extensionFormat = formatForToken(extensionOf(url))

        val known = listOfNotNull(mimeFormat, declared, extensionFormat)
            .filter { it != MediaFormat.UNKNOWN }
        val formats = known.map { it }.distinct()
        val types = known.map { it.mediaType }.filter { it != MediaType.UNKNOWN }.distinct()

        val mediaType = when {
            types.size > 1 -> MediaType.UNKNOWN
            types.size == 1 -> types.single()
            mediaTypeHint != null && mediaTypeHint != MediaType.UNKNOWN -> mediaTypeHint
            else -> MediaType.UNKNOWN
        }
        val format = when {
            formats.size > 1 -> MediaFormat.UNKNOWN
            formats.size == 1 -> formats.single()
            else -> MediaFormat.UNKNOWN
        }
        val isManifest = format == MediaFormat.HLS ||
            format == MediaFormat.DASH ||
            (normalizedMime != null && normalizedMime in MANIFEST_MIME_TYPES)

        return DetectedMediaFormat(
            mediaType = mediaType,
            format = format,
            mimeType = normalizedMime,
            isManifest = isManifest,
        )
    }

    private fun normalizeMime(value: String?): String? = value
        ?.substringBefore(';')
        ?.trim()
        ?.lowercase(Locale.ROOT)
        ?.takeIf { it.isNotEmpty() }

    private fun mimeTypeFromQuery(url: String?): String? {
        val httpUrl = url?.toHttpUrlOrNull() ?: return null
        val raw = httpUrl.queryParameter("mime_type")
            ?: httpUrl.queryParameter("mime")
            ?: return null
        val value = raw.substringBefore(';').trim().lowercase(Locale.ROOT)
        if (value.isEmpty()) return null
        val normalized = if ('/' in value) value else value.replaceFirst('_', '/')
        return normalized.takeIf { formatForToken(it) != MediaFormat.UNKNOWN }
    }

    private fun extensionOf(url: String?): String? {
        val path = url
            ?.substringBefore('?')
            ?.substringBefore('#')
            ?.substringAfterLast('/')
            ?.trim()
            .orEmpty()
        if (path.isEmpty()) return null
        val dot = path.lastIndexOf('.')
        if (dot < 0 || dot == path.lastIndex) return null
        return path.substring(dot + 1)
    }

    private fun formatForToken(token: String?): MediaFormat {
        val value = token
            ?.trim()
            ?.lowercase(Locale.ROOT)
            ?.substringBefore(';')
            ?.takeIf { it.isNotEmpty() }
            ?: return MediaFormat.UNKNOWN

        return when (value) {
            "video/mp4", "mp4", "mpeg4" -> MediaFormat.MP4
            "video/webm", "webm" -> MediaFormat.WEBM
            "video/quicktime", "mov", "qt" -> MediaFormat.MOV
            "application/vnd.apple.mpegurl",
            "application/x-mpegurl",
            "audio/mpegurl",
            "audio/x-mpegurl",
            "m3u8",
            "hls" -> MediaFormat.HLS

            "application/dash+xml", "mpd", "dash" -> MediaFormat.DASH
            "audio/mpeg", "audio/mp3", "mp3" -> MediaFormat.MP3
            "audio/aac", "audio/x-aac", "aac" -> MediaFormat.AAC
            "audio/ogg", "application/ogg", "audio/x-ogg", "ogg", "oga" -> MediaFormat.OGG
            "audio/opus", "audio/x-opus", "opus" -> MediaFormat.OPUS
            "audio/wav", "audio/x-wav", "audio/wave", "wav" -> MediaFormat.WAV
            "audio/flac", "audio/x-flac", "flac" -> MediaFormat.FLAC
            "image/jpeg", "image/jpg", "jpg", "jpeg" -> MediaFormat.JPEG
            "image/png", "png" -> MediaFormat.PNG
            "image/webp", "webp" -> MediaFormat.WEBP
            "image/gif", "gif" -> MediaFormat.GIF
            "image/avif", "avif" -> MediaFormat.AVIF
            "image/heic", "image/heif", "heic", "heif" -> MediaFormat.HEIC
            else -> MediaFormat.UNKNOWN
        }
    }

    private companion object {
        val MANIFEST_MIME_TYPES = setOf(
            "application/vnd.apple.mpegurl",
            "application/x-mpegurl",
            "application/dash+xml",
        )
    }
}
