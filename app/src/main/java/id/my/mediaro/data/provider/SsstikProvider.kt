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
import java.io.IOException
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
import org.jsoup.Jsoup

sealed interface SsstikResult {
    data class Success(
        val videoUrl: String?,
        val audioUrl: String? = null,
        val coverUrl: String? = null,
    ) : SsstikResult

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
}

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
                    result.videoUrl?.let {
                        add(MediaStream(it, MediaType.VIDEO, MediaFormat.MP4, "Video"))
                    }
                    result.audioUrl?.let {
                        add(MediaStream(it, MediaType.AUDIO, MediaFormat.MP3, "Audio"))
                    }
                }
                if (streams.isEmpty()) {
                    Result.failure(IllegalStateException("Media tidak ditemukan."))
                } else {
                    Result.success(
                        MediaResponse(
                            platform = PlatformType.TIKTOK,
                            thumbnailUrl = result.coverUrl,
                            media = streams,
                        ),
                    )
                }
            }

            is SsstikResult.Failure -> Result.failure(
                IllegalStateException("Gagal mengambil media: ${result.reason.name}"),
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
            val token = extractToken(response.body.string())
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
            val html = response.body.string()
            if (html.contains(RICKROLL_MARKER)) {
                return@execute SsstikResult.Failure(
                    reason = SsstikFailureReason.INVALID_LINK,
                    httpStatus = response.code,
                )
            }
            parseResult(html)
        }
    }

    private fun parseResult(html: String): SsstikResult {
        val document = Jsoup.parse(html, baseUrl.toString())
        var video: String? = null
        var audio: String? = null
        for (anchor in document.select("a[href]")) {
            val classes = anchor.className()
            val href = anchor.attr("href").trim()
            if (href.isEmpty()) continue
            if (classes.contains(CLASS_HD_TRIGGER)) continue
            when {
                classes.contains(CLASS_AUDIO) && audio == null -> audio = validatedUrl(href)
                classes.contains(CLASS_VIDEO) && video == null -> video = validatedUrl(href)
            }
        }
        if (video == null) {
            video = document.select("a[href]")
                .asSequence()
                .map { it.attr("href").trim() }
                .filter { it.contains("$TIKCDN_HOST/ssstik/") }
                .firstNotNullOfOrNull(::validatedUrl)
        }
        val cover = document.selectFirst("[style*=background-image]")
            ?.let { BACKGROUND_IMAGE.find(it.attr("style"))?.groupValues?.getOrNull(1) }
            ?.trim()
            ?.trim('\'', '"')
            ?.let(::validatedUrl)
        if (video == null && audio == null) {
            return SsstikResult.Failure(SsstikFailureReason.UNEXPECTED_RESPONSE)
        }
        return SsstikResult.Success(
            videoUrl = video,
            audioUrl = audio,
            coverUrl = cover,
        )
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

    private fun <T> execute(request: Request, block: (okhttp3.Response) -> T): T =
        client.newCall(request).execute().use(block)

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
        private const val CLASS_VIDEO = "without_watermark"
        private const val CLASS_HD_TRIGGER = "without_watermark_hd"
        private const val CLASS_AUDIO = "music"
        private const val TRIGGER_LIMIT = "ssslimitexceed"
        private const val RICKROLL_MARKER = "rickrolled.gif"
        private val S_TT_PATTERN = Regex("""s_tt\s*=\s*['"]([^'"]+)['"]""")
        private val BACKGROUND_IMAGE = Regex("""url\(([^)]+)\)""")
    }
}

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
