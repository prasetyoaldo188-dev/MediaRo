package id.my.mediaro.data.provider

import id.my.mediaro.domain.model.MediaResponse
import id.my.mediaro.domain.model.MediaType
import id.my.mediaro.domain.model.PlatformType
import id.my.mediaro.domain.provider.ScraperProvider
import id.my.mediaro.domain.provider.ScraperProviderFactory
import kotlinx.coroutines.CancellationException

class ScraperProviderTikTokResolver(
    private val providers: ScraperProviderFactory,
    private val serverId: String = ScraperProviderFactory.DEFAULT_SERVER_ID,
    private val providerChain: List<ScraperProvider> = emptyList(),
) : TikTokDownloadLinkResolver {
    override suspend fun resolve(
        videoPageUrl: String,
        locale: String,
    ): SsstikResult {
        val chain = if (providerChain.isNotEmpty()) {
            providerChain
        } else {
            listOfNotNull(providers.provider(serverId, PlatformType.TIKTOK))
        }
        var lastFailure: SsstikResult.Failure? = null
        for (provider in chain) {
            if (PlatformType.TIKTOK !in provider.supportedPlatforms) continue
            val result = try {
                provider.scrape(videoPageUrl)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                null
            } ?: continue
            val response = result.getOrNull()
            if (response == null) {
                lastFailure = SsstikResult.Failure(
                    (result.exceptionOrNull() as? SsstikProviderException)?.reason
                        ?: SsstikFailureReason.NETWORK_ERROR,
                )
                continue
            }
            when (val converted = response.toSsstikResult()) {
                is SsstikResult.Success -> return converted
                is SsstikResult.Failure -> lastFailure = converted
            }
        }
        return lastFailure ?: SsstikResult.Failure(SsstikFailureReason.UNEXPECTED_RESPONSE)
    }

    private fun MediaResponse.toSsstikResult(): SsstikResult {
        val videos = media.filter { it.mediaType == MediaType.VIDEO }
        val hd = videos.firstOrNull { it.label.isLabel("1080p", "hd") }?.url
        val sd = videos
            .firstOrNull { it.label.isLabel("720p", "tanpa watermark", "without watermark", "normal") }
            ?.url
            ?: videos.firstOrNull { it.url != hd }?.url
        val audio = media.firstOrNull {
            it.mediaType == MediaType.AUDIO || it.label?.contains("audio", ignoreCase = true) == true
        }?.url
        if (hd == null && sd == null && audio == null) {
            return SsstikResult.Failure(SsstikFailureReason.UNEXPECTED_RESPONSE)
        }
        return SsstikResult.Success(
            videoHdUrl = hd,
            videoSdUrl = sd,
            audioUrl = audio,
            coverUrl = thumbnailUrl,
        )
    }

    private fun String?.isLabel(vararg labels: String): Boolean {
        val value = this?.trim()?.lowercase() ?: return false
        return labels.any { value == it.lowercase() }
    }
}
