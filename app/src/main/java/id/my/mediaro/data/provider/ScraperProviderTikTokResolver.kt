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
        val video = media.firstOrNull { it.mediaType == MediaType.VIDEO }?.url
        val audio = media.firstOrNull { it.mediaType == MediaType.AUDIO }?.url
        if (video == null && audio == null) {
            return SsstikResult.Failure(SsstikFailureReason.UNEXPECTED_RESPONSE)
        }
        return SsstikResult.Success(
            videoUrl = video,
            audioUrl = audio,
            coverUrl = thumbnailUrl,
        )
    }
}
