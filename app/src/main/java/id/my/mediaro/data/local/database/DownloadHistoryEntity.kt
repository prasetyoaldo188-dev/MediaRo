package id.my.mediaro.data.local.database

import android.net.Uri
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import id.my.mediaro.domain.model.MediaType

@Entity(
    tableName = "download_history",
    indices = [
        Index(value = ["rowId"], unique = true),
        Index(value = ["createdAtEpochMillis"]),
    ],
)
data class DownloadHistoryEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "displayName")
    val displayName: String,
    @ColumnInfo(name = "sourceHost")
    val sourceHost: String?,
    @ColumnInfo(name = "mediaType")
    val mediaType: MediaType,
    @ColumnInfo(name = "mimeType")
    val mimeType: String?,
    @ColumnInfo(name = "contentUri")
    val contentUri: String,
    @ColumnInfo(name = "sizeBytes")
    val sizeBytes: Long?,
    @ColumnInfo(name = "createdAtEpochMillis")
    val createdAtEpochMillis: Long,
    @ColumnInfo(name = "rowId")
    val rowId: String? = null,
    @ColumnInfo(name = "coverUrl")
    val coverUrl: String? = null,
)

internal fun mediaStoreRowId(contentUri: String): String? {
    val id = Uri.parse(contentUri).lastPathSegment ?: return null
    return id.takeIf { it.toLongOrNull() != null }
}
