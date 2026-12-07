package id.my.mediaro.ui.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import id.my.mediaro.R

enum class MediaRoDestination(
    @StringRes val labelRes: Int,
    @DrawableRes val iconRes: Int,
) {
    HOME(R.string.nav_home, R.drawable.ic_home),
    DOWNLOADS(R.string.nav_downloads, R.drawable.ic_download),
    FILES(R.string.nav_files, R.drawable.ic_folder),
    SETTINGS(R.string.nav_settings, R.drawable.ic_settings),
}
