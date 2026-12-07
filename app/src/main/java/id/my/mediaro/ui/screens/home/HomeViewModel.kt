package id.my.mediaro.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.my.mediaro.BuildConfig
import id.my.mediaro.domain.model.AppUpdate
import id.my.mediaro.domain.model.MediaCandidate
import id.my.mediaro.domain.model.ScraperResult
import id.my.mediaro.domain.model.ScraperStatus
import id.my.mediaro.domain.model.UrlPlatform
import id.my.mediaro.domain.repository.AppUpdateRepository
import id.my.mediaro.domain.repository.ScraperRepository
import id.my.mediaro.domain.usecase.HeroMedia
import id.my.mediaro.domain.usecase.HeroMediaSelector
import id.my.mediaro.domain.usecase.SmartQualitySelector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class BatchItem(
    val url: String,
    val result: ScraperResult,
) {
    val bestCandidate: MediaCandidate?
        get() = result.mediaExtraction?.candidates
            ?.let(SmartQualitySelector::bestCandidate)
}

data class BatchUiState(
    val isRunning: Boolean = false,
    val total: Int = 0,
    val completed: Int = 0,
    val items: List<BatchItem> = emptyList(),
) {
    val readyCandidates: List<MediaCandidate>
        get() = items.mapNotNull { it.bestCandidate }

    val progress: Float
        get() = if (total <= 0) 0f else completed.toFloat() / total.toFloat()
}

class HomeViewModel(
    private val scraperRepository: ScraperRepository,
    private val updateRepository: AppUpdateRepository? = null,
    currentVersionName: String = BuildConfig.VERSION_NAME,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ScraperUiState())
    val uiState: StateFlow<ScraperUiState> = _uiState.asStateFlow()

    private val _heroState = MutableStateFlow<HeroMedia?>(null)
    val heroState: StateFlow<HeroMedia?> = _heroState.asStateFlow()

    private val _batchState = MutableStateFlow(BatchUiState())
    val batchState: StateFlow<BatchUiState> = _batchState.asStateFlow()

    private val _updateState = MutableStateFlow<AppUpdate?>(null)
    val updateState: StateFlow<AppUpdate?> = _updateState.asStateFlow()

    private var activeJob: Job? = null
    private var batchJob: Job? = null
    private var updateJob: Job? = null
    private var lastRequestUrl: String? = null
    private var lastPlatform: UrlPlatform? = null

    init {
        val checker = updateRepository
        if (checker != null) {
            updateJob = viewModelScope.launch {
                _updateState.value = try {
                    checker.checkForUpdate(currentVersionName)
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (_: Exception) {
                    null
                }
            }
        }
    }

    fun dismissUpdate() {
        _updateState.value = null
    }

    fun scrape(url: String, platform: UrlPlatform? = null) {
        val requestUrl = url.trim()
        if (requestUrl.isEmpty()) return

        lastRequestUrl = requestUrl
        lastPlatform = platform
        activeJob?.cancel()
        _heroState.value = null
        _uiState.value = ScraperUiState(isLoading = true)
        activeJob = viewModelScope.launch {
            val result = try {
                scraperRepository.scrape(requestUrl)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                ScraperResult.failure(
                    status = ScraperStatus.NETWORK_ERROR,
                    requestUrl = requestUrl,
                    platform = lastPlatform,
                )
            }
            if (!isActive) return@launch
            _uiState.value = ScraperUiState(result = result)
            _heroState.value = HeroMediaSelector.select(result)
        }
    }

    fun scrapeBatch(urls: List<String>) {
        val distinct = urls
            .map(String::trim)
            .filter { it.isNotEmpty() }
            .distinct()
            .take(MAX_BATCH_SIZE)
        if (distinct.isEmpty()) return
        batchJob?.cancel()
        _heroState.value = null
        _batchState.value = BatchUiState(isRunning = true, total = distinct.size)
        batchJob = viewModelScope.launch {
            val collected = mutableListOf<BatchItem>()
            distinct.forEachIndexed { index, url ->
                if (!isActive) return@launch
                val result = try {
                    scraperRepository.scrape(url)
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (error: Exception) {
                    ScraperResult.failure(
                        status = ScraperStatus.NETWORK_ERROR,
                        requestUrl = url,
                    )
                }
                if (!isActive) return@launch
                collected += BatchItem(url = url, result = result)
                _batchState.value = BatchUiState(
                    isRunning = true,
                    total = distinct.size,
                    completed = index + 1,
                    items = collected.toList(),
                )
            }
            _batchState.value = BatchUiState(
                isRunning = false,
                total = distinct.size,
                completed = distinct.size,
                items = collected.toList(),
            )
        }
    }

    fun cancel() {
        val requestUrl = lastRequestUrl ?: return
        activeJob?.cancel()
        activeJob = null
        _heroState.value = null
        _uiState.value = ScraperUiState(
            result = ScraperResult.cancelled(
                requestUrl = requestUrl,
                platform = lastPlatform,
            ),
        )
    }

    fun cancelBatch() {
        batchJob?.cancel()
        batchJob = null
        _batchState.value = _batchState.value.copy(isRunning = false)
    }

    fun retry() {
        lastRequestUrl?.let { url -> scrape(url, lastPlatform) }
    }

    fun reset() {
        activeJob?.cancel()
        activeJob = null
        lastRequestUrl = null
        lastPlatform = null
        _heroState.value = null
        _uiState.value = ScraperUiState()
    }

    fun resetBatch() {
        batchJob?.cancel()
        batchJob = null
        _batchState.value = BatchUiState()
    }

    override fun onCleared() {
        activeJob?.cancel()
        batchJob?.cancel()
        updateJob?.cancel()
        super.onCleared()
    }

    companion object {
        private const val MAX_BATCH_SIZE = 12

        fun factory(
            scraperRepository: ScraperRepository,
            updateRepository: AppUpdateRepository? = null,
        ): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { HomeViewModel(scraperRepository, updateRepository) }
            }
    }
}
