package id.my.mediaro.data.provider

import id.my.mediaro.data.url.PlatformCatalog
import id.my.mediaro.domain.model.MediaResponse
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
        if (contentKind != UrlContentKind.VIDEO && contentKind != UrlContentKind.SHORT_LINK) {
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
        for (provider in chain) {
            if (platform !in provider.supportedPlatforms) continue
            val response = try {
                provider.scrape(url).getOrNull()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                null
            } ?: continue
            return response
        }
        return null
    }
}
