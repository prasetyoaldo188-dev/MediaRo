package id.my.mediaro.util

import java.util.Locale

object MediaFileNameSanitizer {
    private const val MAX_BASE_LENGTH = 80
    private val illegalCharacters = Regex("""[\\/:*?"<>|\u0000-\u001F\u007F]""")
    private val repeatedWhitespace = Regex("""\s+""")
    private val reservedNames = setOf(
        "CON", "PRN", "AUX", "NUL",
        "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
        "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9",
    )

    fun sanitize(
        rawName: String?,
        fallbackBase: String,
        extension: String,
        knownExtensions: Collection<String> = emptyList(),
    ): String {
        val safeExtension = extension
            .trim()
            .trimStart('.')
            .lowercase(Locale.ROOT)
            .ifBlank { "bin" }
        val cleaned = cleanBase(rawName)
            .ifBlank { cleanBase(fallbackBase) }
            .ifBlank { "mediaro-media" }
            .let { removeKnownExtension(it, knownExtensions) }
            .take(MAX_BASE_LENGTH)
            .trim()
            .trimEnd('.')
            .ifBlank { "mediaro-media" }
        val reservedStem = cleaned.substringBefore('.').uppercase(Locale.ROOT)
        val safeBase = if (reservedStem in reservedNames) {
            "mediaro-$cleaned"
        } else {
            cleaned
        }
        return "$safeBase.$safeExtension"
    }

    fun sanitizeTitle(
        title: String?,
        fallbackBase: String,
        extension: String,
        knownExtensions: Collection<String> = emptyList(),
    ): String = sanitize(
        rawName = title,
        fallbackBase = fallbackBase,
        extension = extension,
        knownExtensions = knownExtensions,
    )

    fun cleanBase(value: String?): String {
        val withoutPath = value
            ?.substringAfterLast('/')
            ?.substringAfterLast('\\')
            .orEmpty()
        return withoutPath
            .replace(illegalCharacters, " ")
            .replace(repeatedWhitespace, " ")
            .trim()
            .trimStart('.')
            .trim()
    }

    private fun removeKnownExtension(value: String, knownExtensions: Collection<String>): String {
        val dot = value.lastIndexOf('.')
        if (dot <= 0 || dot == value.lastIndex) return value
        val suffix = value.substring(dot + 1).lowercase(Locale.ROOT)
        val known = knownExtensions.any { it.lowercase(Locale.ROOT) == suffix }
        return if (known) value.substring(0, dot).trim() else value
    }
}
