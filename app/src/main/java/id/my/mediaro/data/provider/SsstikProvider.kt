package id.my.mediaro.data.provider

import id.my.mediaro.data.download.network.DownloadUrlValidation
import id.my.mediaro.data.download.network.DownloadUrlValidator
import id.my.mediaro.data.network.http.MediaRoHttpClient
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.jsoup.Jsoup
import org.jsoup.nodes.Document

sealed interface SsstikResult {
    data class Success(
        val videoHdUrl: String? = null,
        val videoSdUrl: String? = null,
        val videoFallbackUrl: String? = null,
        val audioUrl: String? = null,
        val coverUrl: String? = null,
    ) : SsstikResult {
        val videoUrl: String?
            get() = videoHdUrl ?: videoSdUrl ?: videoFallbackUrl
    }

    data class Failure(
        val reason: SsstikFailureReason,
        val httpStatus: Int? = null,
    ) : SsstikResult
}

enum class SsstikFailureReason {
    INVALID_INPUT,
    LANDING_FAILED,
    TOKEN_MISSING,
    CONVERT_FAILED,
    RATE_LIMITED,
    INVALID_LINK,
    UNEXPECTED_RESPONSE,
    NETWORK_ERROR,
    TIMEOUT,
    RESPONSE_TOO_LARGE,
}

class SsstikProviderException(
    val reason: SsstikFailureReason,
    message: String,
) : IOException(message)

interface TikTokDownloadLinkResolver {
    suspend fun resolve(
        videoPageUrl: String,
        locale: String = SsstikProvider.DEFAULT_LOCALE,
    ): SsstikResult
}

/**
 * Resolves a clean TikTok media URL through ssstik.io.
 *
 * Flow: GET the landing page for the `s_tt` token, POST `/abc?url=dl`, then parse the
 * returned HTML. Session cookies are kept in-memory so the token stays valid per call.
 */
class SsstikProvider(
    private val cookieJar: CookieJar = InMemoryCookieJar(),
    private val client: OkHttpClient = defaultSsstikClient(cookieJar),
    private val baseUrl: HttpUrl = DEFAULT_BASE_URL,
    private val urlValidator: DownloadUrlValidator = DownloadUrlValidator(),
) : TikTokDownloadLinkResolver, ScraperProvider {

    override val id: String = "ssstik"
    override val displayName: String = "Server 1 (Cepat)"
    override val supportedPlatforms: Set<PlatformType> = setOf(PlatformType.TIKTOK)

    override suspend fun scrape(url: String): Result<MediaResponse> {
        return when (val result = resolve(url)) {
            is SsstikResult.Success -> {
                val streams = buildList {
                    result.videoHdUrl?.let {
                        add(MediaStream(it, MediaType.VIDEO, MediaFormat.MP4, QUALITY_HD))
                    }
                    result.videoSdUrl?.let {
                        add(MediaStream(it, MediaType.VIDEO, MediaFormat.MP4, QUALITY_SD))
                    }
                    result.videoFallbackUrl?.let {
                        add(MediaStream(it, MediaType.VIDEO, MediaFormat.MP4, QUALITY_VIDEO))
                    }
                    result.audioUrl?.let {
                        add(MediaStream(it, MediaType.AUDIO, MediaFormat.MP3, QUALITY_AUDIO))
                    }
                }
                val filtered = dropDuplicateLowerQualityStreams(
                    streams = streams,
                    client = client,
                    userAgent = DESKTOP_USER_AGENT,
                    referer = baseUrl.toString(),
                )
                if (filtered.isEmpty()) {
                    Result.failure(
                        SsstikProviderException(
                            reason = SsstikFailureReason.UNEXPECTED_RESPONSE,
                            message = SsstikFailureReason.UNEXPECTED_RESPONSE.userMessage(),
                        ),
                    )
                } else {
                    Result.success(
                        MediaResponse(
                            platform = PlatformType.TIKTOK,
                            thumbnailUrl = result.coverUrl,
                            media = filtered,
                        ),
                    )
                }
            }

            is SsstikResult.Failure -> Result.failure(
                SsstikProviderException(
                    reason = result.reason,
                    message = result.reason.userMessage(),
                ),
            )
        }
    }

    override suspend fun resolve(
        videoPageUrl: String,
        locale: String,
    ): SsstikResult = withContext(Dispatchers.IO) {
        val pageUrl = tiktokPageUrl(videoPageUrl)
            ?: return@withContext SsstikResult.Failure(SsstikFailureReason.INVALID_INPUT)
        try {
            resolveInternal(pageUrl, locale.ifBlank { DEFAULT_LOCALE })
        } catch (error: SsstikResponseTooLargeException) {
            SsstikResult.Failure(SsstikFailureReason.RESPONSE_TOO_LARGE)
        } catch (error: InterruptedIOException) {
            SsstikResult.Failure(SsstikFailureReason.TIMEOUT)
        } catch (error: IOException) {
            SsstikResult.Failure(SsstikFailureReason.NETWORK_ERROR)
        }
    }

    private fun resolveInternal(pageUrl: String, locale: String): SsstikResult {
        return execute(
            Request.Builder()
                .url(baseUrl)
                .get()
                .header(HEADER_USER_AGENT, DESKTOP_USER_AGENT)
                .header(HEADER_ACCEPT, HTML_ACCEPT)
                .header(HEADER_ACCEPT_LANGUAGE, ACCEPT_LANGUAGE)
                .build(),
        ) { response ->
            if (response.code != 200) {
                return@execute SsstikResult.Failure(
                    reason = SsstikFailureReason.LANDING_FAILED,
                    httpStatus = response.code,
                )
            }
            val token = extractToken(readBody(response, MAX_PROVIDER_RESPONSE_BYTES))
                ?: return@execute SsstikResult.Failure(SsstikFailureReason.TOKEN_MISSING)
            convert(pageUrl, locale, token)
        }
    }

    private fun convert(pageUrl: String, locale: String, token: String): SsstikResult {
        val body = FormBody.Builder()
            .add("id", pageUrl)
            .add("locale", locale)
            .add("tt", token)
            .build()
        val request = Request.Builder()
            .url(
                baseUrl.newBuilder()
                    .encodedPath("/abc")
                    .addQueryParameter("url", "dl")
                    .build(),
            )
            .post(body)
            .header(HEADER_USER_AGENT, DESKTOP_USER_AGENT)
            .header(HEADER_ACCEPT, HTML_ACCEPT)
            .header(HEADER_ACCEPT_LANGUAGE, ACCEPT_LANGUAGE)
            .header("Content-Type", "application/x-www-form-urlencoded")
            .header("HX-Request", "true")
            .header("HX-Target", "target")
            .header("Origin", origin())
            .header("Referer", baseUrl.toString())
            .build()
        return execute(request) { response ->
            if (response.code != 200) {
                return@execute SsstikResult.Failure(
                    reason = SsstikFailureReason.CONVERT_FAILED,
                    httpStatus = response.code,
                )
            }
            val trigger = response.header("hx-trigger").orEmpty()
            if (trigger == TRIGGER_LIMIT) {
                return@execute SsstikResult.Failure(
                    reason = SsstikFailureReason.RATE_LIMITED,
                    httpStatus = response.code,
                )
            }
            val html = readBody(response, MAX_PROVIDER_RESPONSE_BYTES)
            if (html.contains(RICKROLL_MARKER)) {
                return@execute SsstikResult.Failure(
                    reason = SsstikFailureReason.INVALID_LINK,
                    httpStatus = response.code,
                )
            }
            parseResult(html, token)
        }
    }

    private fun parseResult(html: String, token: String): SsstikResult {
        val document = Jsoup.parse(html, baseUrl.toString())
        var hdVideo: String? = null
        var hdPath: String? = null
        var sdVideo: String? = null
        var audio: String? = null
        val fallbackVideos = mutableListOf<String>()
        for (anchor in document.select("a[href], a[data-directurl]")) {
            val classes = anchor.className()
                .lowercase(Locale.ROOT)
                .split(CLASS_SEPARATOR)
                .filter { it.isNotEmpty() }
                .toSet()
            val href = anchor.attr("href").trim()
            when {
                CLASS_AUDIO in classes -> {
                    if (audio == null && href.isNotEmpty()) audio = validatedUrl(href)
                }

                CLASS_HD_VIDEO in classes -> {
                    val directUrl = anchor.attr("data-directurl")
                        .trim()
                        .takeIf { it.isNotEmpty() }
                    if (directUrl != null) {
                        if (hdPath == null) hdPath = directUrl
                        if (hdVideo == null) hdVideo = validatedDirectMediaUrl(directUrl)
                    }
                    if (hdVideo == null && href.isNotEmpty()) {
                        hdVideo = validatedUrl(href)
                    }
                }

                CLASS_SD_VIDEO in classes -> {
                    if (sdVideo == null && href.isNotEmpty()) sdVideo = validatedUrl(href)
                }

                href.isNotEmpty() && href.contains("$TIKCDN_HOST/ssstik/") ->
                    fallbackVideos += href
            }
        }
        if (hdVideo == null && hdPath != null) {
            hdVideo = resolveHd(document, token, hdPath)
        }
        val fallbackVideo = if (hdVideo == null && sdVideo == null) {
            fallbackVideos.firstNotNullOfOrNull(::validatedUrl)
        } else {
            null
        }
        val cover = document.selectFirst("[style*=background-image]")
            ?.let { BACKGROUND_IMAGE.find(it.attr("style"))?.groupValues?.getOrNull(1) }
            ?.trim()
            ?.trim('\'', '"')
            ?.let(::validatedUrl)
        if (hdVideo == null && sdVideo == null && fallbackVideo == null && audio == null) {
            return SsstikResult.Failure(SsstikFailureReason.UNEXPECTED_RESPONSE)
        }
        return SsstikResult.Success(
            videoHdUrl = hdVideo,
            videoSdUrl = sdVideo,
            videoFallbackUrl = fallbackVideo,
            audioUrl = audio,
            coverUrl = cover,
        )
    }

    private fun resolveHd(document: Document, token: String, path: String): String? {
        val tt = document.selectFirst("input[name=tt]")
            ?.attr("value")
            ?.trim()
            .orEmpty()
            .ifBlank { token }
        if (tt.isEmpty()) return null
        val requestUrl = baseUrl.resolve(path) ?: return null
        val body = FormBody.Builder().add("tt", tt).build()
        val request = Request.Builder()
            .url(requestUrl)
            .post(body)
            .header(HEADER_USER_AGENT, DESKTOP_USER_AGENT)
            .header(HEADER_ACCEPT, HTML_ACCEPT)
            .header(HEADER_ACCEPT_LANGUAGE, ACCEPT_LANGUAGE)
            .header("Content-Type", "application/x-www-form-urlencoded")
            .header("HX-Request", "true")
            .header("HX-Target", HD_TARGET)
            .header("HX-Include", "[name=tt]")
            .header("Origin", origin())
            .header("Referer", baseUrl.toString())
            .build()
        return try {
            execute(request) { response ->
                if (response.code != 200) return@execute null
                response.header("hx-redirect")
                    ?.let(::validatedUrl)
            }
        } catch (error: IOException) {
            null
        }
    }

    private fun extractToken(html: String): String? {
        val scriptToken = S_TT_PATTERN.find(html)?.groupValues?.getOrNull(1)?.trim()
        if (!scriptToken.isNullOrEmpty()) return scriptToken
        return Jsoup.parse(html)
            .selectFirst("input[name=tt]")
            ?.attr("value")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

    private fun tiktokPageUrl(raw: String): String? {
        val value = raw.trim()
        if (value.isEmpty()) return null
        val url = value.toHttpUrlOrNull() ?: return null
        if (!url.isHttps) return null
        val host = url.host.lowercase(Locale.ROOT)
        if (host != TIKTOK_HOST && !host.endsWith(TIKTOK_HOST_SUFFIX)) return null
        return value
    }

    private fun validatedUrl(raw: String?): String? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return null
        val absolute = baseUrl.resolve(value)?.toString() ?: return null
        return when (urlValidator.validate(absolute)) {
            is DownloadUrlValidation.Valid -> absolute
            is DownloadUrlValidation.Rejected -> null
        }
    }

    private fun validatedDirectMediaUrl(raw: String): String? {
        val value = raw.trim()
        if (!value.startsWith("https://") && !value.startsWith("http://")) return null
        val resolved = baseUrl.resolve(value) ?: return null
        if (resolved.host.equals(baseUrl.host, ignoreCase = true)) return null
        return validatedUrl(value)
    }

    private fun <T> execute(request: Request, block: (okhttp3.Response) -> T): T =
        client.newCall(request).execute().use(block)

    private fun readBody(response: Response, maxBytes: Long): String {
        val body = response.body
        if (body.contentLength() > maxBytes) {
            throw SsstikResponseTooLargeException()
        }
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(BODY_BUFFER_BYTES)
        body.byteStream().use { input ->
            var total = 0L
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                total += read
                if (total > maxBytes) {
                    throw SsstikResponseTooLargeException()
                }
                output.write(buffer, 0, read)
            }
        }
        return output.toByteArray().toString(Charsets.UTF_8)
    }

    private fun origin(): String {
        val defaultPort = if (baseUrl.isHttps) HTTPS_PORT else HTTP_PORT
        return if (baseUrl.port == defaultPort) {
            "${baseUrl.scheme}://${baseUrl.host}"
        } else {
            "${baseUrl.scheme}://${baseUrl.host}:${baseUrl.port}"
        }
    }

    internal class InMemoryCookieJar : CookieJar {
        private val cookies = linkedMapOf<String, MutableList<Cookie>>()

        @Synchronized
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            val key = url.host
            val stored = this.cookies.getOrPut(key) { mutableListOf() }
            for (cookie in cookies) {
                stored.removeAll { it.name == cookie.name && it.path == cookie.path }
                if (cookie.expiresAt > System.currentTimeMillis()) stored += cookie
            }
        }

        @Synchronized
        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            val now = System.currentTimeMillis()
            val stored = cookies[url.host] ?: return emptyList()
            stored.removeAll { it.expiresAt <= now }
            return stored.filter { it.matches(url) }
        }
    }

    companion object {
        const val DEFAULT_LOCALE = "id"
        val DEFAULT_BASE_URL: HttpUrl = "https://ssstik.io/".toHttpUrl()

        private const val DESKTOP_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"
        private const val HTML_ACCEPT = "text/html,application/xhtml+xml,*/*;q=0.8"
        private const val ACCEPT_LANGUAGE = "en-US,en;q=0.9,id;q=0.8"
        private const val HEADER_USER_AGENT = "User-Agent"
        private const val HEADER_ACCEPT = "Accept"
        private const val HEADER_ACCEPT_LANGUAGE = "Accept-Language"
        private const val TIKTOK_HOST = "tiktok.com"
        private const val TIKTOK_HOST_SUFFIX = ".tiktok.com"
        private const val TIKCDN_HOST = "tikcdn.io"
        private const val HTTPS_PORT = 443
        private const val HTTP_PORT = 80
        private const val CLASS_HD_VIDEO = "without_watermark_hd"
        private const val CLASS_SD_VIDEO = "without_watermark"
        private const val CLASS_AUDIO = "music"
        private const val HD_TARGET = "hd_download"
        private const val QUALITY_HD = "1080p"
        private const val QUALITY_SD = "720p"
        private const val QUALITY_VIDEO = "720p"
        private const val QUALITY_AUDIO = "Audio MP3"
        private val CLASS_SEPARATOR = Regex("\\s+")
        private const val TRIGGER_LIMIT = "ssslimitexceed"
        private const val RICKROLL_MARKER = "rickrolled.gif"
        private val S_TT_PATTERN = Regex("""s_tt\s*=\s*['"]([^'"]+)['"]""")
        private val BACKGROUND_IMAGE = Regex("""url\(([^)]+)\)""")
    }
}

private class SsstikResponseTooLargeException : IOException()

internal fun SsstikFailureReason.userMessage(): String = when (this) {
    SsstikFailureReason.INVALID_INPUT -> "Tautan TikTok tidak valid."
    SsstikFailureReason.INVALID_LINK ->
        "Layanan pengambil tautan tidak menemukan media untuk tautan ini. Pastikan video publik dan coba lagi."
    SsstikFailureReason.RATE_LIMITED ->
        "Layanan pengambil tautan sedang membatasi permintaan. Coba lagi nanti."
    SsstikFailureReason.NETWORK_ERROR,
    SsstikFailureReason.TIMEOUT -> "Layanan pengambil tautan tidak bisa dijangkau. Periksa jaringan lalu coba lagi."

    SsstikFailureReason.LANDING_FAILED,
    SsstikFailureReason.TOKEN_MISSING,
    SsstikFailureReason.CONVERT_FAILED,
    SsstikFailureReason.UNEXPECTED_RESPONSE,
    SsstikFailureReason.RESPONSE_TOO_LARGE -> "Layanan pengambil tautan sedang bermasalah. Coba lagi nanti."
}

private const val MAX_PROVIDER_RESPONSE_BYTES = 1L * 1024L * 1024L
private const val BODY_BUFFER_BYTES = 16 * 1024
private const val SESSION_CONNECT_TIMEOUT_SECONDS = 5L
private const val SESSION_READ_TIMEOUT_SECONDS = 8L
private const val SESSION_WRITE_TIMEOUT_SECONDS = 8L
private const val SESSION_CALL_TIMEOUT_SECONDS = 10L

private fun defaultSsstikClient(cookieJar: CookieJar): OkHttpClient =
    MediaRoHttpClient.create()
        .newBuilder()
        .cookieJar(cookieJar)
        .connectTimeout(SESSION_CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(SESSION_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .writeTimeout(SESSION_WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .callTimeout(SESSION_CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build()
