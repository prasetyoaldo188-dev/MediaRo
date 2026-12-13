package id.my.mediaro.domain.repository

import id.my.mediaro.domain.model.DownloadError
import id.my.mediaro.domain.model.DownloadRequest
import id.my.mediaro.domain.model.DownloadStatus
import id.my.mediaro.domain.model.DownloadTask
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

data class DownloadCreateResult(
    val task: DownloadTask,
    val created: Boolean,
)

interface DownloadTaskRepository {
    fun observeAll(): Flow<List<DownloadTask>>

    fun observeCompletedIds(): Flow<Set<String>> =
        observeAll().map { tasks ->
            tasks.asSequence()
                .filter { it.status == DownloadStatus.COMPLETED }
                .mapTo(mutableSetOf()) { it.id }
        }.distinctUntilChanged()

    suspend fun getById(id: String): DownloadTask?

    suspend fun create(request: DownloadRequest): DownloadTask

    suspend fun createIfAbsent(request: DownloadRequest): DownloadCreateResult

    suspend fun updateProgress(
        id: String,
        downloadedBytes: Long,
        totalBytes: Long?,
        etag: String?,
        lastModified: String?,
        contentType: String?,
        updatedAtEpochMillis: Long,
    ): Boolean

    suspend fun updateStatus(
        id: String,
        status: DownloadStatus,
        error: DownloadError?,
        retryCount: Int,
        updatedAtEpochMillis: Long,
    ): Boolean

    suspend fun updateDestination(
        id: String,
        destinationUri: String?,
        partialPath: String?,
        displayName: String,
        updatedAtEpochMillis: Long,
    ): Boolean

    suspend fun complete(
        id: String,
        destinationUri: String,
        displayName: String,
        sizeBytes: Long,
        contentType: String?,
        etag: String?,
        lastModified: String?,
        completedAtEpochMillis: Long,
    ): Boolean

    suspend fun clearSourceUrl(id: String, updatedAtEpochMillis: Long): Boolean

    suspend fun updateSource(
        id: String,
        sourceUrl: String,
        fallbackUrls: List<String>,
        coverUrl: String?,
        updatedAtEpochMillis: Long,
    ): Boolean = false

    suspend fun delete(id: String): Boolean

    suspend fun recoverInterrupted(updatedAtEpochMillis: Long): List<DownloadTask>

    suspend fun getCancelledWithArtifacts(): List<DownloadTask>

    suspend fun clearAll()
}
