package id.my.mediaro.domain.model

data class AppUpdate(
    val latestVersion: String,
    val releaseUrl: String,
    val releaseName: String? = null,
)
