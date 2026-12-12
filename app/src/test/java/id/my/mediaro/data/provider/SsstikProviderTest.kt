package id.my.mediaro.data.provider

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.CookieJar
import okhttp3.OkHttpClient
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SsstikProviderTest {
    private val pageUrl = "https://www.tiktok.com/@user/video/123"

    @Test
    fun extractsTokenAndVideoUrlAndKeepsSessionCookie() = runTest {
        val server = MockWebServer()
        val certificates = certificates()
        server.useHttps(certificates.server.sslSocketFactory())
        server.start()
        try {
            server.enqueue(
                htmlResponse(
                    body = """
                        <html><head>
                        <script>var s_tt = 'token-123';</script>
                        </head></html>
                    """.trimIndent(),
                    setCookie = "session=abc; Path=/",
                ),
            )
            server.enqueue(
                htmlResponse(
                    body = resultHtml(
                        hd = "https://tikcdn.io/ssstik/v/hd",
                        video = "https://tikcdn.io/ssstik/v/abc",
                        audio = "https://tikcdn.io/ssstik/a/def",
                    ),
                    hxTrigger = "ssssuccess_videoandmp3",
                ),
            )
            val jar = SsstikProvider.InMemoryCookieJar()
            val provider = provider(server, certificates.client, jar)

            val result = provider.resolve(pageUrl, "id")

            val success = result as SsstikResult.Success
            assertEquals("https://tikcdn.io/ssstik/v/hd", success.videoHdUrl)
            assertEquals("https://tikcdn.io/ssstik/v/abc", success.videoSdUrl)
            assertEquals("https://tikcdn.io/ssstik/v/hd", success.videoUrl)
            assertEquals("https://tikcdn.io/ssstik/a/def", success.audioUrl)

            val landing = server.takeRequest()
            assertEquals("/", landing.url.encodedPath)

            val convert = server.takeRequest()
            assertEquals("POST", convert.method)
            assertEquals("/abc", convert.url.encodedPath)
            assertEquals("dl", convert.url.queryParameter("url"))
            assertTrue(convert.headers["Cookie"].orEmpty().contains("session=abc"))
            val body = convert.body?.utf8().orEmpty()
            assertTrue(body.contains("id=https%3A%2F%2Fwww.tiktok.com"))
            assertTrue(body.contains("locale=id"))
            assertTrue(body.contains("tt=token-123"))
        } finally {
            server.close()
        }
    }

    @Test
    fun fallsBackToHiddenInputToken() = runTest {
        val server = MockWebServer()
        val certificates = certificates()
        server.useHttps(certificates.server.sslSocketFactory())
        server.start()
        try {
            server.enqueue(
                htmlResponse(
                    body = """<form><input type="hidden" name="tt" value="hidden-token"></form>""",
                ),
            )
            server.enqueue(
                htmlResponse(
                    body = resultHtml(video = "https://tikcdn.io/ssstik/v/hidden"),
                    hxTrigger = "ssssuccess_videoandmp3",
                ),
            )
            val provider = provider(
                server,
                certificates.client,
                SsstikProvider.InMemoryCookieJar(),
            )

            val result = provider.resolve(pageUrl, "id")

            assertEquals(
                "https://tikcdn.io/ssstik/v/hidden",
                (result as SsstikResult.Success).videoUrl,
            )
            server.takeRequest()
            val convert = server.takeRequest()
            assertTrue(convert.body?.utf8().orEmpty().contains("tt=hidden-token"))
        } finally {
            server.close()
        }
    }

    @Test
    fun resolvesAdGatedHdButtonThroughDirectUrl() = runTest {
        val server = MockWebServer()
        val certificates = certificates()
        server.useHttps(certificates.server.sslSocketFactory())
        server.start()
        try {
            server.enqueue(htmlResponse("<script>var s_tt = 'token-123';</script>"))
            server.enqueue(
                htmlResponse(
                    body = """
                        <html><body>
                        <a href="https://tikcdn.io/ssstik/v/sd" class="download_link without_watermark">Video</a>
                        <a id="hd_download" data-directurl="/abc?url=hd" class="download_link without_watermark_hd">HD</a>
                        <input type="hidden" name="tt" value="hd-token">
                        </body></html>
                    """.trimIndent(),
                    hxTrigger = "ssssuccess_videoandmp3",
                ),
            )
            server.enqueue(
                htmlResponse(
                    body = "wait",
                    hxRedirect = "https://tikcdn.io/ssstik/hd",
                ),
            )
            val provider = provider(
                server,
                certificates.client,
                SsstikProvider.InMemoryCookieJar(),
            )

            val result = provider.resolve(pageUrl, "id")

            val success = result as SsstikResult.Success
            assertEquals("https://tikcdn.io/ssstik/hd", success.videoHdUrl)
            assertEquals("https://tikcdn.io/ssstik/v/sd", success.videoSdUrl)
            server.takeRequest()
            server.takeRequest()
            val hdRequest = server.takeRequest()
            assertEquals("/abc", hdRequest.url.encodedPath)
            assertEquals("hd", hdRequest.url.queryParameter("url"))
            assertTrue(hdRequest.body?.utf8().orEmpty().contains("tt=hd-token"))
        } finally {
            server.close()
        }
    }

    @Test
    fun readsHdUrlFromDataDirectUrlAttribute() = runTest {
        val server = MockWebServer()
        val certificates = certificates()
        server.useHttps(certificates.server.sslSocketFactory())
        server.start()
        try {
            server.enqueue(htmlResponse("<script>var s_tt = 'token-123';</script>"))
            server.enqueue(
                htmlResponse(
                    body = """
                        <html><body>
                        <a data-directurl="https://tikcdn.io/ssstik/v/direct-hd" class="download_link without_watermark_hd">HD</a>
                        <a href="https://tikcdn.io/ssstik/v/sd" class="download_link without_watermark">Video</a>
                        </body></html>
                    """.trimIndent(),
                    hxTrigger = "ssssuccess_videoandmp3",
                ),
            )
            val provider = provider(
                server,
                certificates.client,
                SsstikProvider.InMemoryCookieJar(),
            )

            val result = provider.resolve(pageUrl, "id")

            val success = result as SsstikResult.Success
            assertEquals("https://tikcdn.io/ssstik/v/direct-hd", success.videoHdUrl)
            assertEquals("https://tikcdn.io/ssstik/v/sd", success.videoSdUrl)
            assertEquals(2, server.requestCount)
        } finally {
            server.close()
        }
    }

    @Test
    fun returnsRateLimitedFailure() = runTest {
        val server = MockWebServer()
        val certificates = certificates()
        server.useHttps(certificates.server.sslSocketFactory())
        server.start()
        try {
            server.enqueue(htmlResponse("<script>s_tt = 'token';</script>"))
            server.enqueue(htmlResponse("<html></html>", hxTrigger = "ssslimitexceed"))
            val provider = provider(
                server,
                certificates.client,
                SsstikProvider.InMemoryCookieJar(),
            )

            val result = provider.resolve(pageUrl, "id")

            assertEquals(
                SsstikFailureReason.RATE_LIMITED,
                (result as SsstikResult.Failure).reason,
            )
        } finally {
            server.close()
        }
    }

    @Test
    fun reportsMissingToken() = runTest {
        val server = MockWebServer()
        val certificates = certificates()
        server.useHttps(certificates.server.sslSocketFactory())
        server.start()
        try {
            server.enqueue(htmlResponse("<html><body>no token</body></html>"))
            val provider = provider(
                server,
                certificates.client,
                SsstikProvider.InMemoryCookieJar(),
            )

            val result = provider.resolve(pageUrl, "id")

            assertEquals(
                SsstikFailureReason.TOKEN_MISSING,
                (result as SsstikResult.Failure).reason,
            )
            assertEquals(1, server.requestCount)
        } finally {
            server.close()
        }
    }

    @Test
    fun reportsOversizedResponse() = runTest {
        val server = MockWebServer()
        val certificates = certificates()
        server.useHttps(certificates.server.sslSocketFactory())
        server.start()
        try {
            server.enqueue(htmlResponse("a".repeat(1_048_577)))
            val provider = provider(
                server,
                certificates.client,
                SsstikProvider.InMemoryCookieJar(),
            )

            val result = provider.resolve(pageUrl, "id")

            assertEquals(
                SsstikFailureReason.RESPONSE_TOO_LARGE,
                (result as SsstikResult.Failure).reason,
            )
        } finally {
            server.close()
        }
    }

    @Test
    fun rejectsNonTikTokPageUrlWithoutNetwork() = runTest {
        val server = MockWebServer()
        val certificates = certificates()
        server.useHttps(certificates.server.sslSocketFactory())
        server.start()
        try {
            val provider = provider(
                server,
                certificates.client,
                SsstikProvider.InMemoryCookieJar(),
            )

            val result = provider.resolve("https://example.com/video/1", "id")

            assertEquals(
                SsstikFailureReason.INVALID_INPUT,
                (result as SsstikResult.Failure).reason,
            )
            assertEquals(0, server.requestCount)
        } finally {
            server.close()
        }
    }

    private fun provider(
        server: MockWebServer,
        certificates: HandshakeCertificates,
        cookieJar: CookieJar,
    ) = SsstikProvider(
        cookieJar = cookieJar,
        client = client(certificates, cookieJar),
        baseUrl = server.url("/"),
    )

    private fun client(
        certificates: HandshakeCertificates,
        cookieJar: CookieJar,
    ): OkHttpClient = OkHttpClient.Builder()
        .sslSocketFactory(certificates.sslSocketFactory(), certificates.trustManager)
        .cookieJar(cookieJar)
        .followRedirects(false)
        .build()

    private fun certificates(): Certificates {
        val certificate = HeldCertificate.Builder()
            .addSubjectAlternativeName("localhost")
            .addSubjectAlternativeName("127.0.0.1")
            .build()
        return Certificates(
            server = HandshakeCertificates.Builder()
                .heldCertificate(certificate)
                .build(),
            client = HandshakeCertificates.Builder()
                .addTrustedCertificate(certificate.certificate)
                .build(),
        )
    }

    private fun htmlResponse(
        body: String,
        hxTrigger: String? = null,
        hxRedirect: String? = null,
        setCookie: String? = null,
    ): MockResponse = MockResponse.Builder()
        .code(200)
        .addHeader("Content-Type", "text/html; charset=UTF-8")
        .apply {
            hxTrigger?.let { addHeader("hx-trigger", it) }
            hxRedirect?.let { addHeader("hx-redirect", it) }
            setCookie?.let { addHeader("Set-Cookie", it) }
        }
        .body(body)
        .build()

    private fun resultHtml(
        hd: String? = null,
        video: String? = null,
        audio: String? = null,
    ): String = buildString {
        append("<html><body>")
        hd?.let {
            append("""<a href="$it" class="download-button without_watermark_hd">HD</a>""")
        }
        video?.let {
            append("""<a href="$it" class="download-button without_watermark">Video</a>""")
        }
        audio?.let {
            append("""<a href="$it" class="music">Audio</a>""")
        }
        append("</body></html>")
    }

    private data class Certificates(
        val server: HandshakeCertificates,
        val client: HandshakeCertificates,
    )
}
