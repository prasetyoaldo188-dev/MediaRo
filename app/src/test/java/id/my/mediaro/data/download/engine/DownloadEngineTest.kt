package id.my.mediaro.data.download.engine

import id.my.mediaro.data.download.http.DownloadHttpResponse
import id.my.mediaro.data.download.http.DownloadHttpTransport
import id.my.mediaro.data.download.notification.DownloadNotifier
import id.my.mediaro.data.download.storage.DownloadStorage
import id.my.mediaro.data.download.storage.DownloadStorageTarget
import id.my.mediaro.data.download.storage.StoredDownload
import id.my.mediaro.domain.model.DownloadError
import id.my.mediaro.domain.model.DownloadRequest
import id.my.mediaro.domain.model.DownloadStateMachine
import id.my.mediaro.domain.model.DownloadStatus
import id.my.mediaro.domain.model.DownloadTask
import id.my.mediaro.domain.model.DownloadedMedia
import id.my.mediaro.domain.model.MediaFormat
import id.my.mediaro.domain.model.MediaType
import id.my.mediaro.domain.repository.DownloadCreateResult
import id.my.mediaro.domain.repository.DownloadHistoryRepository
import id.my.mediaro.domain.repository.DownloadTaskRepository
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.BufferedSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadEngineTest {
    private val taskId = "task-1"
    private val sourceUrl = "https://cdn.example.com/video.mp4"

    @Test
    fun completesValidDownloadAndSavesHistory() = runTest {
        val bytes = mp4Bytes()
        val repository = FakeTaskRepository(task())
        val storage = FakeStorage()
        val history = FakeHistoryRepository()
        val engine = engine(
            repository = repository,
            storage = storage,
            history = history,
            response = response(200, bytes, "video/mp4"),
        )

        engine.execute(taskId)

        val task = repository.tasks.getValue(taskId)
        assertEquals(DownloadStatus.COMPLETED, task.status)
        assertEquals("content://download/$taskId", task.destinationUri)
        assertEquals(bytes.size.toLong(), task.downloadedBytes)
        assertEquals(1, history.items.size)
        assertTrue(storage.files.isEmpty())
    }

    @Test
    fun restrictedResponseRequiresUserAction() = runTest {
        val repository = FakeTaskRepository(task())
        val engine = engine(
            repository = repository,
            storage = FakeStorage(),
            history = FakeHistoryRepository(),
            response = response(403, ByteArray(0), "text/plain"),
        )

        engine.execute(taskId)

        val task = repository.tasks.getValue(taskId)
        assertEquals(DownloadStatus.NEEDS_USER_ACTION, task.status)
        assertEquals(DownloadError.ACCESS_RESTRICTED, task.error)
        assertNull(task.destinationUri)
    }

    @Test
    fun fallsBackToAlternateUrlAfterForbidden() = runTest {
        val alternateUrl = "https://cdn.example.com/video-alt.mp4"
        val repository = FakeTaskRepository(task().copy(fallbackUrls = listOf(alternateUrl)))
        val storage = FakeStorage()
        val history = FakeHistoryRepository()
        val transport = ScriptedTransport(
            responses = mapOf(
                sourceUrl to response(403, ByteArray(0), "text/plain"),
                alternateUrl to response(200, mp4Bytes(), "video/mp4", url = alternateUrl),
            ),
            default = response(403, ByteArray(0), "text/plain"),
        )
        val engine = engine(
            repository = repository,
            storage = storage,
            history = history,
            response = transport.default,
            transport = transport,
        )

        engine.execute(taskId)

        val task = repository.tasks.getValue(taskId)
        assertEquals(DownloadStatus.COMPLETED, task.status)
        assertEquals(listOf(sourceUrl, sourceUrl, alternateUrl), transport.requestedUrls)
        assertEquals(1, history.items.size)
        assertTrue(storage.files.isEmpty())
    }

    @Test
    fun fallsBackToAlternateUrlAfterUnauthorized() = runTest {
        val alternateUrl = "https://cdn.example.com/video-alt.mp4"
        val repository = FakeTaskRepository(task().copy(fallbackUrls = listOf(alternateUrl)))
        val transport = ScriptedTransport(
            responses = mapOf(
                sourceUrl to response(401, ByteArray(0), "text/plain"),
                alternateUrl to response(200, mp4Bytes(), "video/mp4", url = alternateUrl),
            ),
            default = response(401, ByteArray(0), "text/plain"),
        )
        val engine = engine(
            repository = repository,
            storage = FakeStorage(),
            history = FakeHistoryRepository(),
            response = transport.default,
            transport = transport,
        )

        engine.execute(taskId)

        assertEquals(DownloadStatus.COMPLETED, repository.tasks.getValue(taskId).status)
        assertEquals(listOf(sourceUrl, alternateUrl), transport.requestedUrls)
    }

    @Test
    fun requiresUserActionWhenAllFallbacksAreRestricted() = runTest {
        val alternateUrl = "https://cdn.example.com/video-alt.mp4"
        val repository = FakeTaskRepository(task().copy(fallbackUrls = listOf(alternateUrl)))
        val transport = ScriptedTransport(
            responses = mapOf(
                sourceUrl to response(403, ByteArray(0), "text/plain"),
                alternateUrl to response(403, ByteArray(0), "text/plain", url = alternateUrl),
            ),
            default = response(403, ByteArray(0), "text/plain"),
        )
        val engine = engine(
            repository = repository,
            storage = FakeStorage(),
            history = FakeHistoryRepository(),
            response = transport.default,
            transport = transport,
        )

        engine.execute(taskId)

        val task = repository.tasks.getValue(taskId)
        assertEquals(DownloadStatus.NEEDS_USER_ACTION, task.status)
        assertEquals(DownloadError.ACCESS_RESTRICTED, task.error)
        assertEquals(listOf(sourceUrl, sourceUrl, alternateUrl, alternateUrl), transport.requestedUrls)
    }

    @Test
    fun skipsUnsafeFallbackUrls() = runTest {
        val repository = FakeTaskRepository(
            task().copy(
                fallbackUrls = listOf(
                    "http://cdn.example.com/video.mp4",
                    "https://localhost/video.mp4",
                ),
            ),
        )
        val transport = ScriptedTransport(
            responses = mapOf(
                sourceUrl to response(403, ByteArray(0), "text/plain"),
            ),
            default = response(403, ByteArray(0), "text/plain"),
        )
        val engine = engine(
            repository = repository,
            storage = FakeStorage(),
            history = FakeHistoryRepository(),
            response = transport.default,
            transport = transport,
        )

        engine.execute(taskId)

        assertEquals(DownloadStatus.NEEDS_USER_ACTION, repository.tasks.getValue(taskId).status)
        assertEquals(listOf(sourceUrl, sourceUrl), transport.requestedUrls)
    }

    @Test
    fun insufficientStorageStopsBeforeWriting() = runTest {
        val repository = FakeTaskRepository(task())
        val storage = FakeStorage(available = 10L)
        val engine = engine(
            repository = repository,
            storage = storage,
            history = FakeHistoryRepository(),
            response = response(200, mp4Bytes(), "video/mp4"),
        )

        engine.execute(taskId)

        val task = repository.tasks.getValue(taskId)
        assertEquals(DownloadStatus.INSUFFICIENT_STORAGE, task.status)
        assertEquals(DownloadError.INSUFFICIENT_STORAGE, task.error)
        assertTrue(storage.prepareCount == 0)
    }

    @Test
    fun resumesPartialDownloadWithMatchingRange() = runTest {
        val prefix = mp4Bytes()
        val suffix = ByteArray(64) { 7 }
        val repository = FakeTaskRepository(
            task().copy(
                totalBytes = (prefix.size + suffix.size).toLong(),
                downloadedBytes = prefix.size.toLong(),
                partialPath = "mem:$taskId",
                etag = "\"v1\"",
            ),
        )
        val storage = FakeStorage(initialFiles = mapOf(taskId to prefix))
        val transport = FakeTransport(
            response(
                code = 206,
                body = suffix,
                contentType = "video/mp4",
                headers = mapOf(
                    "Content-Range" to
                        "bytes ${prefix.size}-${prefix.size + suffix.size - 1}/${prefix.size + suffix.size}",
                    "ETag" to "\"v1\"",
                ),
            ),
        )
        val engine = engine(
            repository = repository,
            storage = storage,
            history = FakeHistoryRepository(),
            response = transport.response,
            transport = transport,
        )

        engine.execute(taskId)

        val task = repository.tasks.getValue(taskId)
        assertEquals(DownloadStatus.COMPLETED, task.status)
        assertEquals((prefix.size + suffix.size).toLong(), task.downloadedBytes)
        assertEquals(prefix.size.toLong(), requireNotNull(transport.lastRangeStart))
        assertEquals(1, transport.callCount)
        assertTrue(storage.files.isEmpty())
    }

    @Test
    fun rejectsPartialResponseWhoseContentRangeLengthMismatches() = runTest {
        val repository = FakeTaskRepository(task())
        val storage = FakeStorage()
        val transport = FakeTransport(
            response(
                code = 206,
                body = ByteArray(32) { 1 },
                contentType = "video/mp4",
                headers = mapOf("Content-Range" to "bytes 0-63/64"),
            ),
        )
        val engine = engine(
            repository = repository,
            storage = storage,
            history = FakeHistoryRepository(),
            response = transport.response,
            transport = transport,
        )

        engine.execute(taskId)

        val task = repository.tasks.getValue(taskId)
        assertEquals(DownloadStatus.FAILED, task.status)
        assertEquals(DownloadError.HTTP_ERROR, task.error)
        assertTrue(transport.callCount > 1)
        assertTrue(storage.files.isEmpty())
    }

    @Test
    fun storageFailureMarksTaskFailedWithoutLeavingArtifact() = runTest {
        val repository = FakeTaskRepository(task())
        val storage = FakeStorage(prepareError = IOException("penyimpanan gagal"))
        val engine = engine(
            repository = repository,
            storage = storage,
            history = FakeHistoryRepository(),
            response = response(200, mp4Bytes(), "video/mp4"),
        )

        engine.execute(taskId)

        val task = repository.tasks.getValue(taskId)
        assertEquals(DownloadStatus.FAILED, task.status)
        assertEquals(DownloadError.STORAGE_ERROR, task.error)
        assertTrue(storage.files.isEmpty())
    }

    @Test
    fun signatureMismatchDeletesTemporaryArtifact() = runTest {
        val repository = FakeTaskRepository(task())
        val storage = FakeStorage()
        val engine = engine(
            repository = repository,
            storage = storage,
            history = FakeHistoryRepository(),
            response = response(200, "bukan media".toByteArray(), "video/mp4"),
        )

        engine.execute(taskId)

        val task = repository.tasks.getValue(taskId)
        assertEquals(DownloadStatus.FAILED, task.status)
        assertEquals(DownloadError.CONTENT_SIGNATURE_MISMATCH, task.error)
        assertNull(task.destinationUri)
        assertTrue(storage.deletedTargets > 0)
        assertTrue(storage.files.isEmpty())
    }

    @Test
    fun signatureMismatchCleanupFailureKeepsReferences() = runTest {
        val repository = FakeTaskRepository(task())
        val storage = FakeStorage(deleteSucceeds = false)
        val engine = engine(
            repository = repository,
            storage = storage,
            history = FakeHistoryRepository(),
            response = response(200, "bukan media".toByteArray(), "video/mp4"),
        )

        engine.execute(taskId)

        val task = repository.tasks.getValue(taskId)
        assertEquals(DownloadStatus.FAILED, task.status)
        assertEquals(DownloadError.STORAGE_ERROR, task.error)
        assertEquals("content://download/$taskId", task.destinationUri)
        assertEquals("mem:$taskId", task.partialPath)
        assertTrue(storage.deletedTargets > 0)
    }

    @Test
    fun capacityProbeFailureStopsDownload() = runTest {
        val repository = FakeTaskRepository(task())
        val storage = FakeStorage(availableError = IOException("stat gagal"))
        val engine = engine(
            repository = repository,
            storage = storage,
            history = FakeHistoryRepository(),
            response = response(200, mp4Bytes(), "video/mp4"),
        )

        engine.execute(taskId)

        val task = repository.tasks.getValue(taskId)
        assertEquals(DownloadStatus.FAILED, task.status)
        assertEquals(DownloadError.STORAGE_ERROR, task.error)
        assertEquals(0, storage.prepareCount)
    }

    @Test
    fun checksCapacityWhenResponseLengthIsUnknown() = runTest {
        val repository = FakeTaskRepository(task())
        val storage = FakeStorage(available = 0L)
        val engine = engine(
            repository = repository,
            storage = storage,
            history = FakeHistoryRepository(),
            response = unknownLengthResponse(mp4Bytes(), "video/mp4"),
        )

        engine.execute(taskId)

        val task = repository.tasks.getValue(taskId)
        assertEquals(DownloadStatus.INSUFFICIENT_STORAGE, task.status)
        assertEquals(DownloadError.INSUFFICIENT_STORAGE, task.error)
        assertEquals(0, storage.prepareCount)
    }

    @Test
    fun historyFailureFailsDownloadAndRemovesArtifact() = runTest {
        val repository = FakeTaskRepository(task())
        val storage = FakeStorage()
        val engine = engine(
            repository = repository,
            storage = storage,
            history = FakeHistoryRepository(failInsert = true),
            response = response(200, mp4Bytes(), "video/mp4"),
        )

        engine.execute(taskId)

        val task = repository.tasks.getValue(taskId)
        assertEquals(DownloadStatus.FAILED, task.status)
        assertEquals(DownloadError.STORAGE_ERROR, task.error)
        assertNull(task.destinationUri)
        assertTrue(storage.deletedTargets > 0)
        assertTrue(storage.files.isEmpty())
    }

    @Test
    fun rechecksCapacityWhileTransferIsRunning() = runTest {
        val bytes = mp4Bytes(8 * 1024 * 1024 + 1)
        val repository = FakeTaskRepository(task())
        val storage = FakeStorage(
            availableSequence = listOf(Long.MAX_VALUE, 0L),
        )
        val engine = engine(
            repository = repository,
            storage = storage,
            history = FakeHistoryRepository(),
            response = response(200, bytes, "video/mp4"),
        )

        engine.execute(taskId)

        val task = repository.tasks.getValue(taskId)
        assertEquals(DownloadStatus.INSUFFICIENT_STORAGE, task.status)
        assertEquals(DownloadError.INSUFFICIENT_STORAGE, task.error)
        assertTrue(storage.deletedTargets > 0)
        assertTrue(storage.files.isEmpty())
    }

    @Test
    fun stopsUnknownLengthTransferWhenCapacityDrops() = runTest {
        val bytes = mp4Bytes(8 * 1024 * 1024 + 1)
        val repository = FakeTaskRepository(task())
        val storage = FakeStorage(
            availableSequence = listOf(Long.MAX_VALUE, 0L),
        )
        val engine = engine(
            repository = repository,
            storage = storage,
            history = FakeHistoryRepository(),
            response = unknownLengthResponse(bytes, "video/mp4"),
        )

        engine.execute(taskId)

        val task = repository.tasks.getValue(taskId)
        assertEquals(DownloadStatus.INSUFFICIENT_STORAGE, task.status)
        assertEquals(DownloadError.INSUFFICIENT_STORAGE, task.error)
        assertTrue(storage.files.isEmpty())
    }

    @Test
    fun diskFullDuringStreamingMarksInsufficientStorageAndCleansPartial() = runTest {
        val repository = FakeTaskRepository(task())
        val storage = FakeStorage(
            writeError = IOException("No space left on device"),
        )
        val engine = engine(
            repository = repository,
            storage = storage,
            history = FakeHistoryRepository(),
            response = response(200, mp4Bytes(), "video/mp4"),
        )

        engine.execute(taskId)

        val task = repository.tasks.getValue(taskId)
        assertEquals(DownloadStatus.INSUFFICIENT_STORAGE, task.status)
        assertEquals(DownloadError.INSUFFICIENT_STORAGE, task.error)
        assertNull(task.destinationUri)
        assertTrue(storage.deletedTargets > 0)
        assertTrue(storage.files.isEmpty())
    }

    @Test
    fun rejectsContentLengthNearLongMaxWithoutOverflow() = runTest {
        val repository = FakeTaskRepository(task())
        val storage = FakeStorage(available = Long.MAX_VALUE)
        val engine = engine(
            repository = repository,
            storage = storage,
            history = FakeHistoryRepository(),
            response = hugeLengthResponse(mp4Bytes(), "video/mp4"),
        )

        engine.execute(taskId)

        val task = repository.tasks.getValue(taskId)
        assertEquals(DownloadStatus.INSUFFICIENT_STORAGE, task.status)
        assertEquals(DownloadError.INSUFFICIENT_STORAGE, task.error)
        assertEquals(0, storage.prepareCount)
    }

    @Test
    fun historyUpdateFailureFailsDownloadAndRemovesArtifact() = runTest {
        val repository = FakeTaskRepository(task())
        val storage = FakeStorage()
        val engine = engine(
            repository = repository,
            storage = storage,
            history = FakeHistoryRepository(
                initialItems = listOf(existingHistoryItem()),
                updateResult = false,
            ),
            response = response(200, mp4Bytes(), "video/mp4"),
        )

        engine.execute(taskId)

        val task = repository.tasks.getValue(taskId)
        assertEquals(DownloadStatus.FAILED, task.status)
        assertEquals(DownloadError.STORAGE_ERROR, task.error)
        assertNull(task.destinationUri)
        assertTrue(storage.files.isEmpty())
    }

    @Test
    fun historyUpdateExceptionFailsDownloadAndRemovesArtifact() = runTest {
        val repository = FakeTaskRepository(task())
        val storage = FakeStorage()
        val engine = engine(
            repository = repository,
            storage = storage,
            history = FakeHistoryRepository(
                initialItems = listOf(existingHistoryItem()),
                updateError = IOException("riwayat gagal diperbarui"),
            ),
            response = response(200, mp4Bytes(), "video/mp4"),
        )

        engine.execute(taskId)

        val task = repository.tasks.getValue(taskId)
        assertEquals(DownloadStatus.FAILED, task.status)
        assertEquals(DownloadError.STORAGE_ERROR, task.error)
        assertTrue(storage.files.isEmpty())
    }

    @Test
    fun historyUpdateSuccessCompletesDownload() = runTest {
        val repository = FakeTaskRepository(task())
        val storage = FakeStorage()
        val history = FakeHistoryRepository(
            initialItems = listOf(existingHistoryItem()),
        )
        val engine = engine(
            repository = repository,
            storage = storage,
            history = history,
            response = response(200, mp4Bytes(), "video/mp4"),
        )

        engine.execute(taskId)

        val task = repository.tasks.getValue(taskId)
        assertEquals(DownloadStatus.COMPLETED, task.status)
        assertEquals(mp4Bytes().size.toLong(), history.items.single().sizeBytes)
    }

    @Test
    fun cancellationFromHistoryUpdateIsPropagated() = runTest {
        val repository = FakeTaskRepository(task())
        val storage = FakeStorage()
        val engine = engine(
            repository = repository,
            storage = storage,
            history = FakeHistoryRepository(
                initialItems = listOf(existingHistoryItem()),
                updateError = kotlinx.coroutines.CancellationException("dibatalkan"),
            ),
            response = response(200, mp4Bytes(), "video/mp4"),
        )

        val error = runCatching { engine.execute(taskId) }.exceptionOrNull()

        assertTrue(error is kotlinx.coroutines.CancellationException)
        assertEquals(DownloadStatus.DOWNLOADING, repository.tasks.getValue(taskId).status)
    }

    @Test
    fun resumesFinalizedArtifactWithoutRedownloading() = runTest {
        val bytes = mp4Bytes()
        val repository = FakeTaskRepository(
            task().copy(
                status = DownloadStatus.QUEUED,
                totalBytes = bytes.size.toLong(),
                downloadedBytes = bytes.size.toLong(),
                destinationUri = "content://download/$taskId",
                partialPath = null,
            ),
        )
        val storage = FakeStorage(initialFinalized = mapOf(taskId to bytes))
        val history = FakeHistoryRepository()
        val transport = FailingTransport()
        val engine = engine(
            repository = repository,
            storage = storage,
            history = history,
            response = response(200, ByteArray(0), "video/mp4"),
            transport = transport,
        )

        engine.execute(taskId)

        val task = repository.tasks.getValue(taskId)
        assertEquals(DownloadStatus.COMPLETED, task.status)
        assertEquals(1, history.items.size)
        assertEquals(0, transport.callCount)
        assertEquals(0, storage.finalizeCount)
    }

    @Test
    fun cancellationAfterFinalizeIsRecoveredOnNextRun() = runTest {
        val bytes = mp4Bytes()
        val repository = FakeTaskRepository(task())
        repository.cancelOnFinalDestinationUpdate = true
        val storage = FakeStorage()
        val history = FakeHistoryRepository()
        val engine = engine(
            repository = repository,
            storage = storage,
            history = history,
            response = response(200, bytes, "video/mp4"),
        )

        val error = runCatching { engine.execute(taskId) }.exceptionOrNull()

        assertTrue(error is kotlinx.coroutines.CancellationException)
        assertEquals(DownloadStatus.DOWNLOADING, repository.tasks.getValue(taskId).status)
        assertTrue(storage.finalized.containsKey(taskId))
        assertEquals(1, storage.finalizeCount)

        repository.cancelOnFinalDestinationUpdate = false
        requeue(repository)
        val transport = FailingTransport()
        val resumed = engine(
            repository = repository,
            storage = storage,
            history = history,
            response = response(200, ByteArray(0), "video/mp4"),
            transport = transport,
        )

        resumed.execute(taskId)

        assertEquals(DownloadStatus.COMPLETED, repository.tasks.getValue(taskId).status)
        assertEquals(1, history.items.size)
        assertEquals(0, transport.callCount)
    }

    @Test
    fun cancellationAfterHistoryInsertDoesNotDuplicateHistoryOnResume() = runTest {
        val bytes = mp4Bytes()
        val repository = FakeTaskRepository(task())
        repository.cancelOnComplete = true
        val storage = FakeStorage()
        val history = FakeHistoryRepository()
        val engine = engine(
            repository = repository,
            storage = storage,
            history = history,
            response = response(200, bytes, "video/mp4"),
        )

        val error = runCatching { engine.execute(taskId) }.exceptionOrNull()

        assertTrue(error is kotlinx.coroutines.CancellationException)
        assertEquals(DownloadStatus.DOWNLOADING, repository.tasks.getValue(taskId).status)
        assertEquals(1, history.items.size)

        repository.cancelOnComplete = false
        requeue(repository)
        val transport = FailingTransport()
        val resumed = engine(
            repository = repository,
            storage = storage,
            history = history,
            response = response(200, ByteArray(0), "video/mp4"),
            transport = transport,
        )

        resumed.execute(taskId)

        assertEquals(DownloadStatus.COMPLETED, repository.tasks.getValue(taskId).status)
        assertEquals(1, history.items.size)
        assertEquals(0, transport.callCount)
    }

    @Test
    fun corruptFinalizedArtifactIsRemovedAndRedownloaded() = runTest {
        val bytes = mp4Bytes()
        val repository = FakeTaskRepository(
            task().copy(
                status = DownloadStatus.QUEUED,
                totalBytes = bytes.size.toLong(),
                downloadedBytes = bytes.size.toLong(),
                destinationUri = "content://download/$taskId",
                partialPath = null,
            ),
        )
        val storage = FakeStorage(initialFinalized = mapOf(taskId to ByteArray(8)))
        val history = FakeHistoryRepository()
        val transport = FakeTransport(response(200, bytes, "video/mp4"))
        val engine = engine(
            repository = repository,
            storage = storage,
            history = history,
            response = transport.response,
            transport = transport,
        )

        engine.execute(taskId)

        assertEquals(DownloadStatus.COMPLETED, repository.tasks.getValue(taskId).status)
        assertEquals(bytes.size.toLong(), repository.tasks.getValue(taskId).downloadedBytes)
        assertEquals(1, transport.callCount)
        assertEquals(1, history.items.size)
    }

    @Test
    fun unknownLengthPartialIsNotFinalizedPrematurely() = runTest {
        val partial = mp4Bytes(32)
        val repository = FakeTaskRepository(
            task().copy(
                status = DownloadStatus.QUEUED,
                totalBytes = null,
                downloadedBytes = partial.size.toLong(),
                destinationUri = "content://download/$taskId",
                partialPath = "mem:$taskId",
            ),
        )
        val storage = FakeStorage(initialFiles = mapOf(taskId to partial))
        val engine = engine(
            repository = repository,
            storage = storage,
            history = FakeHistoryRepository(),
            response = response(200, ByteArray(0), "video/mp4"),
            transport = ThrowingTransport(
                DownloadFailure(DownloadError.EXPIRED_LINK, "tautan kedaluwarsa"),
            ),
        )

        engine.execute(taskId)

        assertEquals(
            DownloadStatus.NEEDS_USER_ACTION,
            repository.tasks.getValue(taskId).status,
        )
        assertEquals(0, storage.finalizeCount)
    }

    @Test
    fun failedDownloadKeepsReferencesWhenCleanupFails() = runTest {
        val repository = FakeTaskRepository(
            task().copy(
                destinationUri = "content://download/$taskId",
            ),
        )
        val storage = FakeStorage(
            initialFiles = mapOf(taskId to ByteArray(0)),
            deleteSucceeds = false,
        )
        val engine = engine(
            repository = repository,
            storage = storage,
            history = FakeHistoryRepository(),
            response = response(200, ByteArray(0), "video/mp4"),
            transport = ThrowingTransport(
                DownloadFailure(DownloadError.EXPIRED_LINK, "tautan kedaluwarsa"),
            ),
        )

        engine.execute(taskId)

        val failed = repository.tasks.getValue(taskId)
        assertEquals(DownloadStatus.NEEDS_USER_ACTION, failed.status)
        assertEquals("content://download/$taskId", failed.destinationUri)
        assertNull(failed.partialPath)
        assertTrue(storage.deletedTargets > 0)
    }

    @Test
    fun cancellationBeforeFinalizeLeavesNoFinalArtifact() = runTest {
        val repository = FakeTaskRepository(task())
        val storage = FakeStorage()
        val engine = engine(
            repository = repository,
            storage = storage,
            history = FakeHistoryRepository(),
            response = response(200, ByteArray(0), "video/mp4"),
            transport = ThrowingTransport(
                kotlinx.coroutines.CancellationException("dibatalkan"),
            ),
        )

        val error = runCatching { engine.execute(taskId) }.exceptionOrNull()

        assertTrue(error is kotlinx.coroutines.CancellationException)
        assertEquals(DownloadStatus.DOWNLOADING, repository.tasks.getValue(taskId).status)
        assertTrue(storage.finalized.isEmpty())
        assertEquals(0, storage.finalizeCount)
    }

    private fun existingHistoryItem() = DownloadedMedia(
        id = taskId,
        displayName = "lama.mp4",
        sourceHost = "cdn.example.com",
        mediaType = MediaType.VIDEO,
        mimeType = "video/mp4",
        contentUri = "content://download/lama",
        sizeBytes = 1L,
        createdAtEpochMillis = 1L,
    )

    private fun engine(
        repository: FakeTaskRepository,
        storage: FakeStorage,
        history: FakeHistoryRepository,
        response: DownloadHttpResponse,
        transport: DownloadHttpTransport = FakeTransport(response),
    ) = DownloadEngine(
        repository = repository,
        historyRepository = history,
        storage = storage,
        transport = transport,
        notifier = FakeNotifier(),
        currentTimeMillis = { 1_000L },
        monotonicTimeMillis = { 1_000L },
    )

    private fun requeue(repository: FakeTaskRepository) {
        repository.tasks[taskId] = repository.tasks.getValue(taskId)
            .copy(status = DownloadStatus.QUEUED)
    }

    private fun task() = DownloadTask(
        id = taskId,
        displayName = "video.mp4",
        sourceHost = "cdn.example.com",
        mediaType = MediaType.VIDEO,
        format = MediaFormat.MP4,
        mimeType = "video/mp4",
        sourceUrl = sourceUrl,
        status = DownloadStatus.QUEUED,
        totalBytes = null,
        downloadedBytes = 0L,
        destinationUri = null,
        partialPath = null,
        etag = null,
        lastModified = null,
        contentType = null,
        error = null,
        retryCount = 0,
        createdAtEpochMillis = 1L,
        updatedAtEpochMillis = 1L,
        completedAtEpochMillis = null,
    )

    private fun response(
        code: Int,
        body: ByteArray,
        contentType: String,
        headers: Map<String, String> = emptyMap(),
        url: String = sourceUrl,
    ): DownloadHttpResponse {
        val requestUrl = url.toHttpUrl()
        val request = Request.Builder().url(requestUrl).build()
        val builder = Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("test")
            .body(body.toResponseBody(contentType.toMediaType()))
        headers.forEach { (name, value) -> builder.header(name, value) }
        return DownloadHttpResponse(requestUrl, builder.build())
    }

    private fun unknownLengthResponse(
        body: ByteArray,
        contentType: String,
    ): DownloadHttpResponse {
        val url = sourceUrl.toHttpUrl()
        val request = Request.Builder().url(url).build()
        val responseBody = object : ResponseBody() {
            override fun contentType() = contentType.toMediaType()

            override fun contentLength(): Long = -1L

            override fun source(): BufferedSource = Buffer().write(body)
        }
        val response = Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("test")
            .body(responseBody)
            .build()
        return DownloadHttpResponse(url, response)
    }

    private fun hugeLengthResponse(
        body: ByteArray,
        contentType: String,
    ): DownloadHttpResponse {
        val url = sourceUrl.toHttpUrl()
        val request = Request.Builder().url(url).build()
        val responseBody = object : ResponseBody() {
            override fun contentType() = contentType.toMediaType()

            override fun contentLength(): Long = Long.MAX_VALUE

            override fun source(): BufferedSource = Buffer().write(body)
        }
        val response = Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("test")
            .body(responseBody)
            .build()
        return DownloadHttpResponse(url, response)
    }

    private fun mp4Bytes(size: Int = 64): ByteArray = ByteArray(size).also { bytes ->
        "ftyp".toByteArray().copyInto(bytes, 4)
        "isom".toByteArray().copyInto(bytes, 8)
    }

    private class FakeTransport(
        val response: DownloadHttpResponse,
    ) : DownloadHttpTransport {
        var lastRangeStart: Long? = null
        var callCount = 0

        override suspend fun execute(
            url: okhttp3.HttpUrl,
            rangeStart: Long?,
            userAgent: String,
        ): DownloadHttpResponse {
            callCount += 1
            lastRangeStart = rangeStart
            return response
        }
    }

    private class ScriptedTransport(
        private val responses: Map<String, DownloadHttpResponse>,
        val default: DownloadHttpResponse,
    ) : DownloadHttpTransport {
        val requestedUrls = mutableListOf<String>()

        override suspend fun execute(
            url: okhttp3.HttpUrl,
            rangeStart: Long?,
            userAgent: String,
        ): DownloadHttpResponse {
            val value = url.toString()
            requestedUrls += value
            return responses[value] ?: default
        }
    }

    private class FailingTransport : DownloadHttpTransport {
        var callCount = 0

        override suspend fun execute(
            url: okhttp3.HttpUrl,
            rangeStart: Long?,
            userAgent: String,
        ): DownloadHttpResponse {
            callCount += 1
            error("Unduhan tidak boleh dijalankan ulang.")
        }
    }

    private class ThrowingTransport(
        private val error: Throwable,
    ) : DownloadHttpTransport {
        override suspend fun execute(
            url: okhttp3.HttpUrl,
            rangeStart: Long?,
            userAgent: String,
        ): DownloadHttpResponse = throw error
    }

    private class FakeNotifier : DownloadNotifier {
        override fun notifyProgress(task: DownloadTask) = Unit

        override fun notifyCompleted(task: DownloadTask) = Unit

        override fun notifyFailed(task: DownloadTask) = Unit

        override fun cancel(taskId: String) = Unit
    }

    private class FakeStorage(
        private val available: Long = Long.MAX_VALUE,
        initialFiles: Map<String, ByteArray> = emptyMap(),
        initialFinalized: Map<String, ByteArray> = emptyMap(),
        private val prepareError: IOException? = null,
        private val availableError: IOException? = null,
        private val availableSequence: List<Long>? = null,
        private val writeError: IOException? = null,
        private val deleteSucceeds: Boolean = true,
    ) : DownloadStorage {
        val files = mutableMapOf<String, ByteArrayOutputStream>()
        val finalized = mutableMapOf<String, ByteArrayOutputStream>()
        var prepareCount = 0
        var finalizeCount = 0
        var deletedTargets = 0
        private var availableIndex = 0

        init {
            initialFiles.forEach { (id, bytes) ->
                files[id] = ByteArrayOutputStream().apply { write(bytes) }
            }
            initialFinalized.forEach { (id, bytes) ->
                finalized[id] = ByteArrayOutputStream().apply { write(bytes) }
            }
        }

        override suspend fun availableBytes(): Long {
            availableError?.let { throw it }
            val sequence = availableSequence
            if (sequence != null && sequence.isNotEmpty()) {
                val value = sequence[minOf(availableIndex, sequence.lastIndex)]
                availableIndex += 1
                return value
            }
            return available
        }

        override suspend fun prepare(
            task: DownloadTask,
            proposedDisplayName: String?,
        ): DownloadStorageTarget {
            prepareCount += 1
            prepareError?.let { throw it }
            files.putIfAbsent(task.id, ByteArrayOutputStream())
            return DownloadStorageTarget(
                destinationUri = "content://download/${task.id}",
                partialPath = "mem:${task.id}",
                displayName = proposedDisplayName ?: task.displayName,
                existingBytes = 0L,
            )
        }

        override suspend fun openAppend(target: DownloadStorageTarget): OutputStream {
            val error = writeError
            if (error != null) {
                return object : OutputStream() {
                    override fun write(b: Int) = throw error

                    override fun write(b: ByteArray, off: Int, len: Int) = throw error
                }
            }
            return files.getValue(requireNotNull(target.partialPath).removePrefix("mem:"))
        }

        override suspend fun readPrefix(target: DownloadStorageTarget, maxBytes: Int): ByteArray {
            val bytes = bytesFor(target)
            return bytes.copyOf(minOf(maxBytes, bytes.size))
        }

        override suspend fun size(target: DownloadStorageTarget): Long =
            bytesFor(target).size.toLong()

        override suspend fun finalize(
            target: DownloadStorageTarget,
            task: DownloadTask,
            sizeBytes: Long,
        ): StoredDownload {
            finalizeCount += 1
            val bytes = files.remove(requireNotNull(target.partialPath).removePrefix("mem:"))
                ?.toByteArray()
                ?: ByteArray(0)
            finalized[task.id] = ByteArrayOutputStream().apply { write(bytes) }
            return StoredDownload(
                contentUri = "content://download/${task.id}",
                displayName = target.displayName,
                sizeBytes = bytes.size.toLong(),
            )
        }

        override suspend fun finalizedSize(
            target: DownloadStorageTarget,
            expectedSize: Long,
        ): Long? {
            val id = destinationKey(target) ?: return null
            return finalized[id]?.size()?.toLong()?.takeIf { it > 0L }
        }

        override suspend fun delete(target: DownloadStorageTarget): Boolean {
            deletedTargets += 1
            if (!deleteSucceeds) return false
            target.partialPath
                ?.takeIf { it.startsWith("mem:") }
                ?.removePrefix("mem:")
                ?.let(files::remove)
            destinationKey(target)?.let { key ->
                files.remove(key)
                finalized.remove(key)
            }
            return true
        }

        private fun bytesFor(target: DownloadStorageTarget): ByteArray {
            val partialKey = target.partialPath
                ?.takeIf { it.startsWith("mem:") }
                ?.removePrefix("mem:")
            val key = partialKey ?: destinationKey(target)
                ?: error("Tujuan penyimpanan tidak tersedia.")
            return files[key]?.toByteArray() ?: finalized[key]?.toByteArray()
                ?: error("File tidak ditemukan: $key")
        }

        private fun destinationKey(target: DownloadStorageTarget): String? =
            target.destinationUri
                ?.takeIf { it.startsWith("content://download/") }
                ?.removePrefix("content://download/")
    }

    private class FakeTaskRepository(initial: DownloadTask) : DownloadTaskRepository {
        val tasks = linkedMapOf(initial.id to initial)
        var cancelOnFinalDestinationUpdate = false
        var cancelOnComplete = false

        override fun observeAll(): Flow<List<DownloadTask>> = flowOf(tasks.values.toList())

        override suspend fun getById(id: String): DownloadTask? = tasks[id]

        override suspend fun create(request: DownloadRequest): DownloadTask =
            error("create tidak dipakai")

        override suspend fun createIfAbsent(request: DownloadRequest): DownloadCreateResult =
            error("createIfAbsent tidak dipakai")

        override suspend fun updateProgress(
            id: String,
            downloadedBytes: Long,
            totalBytes: Long?,
            etag: String?,
            lastModified: String?,
            contentType: String?,
            updatedAtEpochMillis: Long,
        ): Boolean = update(id) {
            it.copy(
                downloadedBytes = downloadedBytes,
                totalBytes = totalBytes,
                etag = etag,
                lastModified = lastModified,
                contentType = contentType,
                updatedAtEpochMillis = updatedAtEpochMillis,
            )
        }

        override suspend fun updateStatus(
            id: String,
            status: DownloadStatus,
            error: DownloadError?,
            retryCount: Int,
            updatedAtEpochMillis: Long,
        ): Boolean {
            val current = tasks[id] ?: return false
            if (!DownloadStateMachine.canTransition(current.status, status)) return false
            tasks[id] = current.copy(
                status = status,
                error = error,
                retryCount = retryCount,
                updatedAtEpochMillis = updatedAtEpochMillis,
            )
            return true
        }

        override suspend fun updateDestination(
            id: String,
            destinationUri: String?,
            partialPath: String?,
            displayName: String,
            updatedAtEpochMillis: Long,
        ): Boolean {
            if (cancelOnFinalDestinationUpdate && partialPath == null) {
                throw kotlinx.coroutines.CancellationException("dibatalkan setelah finalisasi")
            }
            return update(id) {
                it.copy(
                    destinationUri = destinationUri,
                    partialPath = partialPath,
                    displayName = displayName,
                    updatedAtEpochMillis = updatedAtEpochMillis,
                )
            }
        }

        override suspend fun complete(
            id: String,
            destinationUri: String,
            displayName: String,
            sizeBytes: Long,
            contentType: String?,
            etag: String?,
            lastModified: String?,
            completedAtEpochMillis: Long,
        ): Boolean {
            if (cancelOnComplete) {
                throw kotlinx.coroutines.CancellationException("dibatalkan sebelum selesai")
            }
            val current = tasks[id] ?: return false
            if (!DownloadStateMachine.canTransition(current.status, DownloadStatus.COMPLETED)) {
                return false
            }
            tasks[id] = current.copy(
                status = DownloadStatus.COMPLETED,
                destinationUri = destinationUri,
                displayName = displayName,
                downloadedBytes = sizeBytes,
                totalBytes = sizeBytes,
                contentType = contentType,
                etag = etag,
                lastModified = lastModified,
                sourceUrl = "",
                error = null,
                completedAtEpochMillis = completedAtEpochMillis,
                updatedAtEpochMillis = completedAtEpochMillis,
            )
            return true
        }

        override suspend fun clearSourceUrl(id: String, updatedAtEpochMillis: Long): Boolean =
            update(id) { it.copy(sourceUrl = "", updatedAtEpochMillis = updatedAtEpochMillis) }

        override suspend fun delete(id: String): Boolean = tasks.remove(id) != null

        override suspend fun recoverInterrupted(updatedAtEpochMillis: Long): List<DownloadTask> =
            emptyList()

        override suspend fun getCancelledWithArtifacts(): List<DownloadTask> = emptyList()

        override suspend fun clearAll() = tasks.clear()

        private fun update(id: String, block: (DownloadTask) -> DownloadTask): Boolean {
            val current = tasks[id] ?: return false
            tasks[id] = block(current)
            return true
        }
    }

    private class FakeHistoryRepository(
        private val failInsert: Boolean = false,
        private val updateResult: Boolean = true,
        private val updateError: Throwable? = null,
        initialItems: List<DownloadedMedia> = emptyList(),
    ) : DownloadHistoryRepository {
        val items = initialItems.toMutableList()

        override fun observeAll(): Flow<List<DownloadedMedia>> = flowOf(items)

        override suspend fun getById(id: String): DownloadedMedia? =
            items.firstOrNull { it.id == id }

        override suspend fun insert(item: DownloadedMedia) {
            if (failInsert) throw IOException("riwayat gagal disimpan")
            items += item
        }

        override suspend fun update(item: DownloadedMedia): Boolean {
            updateError?.let { throw it }
            if (!updateResult) return false
            val index = items.indexOfFirst { it.id == item.id }
            if (index < 0) return false
            items[index] = item
            return true
        }

        override suspend fun delete(id: String): Boolean =
            items.removeAll { it.id == id }

        override suspend fun clear() {
            items.clear()
        }
    }
}
