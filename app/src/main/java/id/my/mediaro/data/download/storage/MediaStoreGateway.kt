package id.my.mediaro.data.download.storage

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.annotation.RequiresApi
import java.io.InputStream
import java.io.OutputStream

internal interface MediaStoreGateway {
    fun insert(values: ContentValues): Uri?

    fun insert(collectionUri: Uri, values: ContentValues): Uri? = insert(values)

    fun update(uri: Uri, values: ContentValues): Int

    fun delete(uri: Uri): Int

    fun exists(uri: Uri): Boolean?

    fun querySize(uri: Uri): Long?

    fun isPending(uri: Uri): Boolean?

    fun nameExists(name: String, relativePath: String): Boolean

    fun nameExists(
        collectionUri: Uri,
        name: String,
        relativePath: String,
    ): Boolean = nameExists(name, relativePath)

    fun findByName(
        collectionUri: Uri,
        name: String,
        relativePath: String,
    ): Uri? = null

    fun openOutputStream(uri: Uri, mode: String): OutputStream?

    fun openInputStream(uri: Uri): InputStream?

    fun openFileDescriptorSize(uri: Uri): Long?
}

internal class ContentResolverMediaStoreGateway(
    private val resolver: ContentResolver,
) : MediaStoreGateway {
    @RequiresApi(Build.VERSION_CODES.Q)
    override fun insert(values: ContentValues): Uri? =
        resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)

    override fun insert(collectionUri: Uri, values: ContentValues): Uri? =
        resolver.insert(collectionUri, values)

    override fun update(uri: Uri, values: ContentValues): Int =
        resolver.update(uri, values, null, null)

    override fun delete(uri: Uri): Int = resolver.delete(uri, null, null)

    override fun exists(uri: Uri): Boolean? = runCatching {
        val projection = arrayOf("_id")
        resolver.query(uri, projection, null, null, null)?.use { cursor ->
            return@runCatching cursor.moveToFirst()
        }
        null
    }.getOrNull()

    override fun querySize(uri: Uri): Long? = runCatching {
        val projection = arrayOf(OpenableColumns.SIZE)
        resolver.query(uri, projection, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (index >= 0 && !cursor.isNull(index)) {
                    return@runCatching cursor.getLong(index).takeIf { it >= 0L }
                }
            }
        }
        null
    }.getOrNull()

    @RequiresApi(Build.VERSION_CODES.Q)
    override fun isPending(uri: Uri): Boolean? = runCatching {
        val projection = arrayOf(MediaStore.Downloads.IS_PENDING)
        resolver.query(uri, projection, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(MediaStore.Downloads.IS_PENDING)
                if (index >= 0 && !cursor.isNull(index)) {
                    return@runCatching cursor.getInt(index) != 0
                }
            }
        }
        null
    }.getOrNull()

    @RequiresApi(Build.VERSION_CODES.Q)
    override fun nameExists(name: String, relativePath: String): Boolean {
        val projection = arrayOf(MediaStore.Downloads._ID)
        val selection = "${MediaStore.Downloads.DISPLAY_NAME} = ? AND " +
            "${MediaStore.Downloads.RELATIVE_PATH} = ?"
        resolver.query(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            arrayOf(name, relativePath),
            null,
        )?.use { cursor ->
            return cursor.moveToFirst()
        }
        return false
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    override fun nameExists(
        collectionUri: Uri,
        name: String,
        relativePath: String,
    ): Boolean {
        val projection = arrayOf(MediaStore.MediaColumns._ID)
        val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND " +
            "${MediaStore.MediaColumns.RELATIVE_PATH} = ?"
        resolver.query(
            collectionUri,
            projection,
            selection,
            arrayOf(name, relativePath),
            null,
        )?.use { cursor ->
            return cursor.moveToFirst()
        }
        return false
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    override fun findByName(
        collectionUri: Uri,
        name: String,
        relativePath: String,
    ): Uri? {
        val projection = arrayOf(MediaStore.MediaColumns._ID)
        val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND " +
            "${MediaStore.MediaColumns.RELATIVE_PATH} = ?"
        resolver.query(
            collectionUri,
            projection,
            selection,
            arrayOf(name, relativePath),
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                if (index >= 0 && !cursor.isNull(index)) {
                    return ContentUris.withAppendedId(collectionUri, cursor.getLong(index))
                }
            }
        }
        return null
    }

    override fun openOutputStream(uri: Uri, mode: String): OutputStream? =
        runCatching { resolver.openOutputStream(uri, mode) }.getOrNull()

    override fun openInputStream(uri: Uri): InputStream? =
        runCatching { resolver.openInputStream(uri) }.getOrNull()

    override fun openFileDescriptorSize(uri: Uri): Long? = runCatching {
        resolver.openFileDescriptor(uri, "r")?.use { descriptor ->
            descriptor.statSize.takeIf { it >= 0L }
        }
    }.getOrNull()
}
