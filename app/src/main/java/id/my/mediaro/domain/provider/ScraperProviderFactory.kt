package id.my.mediaro.domain.provider

import id.my.mediaro.domain.model.MediaResponse
import id.my.mediaro.domain.model.PlatformType

data class ScraperServer(
    val id: String,
    val label: String,
    val provider: ScraperProvider,
)

class ScraperProviderFactory(
    servers: List<ScraperServer>,
) {
    private val registered = servers.distinctBy { it.id }

    fun serversFor(platform: PlatformType): List<ScraperServer> =
        registered.filter { platform in it.provider.supportedPlatforms }

    fun server(serverId: String, platform: PlatformType): ScraperServer? =
        serversFor(platform).firstOrNull { it.id == serverId }

    fun provider(serverId: String, platform: PlatformType): ScraperProvider? =
        server(serverId, platform)?.provider

    suspend fun scrape(
        serverId: String,
        platform: PlatformType,
        url: String,
    ): Result<MediaResponse> {
        val provider = provider(serverId, platform)
            ?: return Result.failure(
                IllegalArgumentException("Server tidak tersedia untuk platform ini."),
            )
        return provider.scrape(url)
    }

    companion object {
        const val DEFAULT_SERVER_ID = "server-1"
    }
}
