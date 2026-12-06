package id.my.mediaro.data.library

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import id.my.mediaro.data.download.storage.DownloadFileExporter
import id.my.mediaro.domain.model.DownloadedMedia
import id.my.mediaro.domain.model.MediaType
import java.util.concurrent.TimeUnit

enum class FileAvailability {
    AVAILABLE,
    MISSING,
    UNKNOWN,
}

class MediaStoreLibrary(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val resolver: ContentResolver = appContext.contentResolver
    private val fileExporter = DownloadFileExporter(appContext)

    fun queryMediaRoMedia(): List<DownloadedMedia>? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            queryMediaStoreApi29()
        } else {
            queryMediaStoreLegacy()
        }
    }.getOrNull()

    fun availability(uri: Uri): FileAvailability {
        if (!isManagedUri(uri)) return FileAvailability.UNKNOWN
        if (uri.authority == fileProviderAuthority()) {
            val file = fileExporter.resolve(uri) ?: return FileAvailability.UNKNOWN
            return if (file.exists()) FileAvailability.AVAILABLE else FileAvailability.MISSING
        }
        val projection = arrayOf(MediaStore.MediaColumns._ID)
        return try {
            resolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) FileAvailability.AVAILABLE else FileAvailability.MISSING
            } ?: FileAvailability.UNKNOWN
        } catch (error: SecurityException) {
            FileAvailability.UNKNOWN
        } catch (error: RuntimeException) {
            FileAvailability.UNKNOWN
        }
    }

    fun delete(uri: Uri): Boolean {
        if (!isManagedUri(uri)) return false
        val deleted = if (uri.authority == fileProviderAuthority()) {
            fileExporter.delete(uri)
        } else {
            runCatching { resolver.delete(uri, null, null) }.getOrDefault(0) > 0
        }
        return deleted || availability(uri) != FileAvailability.AVAILABLE
    }

    fun isManagedUri(uri: Uri): Boolean {
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) return false
        return uri.authority == MediaStore.AUTHORITY || uri.authority == fileProviderAuthority()
    }

    private fun fileProviderAuthority(): String = "${appContext.packageName}.fileprovider"

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun queryMediaStoreApi29(): List<DownloadedMedia> {
        val paths = listOf(
            "Movies/MediaRo/",
            "Music/MediaRo/",
            "Pictures/MediaRo/",
            "Download/MediaRo/",
        )
        val selection = paths.joinToString(
            prefix = "(",
            postfix = ") AND ${MediaStore.MediaColumns.IS_PENDING} = 0",
            separator = " OR ",
        ) { "${MediaStore.MediaColumns.RELATIVE_PATH} = ?" }
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.Files.FileColumns.MEDIA_TYPE,
        )
        return queryFiles(
            collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL),
            projection = projection,
            selection = selection,
            selectionArgs = paths.toTypedArray(),
        )
    }

    @Suppress("DEPRECATION")
    private fun queryMediaStoreLegacy(): List<DownloadedMedia> {
        val directories = listOf(
            Environment.DIRECTORY_MOVIES,
            Environment.DIRECTORY_MUSIC,
            Environment.DIRECTORY_PICTURES,
            Environment.DIRECTORY_DOWNLOADS,
        )
        val prefixes = directories.map { directory ->
            FilePath.prefix(Environment.getExternalStoragePublicDirectory(directory), "MediaRo")
        }
        val selection = prefixes.joinToString(separator = " OR ") {
            "${MediaStore.MediaColumns.DATA} LIKE ?"
        }
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.Files.FileColumns.MEDIA_TYPE,
        )
        return queryFiles(
            collection = MediaStore.Files.getContentUri("external"),
            projection = projection,
            selection = selection,
            selectionArgs = prefixes.toTypedArray(),
        )
    }

    private fun queryFiles(
        collection: Uri,
        projection: Array<String>,
        selection: String,
        selectionArgs: Array<String>,
    ): List<DownloadedMedia> {
        val items = ArrayList<DownloadedMedia>()
        resolver.query(
            collection,
            projection,
            selection,
            selectionArgs,
            "${MediaStore.MediaColumns.DATE_ADDED} DESC",
        )?.use { cursor ->
            val idIndex = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
            val displayNameIndex = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
            val mimeTypeIndex = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
            val sizeIndex = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
            val dateAddedIndex = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
            val mediaTypeIndex = cursor.getColumnIndex(MediaStore.Files.FileColumns.MEDIA_TYPE)
            if (idIndex < 0 || displayNameIndex < 0) return emptyList()
            while (cursor.moveToNext()) {
                if (cursor.isNull(idIndex)) continue
                val id = cursor.getLong(idIndex)
                if (cursor.isNull(displayNameIndex)) continue
                val displayName = cursor.getString(displayNameIndex)
                if (displayName.isNullOrBlank()) continue
                val mimeType = mimeTypeIndex
                    .takeIf { it >= 0 && !cursor.isNull(it) }
                    ?.let(cursor::getString)
                    ?.takeIf { it.isNotBlank() }
                val size = sizeIndex
                    .takeIf { it >= 0 && !cursor.isNull(it) }
                    ?.let(cursor::getLong)
                    ?.takeIf { it >= 0L }
                val dateAdded = dateAddedIndex
                    .takeIf { it >= 0 && !cursor.isNull(it) }
                    ?.let(cursor::getLong)
                    ?.takeIf { it >= 0L }
                    ?: 0L
                val mediaType = mediaTypeIndex
                    .takeIf { it >= 0 && !cursor.isNull(it) }
                    ?.let(cursor::getInt)
                    ?.let(::mediaTypeFor)
                    ?: MediaType.OTHER
                val contentUri = contentUriFor(mediaType, id) ?: continue
                items += DownloadedMedia(
                    id = contentUri.toString(),
                    displayName = displayName,
                    sourceHost = null,
                    mediaType = mediaType,
                    mimeType = mimeType,
                    contentUri = contentUri.toString(),
                    sizeBytes = size,
                    createdAtEpochMillis = TimeUnit.SECONDS.toMillis(dateAdded),
                )
            }
        }
        return items.distinctBy { it.contentUri }
    }

    private fun contentUriFor(mediaType: MediaType, id: Long): Uri? = runCatching {
        when (mediaType) {
            MediaType.VIDEO -> ContentUris.withAppendedId(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                id,
            )
            MediaType.AUDIO -> ContentUris.withAppendedId(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                id,
            )
            MediaType.IMAGE -> ContentUris.withAppendedId(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                id,
            )
            MediaType.UNKNOWN, MediaType.OTHER -> ContentUris.withAppendedId(
                MediaStore.Files.getContentUri("external"),
                id,
            )
        }
    }.getOrNull()

    private fun mediaTypeFor(value: Int): MediaType = when (value) {
        MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO -> MediaType.VIDEO
        MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO -> MediaType.AUDIO
        MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE -> MediaType.IMAGE
        else -> MediaType.OTHER
    }

    private object FilePath {
        fun prefix(base: java.io.File, directoryName: String): String =
            "${base.absolutePath}/$directoryName/%"
    }
}
