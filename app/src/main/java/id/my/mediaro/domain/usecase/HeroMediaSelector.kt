package id.my.mediaro.domain.usecase

import id.my.mediaro.domain.model.DownloadEligibility
import id.my.mediaro.domain.model.MediaCandidate
import id.my.mediaro.domain.model.MediaType
import id.my.mediaro.domain.model.ScraperResult
import id.my.mediaro.domain.model.UrlPlatform

data class HeroMedia(
    val title: String,
    val platform: UrlPlatform?,
    val thumbnailUrl: String?,
    val previewCandidate: MediaCandidate?,
    val qualities: List<HeroQuality>,
)

data class HeroQuality(
    val candidate: MediaCandidate,
    val kind: HeroQualityKind,
    val label: String? = null,
)

enum class HeroQualityKind {
    VIDEO,
    AUDIO,
    IMAGE,
}

object HeroMediaSelector {
    private const val MIN_VIDEO_HEIGHT = 720

    fun select(result: ScraperResult): HeroMedia? {
        if (!result.isSuccess) return null
        val extraction = result.mediaExtraction ?: return null
        val eligible = extraction.candidates.filter(DownloadEligibility::isEligible)

        val videos = eligible
            .filter { it.mediaType == MediaType.VIDEO }
            .filter { candidate ->
                candidate.height == null || candidate.height >= MIN_VIDEO_HEIGHT
            }
            .groupBy { candidate ->
                candidate.height ?: candidate.qualityLabel?.lowercase() ?: candidate.id
            }
            .values
            .mapNotNull { group -> group.maxWithOrNull(VIDEO_COMPARATOR) }
            .distinctBy { it.url }
            .sortedWith(VIDEO_COMPARATOR.reversed())

        val audios = eligible
            .filter { it.mediaType == MediaType.AUDIO }
            .groupBy { candidate ->
                candidate.qualityLabel?.lowercase() ?: candidate.format.storageValue
            }
            .values
            .mapNotNull { group -> group.maxWithOrNull(AUDIO_COMPARATOR) }
            .distinctBy { it.url }
            .sortedWith(AUDIO_COMPARATOR.reversed())

        val images = eligible
            .filter { it.mediaType == MediaType.IMAGE }
            .groupBy { candidate ->
                candidate.height ?: candidate.qualityLabel?.lowercase() ?: candidate.id
            }
            .values
            .mapNotNull { group -> group.maxWithOrNull(IMAGE_COMPARATOR) }
            .distinctBy { it.url }
            .sortedWith(IMAGE_COMPARATOR.reversed())

        val heroCandidate = videos.firstOrNull()
            ?: audios.firstOrNull()
            ?: images.firstOrNull()
            ?: return null

        val qualities = buildList {
            videos.forEach { candidate ->
                add(
                    HeroQuality(
                        candidate = candidate,
                        kind = HeroQualityKind.VIDEO,
                        label = candidate.height?.let { "${it}p" }
                            ?: candidate.qualityLabel?.takeIf { it.isNotBlank() },
                    ),
                )
            }
            audios.forEach { candidate ->
                add(
                    HeroQuality(
                        candidate = candidate,
                        kind = HeroQualityKind.AUDIO,
                        label = candidate.qualityLabel?.takeIf { it.isNotBlank() },
                    ),
                )
            }
            if (videos.isEmpty() && audios.isEmpty()) {
                images.forEach { candidate ->
                    add(
                        HeroQuality(
                            candidate = candidate,
                            kind = HeroQualityKind.IMAGE,
                            label = candidate.height?.let { "${it}p" }
                                ?: candidate.qualityLabel?.takeIf { it.isNotBlank() },
                        ),
                    )
                }
            }
        }
        if (qualities.isEmpty()) return null

        val thumbnailUrl = result.metadata.previewImageUrl
            ?.takeIf { it.isNotBlank() }
            ?: heroCandidate.url.takeIf { heroCandidate.mediaType == MediaType.IMAGE }
        val title = result.metadata.title
            ?.takeIf { it.isNotBlank() }
            ?: heroCandidate.title?.takeIf { it.isNotBlank() }
            ?: result.requestUrl
        val platform = result.platform
            ?: extraction.platform
            ?: heroCandidate.platform

        return HeroMedia(
            title = title,
            platform = platform,
            thumbnailUrl = thumbnailUrl,
            previewCandidate = heroCandidate.takeIf {
                it.mediaType == MediaType.VIDEO || it.mediaType == MediaType.AUDIO
            },
            qualities = qualities,
        )
    }

    private val VIDEO_COMPARATOR: Comparator<MediaCandidate> = compareBy(
        { it.height ?: 0 },
        { it.width ?: 0 },
        { it.bitrateKbps ?: 0 },
        { it.fileSizeBytes ?: 0L },
    )

    private val AUDIO_COMPARATOR: Comparator<MediaCandidate> = compareBy(
        { it.bitrateKbps ?: 0 },
        { it.fileSizeBytes ?: 0L },
    )

    private val IMAGE_COMPARATOR: Comparator<MediaCandidate> = compareBy(
        { it.height ?: 0 },
        { it.width ?: 0 },
        { it.fileSizeBytes ?: 0L },
    )
}
