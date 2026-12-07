package id.my.mediaro.domain.provider

import id.my.mediaro.domain.model.MediaResponse
import id.my.mediaro.domain.model.PlatformType

interface ScraperProvider {
    val id: String
    val displayName: String
    val supportedPlatforms: Set<PlatformType>

    suspend fun scrape(url: String): Result<MediaResponse>
}
