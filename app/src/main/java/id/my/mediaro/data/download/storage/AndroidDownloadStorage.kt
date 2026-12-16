package id.my.mediaro.data.download.storage

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import id.my.mediaro.data.download.DownloadFileNameSanitizer
import id.my.mediaro.domain.model.DownloadTask
import id.my.mediaro.domain.model.MediaFormat
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class AndroidDownloadStorage internal constructor(
    private val context: Context,
    private val mediaStore: MediaStoreGateway,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val saveToGallery: () -> Boolean = { true },
    private val saveTreeUri: suspend () -> String? = { null },
) : DownloadStorage {
    constructor(context: Context) : this(
        context = context,
        mediaStore = ContentResolverMediaStoreGateway(context.contentResolver),
    )

    constructor(
        context: Context,
        saveToGallery: () -> Boolean,
    ) : this(
        context = context,
        mediaStore = ContentResolverMediaStoreGateway(context.contentResolver),
        saveToGallery = saveToGallery,
    )

    constructor(
        context: Context,
        saveToGallery: () -> Boolean,
        saveTreeUri: suspend () -> String?,
    ) : this(
        context = context,
        mediaStore = ContentResolverMediaStoreGateway(context.contentResolver),
        saveToGallery = saveToGallery,
        saveTreeUri = saveTreeUri,
    )

    private val fileExporter = DownloadFileExporter(context)
    private val prepareMutex = Mutex()

    private fun usesMediaStore(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && saveToGallery()

    private suspend fun resolvedTreeUri(): Uri? =
        saveTreeUri()
            ?.takeIf { it.isNotBlank() }
            ?.let { value -> runCatching { Uri.parse(value) }.getOrNull() }

    private fun isMediaStoreUri(uri: Uri): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uri.authority == MediaStore.AUTHORITY

    private fun isFileProviderUri(uri: Uri): Boolean =
        uri.authority == "${context.packageName}.fileprovider"

    private fun isDocumentUri(uri: Uri): Boolean =
        uri.scheme == "content" && !isMediaStoreUri(uri) && !isFileProviderUri(uri)

    @Suppress("DEPRECATION")
    override suspend fun availableBytes(): Long = withContext(ioDispatcher) {
        val directory = Environment.getExternalStorageDirectory()
        try {
            StatFs(directory.absolutePath).availableBytes
        } catch (error: RuntimeException) {
            throw IOException("Ruang penyimpanan tidak dapat diperiksa.", error)
        }
    }

    override suspend fun prepare(
        task: DownloadTask,
        proposedDisplayName: String?,
    ): DownloadStorageTarget = withContext(ioDispatcher) {
        prepareMutex.withLock {
            val treeUri = resolvedTreeUri()
            when {
                treeUri != null -> prepareDocument(treeUri, task, proposedDisplayName)
                usesMediaStore() -> prepareMediaStore(task, proposedDisplayName)
                else -> prepareLegacyFile(task, proposedDisplayName)
            }
        }
    }

    override suspend fun openAppend(target: DownloadStorageTarget): OutputStream =
        withContext(ioDispatcher) {
            target.partialPath?.let { path ->
                val file = File(path)
                runCatching { file.parentFile?.mkdirs() }
                return@withContext FileOutputStream(file, true)
            }
            val uri = target.destinationUri?.let { value -> Uri.parse(value) }
                ?: throw IOException("Tujuan penyimpanan tidak tersedia.")
            val mode = if (target.truncateBeforeWrite) "wt" else "wa"
            mediaStore.openOutputStream(uri, mode)
                ?: throw IOException("Tidak dapat membuka tujuan penyimpanan.")
        }

    override suspend fun readPrefix(
        target: DownloadStorageTarget,
        maxBytes: Int,
    ): ByteArray = withContext(ioDispatcher) {
        val input = target.partialPath?.let { path ->
            File(path).inputStream()
        } ?: target.destinationUri?.let { value -> Uri.parse(value) }?.let { uri ->
            mediaStore.openInputStream(uri)
        } ?: throw IOException("File unduhan tidak ditemukan.")
        input.use { stream ->
            val buffer = ByteArray(maxBytes)
            var total = 0
            while (total < maxBytes) {
                val read = stream.read(buffer, total, maxBytes - total)
                if (read <= 0) break
                total += read
            }
            buffer.copyOf(total)
        }
    }

    override suspend fun size(target: DownloadStorageTarget): Long = withContext(ioDispatcher) {
        target.partialPath?.let { path ->
            return@withContext File(path).length().coerceAtLeast(0L)
        }
        val uri = target.destinationUri?.let { value -> Uri.parse(value) }
            ?: return@withContext 0L
        mediaStore.openFileDescriptorSize(uri)
            ?: mediaStore.querySize(uri)
            ?: 0L
    }

    override suspend fun finalize(
        target: DownloadStorageTarget,
        task: DownloadTask,
        sizeBytes: Long,
    ): StoredDownload = withContext(ioDispatcher) {
        val destinationUri = target.destinationUri?.let { value -> Uri.parse(value) }
        when {
            destinationUri == null -> finalizeLegacyFile(target, task, sizeBytes)
            isMediaStoreUri(destinationUri) -> finalizeMediaStore(target, sizeBytes)
            isFileProviderUri(destinationUri) -> finalizeLegacyFile(target, task, sizeBytes)
            isDocumentUri(destinationUri) -> finalizeDocument(target, sizeBytes)
            else -> finalizeLegacyFile(target, task, sizeBytes)
        }
    }

    override suspend fun finalizedSize(
        target: DownloadStorageTarget,
        expectedSize: Long,
    ): Long? = withContext(ioDispatcher) {
        val uri = target.destinationUri?.let { value -> Uri.parse(value) }
            ?: return@withContext null
        if (isMediaStoreUri(uri)) {
            val pending = try {
                mediaStore.isPending(uri)
            } catch (error: Exception) {
                null
            }
            if (pending != false) return@withContext null
            val size = try {
                mediaStore.openFileDescriptorSize(uri)
            } catch (error: Exception) {
                null
            } ?: try {
                mediaStore.querySize(uri)
            } catch (error: Exception) {
                null
            }
            return@withContext size?.takeIf { it > 0L }
        }
        if (isFileProviderUri(uri)) {
            val file = fileExporter.resolve(uri) ?: return@withContext null
            if (!file.exists()) return@withContext null
            val length = file.length()
            if (length <= 0L) return@withContext null
            if (length == expectedSize) return@withContext length
            val partialExists = target.partialPath?.let { path -> File(path).exists() } == true
            return@withContext if (partialExists) null else length
        }
        if (isDocumentUri(uri)) {
            val partialExists = target.partialPath?.let { path -> File(path).exists() } == true
            if (partialExists) return@withContext null
            return@withContext documentSize(uri)?.takeIf { it > 0L }
        }
        return@withContext null
    }

    override suspend fun findExisting(task: DownloadTask): StoredDownload? =
        withContext(ioDispatcher) {
            val expected = task.totalBytes?.takeIf { it > 0L }
            val partialPresent = task.partialPath?.let { path -> File(path).exists() } == true
            if (partialPresent) return@withContext null
            task.destinationUri?.let { value ->
                val uri = Uri.parse(value)
                val size = existingSize(uri)
                if (size != null && size > 0L && (expected == null || expected == size)) {
                    return@withContext StoredDownload(
                        contentUri = value,
                        displayName = task.displayName,
                        sizeBytes = size,
                    )
                }
            }
            val name = DownloadFileNameSanitizer.sanitize(
                rawName = task.displayName,
                fallbackBase = task.displayName,
                format = task.format,
            )
            val treeUri = resolvedTreeUri()
            if (treeUri != null) {
                val parent = DocumentFile.fromTreeUri(context, treeUri)
                    ?.takeIf { it.exists() }
                val document = parent?.findFile(name)
                    ?.takeIf { it.exists() && it.isFile }
                    ?: return@withContext null
                val size = documentSize(document.uri) ?: return@withContext null
                if (size <= 0L || (expected != null && expected != size)) {
                    return@withContext null
                }
                return@withContext StoredDownload(
                    contentUri = document.uri.toString(),
                    displayName = document.name ?: name,
                    sizeBytes = size,
                )
            }
            if (usesMediaStore()) {
                val collectionUri = MediaStore.Downloads.EXTERNAL_CONTENT_URI
                val uri = mediaStore.findByName(
                    collectionUri = collectionUri,
                    name = name,
                    relativePath = DOWNLOAD_RELATIVE_PATH,
                ) ?: return@withContext null
                val pending = runCatching { mediaStore.isPending(uri) }.getOrNull()
                if (pending != false) return@withContext null
                val size = existingSize(uri) ?: return@withContext null
                if (size <= 0L || (expected != null && expected != size)) {
                    return@withContext null
                }
                return@withContext StoredDownload(
                    contentUri = uri.toString(),
                    displayName = name,
                    sizeBytes = size,
                )
            }
            val file = File(downloadDirectory(), name)
            if (!file.exists() || !file.isFile || file.length() <= 0L) {
                return@withContext null
            }
            if (expected != null && expected != file.length()) return@withContext null
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            StoredDownload(
                contentUri = uri.toString(),
                displayName = file.name,
                sizeBytes = file.length(),
            )
        }

    override suspend fun delete(target: DownloadStorageTarget): Boolean =
        withContext(ioDispatcher) {
            val partialCleared = target.partialPath?.let { path ->
                runCatching {
                    val file = File(path)
                    !file.exists() || (file.delete() && !file.exists())
                }.getOrDefault(false)
            } ?: true

            val destinationCleared = target.destinationUri
                ?.let { value -> Uri.parse(value) }
                ?.let { uri ->
                    when {
                        isFileProviderUri(uri) -> fileExporter.delete(uri)
                        isMediaStoreUri(uri) -> deleteMediaStore(uri)
                        isDocumentUri(uri) -> deleteDocument(uri)
                        else -> deleteMediaStore(uri)
                    }
                } ?: true

            partialCleared && destinationCleared
        }

    private fun existingSize(uri: Uri): Long? {
        if (isMediaStoreUri(uri)) {
            val pending = runCatching { mediaStore.isPending(uri) }.getOrNull()
            if (pending != false) return null
        }
        return runCatching { mediaStore.openFileDescriptorSize(uri) }
            .getOrNull()
            ?: runCatching { mediaStore.querySize(uri) }.getOrNull()
    }

    private fun documentSize(uri: Uri): Long? =
        runCatching { mediaStore.openFileDescriptorSize(uri) }.getOrNull()
            ?: runCatching { mediaStore.querySize(uri) }.getOrNull()
            ?: runCatching { DocumentFile.fromSingleUri(context, uri)?.length() }
                .getOrNull()
                ?.takeIf { it > 0L }

    private fun deleteDocument(uri: Uri): Boolean {
        val document = DocumentFile.fromSingleUri(context, uri)
        if (document == null) return false
        if (!document.exists()) return true
        val deleted = runCatching { document.delete() }.getOrDefault(false)
        return deleted && !document.exists()
    }

    private fun prepareDocument(
        treeUri: Uri,
        task: DownloadTask,
        proposedDisplayName: String?,
    ): DownloadStorageTarget {
        val parent = DocumentFile.fromTreeUri(context, treeUri)
            ?.takeIf { it.exists() && it.canWrite() }
            ?: throw IOException("Folder simpan tidak dapat diakses.")
        val baseName = DownloadFileNameSanitizer.sanitize(
            rawName = task.displayName,
            fallbackBase = proposedDisplayName ?: task.displayName,
            format = task.format,
        )
        val existingDestination = task.destinationUri
            ?.let { value -> Uri.parse(value) }
            ?.takeIf(::isDocumentUri)
            ?.let { uri -> DocumentFile.fromSingleUri(context, uri) }
            ?.takeIf { it.exists() }
        val destination = when {
            existingDestination != null && existingDestination.length() == 0L ->
                existingDestination

            existingDestination != null -> {
                runCatching { existingDestination.delete() }
                createUniqueDocument(parent, baseName, mimeTypeFor(task))
            }

            else -> createUniqueDocument(parent, baseName, mimeTypeFor(task))
        }
        val partialDirectory = partialDirectory()
        runCatching { partialDirectory.mkdirs() }
        val existingPartial = task.partialPath?.let(::File)
        val partial = if (existingPartial != null && existingPartial.exists()) {
            existingPartial
        } else {
            File(partialDirectory, "${task.id}.part").also { candidate ->
                runCatching { candidate.parentFile?.mkdirs() }
                if (!candidate.exists() && !candidate.createNewFile()) {
                    throw IOException("Tidak dapat membuat file sementara.")
                }
            }
        }
        return DownloadStorageTarget(
            destinationUri = destination.uri.toString(),
            partialPath = partial.absolutePath,
            displayName = destination.name ?: baseName,
            existingBytes = partial.length().coerceAtLeast(0L),
        )
    }

    private fun createUniqueDocument(
        parent: DocumentFile,
        baseName: String,
        mimeType: String,
    ): DocumentFile {
        val dotIndex = baseName.lastIndexOf('.')
        val stem = if (dotIndex > 0) baseName.substring(0, dotIndex) else baseName
        val extension = if (dotIndex > 0) baseName.substring(dotIndex) else ""
        for (index in 0 until MAX_UNIQUE_NAME_ATTEMPTS) {
            val candidate = if (index == 0) baseName else "$stem ($index)$extension"
            if (parent.findFile(candidate) != null) continue
            parent.createFile(mimeType, candidate)?.let { return it }
        }
        throw IOException("Tidak dapat membuat file unduhan.")
    }

    private fun finalizeDocument(
        target: DownloadStorageTarget,
        sizeBytes: Long,
    ): StoredDownload {
        val uri = target.destinationUri?.let { value -> Uri.parse(value) }
            ?: throw IOException("URI unduhan tidak tersedia.")
        if (sizeBytes <= 0L) {
            runCatching { deleteDocument(uri) }
            throw IOException("Ukuran file unduhan tidak valid.")
        }
        val partialPath = target.partialPath
            ?: throw IOException("File sementara tidak tersedia.")
        val partial = File(partialPath)
        if (!partial.exists()) {
            val existing = documentSize(uri)
            if (existing != null && existing == sizeBytes) {
                return StoredDownload(
                    contentUri = uri.toString(),
                    displayName = target.displayName,
                    sizeBytes = existing,
                )
            }
            runCatching { deleteDocument(uri) }
            throw IOException("File sementara tidak ditemukan.")
        }
        try {
            val output = mediaStore.openOutputStream(uri, "wt")
                ?: throw IOException("Tidak dapat membuka tujuan penyimpanan.")
            output.use { destination ->
                partial.inputStream().use { source ->
                    source.fd.sync()
                    source.copyTo(destination)
                }
            }
        } catch (error: IOException) {
            runCatching { deleteDocument(uri) }
            throw error
        }
        val finalSize = documentSize(uri) ?: 0L
        if (finalSize <= 0L || finalSize != sizeBytes) {
            runCatching { deleteDocument(uri) }
            throw IOException("Ukuran file unduhan tidak cocok setelah disimpan.")
        }
        runCatching { partial.delete() }
        return StoredDownload(
            contentUri = uri.toString(),
            displayName = target.displayName,
            sizeBytes = finalSize,
        )
    }

    private fun deleteMediaStore(uri: Uri): Boolean {
        val presentBefore = runCatching { mediaStore.exists(uri) }.getOrNull()
        if (presentBefore == false) return true
        runCatching { mediaStore.delete(uri) }
        val presentAfter = runCatching { mediaStore.exists(uri) }.getOrNull()
        return presentAfter == false
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun prepareMediaStore(
        task: DownloadTask,
        proposedDisplayName: String?,
    ): DownloadStorageTarget {
        val existingUri = task.destinationUri
            ?.takeIf { task.partialPath == null }
            ?.let { value -> Uri.parse(value) }
        if (existingUri != null) {
            val existingSize = mediaStore.querySize(existingUri)
            if (existingSize != null) {
                return DownloadStorageTarget(
                    destinationUri = existingUri.toString(),
                    partialPath = null,
                    displayName = task.displayName,
                    existingBytes = existingSize,
                )
            }
        }

        val baseName = DownloadFileNameSanitizer.sanitize(
            rawName = task.displayName,
            fallbackBase = proposedDisplayName ?: task.displayName,
            format = task.format,
        )
        val collectionUri = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val relativePath = DOWNLOAD_RELATIVE_PATH
        mediaStore.findByName(collectionUri, baseName, relativePath)?.let { existingUri ->
            return DownloadStorageTarget(
                destinationUri = existingUri.toString(),
                partialPath = null,
                displayName = baseName,
                existingBytes = mediaStore.querySize(existingUri)?.coerceAtLeast(0L) ?: 0L,
                truncateBeforeWrite = true,
            )
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, baseName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeTypeFor(task))
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = mediaStore.insert(collectionUri, values)
            ?: throw IOException("Tidak dapat membuat file unduhan.")
        return DownloadStorageTarget(
            destinationUri = uri.toString(),
            partialPath = null,
            displayName = baseName,
            existingBytes = 0L,
        )
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun finalizeMediaStore(
        target: DownloadStorageTarget,
        sizeBytes: Long,
    ): StoredDownload {
        val uri = target.destinationUri?.let { value -> Uri.parse(value) }
            ?: throw IOException("URI unduhan tidak tersedia.")
        if (sizeBytes <= 0L) {
            runCatching { mediaStore.delete(uri) }
            throw IOException("Ukuran file unduhan tidak valid.")
        }
        val verifiedSize = try {
            verifyMediaStoreSize(uri)
        } catch (error: IOException) {
            runCatching { mediaStore.delete(uri) }
            throw error
        }
        if (verifiedSize != sizeBytes) {
            runCatching { mediaStore.delete(uri) }
            throw IOException("Ukuran file unduhan tidak cocok setelah disimpan.")
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.IS_PENDING, 0)
        }
        val updated = try {
            mediaStore.update(uri, values)
        } catch (error: Exception) {
            runCatching { mediaStore.delete(uri) }
            throw if (error is IOException) {
                error
            } else {
                IOException("Tidak dapat menyelesaikan file unduhan.", error)
            }
        }
        if (updated <= 0) {
            runCatching { mediaStore.delete(uri) }
            throw IOException("Tidak dapat menyelesaikan file unduhan.")
        }
        return StoredDownload(
            contentUri = uri.toString(),
            displayName = target.displayName,
            sizeBytes = verifiedSize,
        )
    }

    private fun verifyMediaStoreSize(uri: Uri): Long {
        val descriptorSize = try {
            mediaStore.openFileDescriptorSize(uri)
        } catch (error: Exception) {
            null
        }
        val metadataSize = try {
            mediaStore.querySize(uri)
        } catch (error: Exception) {
            null
        }
        if (descriptorSize != null && metadataSize != null && descriptorSize != metadataSize) {
            throw IOException("Ukuran file unduhan tidak konsisten.")
        }
        val resolvedSize = descriptorSize
            ?: metadataSize
            ?: try {
                countStreamBytes(uri)
            } catch (error: Exception) {
                null
            }
        if (resolvedSize == null || resolvedSize <= 0L) {
            throw IOException("Ukuran file unduhan tidak dapat diverifikasi.")
        }
        return resolvedSize
    }

    private fun countStreamBytes(uri: Uri): Long? {
        val input = mediaStore.openInputStream(uri) ?: return null
        return input.use { stream ->
            val buffer = ByteArray(COUNT_BUFFER_SIZE)
            var total = 0L
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                if (read == 0) continue
                if (total > Long.MAX_VALUE - read.toLong()) {
                    throw IOException("Ukuran file unduhan tidak valid.")
                }
                total += read.toLong()
            }
            total
        }
    }

    private fun prepareLegacyFile(
        task: DownloadTask,
        proposedDisplayName: String?,
    ): DownloadStorageTarget {
        val directory = downloadDirectory()
        runCatching { directory.mkdirs() }
        val partialDirectory = partialDirectory()
        runCatching { partialDirectory.mkdirs() }

        val existingPartial = task.partialPath?.let(::File)
        val partial = if (existingPartial != null && existingPartial.exists()) {
            existingPartial
        } else {
            File(partialDirectory, "${task.id}.part").also { candidate ->
                runCatching { candidate.parentFile?.mkdirs() }
                if (!candidate.exists() && !candidate.createNewFile()) {
                    throw IOException("Tidak dapat membuat file sementara.")
                }
            }
        }

        val existingFinal = task.destinationUri
            ?.let { value -> Uri.parse(value) }
            ?.let { uri -> fileExporter.resolve(uri) }
        val finalFile = when {
            existingFinal != null && existingFinal.exists() && existingFinal.length() == 0L ->
                existingFinal

            existingFinal != null && existingFinal.exists() -> {
                runCatching { existingFinal.delete() }
                reserveLegacyFinal(directory, legacyBaseName(task, proposedDisplayName))
            }

            else -> reserveLegacyFinal(directory, legacyBaseName(task, proposedDisplayName))
        }
        val finalUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            finalFile,
        )
        return DownloadStorageTarget(
            destinationUri = finalUri.toString(),
            partialPath = partial.absolutePath,
            displayName = finalFile.name,
            existingBytes = partial.length().coerceAtLeast(0L),
        )
    }

    private fun finalizeLegacyFile(
        target: DownloadStorageTarget,
        task: DownloadTask,
        sizeBytes: Long,
    ): StoredDownload {
        val partialPath = target.partialPath
            ?: throw IOException("File sementara tidak tersedia.")
        val partial = File(partialPath)
        val finalUri = target.destinationUri?.let { value -> Uri.parse(value) }
            ?: throw IOException("Tujuan unduhan tidak tersedia.")
        val finalFile = fileExporter.resolve(finalUri)
            ?: throw IOException("Tujuan unduhan tidak valid.")
        if (sizeBytes <= 0L) {
            runCatching { partial.delete() }
            runCatching { finalFile.delete() }
            throw IOException("Ukuran file unduhan tidak valid.")
        }
        if (!partial.exists()) {
            if (finalFile.exists() && finalFile.length() == sizeBytes) {
                return StoredDownload(
                    contentUri = finalUri.toString(),
                    displayName = finalFile.name,
                    sizeBytes = finalFile.length(),
                )
            }
            runCatching { finalFile.delete() }
            throw IOException("File sementara tidak ditemukan.")
        }
        try {
            partial.inputStream().use { input ->
                input.fd.sync()
                finalFile.outputStream().use { output -> input.copyTo(output) }
            }
        } catch (error: IOException) {
            runCatching { finalFile.delete() }
            throw error
        }
        val finalSize = finalFile.length()
        if (finalSize <= 0L || finalSize != sizeBytes) {
            runCatching { finalFile.delete() }
            throw IOException("Ukuran file unduhan tidak cocok setelah disimpan.")
        }
        runCatching { partial.delete() }
        runCatching { requestLegacyScan(finalFile) }
        return StoredDownload(
            contentUri = finalUri.toString(),
            displayName = finalFile.name,
            sizeBytes = finalSize,
        )
    }

    @Suppress("DEPRECATION")
    private fun requestLegacyScan(file: File) {
        val publicDirectory = publicDownloadDirectory().absolutePath
        if (!file.absolutePath.startsWith(publicDirectory)) return
        MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), null, null)
    }

    private fun legacyBaseName(
        task: DownloadTask,
        proposedDisplayName: String?,
    ): String = DownloadFileNameSanitizer.sanitize(
        rawName = task.displayName,
        fallbackBase = proposedDisplayName ?: task.displayName,
        format = task.format,
    )

    private fun reserveLegacyFinal(directory: File, requestedName: String): File {
        runCatching { directory.mkdirs() }
        val candidate = File(directory, requestedName)
        if (candidate.exists()) {
            if (candidate.isFile) return candidate
            throw IOException("Tidak dapat menyiapkan file unduhan.")
        }
        if (!candidate.createNewFile()) {
            throw IOException("Tidak dapat menyiapkan file unduhan.")
        }
        return candidate
    }

    @Suppress("DEPRECATION")
    private fun publicDownloadDirectory(): File =
        File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            DIRECTORY_NAME,
        )

    private fun downloadDirectory(): File =
        if (saveToGallery()) publicDownloadDirectory() else appDownloadDirectory()

    private fun appDownloadDirectory(): File {
        val external = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        return if (external != null) {
            File(external, DIRECTORY_NAME)
        } else {
            File(context.filesDir, "Download/$DIRECTORY_NAME")
        }
    }

    private fun partialDirectory(): File {
        val external = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        return if (external != null) {
            File(external, "$DIRECTORY_NAME/$PARTIAL_DIRECTORY")
        } else {
            File(context.filesDir, "Download/$DIRECTORY_NAME/$PARTIAL_DIRECTORY")
        }
    }

    private fun mimeTypeFor(task: DownloadTask): String =
        task.mimeType?.takeIf { it.isNotBlank() } ?: when (task.format) {
            MediaFormat.MP4 -> "video/mp4"
            MediaFormat.WEBM -> "video/webm"
            MediaFormat.MOV -> "video/quicktime"
            MediaFormat.MP3 -> "audio/mpeg"
            MediaFormat.AAC -> "audio/aac"
            MediaFormat.OGG -> "audio/ogg"
            MediaFormat.OPUS -> "audio/opus"
            MediaFormat.WAV -> "audio/wav"
            MediaFormat.FLAC -> "audio/flac"
            MediaFormat.JPEG -> "image/jpeg"
            MediaFormat.PNG -> "image/png"
            MediaFormat.WEBP -> "image/webp"
            MediaFormat.GIF -> "image/gif"
            MediaFormat.AVIF -> "image/avif"
            MediaFormat.HEIC -> "image/heic"
            else -> "application/octet-stream"
        }

    private companion object {
        const val DOWNLOAD_RELATIVE_PATH = "Download/MediaRo/"
        const val DIRECTORY_NAME = "MediaRo"
        const val PARTIAL_DIRECTORY = ".partial"
        const val COUNT_BUFFER_SIZE = 64 * 1024
        const val MAX_UNIQUE_NAME_ATTEMPTS = 100
    }
}
