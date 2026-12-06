package id.my.mediaro.data.download

import id.my.mediaro.domain.model.MediaFormat
import id.my.mediaro.util.MediaFileNameSanitizer
import java.net.URLDecoder

object DownloadFileNameSanitizer {
    private val knownExtensions = MediaFormat.entries.map { it.storageValue }

    fun sanitize(
        rawName: String?,
        fallbackBase: String,
        format: MediaFormat,
    ): String = MediaFileNameSanitizer.sanitize(
        rawName = rawName,
        fallbackBase = fallbackBase,
        extension = extensionFor(format),
        knownExtensions = knownExtensions,
    )

    fun parseContentDisposition(value: String?): String? {
        val header = value?.trim().orEmpty()
        if (header.isEmpty()) return null

        val extended = Regex("""(?i)filename\*\s*=\s*([^;]+)""")
            .find(header)
            ?.groupValues
            ?.getOrNull(1)
            ?.trim()
        if (extended != null) {
            decodeExtendedValue(extended)?.let { return it }
        }

        val regular = Regex("""(?i)filename\s*=\s*("([^"]*)"|[^;]+)""")
            .find(header)
            ?.groupValues
            ?.let { it.getOrNull(2)?.takeIf(String::isNotEmpty) ?: it.getOrNull(1) }
            ?.trim()
            ?.removeSurrounding("\"")
        return regular?.takeIf { it.isNotBlank() }
    }

    fun extensionFor(format: MediaFormat): String = when (format) {
        MediaFormat.MP4 -> "mp4"
        MediaFormat.WEBM -> "webm"
        MediaFormat.MOV -> "mov"
        MediaFormat.HLS -> "m3u8"
        MediaFormat.DASH -> "mpd"
        MediaFormat.MP3 -> "mp3"
        MediaFormat.AAC -> "aac"
        MediaFormat.OGG -> "ogg"
        MediaFormat.OPUS -> "opus"
        MediaFormat.WAV -> "wav"
        MediaFormat.FLAC -> "flac"
        MediaFormat.JPEG -> "jpg"
        MediaFormat.PNG -> "png"
        MediaFormat.WEBP -> "webp"
        MediaFormat.GIF -> "gif"
        MediaFormat.AVIF -> "avif"
        MediaFormat.HEIC -> "heic"
        MediaFormat.UNKNOWN -> "bin"
    }

    private fun decodeExtendedValue(value: String): String? {
        val parts = value.split('\'', limit = 3)
        if (parts.size != 3) return null
        val charset = parts[0].ifBlank { "UTF-8" }
        val encoded = parts[2]
        return runCatching { URLDecoder.decode(encoded, charset) }.getOrNull()
    }
}
