package id.my.mediaro.ui.screens.home

import id.my.mediaro.domain.model.MediaCandidate
import id.my.mediaro.domain.model.MediaExtractionResult
import id.my.mediaro.domain.model.MediaExtractionSource
import id.my.mediaro.domain.model.MediaExtractionStatus
import id.my.mediaro.domain.model.MediaFormat
import id.my.mediaro.domain.model.MediaType
import id.my.mediaro.domain.model.ScraperMetadata
import id.my.mediaro.domain.model.ScraperResult
import id.my.mediaro.domain.model.ScraperStatus
import id.my.mediaro.domain.model.UrlPlatform
import id.my.mediaro.domain.repository.ScraperRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun exposesLoadingThenResult() = runTest(dispatcher) {
        val viewModel = HomeViewModel(FakeScraperRepository { url ->
            success(url)
        })

        viewModel.scrape("https://www.tiktok.com/@mediaro/video/1")
        assertTrue(viewModel.uiState.value.isLoading)

        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals(ScraperStatus.SUCCESS, viewModel.uiState.value.status)
    }

    @Test
    fun cancelStopsFetchAndReportsCancellation() = runTest(dispatcher) {
        val viewModel = HomeViewModel(FakeScraperRepository {
            awaitCancellation()
        })

        viewModel.scrape(
            url = "https://www.tiktok.com/@mediaro/video/1",
            platform = UrlPlatform.TIKTOK,
        )
        viewModel.cancel()

        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals(ScraperStatus.CANCELLED, viewModel.uiState.value.status)
        assertEquals(UrlPlatform.TIKTOK, viewModel.uiState.value.result?.platform)
    }

    @Test
    fun retryUsesTheLastRequest() = runTest(dispatcher) {
        val repository = FakeScraperRepository { url ->
            ScraperResult.failure(ScraperStatus.NETWORK_ERROR, requestUrl = url)
        }
        val viewModel = HomeViewModel(repository)

        viewModel.scrape("https://www.tiktok.com/@mediaro/video/1")
        advanceUntilIdle()
        viewModel.retry()
        advanceUntilIdle()

        assertEquals(2, repository.requests.size)
        assertEquals(repository.requests.first(), repository.requests.last())
    }

    @Test
    fun resetClearsResultAndCancelsWork() = runTest(dispatcher) {
        val repository = FakeScraperRepository { url ->
            success(url)
        }
        val viewModel = HomeViewModel(repository)

        viewModel.scrape("https://www.tiktok.com/@mediaro/video/1")
        advanceUntilIdle()
        viewModel.reset()

        assertEquals(ScraperStatus.IDLE, viewModel.uiState.value.status)
        assertEquals(null, viewModel.uiState.value.result)
    }

    @Test
    fun batchScrapesDistinctUrlsAndReportsProgress() = runTest(dispatcher) {
        val repository = FakeScraperRepository { url ->
            ScraperResult.failure(ScraperStatus.NETWORK_ERROR, requestUrl = url)
        }
        val viewModel = HomeViewModel(repository)

        viewModel.scrapeBatch(listOf("https://a.example/1", "https://b.example/2", "https://a.example/1"))
        advanceUntilIdle()

        assertEquals(listOf("https://a.example/1", "https://b.example/2"), repository.requests)
        assertEquals(2, viewModel.batchState.value.items.size)
        assertEquals(2, viewModel.batchState.value.completed)
        assertEquals(1f, viewModel.batchState.value.progress)
        assertFalse(viewModel.batchState.value.isRunning)
    }

    @Test
    fun batchIsCappedAtTwelveUrls() = runTest(dispatcher) {
        val repository = FakeScraperRepository { url ->
            ScraperResult.failure(ScraperStatus.NETWORK_ERROR, requestUrl = url)
        }
        val viewModel = HomeViewModel(repository)
        val urls = (1..15).map { index -> "https://example.com/$index" }

        viewModel.scrapeBatch(urls)
        advanceUntilIdle()

        assertEquals(12, repository.requests.size)
        assertEquals(12, viewModel.batchState.value.items.size)
    }

    @Test
    fun scrapePublishesHeroMediaAndResetClearsIt() = runTest(dispatcher) {
        val url = "https://www.tiktok.com/@mediaro/video/1"
        val viewModel = HomeViewModel(FakeScraperRepository { requestUrl ->
            successWithVideo(requestUrl)
        })

        viewModel.scrape(url)
        advanceUntilIdle()

        assertEquals("1080p", viewModel.heroState.value?.qualities?.first()?.label)

        viewModel.reset()

        assertEquals(null, viewModel.heroState.value)
    }

    private fun success(url: String) = ScraperResult(
        status = ScraperStatus.SUCCESS,
        requestUrl = url,
        platform = UrlPlatform.TIKTOK,
    )

    private fun successWithVideo(url: String) = ScraperResult(
        status = ScraperStatus.SUCCESS,
        requestUrl = url,
        platform = UrlPlatform.TIKTOK,
        metadata = ScraperMetadata(
            title = "Judul media",
            previewImageUrl = "https://media.example/thumb.jpg",
        ),
        mediaExtraction = MediaExtractionResult(
            status = MediaExtractionStatus.SUCCESS,
            sourceUrl = url,
            platform = UrlPlatform.TIKTOK,
            candidates = listOf(
                MediaCandidate(
                    id = "video-1080",
                    url = "https://media.example/1080.mp4",
                    mediaType = MediaType.VIDEO,
                    format = MediaFormat.MP4,
                    source = MediaExtractionSource.OPEN_GRAPH,
                    height = 1080,
                    width = 1920,
                ),
            ),
        ),
    )

    private class FakeScraperRepository(
        private val block: suspend (String) -> ScraperResult,
    ) : ScraperRepository {
        val requests = mutableListOf<String>()

        override suspend fun scrape(url: String): ScraperResult {
            requests += url
            return block(url)
        }
    }
}
