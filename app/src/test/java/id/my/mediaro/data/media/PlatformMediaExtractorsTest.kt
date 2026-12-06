package id.my.mediaro.data.media

import id.my.mediaro.domain.model.DownloadEligibility
import id.my.mediaro.domain.model.MediaFormat
import id.my.mediaro.domain.model.MediaType
import id.my.mediaro.domain.model.UrlPlatform
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlatformMediaExtractorsTest {
    private val engine = MediaTestSupport.engine()

    @Test
    fun extractsYouTubePlayerResponseWithoutCipherDecoding() {
        val result = engine.extract(
            document = MediaTestSupport.document(MediaTestSupport.fixture("youtube-player")),
            baseUrl = "https://www.youtube.com/watch?v=abc123".toHttpUrl(),
            platform = UrlPlatform.YOUTUBE,
            sourceUrl = "https://www.youtube.com/watch?v=abc123",
        )

        assertTrue(result.candidates.any { it.url == "https://cdn.example.com/yt-video.mp4" })
        assertTrue(result.candidates.any { it.url == "https://cdn.example.com/yt-audio.m4a" })
        assertTrue(result.candidates.any { it.url == "https://cdn.example.com/yt.m3u8" && it.isManifest })
        assertTrue(result.candidates.any { it.url == "https://cdn.example.com/yt-thumb.jpg" && it.isPreview })
        assertTrue(result.candidates.none { it.url.contains("cipher") })
    }

    @Test
    fun extractsTikTokUniversalData() {
        val result = engine.extract(
            document = MediaTestSupport.document(MediaTestSupport.fixture("tiktok-universal")),
            baseUrl = "https://www.tiktok.com/@mediaro/video/1".toHttpUrl(),
            platform = UrlPlatform.TIKTOK,
            sourceUrl = "https://www.tiktok.com/@mediaro/video/1",
        )

        assertTrue(result.candidates.any { it.url == "https://cdn.example.com/tiktok.mp4" })
        assertTrue(result.candidates.any { it.url == "https://cdn.example.com/tiktok-dl.mp4" })
        assertTrue(result.candidates.any { it.url == "https://cdn.example.com/tiktok-720.mp4" })
        assertTrue(result.candidates.any { it.url == "https://cdn.example.com/tiktok.jpg" && it.isPreview })
    }

    @Test
    fun linksTikTokAlternateUrlsForDownloadFallback() {
        val result = engine.extract(
            document = MediaTestSupport.document(MediaTestSupport.fixture("tiktok-universal")),
            baseUrl = "https://www.tiktok.com/@mediaro/video/1".toHttpUrl(),
            platform = UrlPlatform.TIKTOK,
            sourceUrl = "https://www.tiktok.com/@mediaro/video/1",
        )

        val play = result.candidates.first { it.url == "https://cdn.example.com/tiktok.mp4" }
        assertTrue(play.fallbackUrls.contains("https://cdn.example.com/tiktok-dl.mp4"))
        assertTrue(play.fallbackUrls.contains("https://cdn.example.com/tiktok-720.mp4"))

        val request = DownloadEligibility.requestFor(play)
        assertNotNull(request)
        assertTrue(requireNotNull(request).fallbackUrls.contains("https://cdn.example.com/tiktok-dl.mp4"))
    }

    @Test
    fun extractsTikTokReflowVariant() {
        val result = engine.extract(
            document = MediaTestSupport.document(MediaTestSupport.fixture("tiktok-reflow")),
            baseUrl = "https://www.tiktok.com/@mediaro/video/2".toHttpUrl(),
            platform = UrlPlatform.TIKTOK,
            sourceUrl = "https://www.tiktok.com/@mediaro/video/2",
        )

        val play = result.candidates.first {
            it.url.startsWith("https://cdn.example.com/reflow-play/")
        }
        assertEquals(MediaFormat.MP4, play.format)
        assertEquals(MediaType.VIDEO, play.mediaType)
        assertTrue(DownloadEligibility.isEligible(play))
        assertTrue(result.candidates.any {
            it.url.startsWith("https://cdn.example.com/reflow-download/")
        })
    }

    @Test
    fun extractsTikTokExtensionlessUrlUsingMimeTypeQuery() {
        val result = engine.extract(
            document = MediaTestSupport.document(MediaTestSupport.fixture("tiktok-extensionless")),
            baseUrl = "https://www.tiktok.com/@mediaro/video/3".toHttpUrl(),
            platform = UrlPlatform.TIKTOK,
            sourceUrl = "https://www.tiktok.com/@mediaro/video/3",
        )

        val play = result.candidates.first {
            it.url.startsWith("https://cdn.example.com/extensionless-play/")
        }
        assertEquals(MediaFormat.MP4, play.format)
        assertEquals(MediaType.VIDEO, play.mediaType)
        assertEquals("video/mp4", play.mimeType)
        assertTrue(DownloadEligibility.isEligible(play))
    }

    @Test
    fun extractsTikTokRehydrationPayloadLargerThanLegacyBudget() {
        val html = MediaTestSupport.fixture("tiktok-large-payload")
        assertTrue(html.length > 128_000)

        val result = engine.extract(
            document = MediaTestSupport.document(html),
            baseUrl = "https://www.tiktok.com/@mediaro/video/4".toHttpUrl(),
            platform = UrlPlatform.TIKTOK,
            sourceUrl = "https://www.tiktok.com/@mediaro/video/4",
        )

        assertTrue(result.candidates.any { it.url == "https://cdn.example.com/large-play.mp4" })
        assertTrue(result.candidates.any { it.url == "https://cdn.example.com/large-download.mp4" })
    }

    @Test
    fun extractsInstagramEmbeddedMedia() {
        val result = engine.extract(
            document = MediaTestSupport.document(MediaTestSupport.fixture("instagram-embedded")),
            baseUrl = "https://www.instagram.com/p/abc123/".toHttpUrl(),
            platform = UrlPlatform.INSTAGRAM,
            sourceUrl = "https://www.instagram.com/p/abc123/",
        )

        assertTrue(result.candidates.any {
            it.url == "https://cdn.example.com/instagram.mp4" && it.mediaType == MediaType.VIDEO
        })
        assertTrue(result.candidates.any {
            it.url == "https://cdn.example.com/instagram.jpg" && it.isPreview
        })
    }

    @Test
    fun extractsXVideoVariantsAndPhotoPreview() {
        val result = engine.extract(
            document = MediaTestSupport.document(MediaTestSupport.fixture("x-embedded")),
            baseUrl = "https://x.com/mediaro/status/1".toHttpUrl(),
            platform = UrlPlatform.X,
            sourceUrl = "https://x.com/mediaro/status/1",
        )

        assertTrue(result.candidates.any { it.url == "https://cdn.example.com/x.mp4" })
        assertTrue(result.candidates.any { it.url == "https://cdn.example.com/x.m3u8" && it.isManifest })
        assertTrue(result.candidates.any { it.url == "https://cdn.example.com/x.jpg" && it.isPreview })
    }

    @Test
    fun extractsRedditPackagedMedia() {
        val result = engine.extract(
            document = MediaTestSupport.document(MediaTestSupport.fixture("reddit-packaged")),
            baseUrl = "https://www.reddit.com/r/mediaro/comments/abc/".toHttpUrl(),
            platform = UrlPlatform.REDDIT,
            sourceUrl = "https://www.reddit.com/r/mediaro/comments/abc/",
        )

        assertTrue(result.candidates.any { it.url == "https://cdn.example.com/reddit.mp4" })
        assertTrue(result.candidates.any { it.url == "https://cdn.example.com/reddit.jpg" && it.isPreview })
    }

    @Test
    fun keepsFacebookAndPinterestOnTheGenericPath() {
        val html = """
            <html><head>
              <meta property="og:video" content="https://cdn.example.com/generic.mp4">
              <meta property="og:video:type" content="video/mp4">
            </head></html>
        """.trimIndent()
        val facebook = engine.extract(
            document = MediaTestSupport.document(html),
            baseUrl = "https://www.facebook.com/watch/?v=1".toHttpUrl(),
            platform = UrlPlatform.FACEBOOK,
            sourceUrl = "https://www.facebook.com/watch/?v=1",
        )
        val pinterest = engine.extract(
            document = MediaTestSupport.document(html),
            baseUrl = "https://www.pinterest.com/pin/1/".toHttpUrl(),
            platform = UrlPlatform.PINTEREST,
            sourceUrl = "https://www.pinterest.com/pin/1/",
        )

        assertTrue(facebook.candidates.any { it.url == "https://cdn.example.com/generic.mp4" })
        assertTrue(pinterest.candidates.any { it.url == "https://cdn.example.com/generic.mp4" })
    }

    @Test
    fun registryOnlyReturnsExtractorsForPlatformsWithDedicatedParsers() {
        val registry = PlatformMediaExtractorRegistry(EmbeddedJsonMediaParser())

        listOf(
            UrlPlatform.TIKTOK,
            UrlPlatform.INSTAGRAM,
            UrlPlatform.YOUTUBE,
            UrlPlatform.X,
            UrlPlatform.REDDIT,
        ).forEach { platform ->
            assertNotNull(platform.name, registry.extractorFor(platform))
        }
        assertNull(registry.extractorFor(UrlPlatform.FACEBOOK))
        assertNull(registry.extractorFor(UrlPlatform.PINTEREST))
        assertNull(registry.extractorFor(null))
    }
}
