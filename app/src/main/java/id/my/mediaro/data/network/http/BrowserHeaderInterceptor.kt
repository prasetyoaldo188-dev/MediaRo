package id.my.mediaro.data.network.http

import java.util.Locale
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Adds browser headers for known TikTok/Instagram media CDNs. Installed only on the
 * download client, so metadata traffic and arbitrary hosts stay untouched.
 */
class BrowserHeaderInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val referer = MediaCdnHeaderPolicy.refererFor(request.url.host)
            ?: return chain.proceed(request)
        val spoofed = request.newBuilder()
            .header(HEADER_USER_AGENT, MOBILE_USER_AGENT)
            .header(HEADER_REFERER, referer)
            .header(HEADER_ACCEPT, MEDIA_ACCEPT)
            .header(HEADER_ACCEPT_LANGUAGE, ACCEPT_LANGUAGE)
            .build()
        return chain.proceed(spoofed)
    }

    companion object {
        const val MOBILE_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
        const val MEDIA_ACCEPT = "video/mp4,video/*;q=0.9,*/*;q=0.8"
        const val ACCEPT_LANGUAGE = "en-US,en;q=0.9,id;q=0.8"

        private const val HEADER_USER_AGENT = "User-Agent"
        private const val HEADER_REFERER = "Referer"
        private const val HEADER_ACCEPT = "Accept"
        private const val HEADER_ACCEPT_LANGUAGE = "Accept-Language"
    }
}

internal object MediaCdnHeaderPolicy {
    private const val TIKTOK_REFERER = "https://www.tiktok.com/"
    private const val INSTAGRAM_REFERER = "https://www.instagram.com/"

    private val TIKTOK_CDN_SUFFIXES = listOf(
        ".tiktokcdn.com",
        ".tiktokcdn.net",
        ".tiktokcdn-us.com",
        ".tiktokcdn-eu.com",
        ".tiktokv.com",
        ".ibytedtos.com",
        ".byteoversea.com",
    )

    private val TIKTOK_MEDIA_HOST_MARKERS = listOf(
        "-webapp-prime.",
        "-webapp.",
    )

    private val INSTAGRAM_CDN_SUFFIXES = listOf(
        ".cdninstagram.com",
        ".fbcdn.net",
    )

    fun refererFor(rawHost: String): String? {
        val host = rawHost.trim().lowercase(Locale.ROOT)
        if (host.isEmpty()) return null
        return when {
            isTikTokMediaHost(host) -> TIKTOK_REFERER
            matchesSuffix(host, INSTAGRAM_CDN_SUFFIXES) -> INSTAGRAM_REFERER
            else -> null
        }
    }

    private fun isTikTokMediaHost(host: String): Boolean {
        if (matchesSuffix(host, TIKTOK_CDN_SUFFIXES)) return true
        if (!host.endsWith(".tiktok.com")) return false
        return TIKTOK_MEDIA_HOST_MARKERS.any { marker -> host.contains(marker) }
    }

    private fun matchesSuffix(host: String, suffixes: List<String>): Boolean =
        suffixes.any { suffix ->
            host == suffix.removePrefix(".") || host.endsWith(suffix)
        }
}
