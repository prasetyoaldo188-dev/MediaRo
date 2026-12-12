package id.my.mediaro.data.download.storage

import id.my.mediaro.domain.model.DownloadTask
import java.io.OutputStream

data class DownloadStorageTarget(
    val destinationUri: String?,
    val partialPath: String?,
    val displayName: String,
    val existingBytes: Long,
    val truncateBeforeWrite: Boolean = false,
)

data class StoredDownload(
    val contentUri: String,
    val displayName: String,
    val sizeBytes: Long,
)

interface DownloadStorage {
    suspend fun availableBytes(): Long

    suspend fun prepare(
        task: DownloadTask,
        proposedDisplayName: String?,
    ): DownloadStorageTarget

    suspend fun openAppend(target: DownloadStorageTarget): OutputStream

    suspend fun readPrefix(target: DownloadStorageTarget, maxBytes: Int): ByteArray

    suspend fun size(target: DownloadStorageTarget): Long

    suspend fun finalize(
        target: DownloadStorageTarget,
        task: DownloadTask,
        sizeBytes: Long,
    ): StoredDownload

    suspend fun finalizedSize(
        target: DownloadStorageTarget,
        expectedSize: Long,
    ): Long?

    suspend fun findExisting(task: DownloadTask): StoredDownload? = null

    suspend fun delete(target: DownloadStorageTarget): Boolean
}
