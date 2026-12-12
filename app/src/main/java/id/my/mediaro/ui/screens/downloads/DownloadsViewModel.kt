package id.my.mediaro.ui.screens.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.my.mediaro.data.download.DownloadCoordinator
import id.my.mediaro.domain.model.DownloadTask
import id.my.mediaro.domain.repository.DownloadTaskRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(FlowPreview::class)
class DownloadsViewModel(
    repository: DownloadTaskRepository,
    private val coordinator: DownloadCoordinator,
) : ViewModel() {
    val tasks: StateFlow<List<DownloadTask>> = repository.observeAll()
        .distinctUntilChanged()
        .sample(PROGRESS_SAMPLE_MILLIS)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    private val _actionFailed = MutableStateFlow(false)
    val actionFailed: StateFlow<Boolean> = _actionFailed

    fun pause(taskId: String) = runAction { coordinator.pause(taskId) }

    fun resume(taskId: String) = runAction { coordinator.resume(taskId) }

    fun retry(taskId: String) = runAction { coordinator.retry(taskId) }

    fun cancel(taskId: String) = runAction { coordinator.cancel(taskId) }

    fun delete(taskId: String) = runAction { coordinator.delete(taskId) }

    fun acknowledgeActionFailure() {
        _actionFailed.value = false
    }

    private fun runAction(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Throwable) {
                _actionFailed.value = true
            }
        }
    }

    companion object {
        private const val PROGRESS_SAMPLE_MILLIS = 500L

        fun factory(
            repository: DownloadTaskRepository,
            coordinator: DownloadCoordinator,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { DownloadsViewModel(repository, coordinator) }
        }
    }
}
