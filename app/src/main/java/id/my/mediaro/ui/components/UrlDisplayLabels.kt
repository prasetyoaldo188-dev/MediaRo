package id.my.mediaro.ui.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import id.my.mediaro.R
import id.my.mediaro.domain.model.UrlPlatform

@StringRes
internal fun urlPlatformLabelRes(platform: UrlPlatform?): Int {
    return when (platform) {
        UrlPlatform.TIKTOK -> R.string.url_platform_tiktok
        UrlPlatform.INSTAGRAM -> R.string.url_platform_instagram
        UrlPlatform.FACEBOOK -> R.string.url_platform_facebook
        UrlPlatform.YOUTUBE -> R.string.url_platform_youtube
        UrlPlatform.PINTEREST -> R.string.url_platform_pinterest
        UrlPlatform.X -> R.string.url_platform_x
        UrlPlatform.REDDIT -> R.string.url_platform_reddit
        null -> R.string.url_platform_unknown
    }
}

@DrawableRes
internal fun urlPlatformIconRes(platform: UrlPlatform): Int {
    return when (platform) {
        UrlPlatform.TIKTOK -> R.drawable.ic_tiktok
        UrlPlatform.INSTAGRAM -> R.drawable.ic_instagram
        UrlPlatform.FACEBOOK -> R.drawable.ic_facebook
        UrlPlatform.YOUTUBE -> R.drawable.ic_youtube
        UrlPlatform.PINTEREST -> R.drawable.ic_pinterest
        UrlPlatform.X -> R.drawable.ic_x
        UrlPlatform.REDDIT -> R.drawable.ic_reddit
    }
}
