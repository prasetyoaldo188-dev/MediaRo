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
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import org.jsoup.Jsoup

/**
 * Resolves TikTok media through tikdownloader.io.
 *
 * Ported from `coflyn/scrapr` (`lib/tiktok/tikdownloader`). The endpoint answers with a JSON
 * envelope whose `data` field contains the result HTML; download anchors are parsed with Jsoup
 * and mapped to explicit 1080p/720p/Audio labels.
 */
class TikDownloaderProvider(
    private val client: OkHttpClient = defaultTikDownloaderClient(),
    private val urlValidator: DownloadUrlValidator = DownloadUrlValidator(),
) : ScraperProvider {

    override val id: String = "tikdownloader"
    override val displayName: String = "Server 2 (HD 1080p)"
    override val supportedPlatforms: Set<PlatformType> = setOf(PlatformType.TIKTOK)

    override suspend fun scrape(url: String): Result<MediaResponse> = withContext(Dispatchers.IO) {
        try {
            Result.success(scrapeInternal(url))
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: InterruptedIOException) {
            DiagnosticLogger.log(TAG, "TikDownloader TIMEOUT: ${error.message}")
            Result.failure(IOException("TikDownloader timeout.", error))
        } catch (error: Exception) {
            DiagnosticLogger.log(
                TAG,
                "TikDownloader ERROR: ${error.javaClass.simpleName}: ${error.message}",
            )
            Result.failure(error)
        }
    }

    private suspend fun scrapeInternal(rawUrl: String): MediaResponse {
        val cleanUrl = normalize(rawUrl)
            ?: throw IOException("Tautan TikTok tidak valid.")
        val payload = FormBody.Builder()
            .add("q", cleanUrl)
            .add("vt", "id")
            .build()
        val request = Request.Builder()
            .url(API_URL)
            .post(payload)
            .header("User-Agent", USER_AGENT)
            .header("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            .header("X-Requested-With", "XMLHttpRequest")
            .header("Origin", ORIGIN)
            .header("Referer", REFERER)
            .build()

        val body = execute(request) { response ->
            if (response.code != 200) {
                throw IOException("TikDownloader mengembalikan status ${response.code}.")
            }
            readBody(response, MAX_RESPONSE_BYTES)
        }
        DiagnosticLogger.log(TAG, "TikDownloader RAW: ${body.take(RAW_LOG_CHARS)}")
        val trimmed = body.trimStart()
        if (trimmed.startsWith("<")) {
            throw IOException("TikDownloader diblokir Cloudflare.")
        }
        val json = JSONObject(trimmed)
        if (json.optString("status") != "ok") {
            throw IOException(json.optString("msg").ifBlank { "TikDownloader gagal mengambil tautan." })
        }
        val html = json.optString("data")
        if (html.isBlank()) throw IOException("TikDownloader tidak mengembalikan data.")

        return parseData(html)
    }

    private suspend fun parseData(html: String): MediaResponse {
        DiagnosticLogger.log(TAG, "TikDownloader HTML: ${html.take(RAW_LOG_CHARS)}")
        val document = Jsoup.parse(html, BASE_URL.toString())
        val title = document.selectFirst(".clearfix h3")?.text()?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: document.selectFirst("h3")?.text()?.trim()?.takeIf { it.isNotEmpty() }
        val thumbnail = document.selectFirst(".image-tik img")?.attr("src")?.trim()?.takeIf {
            it.isNotEmpty()
        } ?: document.selectFirst("img")?.attr("src")?.trim()?.takeIf { it.isNotEmpty() }

        val streams = mutableListOf<MediaStream>()
        val seen = mutableSetOf<String>()
        for (anchor in document.select("a.tik-button-dl")) {
            val href = anchor.attr("href").trim()
            if (href.isEmpty()) continue
            val url = validatedUrl(href) ?: continue
            if (!seen.add(url)) continue
            val text = anchor.text().trim().lowercase(Locale.ROOT)
            when {
                text.contains("mp4 hd") || text.contains("hd") -> streams += MediaStream(
                    url = url,
                    mediaType = MediaType.VIDEO,
                    format = MediaFormat.MP4,
                    label = LABEL_1080P,
                )

                text.contains("mp4 [2]") -> streams += MediaStream(
                    url = url,
                    mediaType = MediaType.VIDEO,
                    format = MediaFormat.MP4,
                    label = LABEL_720P,
                )

                text.contains("mp4 [1]") ||
                    text.contains("without watermark") ||
                    text.contains("mp4") -> streams += MediaStream(
                    url = url,
                    mediaType = MediaType.VIDEO,
                    format = MediaFormat.MP4,
                    label = LABEL_720P,
                )

                text.contains("mp3") || text.contains("audio") -> streams += MediaStream(
                    url = url,
                    mediaType = MediaType.AUDIO,
                    format = MediaFormat.MP3,
                    label = LABEL_AUDIO,
                )
            }
        }
        val videoCount = streams.count { it.mediaType == MediaType.VIDEO }
        DiagnosticLogger.log(TAG, "TikDownloader VIDEO candidates: $videoCount")
        if (videoCount == 0 && streams.any { it.mediaType == MediaType.AUDIO }) {
            DiagnosticLogger.log(TAG, "TikDownloader AUDIO only")
        }
        if (streams.isEmpty()) {
            throw IOException("TikDownloader tidak menemukan tautan unduhan.")
        }
        val deduped = dropDuplicateLowerQualityStreams(
            streams = streams,
            client = client,
            userAgent = USER_AGENT,
            referer = REFERER,
        )
        return MediaResponse(
            platform = PlatformType.TIKTOK,
            title = title,
            thumbnailUrl = thumbnail?.let(::absoluteOrNull),
            media = deduped,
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

    private fun absoluteOrNull(raw: String): String? {
        val value = raw.trim()
        if (value.isEmpty()) return null
        return baseUrl().resolve(value)?.toString()?.let(::validatedUrl)
    }

    private fun validatedUrl(raw: String): String? {
        val value = raw.trim()
        if (value.isEmpty()) return null
        val absolute = baseUrl().resolve(value)?.toString() ?: return null
        return when (urlValidator.validate(absolute)) {
            is DownloadUrlValidation.Valid -> absolute
            is DownloadUrlValidation.Rejected -> null
        }
    }

    private fun baseUrl(): HttpUrl = BASE_URL

    private fun <T> execute(request: Request, block: (Response) -> T): T =
        client.newCall(request).execute().use(block)

    private fun readBody(response: Response, maxBytes: Long): String {
        val body = response.body
        if (body.contentLength() > maxBytes) {
            throw IOException("Respons TikDownloader terlalu besar.")
        }
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(BODY_BUFFER_BYTES)
        body.byteStream().use { input ->
            var total = 0L
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                total += read
                if (total > maxBytes) throw IOException("Respons TikDownloader terlalu besar.")
                output.write(buffer, 0, read)
            }
        }
        return output.toByteArray().toString(Charsets.UTF_8)
    }

    private companion object {
        const val TAG = "TikDownloader"
        const val RAW_LOG_CHARS = 500
        const val API_URL = "https://tikdownloader.io/api/ajaxSearch"
        const val ORIGIN = "https://tikdownloader.io"
        const val REFERER = "https://tikdownloader.io/id"
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
        const val TIKTOK_HOST = "tiktok.com"
        const val TIKTOK_HOST_SUFFIX = ".tiktok.com"
        const val LABEL_1080P = "1080p"
        const val LABEL_720P = "720p"
        const val LABEL_AUDIO = "Audio"
        const val MAX_RESPONSE_BYTES = 2L * 1024L * 1024L
        const val BODY_BUFFER_BYTES = 16 * 1024
        val BASE_URL: HttpUrl = "https://tikdownloader.io/".toHttpUrl()
        val TT_SITE_PATTERN = Regex(
            """^(?:https?://)?(?:www\.)?tt\.site/(?:t/)?""",
            RegexOption.IGNORE_CASE,
        )
    }
}

private fun defaultTikDownloaderClient(): OkHttpClient =
    MediaRoHttpClient.create()
        .newBuilder()
        .protocols(listOf(Protocol.HTTP_1_1))
        .connectTimeout(8L, TimeUnit.SECONDS)
        .readTimeout(10L, TimeUnit.SECONDS)
        .writeTimeout(10L, TimeUnit.SECONDS)
        .callTimeout(12L, TimeUnit.SECONDS)
        .build()
