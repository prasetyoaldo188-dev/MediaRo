package id.my.mediaro.data.local.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadTaskDao {
    @Query("SELECT * FROM download_tasks ORDER BY createdAtEpochMillis DESC")
    fun observeAll(): Flow<List<DownloadTaskEntity>>

    @Query("SELECT id FROM download_tasks WHERE status = 'COMPLETED'")
    fun observeCompletedIds(): Flow<List<String>>

    @Query("SELECT * FROM download_tasks WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DownloadTaskEntity?

    @Query(
        "SELECT * FROM download_tasks " +
            "WHERE status IN ('QUEUED', 'VALIDATING', 'WAITING_FOR_NETWORK', " +
            "'DOWNLOADING', 'RETRY_WAIT') " +
            "ORDER BY createdAtEpochMillis ASC",
    )
    suspend fun getInterrupted(): List<DownloadTaskEntity>

    @Query(
        "SELECT * FROM download_tasks " +
            "WHERE status = 'CANCELLED' " +
            "AND (destinationUri IS NOT NULL OR partialPath IS NOT NULL) " +
            "ORDER BY updatedAtEpochMillis ASC",
    )
    suspend fun getCancelledWithArtifacts(): List<DownloadTaskEntity>

    @Query("SELECT * FROM download_tasks WHERE dedupKey = :dedupKey LIMIT 1")
    suspend fun findByDedupKey(dedupKey: String): DownloadTaskEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: DownloadTaskEntity)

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
    suspend fun updateProgress(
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
    suspend fun transitionStatus(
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
    suspend fun updateDestination(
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
    suspend fun updateFallbackUrls(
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
    suspend fun updateSource(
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
    suspend fun complete(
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
    suspend fun clearSourceUrl(id: String, updatedAtEpochMillis: Long): Int

    @Query("DELETE FROM download_tasks WHERE id = :id")
    suspend fun deleteById(id: String): Int

    @Query("DELETE FROM download_tasks")
    suspend fun clear()
}
