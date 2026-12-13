package id.my.mediaro.data.provider

import id.my.mediaro.data.url.PlatformCatalog
import id.my.mediaro.domain.model.MediaResponse
import id.my.mediaro.domain.model.MediaStream
import id.my.mediaro.domain.model.MediaType
import id.my.mediaro.domain.model.PlatformType
import id.my.mediaro.domain.model.ScraperResult
import id.my.mediaro.domain.model.UrlContentKind
import id.my.mediaro.domain.model.UrlPlatform
import id.my.mediaro.domain.provider.ScraperProvider
import id.my.mediaro.domain.provider.ScraperProviderFactory
import id.my.mediaro.domain.repository.ScraperRepository
import kotlinx.coroutines.CancellationException
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

class ProviderFirstScraperRepository(
    private val fallback: ScraperRepository,
    private val providers: ScraperProviderFactory,
    private val mapper: ProviderMediaMapper = ProviderMediaMapper(),
    private val serverId: String = ScraperProviderFactory.DEFAULT_SERVER_ID,
    private val providerChain: List<ScraperProvider> = emptyList(),
) : ScraperRepository {
    override suspend fun scrape(url: String): ScraperResult {
        val normalized = url.trim()
        val httpUrl = normalized.toHttpUrlOrNull() ?: return fallback.scrape(url)
        val platform = PlatformCatalog.platformFor(httpUrl.host) ?: return fallback.scrape(url)
        if (platform != UrlPlatform.TIKTOK) return fallback.scrape(url)
        val contentKind = PlatformCatalog.classify(platform, httpUrl)
        if (contentKind != UrlContentKind.VIDEO &&
            contentKind != UrlContentKind.SHORT_LINK &&
            contentKind != UrlContentKind.POST
        ) {
            return fallback.scrape(url)
        }
        val response = scrapeWithChain(normalized, PlatformType.TIKTOK)
            ?: return fallback.scrape(url)
        val mapped = mapper.toScraperResult(
            pageUrl = normalized,
            platform = platform,
            response = response,
        )
        return if (mapped.isSuccess) mapped else fallback.scrape(url)
    }

    private suspend fun scrapeWithChain(
        url: String,
        platform: PlatformType,
    ): MediaResponse? {
        val chain = if (providerChain.isNotEmpty()) {
            providerChain
        } else {
            listOfNotNull(providers.provider(serverId, platform))
        }
        val media = mutableListOf<MediaStream>()
        val seenUrls = mutableSetOf<String>()
        val mergedTypes = mutableSetOf<MediaType>()
        var title: String? = null
        var titleFromVideo = false
        var thumbnailUrl: String? = null
        var thumbnailFromVideo = false

        for (provider in chain) {
            if (platform !in provider.supportedPlatforms) continue
            val response = try {
                provider.scrape(url).getOrNull()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                null
            } ?: continue
            if (response.media.isEmpty()) continue
            val responseHasVideo = response.media.any { it.mediaType == MediaType.VIDEO }
            for (stream in response.media) {
                if (seenUrls.add(normalizeUrl(stream.url))) {
                    media += stream
                    mergedTypes += stream.mediaType
                }
            }
            if (!response.title.isNullOrBlank() &&
                (title.isNullOrBlank() || (!titleFromVideo && responseHasVideo))
            ) {
                title = response.title
                titleFromVideo = responseHasVideo
            }
            if (!response.thumbnailUrl.isNullOrBlank() &&
                (thumbnailUrl.isNullOrBlank() || (!thumbnailFromVideo && responseHasVideo))
            ) {
                thumbnailUrl = response.thumbnailUrl
                thumbnailFromVideo = responseHasVideo
            }
            val hasVideo = MediaType.VIDEO in mergedTypes
            val hasImageOrAudio =
                MediaType.IMAGE in mergedTypes || MediaType.AUDIO in mergedTypes
            if (hasVideo && hasImageOrAudio) break
        }
        if (media.isEmpty()) return null
        return MediaResponse(
            platform = platform,
            title = title,
            thumbnailUrl = thumbnailUrl,
            media = media.sortedBy { mediaTypeOrder(it.mediaType) },
        )
    }

    private fun mediaTypeOrder(mediaType: MediaType): Int = when (mediaType) {
        MediaType.VIDEO -> 0
        MediaType.IMAGE -> 1
        MediaType.AUDIO -> 2
        else -> 3
    }

    private fun normalizeUrl(url: String): String {
        val trimmed = url.trim()
        return trimmed.toHttpUrlOrNull()?.toString() ?: trimmed
    }
}
