package id.my.mediaro.data.download.engine

import android.os.SystemClock
import id.my.mediaro.data.download.DownloadCleanupManager
import id.my.mediaro.data.download.DownloadCleanupRepository
import id.my.mediaro.data.download.DownloadContentValidation
import id.my.mediaro.data.download.DownloadContentValidator
import id.my.mediaro.data.download.DownloadFileNameSanitizer
import id.my.mediaro.data.download.DownloadTaskExecutor
import id.my.mediaro.data.download.MediaSignatureResult
import id.my.mediaro.data.download.MediaSignatureValidator
import id.my.mediaro.data.download.ProgressTracker
import id.my.mediaro.data.download.http.DownloadHttpTransport
import id.my.mediaro.data.download.http.DownloadHttpClient
import id.my.mediaro.data.download.http.DownloadHttpResponse
import id.my.mediaro.data.download.http.DownloadRedirectResolver
import id.my.mediaro.data.download.network.DownloadUrlValidation
import id.my.mediaro.data.download.network.DownloadUrlValidator
import id.my.mediaro.data.download.network.UnsafeDownloadHostException
import id.my.mediaro.data.download.notification.DownloadNotifier
import id.my.mediaro.data.download.storage.DownloadStorage
import id.my.mediaro.data.download.storage.DownloadStorageTarget
import id.my.mediaro.data.download.storage.StoredDownload
import id.my.mediaro.data.utils.DiagnosticLogger
import id.my.mediaro.domain.model.DownloadError
import id.my.mediaro.domain.model.DownloadStatus
import id.my.mediaro.domain.model.DownloadTask
import id.my.mediaro.domain.model.DownloadedMedia
import id.my.mediaro.domain.model.MediaCandidate
import id.my.mediaro.domain.model.MediaType
import id.my.mediaro.domain.repository.DownloadHistoryRepository
import id.my.mediaro.domain.repository.DownloadTaskRepository
import id.my.mediaro.domain.repository.ScraperRepository
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

class DownloadEngine(
    private val repository: DownloadTaskRepository,
    private val historyRepository: DownloadHistoryRepository,
    private val storage: DownloadStorage,
    private val transport: DownloadHttpTransport,
    private val notifier: DownloadNotifier,
    private val scraperRepository: ScraperRepository? = null,
    private val urlValidator: DownloadUrlValidator = DownloadUrlValidator(),
    private val redirectResolver: DownloadRedirectResolver = DownloadRedirectResolver(urlValidator),
    private val contentValidator: DownloadContentValidator = DownloadContentValidator(),
    private val signatureValidator: MediaSignatureValidator = MediaSignatureValidator(),
    private val retryPolicy: DownloadRetryPolicy = DownloadRetryPolicy(),
    private val userAgent: String = DownloadHttpClient.CHROME_ANDROID_USER_AGENT,
    cleanupRepository: DownloadCleanupRepository? = null,
    private val currentTimeMillis: () -> Long = System::currentTimeMillis,
    private val monotonicTimeMillis: () -> Long = SystemClock::elapsedRealtime,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : DownloadTaskExecutor {
    private val cleanup = cleanupRepository?.let { cleanupStore ->
        DownloadCleanupManager(
            repository = repository,
            historyRepository = historyRepository,
            storage = storage,
            cleanupRepository = cleanupStore,
            currentTimeMillis = currentTimeMillis,
        )
    }
    override suspend fun execute(taskId: String) = withContext(ioDispatcher) {
        executeInternal(taskId)
    }

    private suspend fun executeInternal(taskId: String) {
        val initial = repository.getById(taskId) ?: return
        ProgressTracker.clear(taskId)
        if (initial.status != DownloadStatus.QUEUED) return

        val markedDownloading = repository.updateStatus(
            id = taskId,
            status = DownloadStatus.DOWNLOADING,
            error = null,
            retryCount = initial.retryCount,
            updatedAtEpochMillis = currentTimeMillis(),
        )
        if (!markedDownloading) return
        repository.getById(taskId)?.let(notifier::notifyProgress)

        try {
            val task = repository.getById(taskId) ?: initial
            DiagnosticLogger.log("M2_EXECUTE", buildString {
                append("taskId=${task.id} ")
                append("sourceUrl=${task.sourceUrl.takeLast(40)} ")
                append("mediaType=${task.mediaType}")
            })
            val artifact = finalizedArtifact(task)
                ?: reusableExistingArtifact(task)
                ?: run {
                    if (task.sourceUrl.isBlank()) {
                        markFailed(task, DownloadError.ENCRYPTION_ERROR)
                        return
                    }
                    downloadWithRetry(task)
                }
            finishDownload(taskId, artifact)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: DownloadFailure) {
            if (!currentCoroutineContext().isActive) {
                throw CancellationException("Unduhan dihentikan.")
            }
            DiagnosticLogger.log(
                TAG,
                "DOWNLOAD FAILED: error=${failure.error}, http=${failure.httpStatus}, " +
                    "message=${failure.message}",
            )
            markFailed(initial, failure.error)
        } catch (error: Throwable) {
            if (!currentCoroutineContext().isActive) {
                throw CancellationException("Unduhan dihentikan.")
            }
            DiagnosticLogger.log(
                TAG,
                "DOWNLOAD ERROR: ${error.javaClass.simpleName}: ${error.message}",
            )
            markFailed(initial, mapError(error))
        }
    }

    private suspend fun reusableExistingArtifact(task: DownloadTask): DownloadArtifact? {
        val stored = try {
            storage.findExisting(task)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: IOException) {
            null
        } ?: return null
        if (stored.sizeBytes <= 0L) return null
        val target = storedTarget(stored)
        val prefix = try {
            storage.readPrefix(target.copy(partialPath = null), SIGNATURE_PREFIX_BYTES)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: IOException) {
            null
        } ?: return null
        if (signatureValidator.validate(prefix, task.format, task.mediaType) != MediaSignatureResult.VALID) {
            runCatching { storage.delete(target) }
            return null
        }
        return DownloadArtifact(
            stored = stored,
            contentType = task.contentType,
            etag = task.etag,
            lastModified = task.lastModified,
        )
    }

    private suspend fun finalizeStorage(
        target: DownloadStorageTarget,
        task: DownloadTask,
        sizeBytes: Long,
    ): StoredDownload = withContext(NonCancellable + ioDispatcher) {
        val startedAt = currentTimeMillis()
        val stored = try {
            storage.finalize(target, task, sizeBytes)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            DiagnosticLogger.log(
                TAG,
                "FINALIZATION ERROR: ${error.javaClass.simpleName}: ${error.message}",
            )
            throw error
        }
        val elapsed = currentTimeMillis() - startedAt
        if (elapsed > SLOW_FINALIZATION_MILLIS) {
            DiagnosticLogger.log(TAG, "SLOW FINALIZATION: ${elapsed}ms")
        }
        stored
    }

    private suspend fun finishDownload(
        taskId: String,
        artifact: DownloadArtifact,
    ) = withContext(NonCancellable + ioDispatcher) {
        val completedAt = currentTimeMillis()
        val destinationSaved = repository.updateDestination(
            id = taskId,
            destinationUri = artifact.stored.contentUri,
            partialPath = null,
            displayName = artifact.stored.displayName,
            updatedAtEpochMillis = completedAt,
        )
        if (!destinationSaved) {
            deleteArtifact(
                target = storedTarget(artifact.stored),
                task = repository.getById(taskId),
            )
            throw DownloadFailure(DownloadError.STORAGE_ERROR, "Tujuan unduhan tidak dapat disimpan.")
        }
        val completedTask = repository.getById(taskId)
            ?: throw DownloadFailure(DownloadError.INTERRUPTED, "Unduhan tidak ditemukan.")
        try {
            saveHistory(completedTask, artifact.stored, completedAt)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            runCatching { historyRepository.delete(taskId) }
            deleteArtifact(
                target = storedTarget(artifact.stored),
                task = repository.getById(taskId),
            )
            throw DownloadFailure(
                error = DownloadError.STORAGE_ERROR,
                message = "Riwayat unduhan tidak dapat disimpan.",
            )
        }
        val didComplete = repository.complete(
            id = taskId,
            destinationUri = artifact.stored.contentUri,
            displayName = artifact.stored.displayName,
            sizeBytes = artifact.stored.sizeBytes,
            contentType = artifact.contentType,
            etag = artifact.etag,
            lastModified = artifact.lastModified,
            completedAtEpochMillis = completedAt,
        )
        if (!didComplete) {
            runCatching { historyRepository.delete(taskId) }
            deleteArtifact(
                target = storedTarget(artifact.stored),
                task = repository.getById(taskId),
            )
            throw DownloadFailure(DownloadError.STORAGE_ERROR, "Status unduhan tidak tersimpan.")
        }
        val completed = repository.getById(taskId) ?: completedTask
        ProgressTracker.flush(taskId)
        ProgressTracker.clear(taskId)
        notifier.notifyCompleted(completed)
    }

    private suspend fun finalizedArtifact(task: DownloadTask): DownloadArtifact? {
        val target = targetFor(task) ?: return null
        val expected = task.totalBytes?.takeIf { it > 0L } ?: return null
        val finalSize = try {
            storage.finalizedSize(target, expected)
        } catch (error: IOException) {
            throw storageFailure(error, "Ukuran file unduhan tidak dapat dibaca.")
        }
        if (finalSize != null) {
            val signatureTarget = target.copy(partialPath = null)
            val prefix = try {
                storage.readPrefix(signatureTarget, SIGNATURE_PREFIX_BYTES)
            } catch (error: IOException) {
                null
            }
            val valid = finalSize == expected &&
                prefix != null &&
                signatureValidator.validate(
                    prefix,
                    task.format,
                    task.mediaType,
                ) == MediaSignatureResult.VALID
            if (valid) {
                runCatching { storage.delete(target.copy(destinationUri = null)) }
                return DownloadArtifact(
                    stored = StoredDownload(
                        contentUri = requireNotNull(target.destinationUri),
                        displayName = task.displayName,
                        sizeBytes = finalSize,
                    ),
                    contentType = task.contentType,
                    etag = task.etag,
                    lastModified = task.lastModified,
                )
            }
            if (!deleteArtifact(target, task)) {
                throw DownloadFailure(
                    DownloadError.STORAGE_ERROR,
                    "File unduhan lama tidak dapat dibersihkan.",
                )
            }
            resetDestination(task)
            return null
        }
        return finalizeReadyArtifact(task, target, expected)
    }

    private suspend fun finalizeReadyArtifact(
        task: DownloadTask,
        target: DownloadStorageTarget,
        expected: Long,
    ): DownloadArtifact? {
        val actual = try {
            storage.size(target)
        } catch (error: IOException) {
            throw storageFailure(error, "File unduhan tidak dapat dibaca.")
        }
        if (actual != expected) return null
        val prefix = try {
            storage.readPrefix(target, SIGNATURE_PREFIX_BYTES)
        } catch (error: IOException) {
            throw storageFailure(error, "File unduhan tidak dapat dibaca.")
        }
        if (signatureValidator.validate(prefix, task.format, task.mediaType) != MediaSignatureResult.VALID) {
            if (!deleteArtifact(target, task)) {
                throw DownloadFailure(
                    DownloadError.STORAGE_ERROR,
                    "File unduhan tidak dapat dibersihkan.",
                )
            }
            resetDestination(task)
            return null
        }
        val stored = try {
            finalizeStorage(
                target = target,
                task = task.copy(displayName = target.displayName),
                sizeBytes = actual,
            )
        } catch (error: IOException) {
            if (!deleteArtifact(target, task)) {
                throw storageFailure(error, "File unduhan tidak dapat diselesaikan.")
            }
            resetDestination(task)
            return null
        }
        return DownloadArtifact(
            stored = stored,
            contentType = task.contentType,
            etag = task.etag,
            lastModified = task.lastModified,
        )
    }

    private suspend fun downloadWithRetry(initial: DownloadTask): DownloadArtifact {
        var retryCount = initial.retryCount
        while (true) {
            val task = repository.getById(initial.id)
                ?: throw DownloadFailure(DownloadError.INTERRUPTED, "Unduhan tidak ditemukan.")
            if (task.status != DownloadStatus.DOWNLOADING) {
                throw CancellationException("Unduhan tidak lagi berjalan.")
            }

            try {
                return downloadOnce(task)
            } catch (failure: DownloadFailure) {
                if (!currentCoroutineContext().isActive) {
                    throw CancellationException("Unduhan dihentikan.")
                }
                if (!retryPolicy.shouldRetry(failure.error, failure.httpStatus, retryCount)) {
                    throw failure
                }
                val waitMillis = retryPolicy.delayMillis(retryCount, failure.retryAfter)
                retryCount += 1
                val waiting = repository.updateStatus(
                    id = task.id,
                    status = DownloadStatus.RETRY_WAIT,
                    error = failure.error,
                    retryCount = retryCount,
                    updatedAtEpochMillis = currentTimeMillis(),
                )
                if (!waiting) {
                    throw CancellationException("Unduhan tidak lagi berjalan.")
                }
                repository.getById(task.id)?.let(notifier::notifyProgress)
                delay(waitMillis)
                val resumed = repository.updateStatus(
                    id = task.id,
                    status = DownloadStatus.DOWNLOADING,
                    error = failure.error,
                    retryCount = retryCount,
                    updatedAtEpochMillis = currentTimeMillis(),
                )
                if (!resumed) {
                    throw CancellationException("Unduhan tidak lagi berjalan.")
                }
            }
        }
    }

    private suspend fun downloadOnce(initialTask: DownloadTask): DownloadArtifact {
        var task = initialTask
        var urlPlan = buildUrlPlan(task)
        var urlIndex = 0
        var currentUrl = urlPlan[urlIndex]
        var redirectCount = 0
        var restartAttempted = false
        var limitedRetried = false
        var refreshAttempted = false

        while (true) {
            val existingTarget = targetFor(task)
            val offset = try {
                existingTarget?.let { storage.size(it) } ?: 0L
            } catch (error: IOException) {
                throw storageFailure(error, "File sementara tidak dapat dibaca.")
            }
            if (offset < 0L) {
                throw DownloadFailure(
                    error = DownloadError.STORAGE_ERROR,
                    message = "Ukuran file sementara tidak valid.",
                )
            }
            if (offset != task.downloadedBytes) {
                repository.updateProgress(
                    id = task.id,
                    downloadedBytes = offset,
                    totalBytes = task.totalBytes,
                    etag = task.etag,
                    lastModified = task.lastModified,
                    contentType = task.contentType,
                    updatedAtEpochMillis = currentTimeMillis(),
                )
                task = task.copy(downloadedBytes = offset)
            }

            DiagnosticLogger.log(
                TAG,
                "REQUEST: url=$currentUrl, quality=${diagnosticQualityLabel(task)}",
            )
            val response = try {
                transport.execute(currentUrl, offset, userAgent)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: DownloadFailure) {
                throw failure
            } catch (error: Throwable) {
                throw DownloadFailure(
                    error = mapError(error),
                    message = error.message ?: "Permintaan unduhan gagal.",
                )
            }
            DiagnosticLogger.log(
                TAG,
                "RESPONSE: code=${response.code}, " +
                    "content-type=${response.header("Content-Type")}, " +
                    "content-length=${response.header("Content-Length")}",
            )

            if (response.code == 403 || response.code == 429) {
                val code = response.code
                val oldUrl = currentUrl.toString()
                logErrorBody(response)
                response.close()
                if (!limitedRetried) {
                    limitedRetried = true
                    delay(LIMITED_RETRY_DELAY_MILLIS)
                    continue
                }
                if (code == 403 && urlIndex < urlPlan.lastIndex) {
                    resetForFallback(task, existingTarget)
                    task = repository.getById(task.id)
                        ?: throw DownloadFailure(
                            DownloadError.INTERRUPTED,
                            "Unduhan tidak ditemukan.",
                        )
                    urlIndex += 1
                    currentUrl = urlPlan[urlIndex]
                    redirectCount = 0
                    limitedRetried = false
                    DiagnosticLogger.log(
                        TAG,
                        "ACCESS RESTRICTED: code=$code, oldUrl=$oldUrl, newUrl=$currentUrl",
                    )
                    continue
                }
                val requestedQuality = requestedVideoQualityRank(task)
                if (!refreshAttempted) {
                    refreshAttempted = true
                    val refreshed = refreshSourceAfterAccessRestriction(
                        task = task,
                        target = existingTarget,
                        currentPlan = urlPlan,
                        requestedQuality = requestedQuality,
                    )
                    if (refreshed != null) {
                        task = refreshed
                        urlPlan = buildUrlPlan(task)
                        urlIndex = 0
                        currentUrl = urlPlan[urlIndex]
                        redirectCount = 0
                        limitedRetried = false
                        DiagnosticLogger.log(
                            TAG,
                            "ACCESS RESTRICTED: code=$code, oldUrl=$oldUrl, newUrl=$currentUrl",
                        )
                        continue
                    }
                }
                if (refreshAttempted && requestedQuality != null) {
                    throw DownloadFailure(
                        error = DownloadError.QUALITY_UNAVAILABLE,
                        message = "Kualitas video yang dipilih tidak tersedia dari server " +
                            "(HTTP $code). Coba lagi nanti.",
                        httpStatus = code,
                    )
                }
                throw DownloadFailure(
                    error = DownloadError.ACCESS_RESTRICTED,
                    message = "Server membatasi akses unduhan (HTTP $code). Coba lagi nanti.",
                    httpStatus = code,
                )
            }

            if (response.code == 401) {
                val code = response.code
                val oldUrl = currentUrl.toString()
                logErrorBody(response)
                if (urlIndex >= urlPlan.lastIndex) {
                    response.close()
                    throw DownloadFailure(
                        error = DownloadError.ACCESS_RESTRICTED,
                        message = "Server membatasi akses unduhan (HTTP $code). Coba lagi nanti.",
                        httpStatus = code,
                    )
                }
                response.close()
                resetForFallback(task, existingTarget)
                task = repository.getById(task.id)
                    ?: throw DownloadFailure(
                        DownloadError.INTERRUPTED,
                        "Unduhan tidak ditemukan.",
                    )
                urlIndex += 1
                currentUrl = urlPlan[urlIndex]
                redirectCount = 0
                DiagnosticLogger.log(
                    TAG,
                    "ACCESS RESTRICTED: code=$code, oldUrl=$oldUrl, newUrl=$currentUrl",
                )
                continue
            }

            if (response.code !in REDIRECT_CODES && response.code !in 200..299) {
                logErrorBody(response)
            }

            response.use {
                when (val code = response.code) {
                    in REDIRECT_CODES -> {
                        val resolution = redirectResolver.resolve(
                            currentUrl = currentUrl,
                            location = response.header("Location"),
                            redirectCount = redirectCount,
                        )
                        when (resolution) {
                            is DownloadRedirectResolver.Result.Resolved -> {
                                currentUrl = resolution.url.toHttpUrlOrNull()
                                    ?: throw DownloadFailure(
                                        DownloadError.REDIRECT_REJECTED,
                                        "Tujuan pengalihan tidak valid.",
                                    )
                                redirectCount = resolution.redirectCount
                            }

                            is DownloadRedirectResolver.Result.Rejected -> throw DownloadFailure(
                                error = DownloadError.REDIRECT_REJECTED,
                                message = "Pengalihan unduhan ditolak.",
                                httpStatus = code,
                            )
                        }
                    }

                    200, 206 -> {
                        val responseContentType = response.header("Content-Type")
                            ?.lowercase()
                            .orEmpty()
                        if (responseContentType.startsWith("audio/") &&
                            task.mediaType == MediaType.VIDEO
                        ) {
                            throw DownloadFailure(
                                error = DownloadError.TYPE_MISMATCH,
                                message = "Server mengirim audio padahal diminta video",
                                httpStatus = code,
                            )
                        }
                        try {
                            return handleSuccess(
                                task = task,
                                response = response,
                                offset = offset,
                                existingTarget = existingTarget,
                                isPartialResponse = code == 206,
                            )
                        } catch (restart: RestartDownloadException) {
                            if (restartAttempted) {
                                throw DownloadFailure(
                                    error = DownloadError.HTTP_ERROR,
                                    message = restart.message ?: "Unduhan tidak dapat dimulai ulang.",
                                )
                            }
                            restartAttempted = true
                            val refreshed = repository.getById(task.id)
                                ?: throw DownloadFailure(
                                    DownloadError.INTERRUPTED,
                                    "Unduhan tidak ditemukan.",
                                )
                            task = refreshed
                            urlPlan = buildUrlPlan(refreshed)
                            urlIndex = 0
                            currentUrl = urlPlan[urlIndex]
                            redirectCount = 0
                        }
                    }

                    416 -> {
                        existingTarget?.let { target ->
                            if (!deleteArtifact(target, task)) {
                                throw DownloadFailure(
                                    DownloadError.STORAGE_ERROR,
                                    "File unduhan tidak dapat dibersihkan.",
                                )
                            }
                        }
                        resetDestination(task)
                        throw DownloadFailure(
                            error = DownloadError.HTTP_ERROR,
                            message = "Rentang unduhan tidak dapat dilanjutkan.",
                            httpStatus = code,
                        )
                    }

                    404, 410 -> throw DownloadFailure(
                        error = DownloadError.EXPIRED_LINK,
                        message = "Tautan unduhan tidak lagi tersedia.",
                        httpStatus = code,
                    )

                    else -> throw DownloadFailure(
                        error = DownloadError.HTTP_ERROR,
                        message = "Server mengembalikan status ${code}.",
                        httpStatus = code,
                        retryAfter = response.header("Retry-After"),
                    )
                }
            }
        }
    }

    private suspend fun handleSuccess(
        task: DownloadTask,
        response: id.my.mediaro.data.download.http.DownloadHttpResponse,
        offset: Long,
        existingTarget: DownloadStorageTarget?,
        isPartialResponse: Boolean,
    ): DownloadArtifact {
        val contentType = response.header("Content-Type")
        val contentEncoding = response.header("Content-Encoding")
        when (contentValidator.validate(contentType, contentEncoding, task.mediaType)) {
            DownloadContentValidation.ACCEPTED -> Unit
            DownloadContentValidation.ENCODING_REJECTED -> throw DownloadFailure(
                DownloadError.CONTENT_ENCODING_REJECTED,
                "Encoding konten tidak didukung.",
                httpStatus = response.code,
            )

            DownloadContentValidation.TYPE_REJECTED -> throw DownloadFailure(
                DownloadError.CONTENT_TYPE_REJECTED,
                "Jenis konten bukan media yang didukung.",
                httpStatus = response.code,
            )
        }

        val contentLength = response.body.contentLength()
            .takeIf { it >= 0L }
            ?: response.header("Content-Length")?.toLongOrNull()?.takeIf { it >= 0L }
        val contentRange = ContentRangeParser.parse(response.header("Content-Range"))

        if (isPartialResponse) {
            if (offset == 0L && contentRange?.start != 0L) {
                resetForRestart(task, existingTarget, "Rentang respons tidak cocok.")
            }
            if (contentRange == null || contentRange.start != offset) {
                resetForRestart(task, existingTarget, "Rentang respons tidak cocok.")
            }
            val rangeEnd = contentRange.end
            if (rangeEnd != null && contentLength != null) {
                val rangeLength = if (rangeEnd >= offset && rangeEnd - offset != Long.MAX_VALUE) {
                    rangeEnd - offset + 1L
                } else {
                    null
                }
                if (rangeLength == null || contentLength != rangeLength) {
                    resetForRestart(task, existingTarget, "Panjang rentang respons tidak cocok.")
                }
            }
        } else if (offset > 0L) {
            resetForRestart(task, existingTarget, "Server mengabaikan permintaan lanjutan.")
        }

        val totalBytes = if (isPartialResponse) {
            contentRange?.total
        } else {
            contentLength
        }
        if (totalBytes != null && offset > totalBytes) {
            resetForRestart(task, existingTarget, "Posisi lanjutan melebihi ukuran file.")
        }
        if (totalBytes != null) {
            ensureCapacity(totalBytes - offset)
        } else {
            ensureCapacity(MIN_UNKNOWN_LENGTH_RESERVE_BYTES)
        }

        if (offset > 0L) {
            val responseEtag = response.header("ETag")
            val responseLastModified = response.header("Last-Modified")
            if (task.etag != null && responseEtag != task.etag) {
                resetForRestart(task, existingTarget, "ETag berubah.")
            }
            if (task.lastModified != null && responseLastModified != task.lastModified) {
                resetForRestart(task, existingTarget, "Waktu modifikasi berubah.")
            }
            if (task.totalBytes != null && totalBytes != null && task.totalBytes != totalBytes) {
                resetForRestart(task, existingTarget, "Ukuran file berubah.")
            }
        }

        val proposedName = if (offset == 0L) {
            DownloadFileNameSanitizer.parseContentDisposition(
                response.header("Content-Disposition"),
            )
        } else {
            null
        }
        val target = try {
            when {
                offset == 0L -> storage.prepare(task, proposedName)
                existingTarget == null -> storage.prepare(task, proposedName)
                existingTarget.destinationUri == null ->
                    storage.prepare(task.copy(partialPath = existingTarget.partialPath), proposedName)

                else -> existingTarget
            }
        } catch (error: IOException) {
            throw storageFailure(error, "File unduhan tidak dapat dibuat.")
        }

        val destinationSaved = repository.updateDestination(
            id = task.id,
            destinationUri = target.destinationUri,
            partialPath = target.partialPath,
            displayName = target.displayName,
            updatedAtEpochMillis = currentTimeMillis(),
        )
        if (!destinationSaved) {
            deleteArtifact(target, task)
            throw DownloadFailure(
                error = DownloadError.STORAGE_ERROR,
                message = "Tujuan unduhan tidak dapat disimpan.",
            )
        }

        val etag = response.header("ETag")
        val lastModified = response.header("Last-Modified")
        var downloaded = offset
        var nextStorageCheckAt = saturatingAdd(downloaded, STORAGE_RECHECK_BYTES)
        var lastBackupAt = monotonicTimeMillis()
        var lastNotifiedAt = 0L
        var lastNotifiedPercent = -1
        var lastBackedUpPercent = progressPercent(offset, totalBytes) ?: -1
        var lastStatusCheckAt = currentTimeMillis()

        val rawOutput = try {
            storage.openAppend(target)
        } catch (error: IOException) {
            throw storageFailure(error, "File unduhan tidak dapat dibuka.")
        }
        BufferedOutputStream(rawOutput, BUFFER_SIZE).use { outputStream ->
            val rawInput = try {
                response.body.byteStream()
            } catch (error: IOException) {
                throw DownloadFailure(
                    error = DownloadError.NETWORK_UNAVAILABLE,
                    message = error.message ?: "Aliran unduhan tidak dapat dibuka.",
                )
            }
            BufferedInputStream(rawInput, BUFFER_SIZE).use { input ->
                val buffer = ByteArray(BUFFER_SIZE)
                while (true) {
                    val read = try {
                        input.read(buffer)
                    } catch (error: IOException) {
                        throw DownloadFailure(
                            error = DownloadError.NETWORK_UNAVAILABLE,
                            message = error.message ?: "Koneksi unduhan terputus.",
                        )
                    }
                    if (read == -1) break
                    try {
                        outputStream.write(buffer, 0, read)
                    } catch (error: IOException) {
                        throw storageFailure(error, "File unduhan tidak dapat ditulis.")
                    }
                    downloaded = addDownloadedBytes(downloaded, read)
                    if (totalBytes != null && downloaded > totalBytes) {
                        resetForRestart(task, target, "Data unduhan melebihi ukuran file.")
                    }
                    if (downloaded >= nextStorageCheckAt) {
                        val remaining = totalBytes?.let { total ->
                            if (downloaded >= total) 0L else total - downloaded
                        }
                        ensureCapacity(remaining ?: MIN_UNKNOWN_LENGTH_RESERVE_BYTES)
                        nextStorageCheckAt = saturatingAdd(downloaded, STORAGE_RECHECK_BYTES)
                    }

                    val now = currentTimeMillis()
                    val percent = progressPercent(downloaded, totalBytes)
                    ProgressTracker.update(
                        taskId = task.id,
                        downloadedBytes = downloaded,
                        totalBytes = totalBytes,
                    )

                    val backupNow = monotonicTimeMillis()
                    val shouldBackup = backupNow - lastBackupAt >= PROGRESS_BACKUP_INTERVAL_MILLIS ||
                        (percent != null && percent - lastBackedUpPercent >= PROGRESS_BACKUP_STEP)
                    if (shouldBackup) {
                        try {
                            outputStream.flush()
                        } catch (error: IOException) {
                            throw storageFailure(error, "File unduhan tidak dapat ditulis.")
                        }
                        repository.updateProgress(
                            id = task.id,
                            downloadedBytes = downloaded,
                            totalBytes = totalBytes,
                            etag = etag,
                            lastModified = lastModified,
                            contentType = contentType,
                            updatedAtEpochMillis = now,
                        )
                        lastBackupAt = backupNow
                        if (percent != null) lastBackedUpPercent = percent
                    }

                    if (
                        percent != null &&
                        shouldNotifyProgress(
                            percent,
                            lastNotifiedPercent,
                            now,
                            lastNotifiedAt,
                        )
                    ) {
                        repository.getById(task.id)?.let(notifier::notifyProgress)
                        lastNotifiedPercent = percent
                        lastNotifiedAt = now
                    }
                    if (now - lastStatusCheckAt >= STATUS_CHECK_INTERVAL_MILLIS) {
                        val status = repository.getById(task.id)?.status
                        if (status != DownloadStatus.DOWNLOADING) {
                            throw CancellationException("Unduhan dihentikan.")
                        }
                        lastStatusCheckAt = now
                    }
                }
            }
        }

        val finalSize = try {
            storage.size(target)
        } catch (error: IOException) {
            throw storageFailure(error, "Ukuran file unduhan tidak dapat dibaca.")
        }
        if (finalSize <= offset) {
            resetForRestart(task, target, "Tidak ada data unduhan baru.")
        }
        if (totalBytes != null && finalSize != totalBytes) {
            resetForRestart(task, target, "Ukuran file tidak lengkap.")
        }
        if (finalSize <= 0L) {
            resetForRestart(task, target, "File hasil unduhan kosong.")
        }

        val prefix = try {
            storage.readPrefix(target, SIGNATURE_PREFIX_BYTES)
        } catch (error: IOException) {
            throw storageFailure(error, "File unduhan tidak dapat dibaca.")
        }
        if (signatureValidator.validate(prefix, task.format, task.mediaType) != MediaSignatureResult.VALID) {
            if (!deleteArtifact(target, task)) {
                throw DownloadFailure(
                    DownloadError.STORAGE_ERROR,
                    "File unduhan tidak dapat dibersihkan.",
                )
            }
            resetDestination(task)
            throw DownloadFailure(
                error = DownloadError.CONTENT_SIGNATURE_MISMATCH,
                message = "Isi file tidak cocok dengan format media.",
            )
        }

        repository.updateProgress(
            id = task.id,
            downloadedBytes = finalSize,
            totalBytes = totalBytes ?: finalSize,
            etag = etag,
            lastModified = lastModified,
            contentType = contentType,
            updatedAtEpochMillis = currentTimeMillis(),
        )

        val stored = try {
            finalizeStorage(
                target = target,
                task = task.copy(displayName = target.displayName),
                sizeBytes = finalSize,
            )
        } catch (error: IOException) {
            throw storageFailure(error, "File unduhan tidak dapat diselesaikan.")
        }
        return DownloadArtifact(
            stored = stored,
            contentType = contentType,
            etag = etag,
            lastModified = lastModified,
        )
    }

    private suspend fun deleteArtifact(
        target: DownloadStorageTarget,
        task: DownloadTask?,
    ): Boolean {
        val cleared = try {
            storage.delete(target)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            false
        }
        if (cleared) return true
        val manager = cleanup ?: return false
        val owner = task ?: return false
        return withContext(NonCancellable + ioDispatcher) {
            val queued = try {
                manager.enqueue(
                    task = owner.copy(
                        destinationUri = target.destinationUri,
                        partialPath = target.partialPath,
                    ),
                    deleteTask = false,
                    clearSourceUrl = false,
                )
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                false
            }
            if (!queued) return@withContext false
            try {
                manager.process(owner.id)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                false
            }
        }
    }

    private suspend fun resetForRestart(
        task: DownloadTask,
        target: DownloadStorageTarget?,
        reason: String,
    ): Nothing {
        target?.let { storageTarget ->
            if (!deleteArtifact(storageTarget, task)) {
                throw DownloadFailure(
                    DownloadError.STORAGE_ERROR,
                    "File unduhan tidak dapat dibersihkan.",
                )
            }
        }
        resetDestination(task)
        throw RestartDownloadException(reason)
    }

    private suspend fun resetDestination(task: DownloadTask) = withContext(ioDispatcher) {
        val now = currentTimeMillis()
        repository.updateDestination(
            id = task.id,
            destinationUri = null,
            partialPath = null,
            displayName = task.displayName,
            updatedAtEpochMillis = now,
        )
        repository.updateProgress(
            id = task.id,
            downloadedBytes = 0L,
            totalBytes = null,
            etag = null,
            lastModified = null,
            contentType = null,
            updatedAtEpochMillis = now,
        )
        ProgressTracker.clear(task.id)
    }

    private fun buildUrlPlan(task: DownloadTask): List<HttpUrl> {
        val primary = validateInitialUrl(task.sourceUrl)
        val plan = mutableListOf(primary)
        val seen = mutableSetOf(primary.toString())
        for (raw in task.fallbackUrls) {
            val validated = runCatching { validateInitialUrl(raw) }.getOrNull() ?: continue
            if (seen.add(validated.toString())) {
                plan += validated
            }
        }
        return plan
    }

    private suspend fun resetForFallback(
        task: DownloadTask,
        target: DownloadStorageTarget?,
    ) {
        if (target != null && !deleteArtifact(target, task)) {
            throw DownloadFailure(
                DownloadError.STORAGE_ERROR,
                "File unduhan tidak dapat dibersihkan.",
            )
        }
        resetDestination(task)
    }

    private suspend fun refreshSourceAfterAccessRestriction(
        task: DownloadTask,
        target: DownloadStorageTarget?,
        currentPlan: List<HttpUrl>,
        requestedQuality: Int?,
    ): DownloadTask? {
        val pageUrl = task.pageUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val scraper = scraperRepository ?: return null
        val result = try {
            scraper.scrape(pageUrl)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            return null
        }
        if (!result.isSuccess) return null
        val candidates = result.mediaExtraction?.candidates.orEmpty()
        if (candidates.isEmpty()) return null

        val planned = buildSet {
            currentPlan.forEach { add(it.toString()) }
            add(task.sourceUrl.trim())
            task.fallbackUrls.forEach { add(it.trim()) }
        }
        val eligible = candidates.filter { candidate ->
            candidate.mediaType == task.mediaType &&
                !candidate.isPreview &&
                !candidate.isManifest &&
                candidate.url.isNotBlank() &&
                candidate.url.trim() !in planned &&
                runCatching { validateInitialUrl(candidate.url) }.isSuccess
        }
        val chosen = selectRefreshedCandidate(task.mediaType, eligible, requestedQuality)
            ?: return null
        val newSource = chosen.url.trim()
        if (newSource.isEmpty() || newSource in planned) return null

        val fallbacks = buildList {
            eligible.forEach { candidate ->
                val url = candidate.url.trim()
                if (url != newSource) add(url)
            }
            add(task.sourceUrl.trim())
            addAll(task.fallbackUrls.map(String::trim))
        }
            .filter { it.isNotEmpty() && it != newSource }
            .distinct()
            .take(MAX_REFRESH_FALLBACKS)

        val cover = result.metadata.previewImageUrl?.takeIf { it.isNotBlank() }
            ?: task.coverUrl
        val updated = repository.updateSource(
            id = task.id,
            sourceUrl = newSource,
            fallbackUrls = fallbacks,
            coverUrl = cover,
            updatedAtEpochMillis = currentTimeMillis(),
        )
        if (!updated) return null

        resetForFallback(task, target)
        return repository.getById(task.id)
    }

    private fun selectRefreshedCandidate(
        mediaType: MediaType,
        candidates: List<MediaCandidate>,
        requestedQuality: Int?,
    ): MediaCandidate? {
        return when (mediaType) {
            MediaType.VIDEO -> {
                val matched = if (requestedQuality == null) {
                    candidates
                } else {
                    candidates.filter { videoQualityRank(it) == requestedQuality }
                }
                if (matched.isEmpty()) return null
                matched.maxWithOrNull(
                    compareBy<MediaCandidate> { videoQualityRank(it) }
                        .thenBy { it.height ?: 0 }
                        .thenBy { it.width ?: 0 }
                        .thenBy { it.fileSizeBytes ?: 0L },
                )
            }

            MediaType.AUDIO -> candidates.maxWithOrNull(
                compareBy<MediaCandidate> { it.bitrateKbps ?: 0 }
                    .thenBy { it.fileSizeBytes ?: 0L },
            )

            else -> candidates.firstOrNull()
        }
    }

    private fun videoQualityRank(candidate: MediaCandidate): Int {
        val label = candidate.qualityLabel?.lowercase().orEmpty()
        val height = candidate.height ?: 0
        return when {
            label.contains("1080") || label == "hd" || height >= 1080 -> 2
            label.contains("720") || label.contains("sd") || height >= 720 -> 1
            else -> 0
        }
    }

    private fun requestedVideoQualityRank(task: DownloadTask): Int? {
        if (task.mediaType != MediaType.VIDEO) return null
        if (task.pageUrl?.contains("tiktok.com", ignoreCase = true) != true) return null
        val label = QUALITY_LABEL.find(task.displayName.lowercase())?.groupValues?.getOrNull(1)
            ?: return null
        return when (label) {
            "1080p" -> 2
            "720p" -> 1
            else -> null
        }
    }

    private fun diagnosticQualityLabel(task: DownloadTask): String =
        when (requestedVideoQualityRank(task)) {
            2 -> "1080p"
            1 -> "720p"
            else -> task.mediaType.name.lowercase()
        }

    private fun validateInitialUrl(value: String): HttpUrl {
        return when (val validation = urlValidator.validate(value)) {
            is DownloadUrlValidation.Valid ->
                validation.url.toHttpUrlOrNull()
                    ?: throw DownloadFailure(DownloadError.INVALID_URL, "URL tidak valid.")

            is DownloadUrlValidation.Rejected -> throw DownloadFailure(
                error = when (validation.reason) {
                    id.my.mediaro.data.download.network.DownloadUrlRejection.NOT_HTTPS,
                    id.my.mediaro.data.download.network.DownloadUrlRejection.NON_STANDARD_PORT,
                    id.my.mediaro.data.download.network.DownloadUrlRejection.CREDENTIALS,
                    id.my.mediaro.data.download.network.DownloadUrlRejection.LOCAL_HOST,
                    id.my.mediaro.data.download.network.DownloadUrlRejection.IP_LITERAL,
                    id.my.mediaro.data.download.network.DownloadUrlRejection.UNSAFE_HOST ->
                        DownloadError.UNSAFE_URL

                    else -> DownloadError.INVALID_URL
                },
                message = "URL unduhan ditolak.",
            )
        }
    }

    private fun targetFor(task: DownloadTask): DownloadStorageTarget? {
        if (task.destinationUri == null && task.partialPath == null) return null
        return DownloadStorageTarget(
            destinationUri = task.destinationUri,
            partialPath = task.partialPath,
            displayName = task.displayName,
            existingBytes = task.downloadedBytes,
        )
    }

    private suspend fun saveHistory(
        task: DownloadTask,
        stored: StoredDownload,
        completedAtEpochMillis: Long,
    ) {
        val media = DownloadedMedia(
            id = task.id,
            displayName = stored.displayName,
            sourceHost = task.sourceHost,
            mediaType = task.mediaType,
            mimeType = task.contentType?.takeIf { it.isNotBlank() } ?: task.mimeType,
            contentUri = stored.contentUri,
            sizeBytes = stored.sizeBytes,
            createdAtEpochMillis = completedAtEpochMillis,
            coverUrl = task.coverUrl,
        )
        if (historyRepository.getById(task.id) == null) {
            try {
                historyRepository.insert(media)
                return
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (insertError: Exception) {
                if (!historyRepository.update(media)) {
                    throw insertError
                }
                return
            }
        }
        if (!historyRepository.update(media)) {
            throw IOException("Riwayat unduhan tidak dapat diperbarui.")
        }
    }

    private fun storedTarget(stored: StoredDownload): DownloadStorageTarget =
        DownloadStorageTarget(
            destinationUri = stored.contentUri,
            partialPath = null,
            displayName = stored.displayName,
            existingBytes = stored.sizeBytes,
        )

    private suspend fun markFailed(task: DownloadTask, error: DownloadError) {
        withContext(ioDispatcher) {
            markFailedOnIo(task, error)
        }
    }

    private suspend fun markFailedOnIo(task: DownloadTask, error: DownloadError) {
        val current = repository.getById(task.id) ?: return
        val targetStatus = when (error) {
            DownloadError.ACCESS_RESTRICTED,
            DownloadError.EXPIRED_LINK,
            DownloadError.QUALITY_UNAVAILABLE -> DownloadStatus.NEEDS_USER_ACTION

            DownloadError.INSUFFICIENT_STORAGE -> DownloadStatus.INSUFFICIENT_STORAGE
            else -> DownloadStatus.FAILED
        }
        val updated = repository.updateStatus(
            id = task.id,
            status = targetStatus,
            error = error,
            retryCount = current.retryCount,
            updatedAtEpochMillis = currentTimeMillis(),
        )
        if (!updated) return

        val manager = cleanup
        if (manager != null) {
            val queued = withContext(NonCancellable + ioDispatcher) {
                try {
                    manager.enqueue(
                        task = current,
                        deleteTask = false,
                        clearSourceUrl = false,
                    )
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (error: Exception) {
                    false
                }
            }
            if (queued) {
                withContext(NonCancellable + ioDispatcher) {
                    try {
                        manager.process(task.id)
                    } catch (cancellation: CancellationException) {
                        throw cancellation
                    } catch (error: Exception) {
                        Unit
                    }
                }
                repository.getById(task.id)?.let(notifier::notifyFailed)
                return
            }
        }

        withContext(NonCancellable + ioDispatcher) {
            val target = targetFor(current)
            val storageCleared = target?.let { storageTarget ->
                try {
                    storage.delete(storageTarget)
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (error: Exception) {
                    false
                }
            } ?: true
            if (!storageCleared) return@withContext
            try {
                historyRepository.delete(task.id)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                Unit
            }
            val now = currentTimeMillis()
            repository.updateDestination(
                id = task.id,
                destinationUri = null,
                partialPath = null,
                displayName = current.displayName,
                updatedAtEpochMillis = now,
            )
            repository.updateProgress(
                id = task.id,
                downloadedBytes = 0L,
                totalBytes = null,
                etag = null,
                lastModified = null,
                contentType = null,
                updatedAtEpochMillis = now,
            )
            ProgressTracker.clear(task.id)
        }
        repository.getById(task.id)?.let(notifier::notifyFailed)
    }

    private fun addDownloadedBytes(downloaded: Long, read: Int): Long {
        if (read <= 0 || downloaded > Long.MAX_VALUE - read.toLong()) {
            throw DownloadFailure(
                error = DownloadError.STORAGE_ERROR,
                message = "Ukuran unduhan tidak valid.",
            )
        }
        return downloaded + read.toLong()
    }

    private fun saturatingAdd(value: Long, delta: Long): Long =
        if (value > Long.MAX_VALUE - delta) Long.MAX_VALUE else value + delta

    private suspend fun ensureCapacity(requiredBytes: Long) {
        if (requiredBytes <= 0L) return
        if (requiredBytes > Long.MAX_VALUE - STORAGE_SAFETY_MARGIN_BYTES) {
            throw DownloadFailure(
                error = DownloadError.INSUFFICIENT_STORAGE,
                message = "Ruang penyimpanan tidak mencukupi.",
            )
        }
        val requiredWithMargin = requiredBytes + STORAGE_SAFETY_MARGIN_BYTES
        val available = try {
            storage.availableBytes()
        } catch (error: IOException) {
            throw DownloadFailure(
                error = DownloadError.STORAGE_ERROR,
                message = "Ruang penyimpanan tidak dapat diperiksa.",
            )
        }
        if (available < requiredWithMargin) {
            throw DownloadFailure(
                error = DownloadError.INSUFFICIENT_STORAGE,
                message = "Ruang penyimpanan tidak mencukupi.",
            )
        }
    }

    private fun logErrorBody(response: DownloadHttpResponse) {
        DiagnosticLogger.log(TAG, "RESPONSE BODY (jika error): ${errorBodySnippet(response)}")
    }

    private fun errorBodySnippet(response: DownloadHttpResponse): String = runCatching {
        response.body.byteStream().use { input ->
            val buffer = ByteArray(ERROR_BODY_SNIPPET_BYTES)
            var total = 0
            while (total < buffer.size) {
                val read = input.read(buffer, total, buffer.size - total)
                if (read == -1) break
                total += read
            }
            String(buffer, 0, total, Charsets.UTF_8)
        }
    }.getOrDefault("")

    private fun mapError(error: Throwable): DownloadError = when (error) {
        is DownloadFailure -> error.error
        is UnsafeDownloadHostException -> DownloadError.DNS_REJECTED
        is UnknownHostException -> DownloadError.NETWORK_UNAVAILABLE
        is SocketTimeoutException -> DownloadError.TIMEOUT
        is InterruptedIOException -> DownloadError.TIMEOUT
        is SSLException -> DownloadError.HTTP_ERROR
        is IOException -> if (isNoSpace(error)) {
            DownloadError.INSUFFICIENT_STORAGE
        } else {
            DownloadError.NETWORK_UNAVAILABLE
        }

        else -> DownloadError.UNKNOWN
    }

    private fun storageFailure(error: IOException, fallback: String): DownloadFailure =
        DownloadFailure(
            error = if (isNoSpace(error)) {
                DownloadError.INSUFFICIENT_STORAGE
            } else {
                DownloadError.STORAGE_ERROR
            },
            message = error.message ?: fallback,
        )

    private fun isNoSpace(error: Throwable): Boolean {
        val message = error.message.orEmpty().lowercase()
        return message.contains("no space left") ||
            message.contains("enospc") ||
            message.contains("disk full")
    }

    private data class DownloadArtifact(
        val stored: StoredDownload,
        val contentType: String?,
        val etag: String?,
        val lastModified: String?,
    )

    private class RestartDownloadException(message: String) : Exception(message)

    private companion object {
        const val TAG = "Download"
        const val BUFFER_SIZE = 64 * 1024
        const val SIGNATURE_PREFIX_BYTES = 64
        const val SLOW_FINALIZATION_MILLIS = 5_000L
        const val ERROR_BODY_SNIPPET_BYTES = 100
        const val PROGRESS_BACKUP_INTERVAL_MILLIS = 30_000L
        const val PROGRESS_BACKUP_STEP = 10
        const val STATUS_CHECK_INTERVAL_MILLIS = 1_000L
        const val LIMITED_RETRY_DELAY_MILLIS = 1_000L
        const val STORAGE_RECHECK_BYTES = 8L * 1024L * 1024L
        const val STORAGE_SAFETY_MARGIN_BYTES = 64L * 1024L * 1024L
        const val MIN_UNKNOWN_LENGTH_RESERVE_BYTES = 8L * 1024L * 1024L
        const val MAX_REFRESH_FALLBACKS = 4
        val REDIRECT_CODES = setOf(300, 301, 302, 303, 307, 308)
        val QUALITY_LABEL = Regex("""(?:^|[\s._-])(1080p|720p)(?:[\s._-]|$)""")
    }
}

internal const val PROGRESS_NOTIFICATION_INTERVAL_MILLIS = 1_000L

internal fun progressPercent(downloadedBytes: Long, totalBytes: Long?): Int? {
    if (totalBytes == null || totalBytes <= 0L) return null
    return ((downloadedBytes.coerceAtLeast(0L) * 100L) / totalBytes)
        .coerceIn(0L, 100L)
        .toInt()
}

internal fun shouldNotifyProgress(
    percent: Int,
    lastNotifiedPercent: Int,
    now: Long,
    lastNotifiedAt: Long,
): Boolean =
    percent != lastNotifiedPercent &&
        now - lastNotifiedAt >= PROGRESS_NOTIFICATION_INTERVAL_MILLIS
