package id.my.mediaro.data.provider

import id.my.mediaro.domain.model.MediaResponse
import id.my.mediaro.domain.model.MediaType
import id.my.mediaro.domain.model.PlatformType
import id.my.mediaro.domain.provider.ScraperProviderFactory

class ScraperProviderTikTokResolver(
    private val providers: ScraperProviderFactory,
    private val serverId: String = ScraperProviderFactory.DEFAULT_SERVER_ID,
) : TikTokDownloadLinkResolver {
    override suspend fun resolve(
        videoPageUrl: String,
        locale: String,
    ): SsstikResult {
        val provider = providers.provider(serverId, PlatformType.TIKTOK)
            ?: return SsstikResult.Failure(SsstikFailureReason.UNEXPECTED_RESPONSE)
        val result = provider.scrape(videoPageUrl)
        val response = result.getOrNull()
            ?: return SsstikResult.Failure(
                (result.exceptionOrNull() as? SsstikProviderException)?.reason
                    ?: SsstikFailureReason.NETWORK_ERROR,
            )
        return response.toSsstikResult()
    }

    private fun MediaResponse.toSsstikResult(): SsstikResult {
        val videos = media.filter { it.mediaType == MediaType.VIDEO }
        val hd = videos.firstOrNull { it.label.equals("HD", ignoreCase = true) }?.url
        val sd = videos
            .firstOrNull { it.label.equals("Tanpa Watermark", ignoreCase = true) }
            ?.url
            ?: videos.firstOrNull { it.url != hd }?.url
        val audio = media.firstOrNull { it.mediaType == MediaType.AUDIO }?.url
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
}
