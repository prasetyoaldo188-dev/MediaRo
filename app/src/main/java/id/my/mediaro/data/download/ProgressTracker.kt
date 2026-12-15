package id.my.mediaro.data.download

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class TaskProgress(
    val downloadedBytes: Long = 0L,
    val totalBytes: Long? = null,
) {
    val fraction: Float
        get() {
            val total = totalBytes ?: return 0f
            if (total <= 0L) return 0f
            return (downloadedBytes.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        }
}

object ProgressTracker {
    private val _progress = MutableStateFlow<Map<String, TaskProgress>>(emptyMap())
    val progress: StateFlow<Map<String, TaskProgress>> = _progress.asStateFlow()

    private val buffer = ConcurrentHashMap<String, TaskProgress>()

    @Synchronized
    fun update(taskId: String, downloadedBytes: Long, totalBytes: Long?) {
        buffer[taskId] = TaskProgress(downloadedBytes, totalBytes)
        _progress.value = buffer.toMap()
    }

    @Synchronized
    fun clear(taskId: String) {
        buffer.remove(taskId)
        _progress.value = buffer.toMap()
    }

    @Synchronized
    fun clearAll() {
        buffer.clear()
        _progress.value = emptyMap()
    }
}
