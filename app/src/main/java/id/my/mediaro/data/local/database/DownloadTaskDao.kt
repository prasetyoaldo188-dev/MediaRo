package id.my.mediaro.data.local.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

data class DedupCreateOutcome(
    val entity: DownloadTaskEntity,
    val created: Boolean,
)

@Dao
abstract class DownloadTaskDao {
    @Query("SELECT * FROM download_tasks ORDER BY createdAtEpochMillis DESC")
    abstract fun observeAll(): Flow<List<DownloadTaskEntity>>

    @Query("SELECT id FROM download_tasks WHERE status = 'COMPLETED'")
    abstract fun observeCompletedIds(): Flow<List<String>>

    @Query("SELECT * FROM download_tasks WHERE id = :id LIMIT 1")
    abstract suspend fun getById(id: String): DownloadTaskEntity?

    @Query(
        "SELECT * FROM download_tasks " +
            "WHERE status IN ('QUEUED', 'VALIDATING', 'WAITING_FOR_NETWORK', " +
            "'DOWNLOADING', 'RETRY_WAIT') " +
            "ORDER BY createdAtEpochMillis ASC",
    )
    abstract suspend fun getInterrupted(): List<DownloadTaskEntity>

    @Query(
        "SELECT * FROM download_tasks " +
            "WHERE status = 'CANCELLED' " +
            "AND (destinationUri IS NOT NULL OR partialPath IS NOT NULL) " +
            "ORDER BY updatedAtEpochMillis ASC",
    )
    abstract suspend fun getCancelledWithArtifacts(): List<DownloadTaskEntity>

    @Query("SELECT * FROM download_tasks WHERE dedupKey = :dedupKey LIMIT 1")
    abstract suspend fun findByDedupKey(dedupKey: String): DownloadTaskEntity?

    @Query(
        "SELECT * FROM download_tasks " +
            "WHERE dedupKey = :dedupKey " +
            "AND status IN ('QUEUED', 'VALIDATING', 'WAITING_FOR_NETWORK', " +
            "'DOWNLOADING', 'PAUSED', 'RETRY_WAIT', 'COMPLETED') " +
            "LIMIT 1",
    )
    abstract suspend fun findReusableByDedupKey(dedupKey: String): DownloadTaskEntity?

    @Transaction
    open suspend fun insertIfAbsent(
        entity: DownloadTaskEntity,
        dedupKey: String,
        updatedAtEpochMillis: Long,
    ): DedupCreateOutcome {
        findReusableByDedupKey(dedupKey)?.let { existing ->
            return DedupCreateOutcome(existing, created = false)
        }
        findByDedupKey(dedupKey)?.let { stale ->
            clearDedupKey(stale.id, updatedAtEpochMillis)
        }
        insert(entity)
        return DedupCreateOutcome(entity, created = true)
    }

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insert(entity: DownloadTaskEntity)

    @Query(
        "UPDATE download_tasks SET " +
            "downloadedBytes = :downloadedBytes, " +
            "totalBytes = :totalBytes, " +
            "etag = :etag, " +
            "lastModified = :lastModified, " +
            "contentType = :contentType, " +
            "updatedAtEpochMillis = :updatedAtEpochMillis " +
            "WHERE id = :id",
    )
    abstract suspend fun updateProgress(
        id: String,
        downloadedBytes: Long,
        totalBytes: Long?,
        etag: String?,
        lastModified: String?,
        contentType: String?,
        updatedAtEpochMillis: Long,
    ): Int

    @Query(
        "UPDATE download_tasks SET " +
            "status = :status, " +
            "error = :error, " +
            "retryCount = :retryCount, " +
            "updatedAtEpochMillis = :updatedAtEpochMillis " +
            "WHERE id = :id AND status = :fromStatus",
    )
    abstract suspend fun transitionStatus(
        id: String,
        fromStatus: String,
        status: String,
        error: String?,
        retryCount: Int,
        updatedAtEpochMillis: Long,
    ): Int

    @Query(
        "UPDATE download_tasks SET " +
            "destinationUri = :destinationUri, " +
            "partialPath = :partialPath, " +
            "displayName = :displayName, " +
            "updatedAtEpochMillis = :updatedAtEpochMillis " +
            "WHERE id = :id",
    )
    abstract suspend fun updateDestination(
        id: String,
        destinationUri: String?,
        partialPath: String?,
        displayName: String,
        updatedAtEpochMillis: Long,
    ): Int

    @Query(
        "UPDATE download_tasks SET " +
            "encryptedFallbackUrls = :encryptedFallbackUrls, " +
            "fallbackUrlsIv = :fallbackUrlsIv, " +
            "fallbackEncryptionVersion = :fallbackEncryptionVersion, " +
            "updatedAtEpochMillis = :updatedAtEpochMillis " +
            "WHERE id = :id",
    )
    abstract suspend fun updateFallbackUrls(
        id: String,
        encryptedFallbackUrls: String,
        fallbackUrlsIv: String,
        fallbackEncryptionVersion: Int,
        updatedAtEpochMillis: Long,
    ): Int

    @Query(
        "UPDATE download_tasks SET " +
            "encryptedSourceUrl = :encryptedSourceUrl, " +
            "urlIv = :urlIv, " +
            "encryptionVersion = :encryptionVersion, " +
            "encryptedFallbackUrls = :encryptedFallbackUrls, " +
            "fallbackUrlsIv = :fallbackUrlsIv, " +
            "fallbackEncryptionVersion = :fallbackEncryptionVersion, " +
            "coverUrl = :coverUrl, " +
            "updatedAtEpochMillis = :updatedAtEpochMillis " +
            "WHERE id = :id",
    )
    abstract suspend fun updateSource(
        id: String,
        encryptedSourceUrl: String,
        urlIv: String,
        encryptionVersion: Int,
        encryptedFallbackUrls: String,
        fallbackUrlsIv: String,
        fallbackEncryptionVersion: Int,
        coverUrl: String?,
        updatedAtEpochMillis: Long,
    ): Int

    @Query(
        "UPDATE download_tasks SET " +
            "destinationUri = :destinationUri, " +
            "displayName = :displayName, " +
            "partialPath = NULL, " +
            "totalBytes = :sizeBytes, " +
            "downloadedBytes = :sizeBytes, " +
            "contentType = :contentType, " +
            "etag = :etag, " +
            "lastModified = :lastModified, " +
            "status = 'COMPLETED', " +
            "error = NULL, " +
            "encryptedSourceUrl = '', " +
            "urlIv = '', " +
            "encryptionVersion = 0, " +
            "encryptedFallbackUrls = '', " +
            "fallbackUrlsIv = '', " +
            "fallbackEncryptionVersion = 0, " +
            "updatedAtEpochMillis = :completedAtEpochMillis, " +
            "completedAtEpochMillis = :completedAtEpochMillis " +
            "WHERE id = :id AND status = :fromStatus",
    )
    abstract suspend fun complete(
        id: String,
        fromStatus: String,
        destinationUri: String,
        displayName: String,
        sizeBytes: Long,
        contentType: String?,
        etag: String?,
        lastModified: String?,
        completedAtEpochMillis: Long,
    ): Int

    @Query(
        "UPDATE download_tasks SET " +
            "dedupKey = NULL, " +
            "encryptedSourceUrl = '', " +
            "urlIv = '', " +
            "encryptionVersion = 0, " +
            "encryptedFallbackUrls = '', " +
            "fallbackUrlsIv = '', " +
            "fallbackEncryptionVersion = 0, " +
            "updatedAtEpochMillis = :updatedAtEpochMillis " +
            "WHERE id = :id",
    )
    abstract suspend fun clearSourceUrl(id: String, updatedAtEpochMillis: Long): Int

    @Query(
        "UPDATE download_tasks SET " +
            "dedupKey = NULL, " +
            "updatedAtEpochMillis = :updatedAtEpochMillis " +
            "WHERE id = :id",
    )
    abstract suspend fun clearDedupKey(id: String, updatedAtEpochMillis: Long): Int

    @Query("DELETE FROM download_tasks WHERE id = :id")
    abstract suspend fun deleteById(id: String): Int

    @Query("DELETE FROM download_tasks")
    abstract suspend fun clear()
}
