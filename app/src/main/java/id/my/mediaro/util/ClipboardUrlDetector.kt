package id.my.mediaro.util

import id.my.mediaro.data.url.UrlCandidateExtractor
import id.my.mediaro.data.url.UrlDetectionRepositoryImpl
import id.my.mediaro.domain.model.UrlDetectionStatus

/**
 * Reads clipboard/share text and returns the first URL that MediaRo can actually handle.
 * The check is local and synchronous, so it never touches the network.
 */
object ClipboardUrlDetector {
    private val repository = UrlDetectionRepositoryImpl()

    fun detect(text: String?): String? {
        val trimmed = text?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val candidates = UrlCandidateExtractor.extract(trimmed)
        for (candidate in candidates) {
            val result = repository.detectCandidate(candidate)
            val detected = result.detectedUrl ?: continue
            if (result.status.isHandledPlatform()) {
                return detected.normalizedUrl
            }
        }
        return null
    }

    private fun UrlDetectionStatus.isHandledPlatform(): Boolean = when (this) {
        UrlDetectionStatus.RECOGNIZED,
        UrlDetectionStatus.SHORT_LINK_RECOGNIZED,
        UrlDetectionStatus.VALID,
        -> true

        else -> false
    }
}
