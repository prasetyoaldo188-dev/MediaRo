package id.my.mediaro.domain.model

data class MediaResponse(
    val platform: PlatformType,
    val title: String? = null,
    val thumbnailUrl: String? = null,
    val media: List<MediaStream> = emptyList(),
)

data class MediaStream(
    val url: String,
    val mediaType: MediaType,
    val format: MediaFormat,
    val label: String? = null,
)
