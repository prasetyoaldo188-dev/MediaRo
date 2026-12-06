package id.my.mediaro.data.network.http

import okhttp3.Headers
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BrowserHeaderInterceptorTest {

    @Test
    fun spoofsTikTokMediaCdnRequest() {
        val headers = capture("https://v16-webapp-prime.tiktok.com/video.mp4?mime_type=video_mp4")

        assertEquals(BrowserHeaderInterceptor.MOBILE_USER_AGENT, headers["User-Agent"])
        assertEquals("https://www.tiktok.com/", headers["Referer"])
        assertEquals(BrowserHeaderInterceptor.MEDIA_ACCEPT, headers["Accept"])
        assertEquals(BrowserHeaderInterceptor.ACCEPT_LANGUAGE, headers["Accept-Language"])
        assertEquals("identity", headers["Accept-Encoding"])
        assertEquals("bytes=0-", headers["Range"])
    }

    @Test
    fun spoofsInstagramCdnRequest() {
        val headers = capture("https://scontent.cdninstagram.com/v/t51/video.mp4")

        assertEquals(BrowserHeaderInterceptor.MOBILE_USER_AGENT, headers["User-Agent"])
        assertEquals("https://www.instagram.com/", headers["Referer"])
    }

    @Test
    fun spoofsInstagramMediaServedFromFbcdn() {
        val headers = capture("https://instagram.fabc1-1.fna.fbcdn.net/v/t51/video.mp4")

        assertEquals(BrowserHeaderInterceptor.MOBILE_USER_AGENT, headers["User-Agent"])
        assertEquals("https://www.instagram.com/", headers["Referer"])
    }

    @Test
    fun leavesArbitraryHostsUntouched() {
        val headers = capture("https://cdn.example.com/video.mp4")

        assertEquals("MediaRo/test", headers["User-Agent"])
        assertNull(headers["Referer"])
        assertNull(headers["Accept-Language"])
    }

    @Test
    fun doesNotSpoofPlatformMetadataHosts() {
        val headers = capture("https://www.tiktok.com/@mediaro/video/1")

        assertEquals("MediaRo/test", headers["User-Agent"])
        assertNull(headers["Referer"])
    }

    private fun capture(url: String): Headers {
        var captured: Headers? = null
        val terminal = object : Interceptor {
            override fun intercept(chain: Interceptor.Chain): Response {
                captured = chain.request().headers
                return Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("ok".toResponseBody("text/plain".toMediaType()))
                    .build()
            }
        }
        val client = OkHttpClient.Builder()
            .addInterceptor(BrowserHeaderInterceptor())
            .addInterceptor(terminal)
            .build()
        client.newCall(
            Request.Builder()
                .url(url)
                .header("User-Agent", "MediaRo/test")
                .header("Accept-Encoding", "identity")
                .header("Range", "bytes=0-")
                .build(),
        ).execute().use { response ->
            assertEquals(200, response.code)
        }
        return requireNotNull(captured)
    }
}
