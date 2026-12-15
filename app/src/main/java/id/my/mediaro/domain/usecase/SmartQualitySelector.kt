package id.my.mediaro.domain.usecase

import id.my.mediaro.domain.model.DownloadEligibility
import id.my.mediaro.domain.model.MediaCandidate
import id.my.mediaro.domain.model.MediaType

/**
 * Picks the most useful download for a user who does not want to inspect every candidate.
 * Video wins over image, image over audio; within a media type the highest resolution wins,
 * then bitrate and finally file size. Only candidates that pass [DownloadEligibility] qualify.
 */
object SmartQualitySelector {
    fun bestCandidate(candidates: List<MediaCandidate>): MediaCandidate? {
        val eligible = candidates.filter(DownloadEligibility::isEligible)
        if (eligible.isEmpty()) return null
        val videos = eligible.filter { it.mediaType == MediaType.VIDEO }
        val images = eligible.filter { it.mediaType == MediaType.IMAGE }
        val audios = eligible.filter { it.mediaType == MediaType.AUDIO }
        val pool = when {
            videos.isNotEmpty() -> videos
            images.isNotEmpty() -> images
            audios.isNotEmpty() -> audios
            else -> return null
        }
        return pool.maxWithOrNull(QUALITY_COMPARATOR)
    }

    fun bestCandidates(
        candidates: List<MediaCandidate>,
        limit: Int = 1,
    ): List<MediaCandidate> {
        if (limit <= 0) return emptyList()
        return candidates
            .filter(DownloadEligibility::isEligible)
            .sortedWith(
                compareBy<MediaCandidate> { mediaTypePriority(it.mediaType) }
                    .then(QUALITY_COMPARATOR.reversed()),
            )
            .distinctBy { it.mediaType }
            .take(limit)
    }

    fun qualitySummary(candidate: MediaCandidate): String? {
        val resolution = when {
            candidate.height != null && candidate.width != null ->
                "${candidate.height}p"

            candidate.height != null -> "${candidate.height}p"
            candidate.qualityLabel != null -> candidate.qualityLabel
            else -> null
        }
        return resolution
    }

    private val QUALITY_COMPARATOR: Comparator<MediaCandidate> = compareBy(
        { it.height ?: 0 },
        { it.width ?: 0 },
        { it.bitrateKbps ?: 0 },
        { it.fileSizeBytes ?: 0L },
    )

    private fun mediaTypePriority(mediaType: MediaType): Int = when (mediaType) {
        MediaType.VIDEO -> 0
        MediaType.IMAGE -> 1
        MediaType.AUDIO -> 2
        else -> 3
    }
}
