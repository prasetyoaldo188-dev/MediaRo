package id.my.mediaro.data.media

import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

class EmbeddedJsonMediaParser(
    private val prioritizedScriptIds: Set<String> = DEFAULT_PRIORITIZED_SCRIPT_IDS,
) {
    fun scriptTexts(document: Document): List<String> = collectScriptTexts(document).texts

    fun parseJsonScripts(document: Document): List<Any> {
        val output = mutableListOf<Any>()
        for (text in scriptTexts(document)) {
            val trimmed = text.trim()
            if (!trimmed.startsWith("{") && !trimmed.startsWith("[")) continue
            parseJson(trimmed)?.let(output::add)
        }
        return output
    }

    fun parseJsonValue(value: String): Any? = parseJson(value.trim())

    fun extractObjectAfter(text: String, marker: String): JSONObject? {
        val markerIndex = text.indexOf(marker)
        if (markerIndex < 0) return null
        val start = text.indexOf('{', markerIndex + marker.length)
        if (start < 0) return null
        val end = findMatchingBrace(text, start) ?: return null
        if (end <= start) return null
        return parseJson(text.substring(start, end + 1)) as? JSONObject
    }

    fun walk(value: Any?, visit: (JSONObject) -> Unit) {
        var visited = 0
        fun walkValue(current: Any?, depth: Int) {
            if (depth > MAX_JSON_DEPTH || visited >= MAX_JSON_OBJECTS) return
            when (current) {
                is JSONObject -> {
                    visited++
                    visit(current)
                    val keys = current.keys()
                    while (keys.hasNext()) {
                        walkValue(current.opt(keys.next()), depth + 1)
                    }
                }

                is JSONArray -> {
                    for (index in 0 until current.length()) {
                        walkValue(current.opt(index), depth + 1)
                    }
                }
            }
        }
        walkValue(value, depth = 0)
    }

    fun collectObjectsWithKey(value: Any?, key: String): List<JSONObject> {
        val output = mutableListOf<JSONObject>()
        walk(value) { objectValue ->
            if (objectValue.has(key) && !objectValue.isNull(key)) output += objectValue
        }
        return output
    }

    fun findObjectWithKey(value: Any?, key: String): JSONObject? =
        collectObjectsWithKey(value, key).firstOrNull()

    fun string(value: Any?): String? = when (value) {
        is String -> value.trim().takeIf { it.isNotEmpty() }
        is Number -> value.toString()
        is JSONObject -> firstNonBlank(
            string(value.opt("url")),
            string(value.opt("contentUrl")),
        )

        else -> null
    }

    fun stringList(value: Any?): List<String> = when (value) {
        is String -> listOfNotNull(string(value))
        is JSONArray -> (0 until value.length()).mapNotNull { string(value.opt(it)) }
        else -> emptyList()
    }

    fun int(value: Any?): Int? = when (value) {
        is Number -> value.toInt().takeIf { it > 0 }
        is String -> value.trim().toIntOrNull()?.takeIf { it > 0 }
        else -> null
    }

    fun long(value: Any?): Long? = when (value) {
        is Number -> value.toLong().takeIf { it > 0 }
        is String -> value.trim().toLongOrNull()?.takeIf { it > 0 }
        else -> null
    }

    fun array(value: Any?): JSONArray? = value as? JSONArray

    fun objectValue(value: Any?): JSONObject? = value as? JSONObject

    fun firstNonBlank(vararg values: String?): String? =
        values.firstOrNull { !it.isNullOrBlank() }?.trim()

    fun isManifestMime(value: String?): Boolean {
        val normalized = value?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT) ?: return false
        return normalized in MANIFEST_MIME_TYPES
    }

    fun isTextMime(value: String?): Boolean =
        value?.trim()?.lowercase(Locale.ROOT)?.startsWith("text/") == true

    internal fun collectScriptTexts(document: Document): ScriptCollectionResult {
        val texts = mutableListOf<String>()
        val skipped = mutableListOf<SkippedScript>()
        var remaining = MAX_TOTAL_SCRIPT_CHARACTERS
        var genericCharacters = 0
        var examinedTargetScripts = 0
        var examinedGenericScripts = 0
        var limitRecorded = false
        var stop = false

        fun recordLimitOnce() {
            if (!limitRecorded) {
                skipped += SkippedScript(null, ScriptSkipReason.SCRIPT_LIMIT_REACHED, 0)
                limitRecorded = true
            }
        }

        for (script in document.select("script")) {
            if (script.attr("id") !in prioritizedScriptIds) continue
            if (remaining <= 0) {
                stop = true
                break
            }
            if (texts.size >= MAX_SCRIPTS) {
                recordLimitOnce()
                stop = true
                break
            }
            examinedTargetScripts++
            if (script.isJsonLd()) continue
            val data = script.data()
            if (data.isBlank()) continue
            if (data.length > MAX_TARGET_SCRIPT_CHARACTERS) {
                skipped += SkippedScript(
                    script.attr("id"),
                    ScriptSkipReason.TARGET_TOO_LARGE,
                    data.length,
                )
                continue
            }
            if (data.length > remaining) {
                skipped += SkippedScript(
                    script.attr("id"),
                    ScriptSkipReason.BUDGET_EXHAUSTED,
                    data.length,
                )
                break
            }
            remaining -= data.length
            texts += data
            if (remaining <= 0) {
                stop = true
                break
            }
        }

        if (!stop) {
            for (script in document.select("script")) {
                if (script.attr("id") in prioritizedScriptIds) continue
                if (remaining <= 0 || genericCharacters >= MAX_GENERIC_TOTAL_CHARACTERS) break
                if (texts.size >= MAX_SCRIPTS) {
                    recordLimitOnce()
                    break
                }
                if (examinedGenericScripts >= MAX_EXAMINED_SCRIPTS) {
                    recordLimitOnce()
                    break
                }
                examinedGenericScripts++
                if (script.isJsonLd()) continue
                val data = script.data()
                if (data.isBlank()) continue
                if (data.length > MAX_GENERIC_SCRIPT_CHARACTERS) {
                    skipped += SkippedScript(
                        null,
                        ScriptSkipReason.GENERIC_TOO_LARGE,
                        data.length,
                    )
                    continue
                }
                if (genericCharacters + data.length > MAX_GENERIC_TOTAL_CHARACTERS) {
                    skipped += SkippedScript(
                        null,
                        ScriptSkipReason.BUDGET_EXHAUSTED,
                        data.length,
                    )
                    break
                }
                if (data.length > remaining) {
                    skipped += SkippedScript(
                        null,
                        ScriptSkipReason.BUDGET_EXHAUSTED,
                        data.length,
                    )
                    break
                }
                remaining -= data.length
                genericCharacters += data.length
                texts += data
            }
        }

        return ScriptCollectionResult(
            texts = texts,
            skipped = skipped,
            examinedScripts = examinedTargetScripts + examinedGenericScripts,
            examinedGenericScripts = examinedGenericScripts,
        )
    }

    private fun Element.isJsonLd(): Boolean =
        attr("type").equals("application/ld+json", ignoreCase = true)

    private fun parseJson(value: String): Any? = try {
        JSONObject(value)
    } catch (exception: Exception) {
        try {
            JSONArray(value)
        } catch (exception: Exception) {
            null
        }
    }

    private fun findMatchingBrace(text: String, start: Int): Int? {
        var depth = 0
        var inString = false
        var escaped = false
        for (index in start until text.length) {
            val char = text[index]
            if (inString) {
                when {
                    escaped -> escaped = false
                    char == '\\' -> escaped = true
                    char == '"' -> inString = false
                }
                continue
            }
            when (char) {
                '"' -> inString = true
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return index
                }
            }
        }
        return null
    }

    companion object {
        internal val DEFAULT_PRIORITIZED_SCRIPT_IDS: Set<String> =
            setOf("__UNIVERSAL_DATA_FOR_REHYDRATION__")
        internal const val MAX_SCRIPTS = 20
        internal const val MAX_EXAMINED_SCRIPTS = 100
        internal const val MAX_TOTAL_SCRIPT_CHARACTERS = 2_000_000
        internal const val MAX_TARGET_SCRIPT_CHARACTERS = 1_500_000
        internal const val MAX_GENERIC_SCRIPT_CHARACTERS = 512_000
        internal const val MAX_GENERIC_TOTAL_CHARACTERS = 512_000
        private const val MAX_JSON_DEPTH = 8
        private const val MAX_JSON_OBJECTS = 500
        private val MANIFEST_MIME_TYPES = setOf(
            "application/vnd.apple.mpegurl",
            "application/x-mpegurl",
            "application/dash+xml",
        )
    }
}

internal data class ScriptCollectionResult(
    val texts: List<String>,
    val skipped: List<SkippedScript>,
    val examinedScripts: Int,
    val examinedGenericScripts: Int,
)

internal data class SkippedScript(
    val scriptId: String?,
    val reason: ScriptSkipReason,
    val characterCount: Int,
)

internal enum class ScriptSkipReason {
    TARGET_TOO_LARGE,
    GENERIC_TOO_LARGE,
    BUDGET_EXHAUSTED,
    SCRIPT_LIMIT_REACHED,
}
