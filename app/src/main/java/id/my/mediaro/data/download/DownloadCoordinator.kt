package id.my.mediaro.data.download

import id.my.mediaro.data.download.engine.DownloadFailure
import id.my.mediaro.data.download.notification.DownloadNotifier
import id.my.mediaro.data.download.scheduler.DownloadScheduler
import id.my.mediaro.data.download.storage.DownloadStorage
import id.my.mediaro.data.provider.SsstikFailureReason
import id.my.mediaro.data.provider.SsstikResult
import id.my.mediaro.data.provider.TikTokDownloadLinkResolver
import id.my.mediaro.data.utils.DiagnosticLogger
import id.my.mediaro.domain.model.DownloadError
import id.my.mediaro.domain.model.DownloadRequest
import id.my.mediaro.domain.model.DownloadStatus
import id.my.mediaro.domain.model.DownloadTask
import id.my.mediaro.domain.model.MediaType
import id.my.mediaro.domain.model.UrlPlatform
import id.my.mediaro.domain.repository.DownloadHistoryRepository
import id.my.mediaro.domain.repository.DownloadTaskRepository
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

fun interface DownloadTaskExecutor {
    suspend fun execute(taskId: String)
}

class DownloadCoordinator(
    private val repository: DownloadTaskRepository,
    private val historyRepository: DownloadHistoryRepository,
    private val storage: DownloadStorage,
    private val scheduler: DownloadScheduler,
    private val notifier: DownloadNotifier,
    private val executor: DownloadTaskExecutor,
    cleanupRepository: DownloadCleanupRepository,
    private val tikTokLinkResolver: TikTokDownloadLinkResolver? = null,
    private val tikTokLocale: String = "id",
    private val currentTimeMillis: () -> Long = System::currentTimeMillis,
    private val cleanupDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val ioDispatcher: CoroutineDispatcher = cleanupDispatcher,
) {
    private val jobs = ConcurrentHashMap<String, Job>()
    private val taskLocks = ConcurrentHashMap<String, Mutex>()
    private val startLocks = ConcurrentHashMap<String, Mutex>()
    private val providerFailures = ConcurrentHashMap<String, DownloadError>()
    private val downloadSlots = Semaphore(MAX_CONCURRENT_DOWNLOADS)
    private val cleanup = DownloadCleanupManager(
        repository = repository,
        historyRepository = historyRepository,
        storage = storage,
        cleanupRepository = cleanupRepository,
        currentTimeMillis = currentTimeMillis,
    )

    private suspend fun <T> withTaskLock(taskId: String, block: suspend () -> T): T {
        val lock = taskLocks.computeIfAbsent(taskId) { Mutex() }
        return lock.withLock { block() }
    }

    private suspend fun <T> withStartLock(deduplicationKey: String, block: suspend () -> T): T {
        val lock = startLocks.computeIfAbsent(deduplicationKey) { Mutex() }
        return lock.withLock { block() }
    }

    suspend fun start(request: DownloadRequest): DownloadTask {
        val prepared = withContext(ioDispatcher) { prepareRequest(request) }
        val deduplicationKey = DownloadDeduplicationKey.fromRequest(prepared.request)
        val creation = withStartLock(deduplicationKey) {
            repository.createIfAbsent(prepared.request)
        }
        val task = creation.task
        if (creation.created) {
            prepared.providerError?.let { providerFailures[task.id] = it }
        }
        if (!creation.created) {
            when {
                task.status.canResume -> resume(task.id)
                task.status.canRetry -> retry(task.id)
                else -> repository.getById(task.id)?.let(notifier::notifyProgress)
            }
            return repository.getById(task.id) ?: task
        }
        if (!scheduleSafely(task)) {
            failScheduling(task)
            throw DownloadFailure(
                error = DownloadError.INTERRUPTED,
                message = "Unduhan tidak dapat dijadwalkan.",
            )
        }
        repository.getById(task.id)?.let(notifier::notifyProgress)
        return repository.getById(task.id) ?: task
    }

    fun startJob(taskId: String, scope: CoroutineScope): Job {
        synchronized(this) {
            val existing = jobs[taskId]
            if (existing != null && existing.isActive) return existing
            val job = scope.launch(start = CoroutineStart.LAZY) {
                val self = coroutineContext[Job]
                try {
                    val admitted = withTaskLock(taskId) {
                        if (jobs[taskId] !== self) return@withTaskLock false
                        val task = repository.getById(taskId)
                        task?.status == DownloadStatus.QUEUED
                    }
                    if (!admitted) return@launch
                    downloadSlots.withPermit {
                        try {
                            executor.execute(taskId)
                            applyProviderFailure(taskId)
                        } catch (error: Throwable) {
                            providerFailures.remove(taskId)
                            throw error
                        }
                    }
                } finally {
                    synchronized(this@DownloadCoordinator) {
                        if (jobs[taskId] === self) {
                            jobs.remove(taskId)
                        }
                    }
                }
            }
            jobs[taskId] = job
            if (!job.start()) {
                jobs.remove(taskId)
            }
            return job
        }
    }

    suspend fun pause(taskId: String) {
        withTaskLock(taskId) {
            val task = repository.getById(taskId) ?: return@withTaskLock
            if (!task.status.canPause) return@withTaskLock
            jobs.remove(taskId)?.cancelAndJoin()
            val latest = repository.getById(taskId) ?: return@withTaskLock
            if (latest.status.isTerminal) return@withTaskLock
            repository.updateStatus(
                id = taskId,
                status = DownloadStatus.PAUSED,
                error = null,
                retryCount = latest.retryCount,
                updatedAtEpochMillis = currentTimeMillis(),
            )
            ProgressTracker.flush(taskId)
            persistTrackedProgress(latest)
            cancelSafely(taskId)
            repository.getById(taskId)?.let(notifier::notifyProgress)
        }
    }

    suspend fun requeue(taskId: String, reason: String) {
        withTaskLock(taskId) {
            val task = repository.getById(taskId) ?: return@withTaskLock
            if (!task.status.canPause && task.status != DownloadStatus.PAUSED) {
                return@withTaskLock
            }
            jobs.remove(taskId)?.cancelAndJoin()
            val latest = repository.getById(taskId) ?: return@withTaskLock
            if (!latest.status.canPause && latest.status != DownloadStatus.PAUSED) {
                return@withTaskLock
            }
            persistTrackedProgress(latest)
            val updated = repository.updateStatus(
                id = taskId,
                status = DownloadStatus.QUEUED,
                error = null,
                retryCount = latest.retryCount,
                updatedAtEpochMillis = currentTimeMillis(),
            )
            if (updated) {
                ProgressTracker.flush(taskId)
                scheduler.schedule(latest.copy(status = DownloadStatus.QUEUED))
            } else {
                DiagnosticLogger.log("REQUEUE", "taskId=$taskId reason=$reason updateStatus=false")
            }
        }
    }

    private suspend fun persistTrackedProgress(task: DownloadTask) {
        val tracked = ProgressTracker.progress.value[task.id] ?: return
        if (tracked.downloadedBytes == task.downloadedBytes && tracked.totalBytes == task.totalBytes) {
            return
        }
        repository.updateProgress(
            id = task.id,
            downloadedBytes = tracked.downloadedBytes,
            totalBytes = tracked.totalBytes,
            etag = task.etag,
            lastModified = task.lastModified,
            contentType = task.contentType,
            updatedAtEpochMillis = currentTimeMillis(),
        )
    }

    suspend fun resume(taskId: String) {
        withTaskLock(taskId) {
            val task = repository.getById(taskId) ?: return@withTaskLock
            if (task.status != DownloadStatus.PAUSED) return@withTaskLock
            jobs.remove(taskId)?.cancelAndJoin()
            val latest = repository.getById(taskId) ?: return@withTaskLock
            if (latest.status != DownloadStatus.PAUSED) return@withTaskLock
            if (latest.sourceUrl.isBlank()) {
                repository.updateStatus(
                    id = taskId,
                    status = DownloadStatus.FAILED,
                    error = DownloadError.ENCRYPTION_ERROR,
                    retryCount = latest.retryCount,
                    updatedAtEpochMillis = currentTimeMillis(),
                )
                repository.getById(taskId)?.let(notifier::notifyFailed)
                return@withTaskLock
            }
            val cleanupCleared = withContext(NonCancellable + cleanupDispatcher) {
                cleanup.process(taskId)
            }
            if (!cleanupCleared) {
                throw IOException("Pembersihan unduhan sebelumnya belum selesai.")
            }
            val updated = repository.updateStatus(
                id = taskId,
                status = DownloadStatus.QUEUED,
                error = null,
                retryCount = latest.retryCount,
                updatedAtEpochMillis = currentTimeMillis(),
            )
            if (!updated) {
                DiagnosticLogger.log("RESUME", "taskId=$taskId updateStatus=false")
                return@withTaskLock
            }
            val queued = repository.getById(taskId) ?: return@withTaskLock
            notifier.notifyProgress(queued)
            if (!scheduleSafely(queued)) {
                failScheduling(queued)
            }
        }
    }

    suspend fun retry(taskId: String) {
        withTaskLock(taskId) {
            val task = repository.getById(taskId) ?: return@withTaskLock
            if (!task.status.canRetry) return@withTaskLock
            jobs.remove(taskId)?.cancelAndJoin()
            val latest = repository.getById(taskId) ?: return@withTaskLock
            if (!latest.status.canRetry) return@withTaskLock
            if (latest.sourceUrl.isBlank()) return@withTaskLock
            val cleanupCleared = withContext(NonCancellable + cleanupDispatcher) {
                cleanup.process(taskId)
            }
            if (!cleanupCleared) {
                throw IOException("Pembersihan unduhan sebelumnya belum selesai.")
            }
            repository.updateStatus(
                id = taskId,
                status = DownloadStatus.QUEUED,
                error = null,
                retryCount = 0,
                updatedAtEpochMillis = currentTimeMillis(),
            )
            val queued = repository.getById(taskId) ?: return@withTaskLock
            notifier.notifyProgress(queued)
            if (!scheduleSafely(queued)) {
                failScheduling(queued)
            }
        }
    }

    suspend fun cancel(taskId: String) {
        withTaskLock(taskId) {
            providerFailures.remove(taskId)
            val task = repository.getById(taskId) ?: return@withTaskLock
            if (!task.status.canCancel) return@withTaskLock
            jobs.remove(taskId)?.cancelAndJoin()
            val latest = repository.getById(taskId) ?: return@withTaskLock
            if (!latest.status.canCancel) return@withTaskLock
            val cancelled = repository.updateStatus(
                id = taskId,
                status = DownloadStatus.CANCELLED,
                error = null,
                retryCount = latest.retryCount,
                updatedAtEpochMillis = currentTimeMillis(),
            )
            if (!cancelled && repository.getById(taskId)?.status != DownloadStatus.CANCELLED) {
                return@withTaskLock
            }
            cancelSafely(taskId)
            ProgressTracker.clear(taskId)
            val queued = cleanup.enqueue(
                task = latest,
                deleteTask = false,
                clearSourceUrl = true,
            )
            if (!queued) {
                throw IOException("Pembersihan unduhan belum dapat disimpan.")
            }
            runCatching { repository.clearSourceUrl(taskId, currentTimeMillis()) }
            notifier.cancel(taskId)
            val cleared = withContext(NonCancellable + cleanupDispatcher) {
                cleanup.process(taskId)
            }
            if (!cleared) {
                throw IOException("File unduhan belum dapat dibersihkan.")
            }
        }
    }

    suspend fun delete(taskId: String) {
        withTaskLock(taskId) {
            providerFailures.remove(taskId)
            val task = repository.getById(taskId)
            jobs.remove(taskId)?.cancelAndJoin()
            val latest = repository.getById(taskId) ?: task
            cancelSafely(taskId)
            ProgressTracker.clear(taskId)
            if (latest != null) {
                val queued = cleanup.enqueue(
                    task = latest,
                    deleteTask = true,
                    clearSourceUrl = true,
                )
                if (!queued) {
                    throw IOException("Pembersihan unduhan belum dapat disimpan.")
                }
            }
            val cleared = withContext(NonCancellable + cleanupDispatcher) {
                cleanup.process(taskId)
            }
            if (!cleared) {
                throw IOException("File unduhan belum dapat dihapus.")
            }
            notifier.cancel(taskId)
        }
    }

    suspend fun recoverInterrupted() {
        withContext(NonCancellable + cleanupDispatcher) {
            cleanup.processAll()
        }
        repository.getCancelledWithArtifacts().forEach { task ->
            val queued = cleanup.enqueueIfAbsent(task = task, clearSourceUrl = true)
            if (queued) {
                withContext(NonCancellable + cleanupDispatcher) {
                    cleanup.process(task.id)
                }
            }
        }
        val interrupted = repository.recoverInterrupted(currentTimeMillis())
        interrupted.forEach { task ->
            if (activeJob(task.id)?.isActive == true) return@forEach
            val cleanupCleared = withContext(NonCancellable + cleanupDispatcher) {
                cleanup.process(task.id)
            }
            if (!cleanupCleared) return@forEach
            if (task.sourceUrl.isBlank()) {
                repository.updateStatus(
                    id = task.id,
                    status = DownloadStatus.FAILED,
                    error = DownloadError.ENCRYPTION_ERROR,
                    retryCount = task.retryCount,
                    updatedAtEpochMillis = currentTimeMillis(),
                )
                repository.getById(task.id)?.let(notifier::notifyFailed)
            } else {
                repository.updateStatus(
                    id = task.id,
                    status = DownloadStatus.QUEUED,
                    error = null,
                    retryCount = task.retryCount,
                    updatedAtEpochMillis = currentTimeMillis(),
                )
                val queued = repository.getById(task.id) ?: return@forEach
                if (!scheduleSafely(queued)) {
                    failScheduling(queued)
                }
            }
        }
    }

    private suspend fun prepareRequest(request: DownloadRequest): PreparedRequest {
        val resolver = tikTokLinkResolver ?: return PreparedRequest(request)
        if (request.platform != UrlPlatform.TIKTOK) return PreparedRequest(request)
        if (request.mediaType != MediaType.VIDEO && request.mediaType != MediaType.AUDIO) {
            return PreparedRequest(request)
        }
        val pageUrl = request.pageUrl?.takeIf { it.isNotBlank() } ?: return PreparedRequest(request)
        DiagnosticLogger.log("M2_PREPARE", buildString {
            append("url=${request.sourceUrl.takeLast(40)} ")
            append("mediaType=${request.mediaType} ")
            append("qualityLabel=${request.qualityLabel} ")
            append("format=${request.format}")
        })
        val result = try {
            resolver.resolve(pageUrl, tikTokLocale)
        } catch (cancellation: kotlinx.coroutines.CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            return PreparedRequest(request, DownloadError.PROVIDER_UNAVAILABLE)
        }
        val success = result as? SsstikResult.Success
        if (success == null) {
            val failure = result as SsstikResult.Failure
            return PreparedRequest(request, failure.reason.toProviderDownloadError())
        }
        DiagnosticLogger.log("M2_RESOLVED", buildString {
            val resolvedUrl = success.videoHdUrl
                ?: success.videoSdUrl
                ?: success.videoFallbackUrl
                ?: success.audioUrl
            append("resolvedUrl=${resolvedUrl?.takeLast(40)} ")
            append(
                "resolvedType=" +
                    if (success.audioUrl != null && success.videoUrl == null) {
                        MediaType.AUDIO
                    } else {
                        MediaType.VIDEO
                    },
            )
        })
        val primary = when (request.mediaType) {
            MediaType.VIDEO -> when (requestedVideoQualityRank(request.qualityLabel)) {
                2 -> success.videoHdUrl
                1 -> success.videoSdUrl
                else -> success.videoUrl
            }

            MediaType.AUDIO -> success.audioUrl
            else -> null
        } ?: return PreparedRequest(request)
        val fallbacks = buildList {
            add(request.sourceUrl)
            addAll(request.fallbackUrls)
        }
            .asSequence()
            .map(String::trim)
            .filter { it.isNotEmpty() && it != primary }
            .distinct()
            .take(MAX_PROVIDER_FALLBACKS)
            .toList()
        val audioUrl = sequenceOf(request.sourceUrl, primary)
            .firstOrNull { url ->
                val lower = url.lowercase()
                lower.endsWith(".mp3") ||
                    lower.endsWith(".m4a") ||
                    lower.endsWith(".aac")
            }
        if (request.mediaType == MediaType.VIDEO && audioUrl != null) {
            throw DownloadFailure(
                error = DownloadError.TYPE_MISMATCH,
                message = "URL audio (${audioUrl.takeLast(20)}) untuk mediaType VIDEO",
                httpStatus = null,
            )
        }
        return PreparedRequest(request.copy(sourceUrl = primary, fallbackUrls = fallbacks))
    }

    private suspend fun applyProviderFailure(taskId: String) {
        val error = providerFailures.remove(taskId) ?: return
        val task = repository.getById(taskId) ?: return
        if (task.status != DownloadStatus.FAILED) return
        if (task.error !in PROVIDER_OVERWRITABLE_ERRORS) return
        repository.updateStatus(
            id = taskId,
            status = DownloadStatus.FAILED,
            error = error,
            retryCount = task.retryCount,
            updatedAtEpochMillis = currentTimeMillis(),
        )
    }

    private fun requestedVideoQualityRank(label: String?): Int? {
        val value = label?.trim()?.lowercase() ?: return null
        return when {
            value.contains("1080") || value == "hd" -> 2
            value.contains("720") -> 1
            else -> null
        }
    }

    private fun SsstikFailureReason.toProviderDownloadError(): DownloadError? = when (this) {
        SsstikFailureReason.INVALID_INPUT -> null
        SsstikFailureReason.INVALID_LINK -> DownloadError.EXPIRED_LINK
        SsstikFailureReason.LANDING_FAILED,
        SsstikFailureReason.TOKEN_MISSING,
        SsstikFailureReason.CONVERT_FAILED,
        SsstikFailureReason.RATE_LIMITED,
        SsstikFailureReason.UNEXPECTED_RESPONSE,
        SsstikFailureReason.NETWORK_ERROR,
        SsstikFailureReason.TIMEOUT,
        SsstikFailureReason.RESPONSE_TOO_LARGE -> DownloadError.PROVIDER_UNAVAILABLE
    }

    private fun scheduleSafely(task: DownloadTask): Boolean =
        runCatching { scheduler.schedule(task) }.getOrDefault(false)

    private fun cancelSafely(taskId: String) {
        runCatching { scheduler.cancel(taskId) }
    }

    private suspend fun failScheduling(task: DownloadTask): DownloadTask {
        providerFailures.remove(task.id)
        repository.updateStatus(
            id = task.id,
            status = DownloadStatus.FAILED,
            error = DownloadError.INTERRUPTED,
            retryCount = task.retryCount,
            updatedAtEpochMillis = currentTimeMillis(),
        )
        val failed = repository.getById(task.id) ?: task
        notifier.notifyFailed(failed)
        return failed
    }

    fun activeJob(taskId: String): Job? = jobs[taskId]

    private data class PreparedRequest(
        val request: DownloadRequest,
        val providerError: DownloadError? = null,
    )

    private companion object {
        const val MAX_CONCURRENT_DOWNLOADS = 2
        const val MAX_PROVIDER_FALLBACKS = 4

        val PROVIDER_OVERWRITABLE_ERRORS = setOf(
            DownloadError.INVALID_URL,
            DownloadError.UNSAFE_URL,
            DownloadError.DNS_REJECTED,
            DownloadError.REDIRECT_REJECTED,
            DownloadError.NETWORK_UNAVAILABLE,
            DownloadError.TIMEOUT,
            DownloadError.HTTP_ERROR,
            DownloadError.ACCESS_RESTRICTED,
            DownloadError.EXPIRED_LINK,
        )
    }
}
