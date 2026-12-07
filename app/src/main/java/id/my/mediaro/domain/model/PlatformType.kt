package id.my.mediaro.domain.model

enum class PlatformType(val urlPlatform: UrlPlatform) {
    TIKTOK(UrlPlatform.TIKTOK),
    INSTAGRAM(UrlPlatform.INSTAGRAM),
    YOUTUBE(UrlPlatform.YOUTUBE),
    ;

    companion object {
        fun from(urlPlatform: UrlPlatform?): PlatformType? =
            entries.firstOrNull { it.urlPlatform == urlPlatform }
    }
}
