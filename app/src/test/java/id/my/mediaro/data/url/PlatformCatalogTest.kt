package id.my.mediaro.data.url

import id.my.mediaro.domain.model.UrlContentKind
import id.my.mediaro.domain.model.UrlPlatform
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatformCatalogTest {

    @Test
    fun mapsSupportedHostsWithExactMatching() {
        assertEquals(UrlPlatform.TIKTOK, PlatformCatalog.platformFor("www.tiktok.com"))
        assertEquals(UrlPlatform.INSTAGRAM, PlatformCatalog.platformFor("m.instagram.com"))
        assertEquals(UrlPlatform.FACEBOOK, PlatformCatalog.platformFor("fb.watch"))
        assertEquals(UrlPlatform.YOUTUBE, PlatformCatalog.platformFor("music.youtube.com"))
        assertEquals(UrlPlatform.PINTEREST, PlatformCatalog.platformFor("pin.it"))
        assertEquals(UrlPlatform.X, PlatformCatalog.platformFor("twitter.com"))
        assertEquals(UrlPlatform.REDDIT, PlatformCatalog.platformFor("old.reddit.com"))

        assertNull(PlatformCatalog.platformFor("tiktok.com.evil.example"))
        assertNull(PlatformCatalog.platformFor("notiktok.com"))
        assertNull(PlatformCatalog.platformFor("youtube.co"))
    }

    @Test
    fun identifiesShortLinkHosts() {
        assertTrue(PlatformCatalog.isShortLink("vm.tiktok.com"))
        assertTrue(PlatformCatalog.isShortLink("vt.tiktok.com"))
        assertTrue(PlatformCatalog.isShortLink("youtu.be"))
        assertTrue(PlatformCatalog.isShortLink("fb.watch"))
        assertTrue(PlatformCatalog.isShortLink("fb.me"))
        assertTrue(PlatformCatalog.isShortLink("pin.it"))
        assertTrue(PlatformCatalog.isShortLink("t.co"))
        assertTrue(PlatformCatalog.isShortLink("redd.it"))

        assertFalse(PlatformCatalog.isShortLink("www.tiktok.com"))
        assertFalse(PlatformCatalog.isShortLink("www.youtube.com"))
    }

    @Test
    fun classifiesKnownContentPaths() {
        assertEquals(
            UrlContentKind.VIDEO,
            PlatformCatalog.classify(
                UrlPlatform.TIKTOK,
                "https://www.tiktok.com/@user/video/123".toHttpUrl(),
            ),
        )
        assertEquals(
            UrlContentKind.POST,
            PlatformCatalog.classify(
                UrlPlatform.TIKTOK,
                "https://www.tiktok.com/@user/photo/123".toHttpUrl(),
            ),
        )
        assertEquals(
            UrlContentKind.PROFILE,
            PlatformCatalog.classify(
                UrlPlatform.INSTAGRAM,
                "https://www.instagram.com/mediaro.app/".toHttpUrl(),
            ),
        )
        assertEquals(
            UrlContentKind.SHORT_VIDEO,
            PlatformCatalog.classify(
                UrlPlatform.YOUTUBE,
                "https://www.youtube.com/shorts/abc123".toHttpUrl(),
            ),
        )
        assertEquals(
            UrlContentKind.POST,
            PlatformCatalog.classify(
                UrlPlatform.X,
                "https://x.com/mediaro/status/123".toHttpUrl(),
            ),
        )
        assertEquals(
            UrlContentKind.SUBREDDIT_POST,
            PlatformCatalog.classify(
                UrlPlatform.REDDIT,
                "https://www.reddit.com/r/android/comments/abc/title/".toHttpUrl(),
            ),
        )
        assertEquals(
            UrlContentKind.PIN,
            PlatformCatalog.classify(
                UrlPlatform.PINTEREST,
                "https://www.pinterest.com/pin/123/".toHttpUrl(),
            ),
        )
    }

    @Test
    fun usesShortLinkKindBeforePathClassification() {
        assertEquals(
            UrlContentKind.SHORT_LINK,
            PlatformCatalog.classify(
                UrlPlatform.YOUTUBE,
                "https://youtu.be/abc123".toHttpUrl(),
            ),
        )
    }

    @Test
    fun leavesUnknownPathsUnclassified() {
        assertEquals(
            UrlContentKind.UNKNOWN,
            PlatformCatalog.classify(
                UrlPlatform.FACEBOOK,
                "https://www.facebook.com/login".toHttpUrl(),
            ),
        )
        assertEquals(
            UrlContentKind.UNKNOWN,
            PlatformCatalog.classify(
                null,
                "https://example.com/video/123".toHttpUrl(),
            ),
        )
    }
}
