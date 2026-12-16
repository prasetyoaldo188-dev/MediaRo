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
    private const val EMIT_INTERVAL_MS = 100L

    private val _progress = MutableStateFlow<Map<String, TaskProgress>>(emptyMap())
    val progress: StateFlow<Map<String, TaskProgress>> = _progress.asStateFlow()

    private val buffer = ConcurrentHashMap<String, TaskProgress>()
    private val lastEmitAt = ConcurrentHashMap<String, Long>()

    fun update(taskId: String, downloadedBytes: Long, totalBytes: Long?) {
        buffer[taskId] = TaskProgress(downloadedBytes, totalBytes)
        val now = monotonicMillis()
        val lastEmit = lastEmitAt[taskId] ?: 0L
        if (now - lastEmit >= EMIT_INTERVAL_MS || isNearComplete(downloadedBytes, totalBytes)) {
            emitNow(taskId, now)
        }
    }

    private fun isNearComplete(downloaded: Long, total: Long?): Boolean {
        val t = total ?: return false
        if (t <= 0L) return false
        return downloaded >= t - 65_536L
    }

    private fun emitNow(taskId: String, now: Long) {
        lastEmitAt[taskId] = now
        _progress.value = buffer.toMap()
    }

    fun flush(taskId: String) {
        emitNow(taskId, monotonicMillis())
    }

    fun clear(taskId: String) {
        buffer.remove(taskId)
        lastEmitAt.remove(taskId)
        _progress.value = buffer.toMap()
    }

    private fun monotonicMillis(): Long = System.nanoTime() / 1_000_000L

    fun clearAll() {
        buffer.clear()
        lastEmitAt.clear()
        _progress.value = emptyMap()
    }
}
