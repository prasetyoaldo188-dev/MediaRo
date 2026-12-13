package id.my.mediaro.data.local.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import id.my.mediaro.domain.model.MediaType

@Entity(
    tableName = "download_tasks",
    indices = [
        Index(value = ["status"]),
        Index(value = ["createdAtEpochMillis"]),
        Index(value = ["dedupKey"], unique = true),
    ],
)
data class DownloadTaskEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "dedupKey")
    val dedupKey: String?,
    @ColumnInfo(name = "displayName")
    val displayName: String,
    @ColumnInfo(name = "sourceHost")
    val sourceHost: String?,
    @ColumnInfo(name = "mediaType")
    val mediaType: MediaType,
    @ColumnInfo(name = "format")
    val format: String,
    @ColumnInfo(name = "mimeType")
    val mimeType: String?,
    @ColumnInfo(name = "encryptedSourceUrl")
    val encryptedSourceUrl: String,
    @ColumnInfo(name = "urlIv")
    val urlIv: String,
    @ColumnInfo(name = "encryptionVersion")
    val encryptionVersion: Int,
    @ColumnInfo(name = "encryptedFallbackUrls")
    val encryptedFallbackUrls: String,
    @ColumnInfo(name = "fallbackUrlsIv")
    val fallbackUrlsIv: String,
    @ColumnInfo(name = "fallbackEncryptionVersion")
    val fallbackEncryptionVersion: Int,
    @ColumnInfo(name = "status")
    val status: String,
    @ColumnInfo(name = "totalBytes")
    val totalBytes: Long?,
    @ColumnInfo(name = "downloadedBytes")
    val downloadedBytes: Long,
    @ColumnInfo(name = "destinationUri")
    val destinationUri: String?,
    @ColumnInfo(name = "partialPath")
    val partialPath: String?,
    @ColumnInfo(name = "etag")
    val etag: String?,
    @ColumnInfo(name = "lastModified")
    val lastModified: String?,
    @ColumnInfo(name = "contentType")
    val contentType: String?,
    @ColumnInfo(name = "error")
    val error: String?,
    @ColumnInfo(name = "retryCount")
    val retryCount: Int,
    @ColumnInfo(name = "createdAtEpochMillis")
    val createdAtEpochMillis: Long,
    @ColumnInfo(name = "updatedAtEpochMillis")
    val updatedAtEpochMillis: Long,
    @ColumnInfo(name = "completedAtEpochMillis")
    val completedAtEpochMillis: Long?,
    @ColumnInfo(name = "coverUrl")
    val coverUrl: String? = null,
    @ColumnInfo(name = "pageUrl")
    val pageUrl: String? = null,
)
