package id.my.mediaro.data.provider

import id.my.mediaro.domain.model.MediaFormat
import id.my.mediaro.domain.model.MediaResponse
import id.my.mediaro.domain.model.MediaStream
import id.my.mediaro.domain.model.MediaType
import id.my.mediaro.domain.model.PlatformType
import id.my.mediaro.domain.model.ScraperResult
import id.my.mediaro.domain.model.ScraperStatus
import id.my.mediaro.domain.provider.ScraperProvider
import id.my.mediaro.domain.provider.ScraperProviderFactory
import id.my.mediaro.domain.repository.ScraperRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderFirstScraperRepositoryTest {
    private val pageUrl = "https://www.tiktok.com/@user/video/123"

    @Test
    fun continuesPastAudioOnlyProviderAndMergesVideo() = runTest {
        val fallback = CountingFallback()
        val repository = repository(
            fallback = fallback,
            providers = listOf(
                FakeProvider("audio-only") {
                    MediaStream("https://cdn.example.com/audio.mp3", MediaType.AUDIO, MediaFormat.MP3, "Audio")
                },
                FakeProvider("video") {
                    MediaStream("https://cdn.example.com/video.mp4", MediaType.VIDEO, MediaFormat.MP4, "1080p")
                },
            ),
        )

        val result = repository.scrape(pageUrl)

        assertTrue(result.isSuccess)
        assertEquals(
            listOf(MediaType.VIDEO, MediaType.AUDIO),
            result.mediaExtraction?.candidates?.map { it.mediaType },
        )
        assertEquals(0, fallback.calls)
    }

    @Test
    fun keepsImageCarouselWhenProviderReturnsNoVideo() = runTest {
        val fallback = CountingFallback()
        val repository = repository(
            fallback = fallback,
            providers = listOf(
                FakeProvider("carousel") {
                    MediaStream("https://cdn.example.com/photo-1.jpg", MediaType.IMAGE, MediaFormat.JPEG, "Foto 1")
                },
                FakeProvider("carousel") {
                    MediaStream("https://cdn.example.com/photo-2.jpg", MediaType.IMAGE, MediaFormat.JPEG, "Foto 2")
                },
            ),
        )

        val result = repository.scrape(pageUrl)

        assertTrue(result.isSuccess)
        val candidates = result.mediaExtraction?.candidates.orEmpty()
        assertEquals(
            listOf("Foto 1", "Foto 2"),
            candidates.map { it.qualityLabel },
        )
        assertEquals(0, fallback.calls)
    }

    @Test
    fun deduplicatesMergedStreamsByUrl() = runTest {
        val repository = repository(
            fallback = CountingFallback(),
            providers = listOf(
                FakeProvider("first") {
                    MediaStream("https://cdn.example.com/video.mp4", MediaType.VIDEO, MediaFormat.MP4, "1080p")
                },
                FakeProvider("duplicate") {
                    MediaStream("https://cdn.example.com/video.mp4", MediaType.VIDEO, MediaFormat.MP4, "1080p")
                },
            ),
        )

        val result = repository.scrape(pageUrl)

        assertEquals(1, result.mediaExtraction?.candidates?.size)
    }

    @Test
    fun chainContinuesPast720pVideoWhenHdAvailableFromLaterProvider() = runTest {
        val repository = repository(
            fallback = CountingFallback(),
            providers = listOf(
                ResponseProvider(
                    id = "tikwm",
                    streams = listOf(
                        MediaStream(
                            "https://cdn.example.com/video-720.mp4",
                            MediaType.VIDEO,
                            MediaFormat.MP4,
                            "720p",
                        ),
                        MediaStream(
                            "https://cdn.example.com/audio.mp3",
                            MediaType.AUDIO,
                            MediaFormat.MP3,
                            "Audio MP3",
                        ),
                    ),
                ),
                ResponseProvider(
                    id = "ssstik",
                    streams = listOf(
                        MediaStream(
                            "https://cdn.example.com/video-1080.mp4",
                            MediaType.VIDEO,
                            MediaFormat.MP4,
                            "1080p",
                        ),
                    ),
                ),
            ),
        )

        val result = repository.scrape(pageUrl)

        val labels = result.mediaExtraction?.candidates
            ?.mapNotNull { it.qualityLabel }
            ?.toSet()
            .orEmpty()
        assertTrue("1080p" in labels)
        assertTrue("720p" in labels)
    }

    private fun repository(
        fallback: ScraperRepository,
        providers: List<ScraperProvider>,
    ): ProviderFirstScraperRepository = ProviderFirstScraperRepository(
        fallback = fallback,
        providers = ScraperProviderFactory(emptyList()),
        providerChain = providers,
    )

    private class FakeProvider(
        override val id: String,
        private val stream: () -> MediaStream,
    ) : ScraperProvider {
        override val displayName: String = id
        override val supportedPlatforms: Set<PlatformType> = setOf(PlatformType.TIKTOK)

        override suspend fun scrape(url: String): Result<MediaResponse> = Result.success(
            MediaResponse(
                platform = PlatformType.TIKTOK,
                media = listOf(stream()),
            ),
        )
    }

    private class ResponseProvider(
        override val id: String,
        private val streams: List<MediaStream>,
    ) : ScraperProvider {
        override val displayName: String = id
        override val supportedPlatforms: Set<PlatformType> = setOf(PlatformType.TIKTOK)

        override suspend fun scrape(url: String): Result<MediaResponse> = Result.success(
            MediaResponse(
                platform = PlatformType.TIKTOK,
                media = streams,
            ),
        )
    }

    private class CountingFallback : ScraperRepository {
        var calls: Int = 0

        override suspend fun scrape(url: String): ScraperResult {
            calls++
            return ScraperResult.failure(ScraperStatus.PARSE_ERROR, requestUrl = url)
        }
    }
}
