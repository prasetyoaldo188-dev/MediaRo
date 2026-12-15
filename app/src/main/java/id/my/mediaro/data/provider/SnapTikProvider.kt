package id.my.mediaro.data.provider

import id.my.mediaro.data.download.network.DownloadUrlValidation
import id.my.mediaro.data.download.network.DownloadUrlValidator
import id.my.mediaro.data.network.http.MediaRoHttpClient
import id.my.mediaro.data.utils.DiagnosticLogger
import id.my.mediaro.domain.model.MediaFormat
import id.my.mediaro.domain.model.MediaResponse
import id.my.mediaro.domain.model.MediaStream
import id.my.mediaro.domain.model.MediaType
import id.my.mediaro.domain.model.PlatformType
import id.my.mediaro.domain.provider.ScraperProvider
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.security.MessageDigest
import java.util.Base64
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject

/**
 * Resolves TikTok media through snaptik.app.
 *
 * Ported from `coflyn/scrapr` (`lib/tiktok/snaptik`): fetch an encrypted solvable challenge from
 * `/api/token`, decrypt it with AES-256-CBC, answer the challenge, then call `/api/extract` with
 * the resulting `X-Verify` header.
 */
class SnapTikProvider(
    private val client: OkHttpClient = defaultSnapTikClient(),
    private val urlValidator: DownloadUrlValidator = DownloadUrlValidator(),
) : ScraperProvider {

    override val id: String = "snaptik"
    override val displayName: String = "Server 3 (SnapTik)"
    override val supportedPlatforms: Set<PlatformType> = setOf(PlatformType.TIKTOK)

    override suspend fun scrape(url: String): Result<MediaResponse> = withContext(Dispatchers.IO) {
        try {
            Result.success(scrapeInternal(url))
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: InterruptedIOException) {
            DiagnosticLogger.log(TAG, "SnapTik TIMEOUT: ${error.message}")
            Result.failure(IOException("SnapTik timeout.", error))
        } catch (error: Exception) {
            DiagnosticLogger.log(TAG, "SnapTik ERROR: ${error.javaClass.simpleName}: ${error.message}")
            Result.failure(error)
        }
    }

    private suspend fun scrapeInternal(rawUrl: String): MediaResponse {
        val cleanUrl = normalize(rawUrl)
            ?: throw IOException("Tautan TikTok tidak valid.")

        val tokenBody = execute(
            Request.Builder()
                .url(tokenUrl())
                .post(EMPTY_JSON.toRequestBody(JSON_MEDIA_TYPE))
                .header("User-Agent", USER_AGENT)
                .header("Referer", BASE_URL.toString())
                .header("Origin", ORIGIN)
                .header("X-Requested-With", "XMLHttpRequest")
                .header("Content-Type", "application/json")
                .build(),
        ) { response ->
            if (response.code != 200) {
                throw IOException("SnapTik token gagal: ${response.code}.")
            }
            readBody(response, MAX_RESPONSE_BYTES)
        }
        DiagnosticLogger.log(TAG, "SnapTik TOKEN RAW: ${tokenBody.take(RAW_LOG_CHARS)}")
        val tokenJson = JSONObject(tokenBody)
        val id = tokenJson.optString("id")
        val encrypted = tokenJson.optString("p")
        if (id.isBlank() || encrypted.isBlank()) {
            throw IOException("SnapTik tidak mengembalikan token.")
        }

        val challenge = JSONObject(decryptAes(id, encrypted))
        val extra = challenge.opt("_e")?.toString().orEmpty()
        val header = challenge.opt("_h")?.toString().orEmpty()
        challenge.remove("_e")
        challenge.remove("_h")
        val answer = solveChallenge(challenge)
        val verify = "$id:$answer:$extra:$header"

        val extractUrl = extractUrl(cleanUrl)
        val extractBody = execute(
            Request.Builder()
                .url(extractUrl)
                .get()
                .header("User-Agent", USER_AGENT)
                .header("Referer", BASE_URL.toString())
                .header("Origin", ORIGIN)
                .header("X-Requested-With", "XMLHttpRequest")
                .header("X-Verify", verify)
                .build(),
        ) { response ->
            if (response.code != 200) {
                throw IOException("SnapTik extract gagal: ${response.code}.")
            }
            readBody(response, MAX_RESPONSE_BYTES)
        }
        DiagnosticLogger.log(TAG, "SnapTik EXTRACT RAW: ${extractBody.take(RAW_LOG_CHARS)}")
        val extractJson = JSONObject(extractBody)
        if (!extractJson.optBoolean("success")) {
            throw IOException(
                extractJson.optString("message").ifBlank { "SnapTik tidak menemukan media." },
            )
        }
        val info = extractJson.optJSONObject("data")
            ?: throw IOException("SnapTik tidak mengembalikan data.")
        return toResponse(info)
    }

    private suspend fun toResponse(info: JSONObject): MediaResponse {
        val streams = mutableListOf<MediaStream>()
        val seen = mutableSetOf<String>()

        val hd = info.optString("hdDownloadUrl").trim()
            .takeIf { it.isNotEmpty() }
            ?.let(::absoluteMediaUrl)
        if (hd != null && seen.add(hd)) {
            streams += MediaStream(hd, MediaType.VIDEO, MediaFormat.MP4, LABEL_1080P)
        }
        val normal = info.optString("downloadUrl").trim()
            .takeIf { it.isNotEmpty() }
            ?.let(::absoluteMediaUrl)
        if (normal != null && seen.add(normal)) {
            streams += MediaStream(normal, MediaType.VIDEO, MediaFormat.MP4, LABEL_720P)
        }
        val videoCount = streams.count { it.mediaType == MediaType.VIDEO }
        DiagnosticLogger.log(TAG, "SnapTik VIDEO candidates: $videoCount")
        if (videoCount == 0 && streams.any { it.mediaType == MediaType.AUDIO }) {
            DiagnosticLogger.log(TAG, "SnapTik AUDIO only")
        }
        if (streams.isEmpty()) {
            throw IOException("SnapTik tidak menemukan tautan unduhan.")
        }
        val deduped = dropDuplicateLowerQualityStreams(
            streams = streams,
            client = client,
            userAgent = USER_AGENT,
            referer = BASE_URL.toString(),
        )
        return MediaResponse(
            platform = PlatformType.TIKTOK,
            title = info.optString("title").trim().takeIf { it.isNotEmpty() },
            thumbnailUrl = absoluteMediaUrl(info.optString("thumbnail")),
            media = deduped,
        )
    }

    private fun solveChallenge(challenge: JSONObject): Long = when (challenge.optString("t")) {
        "b" -> ((challenge.optLong("a") xor challenge.optLong("b")) shr
            challenge.optInt("s")) and 0xFFL

        "r" -> {
            val values = challenge.optJSONArray("n") ?: JSONArray()
            var sum = 0L
            for (index in 0 until values.length()) {
                sum += values.optLong(index)
            }
            sum * 2L + 1L
        }

        "c" -> {
            val word = challenge.optString("w")
            val index = challenge.optInt("i")
            val code = if (index in word.indices) word[index].code.toLong() else 0L
            code * challenge.optLong("m")
        }

        "m" -> ((challenge.optLong("a") + challenge.optLong("b")) % 100L) * challenge.optLong("c")
        "n" -> {
            val a = challenge.optLong("a")
            val b = challenge.optLong("b")
            val c = challenge.optLong("c")
            a * b + b * c + c * a - a
        }

        else -> throw IOException("SnapTik challenge tidak dikenal.")
    }

    private fun decryptAes(id: String, encryptedBase64: String): String {
        val data = try {
            Base64.getDecoder().decode(encryptedBase64)
        } catch (error: IllegalArgumentException) {
            throw IOException("Token SnapTik tidak valid.", error)
        }
        if (data.size <= AES_IV_BYTES) throw IOException("Token SnapTik terlalu pendek.")
        val iv = data.copyOfRange(0, AES_IV_BYTES)
        val payload = data.copyOfRange(AES_IV_BYTES, data.size)
        val key = MessageDigest.getInstance("SHA-256")
            .digest("$SALT:$id".toByteArray(Charsets.UTF_8))
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        return String(cipher.doFinal(payload), Charsets.UTF_8)
    }

    private fun normalize(raw: String): String? {
        val value = raw.trim()
        if (value.isEmpty()) return null
        val normalized = TT_SITE_PATTERN.replace(value) { "https://vt.tiktok.com/" }
        val url = normalized.toHttpUrlOrNull() ?: return null
        if (!url.isHttps) return null
        val host = url.host.lowercase(Locale.ROOT)
        if (host != TIKTOK_HOST && !host.endsWith(TIKTOK_HOST_SUFFIX)) return null
        return normalized
    }

    private fun absoluteMediaUrl(raw: String): String? {
        val value = raw.trim()
        if (value.isEmpty()) return null
        val absolute = baseUrl().resolve(value)?.toString() ?: return null
        return when (urlValidator.validate(absolute)) {
            is DownloadUrlValidation.Valid -> absolute
            is DownloadUrlValidation.Rejected -> null
        }
    }

    private fun tokenUrl(): HttpUrl = baseUrl().newBuilder().encodedPath("/api/token").build()

    private fun extractUrl(pageUrl: String): HttpUrl = baseUrl().newBuilder()
        .encodedPath("/api/extract")
        .addQueryParameter("url", pageUrl)
        .build()

    private fun baseUrl(): HttpUrl = BASE_URL

    private fun <T> execute(request: Request, block: (Response) -> T): T =
        client.newCall(request).execute().use(block)

    private fun readBody(response: Response, maxBytes: Long): String {
        val body = response.body
        if (body.contentLength() > maxBytes) {
            throw IOException("Respons SnapTik terlalu besar.")
        }
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(BODY_BUFFER_BYTES)
        body.byteStream().use { input ->
            var total = 0L
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                total += read
                if (total > maxBytes) throw IOException("Respons SnapTik terlalu besar.")
                output.write(buffer, 0, read)
            }
        }
        return output.toByteArray().toString(Charsets.UTF_8)
    }

    private companion object {
        const val TAG = "SnapTik"
        const val RAW_LOG_CHARS = 500
        const val SALT = "sn4pt1k_v3r1fy2026"
        const val ORIGIN = "https://snaptik.app"
        const val EMPTY_JSON = "{}"
        const val AES_IV_BYTES = 16
        const val LABEL_1080P = "1080p"
        const val LABEL_720P = "720p"
        const val TIKTOK_HOST = "tiktok.com"
        const val TIKTOK_HOST_SUFFIX = ".tiktok.com"
        const val MAX_RESPONSE_BYTES = 2L * 1024L * 1024L
        const val BODY_BUFFER_BYTES = 16 * 1024
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
        val JSON_MEDIA_TYPE = "application/json".toMediaType()
        val BASE_URL: HttpUrl = "https://snaptik.app/".toHttpUrl()
        val TT_SITE_PATTERN = Regex(
            """^(?:https?://)?(?:www\.)?tt\.site/(?:t/)?""",
            RegexOption.IGNORE_CASE,
        )
    }
}

private fun defaultSnapTikClient(): OkHttpClient =
    MediaRoHttpClient.create()
        .newBuilder()
        .connectTimeout(8L, TimeUnit.SECONDS)
        .readTimeout(10L, TimeUnit.SECONDS)
        .writeTimeout(10L, TimeUnit.SECONDS)
        .callTimeout(14L, TimeUnit.SECONDS)
        .build()
