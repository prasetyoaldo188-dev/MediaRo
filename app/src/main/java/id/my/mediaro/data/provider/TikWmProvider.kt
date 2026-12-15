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
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject

class TikWmProvider(
    private val client: OkHttpClient = defaultTikWmClient(),
    private val urlValidator: DownloadUrlValidator = DownloadUrlValidator(),
) : ScraperProvider {

    override val id: String = "tikwm"
    override val displayName: String = "Server 1 (TikWM HD)"
    override val supportedPlatforms: Set<PlatformType> = setOf(PlatformType.TIKTOK)

    override suspend fun scrape(url: String): Result<MediaResponse> = withContext(Dispatchers.IO) {
        try {
            Result.success(scrapeInternal(url))
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: InterruptedIOException) {
            DiagnosticLogger.log(TAG, "TikWM TIMEOUT: ${error.message}")
            Result.failure(IOException("TikWM timeout.", error))
        } catch (error: Exception) {
            DiagnosticLogger.log(TAG, "TikWM ERROR: ${error.javaClass.simpleName}: ${error.message}")
            Result.failure(error)
        }
    }

    private suspend fun scrapeInternal(rawUrl: String): MediaResponse {
        val cleanUrl = normalize(rawUrl)
            ?: throw IOException("Tautan TikTok tidak valid.")
        val request = Request.Builder()
            .url(API_URL.newBuilder().addQueryParameter("url", cleanUrl).build())
            .get()
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .header("Referer", REFERER)
            .build()
        val body = execute(request) { response ->
            if (response.code != 200) {
                throw IOException("TikWM mengembalikan status ${response.code}.")
            }
            readBody(response, MAX_RESPONSE_BYTES)
        }
        DiagnosticLogger.log(TAG, "TikWM RAW: ${body.take(RAW_LOG_CHARS)}")
        val trimmed = body.trimStart()
        if (trimmed.startsWith("<")) {
            throw IOException("TikWM diblokir Cloudflare.")
        }
        val json = JSONObject(trimmed)
        if (json.optInt("code", -1) != 0) {
            throw IOException(json.optString("msg").ifBlank { "TikWM gagal mengambil tautan." })
        }
        val data = json.optJSONObject("data")
            ?: throw IOException("TikWM tidak mengembalikan data.")

        val hd = absoluteMediaUrl(data.optString("hdplay"))
        val play = absoluteMediaUrl(data.optString("play"))
        val audio = absoluteMediaUrl(data.optString("music"))
        val images = data.optJSONArray("images")
            ?.let { array ->
                (0 until array.length()).mapNotNull { index ->
                    absoluteMediaUrl(array.optString(index))
                }
            }
            .orEmpty()

        val streams = buildList {
            hd?.let { add(MediaStream(it, MediaType.VIDEO, MediaFormat.MP4, LABEL_1080P)) }
            play?.takeIf { it != hd }?.let {
                add(MediaStream(it, MediaType.VIDEO, MediaFormat.MP4, LABEL_720P))
            }
            images.forEachIndexed { index, image ->
                add(
                    MediaStream(
                        image,
                        MediaType.IMAGE,
                        MediaFormat.JPEG,
                        "$LABEL_PHOTO_PREFIX${index + 1}",
                    ),
                )
            }
            audio?.let { add(MediaStream(it, MediaType.AUDIO, MediaFormat.MP3, LABEL_AUDIO)) }
        }
        val videoCount = streams.count { it.mediaType == MediaType.VIDEO }
        DiagnosticLogger.log(TAG, "TikWM VIDEO candidates: $videoCount")
        if (videoCount == 0 && streams.any { it.mediaType == MediaType.AUDIO }) {
            DiagnosticLogger.log(TAG, "TikWM AUDIO only")
        }
        if (streams.isEmpty()) {
            throw IOException("TikWM tidak menemukan tautan unduhan.")
        }
        val filtered = dropDuplicateLowerQualityStreams(
            streams = streams,
            client = client,
            userAgent = USER_AGENT,
            referer = REFERER,
        )
        if (filtered.isEmpty()) {
            throw IOException("TikWM hanya mengembalikan pratinjau.")
        }
        return MediaResponse(
            platform = PlatformType.TIKTOK,
            title = data.optString("title").trim()
                .takeIf { it.isNotEmpty() && it != "null" },
            thumbnailUrl = absoluteMediaUrl(data.optString("cover")),
            media = filtered,
        )
    }

    private fun normalize(raw: String): String? {
        val value = raw.trim()
        if (value.isEmpty()) return null
        val withoutQuery = value.substringBefore('?')
        val normalized = TT_SITE_PATTERN.replace(withoutQuery) { "https://vt.tiktok.com/" }
        val url = normalized.toHttpUrlOrNull() ?: return null
        if (!url.isHttps) return null
        val host = url.host.lowercase(Locale.ROOT)
        if (host != TIKTOK_HOST && !host.endsWith(TIKTOK_HOST_SUFFIX)) return null
        return normalized
    }

    private fun absoluteMediaUrl(raw: String): String? {
        val value = raw.trim()
        if (value.isEmpty() || value == "null") return null
        val absolute = API_URL.resolve(value)?.toString() ?: return null
        return when (urlValidator.validate(absolute)) {
            is DownloadUrlValidation.Valid -> absolute
            is DownloadUrlValidation.Rejected -> null
        }
    }

    private fun <T> execute(request: Request, block: (Response) -> T): T =
        client.newCall(request).execute().use(block)

    private fun readBody(response: Response, maxBytes: Long): String {
        val body = response.body
        if (body.contentLength() > maxBytes) {
            throw IOException("Respons TikWM terlalu besar.")
        }
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(BODY_BUFFER_BYTES)
        body.byteStream().use { input ->
            var total = 0L
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                total += read
                if (total > maxBytes) throw IOException("Respons TikWM terlalu besar.")
                output.write(buffer, 0, read)
            }
        }
        return output.toByteArray().toString(Charsets.UTF_8)
    }

    private companion object {
        const val TAG = "TikWM"
        const val RAW_LOG_CHARS = 500
        const val REFERER = "https://www.tikwm.com/"
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
        const val TIKTOK_HOST = "tiktok.com"
        const val TIKTOK_HOST_SUFFIX = ".tiktok.com"
        const val LABEL_1080P = "1080p"
        const val LABEL_720P = "720p"
        const val LABEL_AUDIO = "Audio"
        const val LABEL_PHOTO_PREFIX = "Foto "
        const val MAX_RESPONSE_BYTES = 2L * 1024L * 1024L
        const val BODY_BUFFER_BYTES = 16 * 1024
        val API_URL: HttpUrl = "https://www.tikwm.com/api/".toHttpUrl()
        val TT_SITE_PATTERN = Regex(
            """^(?:https?://)?(?:www\.)?tt\.site/(?:t/)?""",
            RegexOption.IGNORE_CASE,
        )
    }
}

private fun defaultTikWmClient(): OkHttpClient =
    MediaRoHttpClient.create()
        .newBuilder()
        .connectTimeout(8L, TimeUnit.SECONDS)
        .readTimeout(10L, TimeUnit.SECONDS)
        .writeTimeout(10L, TimeUnit.SECONDS)
        .callTimeout(14L, TimeUnit.SECONDS)
        .build()
