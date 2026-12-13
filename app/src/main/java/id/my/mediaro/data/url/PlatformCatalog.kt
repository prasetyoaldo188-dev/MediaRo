package id.my.mediaro.data.url

import id.my.mediaro.domain.model.UrlContentKind
import id.my.mediaro.domain.model.UrlPlatform
import java.util.Locale
import okhttp3.HttpUrl

object PlatformCatalog {
    private data class PlatformHosts(
        val platform: UrlPlatform,
        val hosts: Set<String>,
        val shortLinkHosts: Set<String>,
    )

    private val entries = listOf(
        PlatformHosts(
            platform = UrlPlatform.TIKTOK,
            hosts = setOf(
                "tiktok.com",
                "www.tiktok.com",
                "m.tiktok.com",
                "vm.tiktok.com",
                "vt.tiktok.com",
            ),
            shortLinkHosts = setOf("vm.tiktok.com", "vt.tiktok.com"),
        ),
        PlatformHosts(
            platform = UrlPlatform.INSTAGRAM,
            hosts = setOf(
                "instagram.com",
                "www.instagram.com",
                "m.instagram.com",
            ),
            shortLinkHosts = emptySet(),
        ),
        PlatformHosts(
            platform = UrlPlatform.FACEBOOK,
            hosts = setOf(
                "facebook.com",
                "www.facebook.com",
                "m.facebook.com",
                "fb.watch",
                "fb.me",
            ),
            shortLinkHosts = setOf("fb.watch", "fb.me"),
        ),
        PlatformHosts(
            platform = UrlPlatform.YOUTUBE,
            hosts = setOf(
                "youtube.com",
                "www.youtube.com",
                "m.youtube.com",
                "music.youtube.com",
                "youtu.be",
            ),
            shortLinkHosts = setOf("youtu.be"),
        ),
        PlatformHosts(
            platform = UrlPlatform.PINTEREST,
            hosts = setOf(
                "pinterest.com",
                "www.pinterest.com",
                "pin.it",
            ),
            shortLinkHosts = setOf("pin.it"),
        ),
        PlatformHosts(
            platform = UrlPlatform.X,
            hosts = setOf(
                "x.com",
                "www.x.com",
                "twitter.com",
                "www.twitter.com",
                "t.co",
            ),
            shortLinkHosts = setOf("t.co"),
        ),
        PlatformHosts(
            platform = UrlPlatform.REDDIT,
            hosts = setOf(
                "reddit.com",
                "www.reddit.com",
                "old.reddit.com",
                "new.reddit.com",
                "redd.it",
            ),
            shortLinkHosts = setOf("redd.it"),
        ),
    )

    private val platformByHost: Map<String, UrlPlatform> =
        entries.flatMap { entry -> entry.hosts.map { host -> host to entry.platform } }.toMap()

    private val shortLinkHosts: Set<String> =
        entries.flatMap { entry -> entry.shortLinkHosts }.toSet()

    private val instagramReservedPaths = setOf(
        "about",
        "accounts",
        "developer",
        "direct",
        "explore",
        "legal",
        "p",
        "reel",
        "reels",
        "stories",
        "tv",
    )

    private val facebookReservedPaths = setOf(
        "about",
        "business",
        "help",
        "login",
        "marketplace",
        "policy",
        "privacy",
        "reel",
        "reels",
        "settings",
        "share",
        "video",
        "videos",
        "watch",
    )

    private val youtubeReservedPaths = setOf(
        "about",
        "account",
        "feed",
        "playlist",
        "results",
        "shorts",
        "watch",
    )

    private val pinterestReservedPaths = setOf(
        "business",
        "explore",
        "ideas",
        "search",
        "settings",
        "today",
    )

    private val xReservedPaths = setOf(
        "compose",
        "explore",
        "home",
        "i",
        "login",
        "messages",
        "notifications",
        "privacy",
        "search",
        "settings",
        "signup",
        "tos",
    )

    fun platformFor(host: String): UrlPlatform? = platformByHost[host.lowercase(Locale.ROOT)]

    fun isShortLink(host: String): Boolean = host.lowercase(Locale.ROOT) in shortLinkHosts

    fun classify(platform: UrlPlatform?, url: HttpUrl): UrlContentKind {
        if (platform == null) return UrlContentKind.UNKNOWN
        if (isShortLink(url.host)) return UrlContentKind.SHORT_LINK

        val segments = url.pathSegments.filter { it.isNotEmpty() }
        val first = segments.firstOrNull()

        return when (platform) {
            UrlPlatform.TIKTOK -> when {
                segments.contains("video") -> UrlContentKind.VIDEO
                segments.contains("photo") -> UrlContentKind.POST
                first?.startsWith("@") == true -> UrlContentKind.PROFILE
                else -> UrlContentKind.UNKNOWN
            }

            UrlPlatform.INSTAGRAM -> when {
                first == "reel" || first == "reels" || first == "tv" -> UrlContentKind.SHORT_VIDEO
                first == "p" -> UrlContentKind.POST
                first != null && first !in instagramReservedPaths -> UrlContentKind.PROFILE
                else -> UrlContentKind.UNKNOWN
            }

            UrlPlatform.FACEBOOK -> when {
                first == "reel" || first == "reels" -> UrlContentKind.SHORT_VIDEO
                first == "watch" || first == "video" || first == "videos" -> UrlContentKind.VIDEO
                first == "profile.php" -> UrlContentKind.PROFILE
                segments.size == 1 && first != null && first !in facebookReservedPaths ->
                    UrlContentKind.PROFILE

                else -> UrlContentKind.UNKNOWN
            }

            UrlPlatform.YOUTUBE -> when {
                first == "watch" -> UrlContentKind.VIDEO
                first == "shorts" -> UrlContentKind.SHORT_VIDEO
                first == "channel" || first == "c" || first == "user" -> UrlContentKind.PROFILE
                first?.startsWith("@") == true -> UrlContentKind.PROFILE
                else -> UrlContentKind.UNKNOWN
            }

            UrlPlatform.PINTEREST -> when {
                first == "pin" -> UrlContentKind.PIN
                segments.size == 1 && first != null && first !in pinterestReservedPaths ->
                    UrlContentKind.PROFILE

                else -> UrlContentKind.UNKNOWN
            }

            UrlPlatform.X -> when {
                segments.contains("status") || segments.contains("statuses") -> UrlContentKind.POST
                segments.size == 1 && first != null && first !in xReservedPaths ->
                    UrlContentKind.PROFILE

                else -> UrlContentKind.UNKNOWN
            }

            UrlPlatform.REDDIT -> when {
                first == "r" && segments.contains("comments") -> UrlContentKind.SUBREDDIT_POST
                first == "u" || first == "user" -> UrlContentKind.PROFILE
                else -> UrlContentKind.UNKNOWN
            }
        }
    }
}
