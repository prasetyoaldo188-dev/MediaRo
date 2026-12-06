package id.my.mediaro.data.download.storage

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.OpenableColumns
import java.io.File

class DownloadFileExporter(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val resolver = appContext.contentResolver

    fun export(sourceUri: Uri, targetUri: Uri): Boolean = runCatching {
        val input = resolver.openInputStream(sourceUri) ?: return@runCatching false
        input.use { source ->
            val output = resolver.openOutputStream(targetUri, "w")
                ?: return@runCatching false
            output.use { target -> source.copyTo(target) }
        }
        true
    }.getOrDefault(false)

    fun delete(uri: Uri): Boolean = runCatching {
        if (isFileProviderUri(uri)) {
            deleteFileProviderUri(uri)
        } else {
            resolver.delete(uri, null, null)
            !exists(uri)
        }
    }.getOrDefault(false)

    fun resolve(uri: Uri): File? = runCatching {
        if (!isFileProviderUri(uri)) return@runCatching null
        val segments = uri.pathSegments
        if (segments.size < 2) return@runCatching null
        val root = fileProviderRoot(segments.first()) ?: return@runCatching null
        val relative = segments.drop(1).joinToString(File.separator)
        if (relative.isBlank()) return@runCatching null
        val canonicalRoot = root.canonicalFile
        val file = File(canonicalRoot, relative).canonicalFile
        if (!file.path.startsWith(canonicalRoot.path + File.separator)) return@runCatching null
        file
    }.getOrNull()

    private fun isFileProviderUri(uri: Uri): Boolean =
        uri.scheme == "content" && uri.authority == "${appContext.packageName}.fileprovider"

    private fun deleteFileProviderUri(uri: Uri): Boolean {
        val file = resolve(uri) ?: return false
        if (!file.exists()) return true
        return file.delete() && !file.exists()
    }

    private fun exists(uri: Uri): Boolean = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
            ?.use { cursor -> cursor.moveToFirst() } ?: true
    }.getOrDefault(true)

    @Suppress("DEPRECATION")
    private fun fileProviderRoot(name: String): File? {
        val external = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?.let { File(it, DIRECTORY_NAME) }
        val internal = File(appContext.filesDir, "Download/$DIRECTORY_NAME")
        val public = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            DIRECTORY_NAME,
        )
        return when (name) {
            "mediaro_downloads" -> external ?: internal
            "mediaro_partials" -> File(external ?: internal, PARTIAL_DIRECTORY)
            "mediaro_internal_downloads" -> internal
            "mediaro_internal_partials" -> File(internal, PARTIAL_DIRECTORY)
            "mediaro_public_downloads" -> public
            else -> null
        }
    }

    private companion object {
        const val DIRECTORY_NAME = "MediaRo"
        const val PARTIAL_DIRECTORY = ".partial"
    }
}
