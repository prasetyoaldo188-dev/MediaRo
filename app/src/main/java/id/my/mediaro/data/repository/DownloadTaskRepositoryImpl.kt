package id.my.mediaro.data.repository

import android.database.sqlite.SQLiteConstraintException
import id.my.mediaro.data.download.DownloadDeduplicationKey
import id.my.mediaro.data.download.DownloadFileNameSanitizer
import id.my.mediaro.data.download.crypto.UrlCipher
import id.my.mediaro.data.local.database.DedupCreateOutcome
import id.my.mediaro.data.local.database.DownloadTaskDao
import id.my.mediaro.data.local.database.DownloadTaskEntity
import id.my.mediaro.domain.model.DownloadError
import id.my.mediaro.domain.model.DownloadRequest
import id.my.mediaro.domain.model.DownloadStateMachine
import id.my.mediaro.domain.model.DownloadStatus
import id.my.mediaro.domain.model.DownloadTask
import id.my.mediaro.domain.model.MediaFormat
import id.my.mediaro.domain.model.MediaType
import id.my.mediaro.domain.repository.DownloadCreateResult
import id.my.mediaro.domain.repository.DownloadTaskRepository
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class DownloadTaskRepositoryImpl(
    private val dao: DownloadTaskDao,
    private val urlCipher: UrlCipher,
    private val currentTimeMillis: () -> Long = System::currentTimeMillis,
) : DownloadTaskRepository {
    private val createMutex = Mutex()
    private val taskCache = ConcurrentHashMap<String, DownloadTask>()
    private val decryptedUrlCache = ConcurrentHashMap<String, String>()

    private fun decryptUrlCached(ciphertext: String, iv: String, version: Int): String {
        val key = "$version|$iv|$ciphertext"
        return decryptedUrlCache.getOrPut(key) {
            urlCipher.decrypt(ciphertext, iv, version)
        }
    }

    override fun observeAll(): Flow<List<DownloadTask>> =
        dao.observeAll()
            .map { entities -> entities.map(::mapWithCache) }
            .distinctUntilChanged()
            .flowOn(Dispatchers.IO)

    private fun mapWithCache(entity: DownloadTaskEntity): DownloadTask =
        taskCache.getOrPut(entity.id) { mapEntity(entity) }

    private fun mapEntity(entity: DownloadTaskEntity): DownloadTask =
        entity.toDomain(::decryptUrlCached)

    override fun observeCompletedIds(): Flow<Set<String>> =
        dao.observeCompletedIds()
            .map { ids -> ids.toSet() }
            .distinctUntilChanged()
            .flowOn(Dispatchers.IO)

    override suspend fun getById(id: String): DownloadTask? {
        require(id.isNotBlank()) { "ID unduhan tidak boleh kosong." }
        return dao.getById(id)?.let(::mapEntity)
    }

    override suspend fun create(request: DownloadRequest): DownloadTask =
        createIfAbsent(request).task

    override suspend fun createIfAbsent(request: DownloadRequest): DownloadCreateResult =
        createMutex.withLock {
            val dedupKey = DownloadDeduplicationKey.fromRequest(request)
            val now = currentTimeMillis()
            val id = UUID.randomUUID().toString()
            val displayName = DownloadFileNameSanitizer.sanitize(
                rawName = request.displayName,
                fallbackBase = "MediaRo-media",
                format = request.format,
            )
            val encrypted = urlCipher.encrypt(request.sourceUrl)
            val fallbackUrls = normalizeFallbackUrls(
                raw = request.fallbackUrls,
                excluded = setOf(request.sourceUrl.trim()),
            )
            val encryptedFallbacks = if (fallbackUrls.isEmpty()) {
                null
            } else {
                urlCipher.encrypt(fallbackUrls.joinToString(FALLBACK_SEPARATOR))
            }
            val entity = DownloadTaskEntity(
                id = id,
                dedupKey = dedupKey,
                displayName = displayName,
                sourceHost = request.sourceHost?.takeIf { it.isNotBlank() },
                mediaType = request.mediaType,
                format = request.format.name,
                mimeType = request.mimeType?.takeIf { it.isNotBlank() },
                encryptedSourceUrl = encrypted.ciphertext,
                urlIv = encrypted.iv,
                encryptionVersion = encrypted.version,
                encryptedFallbackUrls = encryptedFallbacks?.ciphertext.orEmpty(),
                fallbackUrlsIv = encryptedFallbacks?.iv.orEmpty(),
                fallbackEncryptionVersion = encryptedFallbacks?.version ?: 0,
                status = DownloadStatus.QUEUED.name,
                totalBytes = null,
                downloadedBytes = 0L,
                destinationUri = null,
                partialPath = null,
                etag = null,
                lastModified = null,
                contentType = null,
                error = null,
                retryCount = 0,
                createdAtEpochMillis = now,
                updatedAtEpochMillis = now,
                completedAtEpochMillis = null,
                coverUrl = request.coverUrl?.takeIf { it.isNotBlank() },
                pageUrl = request.pageUrl?.takeIf { it.isNotBlank() },
            )
            val outcome = try {
                dao.insertIfAbsent(entity, dedupKey, now)
            } catch (error: SQLiteConstraintException) {
                val existing = dao.findByDedupKey(dedupKey) ?: throw error
                DedupCreateOutcome(existing, created = false)
            }
            DownloadCreateResult(
                task = mergeFallbackUrls(outcome.entity, request),
                created = outcome.created,
            )
        }

    override suspend fun updateProgress(
        id: String,
        downloadedBytes: Long,
        totalBytes: Long?,
        etag: String?,
        lastModified: String?,
        contentType: String?,
        updatedAtEpochMillis: Long,
    ): Boolean {
        require(id.isNotBlank()) { "ID unduhan tidak boleh kosong." }
        require(downloadedBytes >= 0) { "Ukuran terunduh tidak boleh negatif." }
        require(totalBytes == null || totalBytes >= 0) { "Ukuran total tidak boleh negatif." }
        taskCache.remove(id)
        return dao.updateProgress(
            id = id,
            downloadedBytes = downloadedBytes,
            totalBytes = totalBytes,
            etag = etag,
            lastModified = lastModified,
            contentType = contentType,
            updatedAtEpochMillis = updatedAtEpochMillis,
        ) > 0
    }

    override suspend fun updateStatus(
        id: String,
        status: DownloadStatus,
        error: DownloadError?,
        retryCount: Int,
        updatedAtEpochMillis: Long,
    ): Boolean {
        require(id.isNotBlank()) { "ID unduhan tidak boleh kosong." }
        require(retryCount >= 0) { "Jumlah percobaan ulang tidak boleh negatif." }
        val current = dao.getById(id) ?: return false
        val currentStatus = DownloadStatus.fromStorageValue(current.status)
        if (!DownloadStateMachine.canTransition(currentStatus, status)) return false
        taskCache.remove(id)
        return dao.transitionStatus(
            id = id,
            fromStatus = current.status,
            status = status.name,
            error = error?.name,
            retryCount = retryCount,
            updatedAtEpochMillis = updatedAtEpochMillis,
        ).also { updated -> if (updated > 0) taskCache.remove(id) } > 0
    }

    override suspend fun updateDestination(
        id: String,
        destinationUri: String?,
        partialPath: String?,
        displayName: String,
        updatedAtEpochMillis: Long,
    ): Boolean {
        require(id.isNotBlank()) { "ID unduhan tidak boleh kosong." }
        require(displayName.isNotBlank()) { "Nama unduhan tidak boleh kosong." }
        taskCache.remove(id)
        return dao.updateDestination(
            id = id,
            destinationUri = destinationUri,
            partialPath = partialPath,
            displayName = displayName,
            updatedAtEpochMillis = updatedAtEpochMillis,
        ).also { updated -> if (updated > 0) taskCache.remove(id) } > 0
    }

    override suspend fun complete(
        id: String,
        destinationUri: String,
        displayName: String,
        sizeBytes: Long,
        contentType: String?,
        etag: String?,
        lastModified: String?,
        completedAtEpochMillis: Long,
    ): Boolean {
        require(id.isNotBlank()) { "ID unduhan tidak boleh kosong." }
        require(destinationUri.isNotBlank()) { "URI tujuan tidak boleh kosong." }
        require(displayName.isNotBlank()) { "Nama unduhan tidak boleh kosong." }
        require(sizeBytes >= 0) { "Ukuran file tidak boleh negatif." }
        val current = dao.getById(id) ?: return false
        val currentStatus = DownloadStatus.fromStorageValue(current.status)
        if (!DownloadStateMachine.canTransition(currentStatus, DownloadStatus.COMPLETED)) {
            return false
        }
        taskCache.remove(id)
        return dao.complete(
            id = id,
            fromStatus = current.status,
            destinationUri = destinationUri,
            displayName = displayName,
            sizeBytes = sizeBytes,
            contentType = contentType,
            etag = etag,
            lastModified = lastModified,
            completedAtEpochMillis = completedAtEpochMillis,
        ).also { completed ->
            if (completed > 0) taskCache.remove(id)
        } > 0
    }

    override suspend fun clearSourceUrl(id: String, updatedAtEpochMillis: Long): Boolean {
        require(id.isNotBlank()) { "ID unduhan tidak boleh kosong." }
        taskCache.remove(id)
        return dao.clearSourceUrl(id, updatedAtEpochMillis)
            .also { updated -> if (updated > 0) taskCache.remove(id) } > 0
    }

    override suspend fun updateSource(
        id: String,
        sourceUrl: String,
        fallbackUrls: List<String>,
        coverUrl: String?,
        updatedAtEpochMillis: Long,
    ): Boolean {
        require(id.isNotBlank()) { "ID unduhan tidak boleh kosong." }
        val normalizedSource = sourceUrl.trim()
        require(normalizedSource.isNotEmpty()) { "URL sumber tidak boleh kosong." }
        val normalizedFallbacks = normalizeFallbackUrls(
            raw = fallbackUrls,
            excluded = setOf(normalizedSource),
        )
        val encryptedSource = urlCipher.encrypt(normalizedSource)
        val encryptedFallbacks = if (normalizedFallbacks.isEmpty()) {
            null
        } else {
            urlCipher.encrypt(normalizedFallbacks.joinToString(FALLBACK_SEPARATOR))
        }
        taskCache.remove(id)
        return dao.updateSource(
            id = id,
            encryptedSourceUrl = encryptedSource.ciphertext,
            urlIv = encryptedSource.iv,
            encryptionVersion = encryptedSource.version,
            encryptedFallbackUrls = encryptedFallbacks?.ciphertext.orEmpty(),
            fallbackUrlsIv = encryptedFallbacks?.iv.orEmpty(),
            fallbackEncryptionVersion = encryptedFallbacks?.version ?: 0,
            coverUrl = coverUrl?.takeIf { it.isNotBlank() },
            updatedAtEpochMillis = updatedAtEpochMillis,
        ).also { updated -> if (updated > 0) taskCache.remove(id) } > 0
    }

    override suspend fun delete(id: String): Boolean {
        require(id.isNotBlank()) { "ID unduhan tidak boleh kosong." }
        taskCache.remove(id)
        return dao.deleteById(id)
            .also { deleted -> if (deleted > 0) taskCache.remove(id) } > 0
    }

    override suspend fun recoverInterrupted(updatedAtEpochMillis: Long): List<DownloadTask> =
        dao.getInterrupted().map(::mapEntity)

    override suspend fun getCancelledWithArtifacts(): List<DownloadTask> =
        dao.getCancelledWithArtifacts().map(::mapEntity)

    override suspend fun clearAll() {
        dao.clear()
        taskCache.clear()
        decryptedUrlCache.clear()
    }

    private suspend fun mergeFallbackUrls(
        existing: DownloadTaskEntity,
        request: DownloadRequest,
    ): DownloadTask {
        val existingTask = mapEntity(existing)
        val merged = normalizeFallbackUrls(
            raw = existingTask.fallbackUrls + request.fallbackUrls,
            excluded = setOf(existingTask.sourceUrl.trim(), request.sourceUrl.trim()),
        )
        if (merged == existingTask.fallbackUrls) return existingTask

        val encrypted = if (merged.isEmpty()) {
            null
        } else {
            urlCipher.encrypt(merged.joinToString(FALLBACK_SEPARATOR))
        }
        taskCache.remove(existing.id)
        val updated = dao.updateFallbackUrls(
            id = existing.id,
            encryptedFallbackUrls = encrypted?.ciphertext.orEmpty(),
            fallbackUrlsIv = encrypted?.iv.orEmpty(),
            fallbackEncryptionVersion = encrypted?.version ?: 0,
            updatedAtEpochMillis = currentTimeMillis(),
        )
        if (updated > 0) taskCache.remove(existing.id)
        return if (updated > 0) existingTask.copy(fallbackUrls = merged) else existingTask
    }

    private fun normalizeFallbackUrls(
        raw: List<String>,
        excluded: Set<String>,
    ): List<String> = raw
        .asSequence()
        .map(String::trim)
        .filter { it.isNotEmpty() }
        .filter { !it.contains('\n') && !it.contains('\r') }
        .filter { it !in excluded }
        .distinct()
        .take(MAX_FALLBACK_URLS)
        .toList()
}

private fun DownloadTaskEntity.toDomain(
    decryptUrl: (ciphertext: String, iv: String, version: Int) -> String,
): DownloadTask {
    val downloadStatus = DownloadStatus.fromStorageValue(status)
    val storedError = DownloadError.fromStorageValue(error)
    val decryptedUrl = if (encryptedSourceUrl.isBlank()) {
        ""
    } else {
        runCatching {
            decryptUrl(encryptedSourceUrl, urlIv, encryptionVersion)
        }.getOrNull().orEmpty()
    }
    val finalError = when {
        storedError != null -> storedError
        encryptedSourceUrl.isNotBlank() && decryptedUrl.isBlank() -> DownloadError.ENCRYPTION_ERROR
        else -> null
    }
    val decryptedFallbacks = if (encryptedFallbackUrls.isBlank()) {
        emptyList()
    } else {
        runCatching {
            decryptUrl(encryptedFallbackUrls, fallbackUrlsIv, fallbackEncryptionVersion)
                .split(FALLBACK_SEPARATOR)
                .map(String::trim)
                .filter { it.isNotEmpty() }
        }.getOrDefault(emptyList())
    }

    return DownloadTask(
        id = id,
        displayName = displayName,
        sourceHost = sourceHost,
        mediaType = mediaType,
        format = MediaFormat.entries.firstOrNull { it.name == format } ?: MediaFormat.UNKNOWN,
        mimeType = mimeType,
        sourceUrl = decryptedUrl,
        status = downloadStatus,
        totalBytes = totalBytes,
        downloadedBytes = downloadedBytes,
        destinationUri = destinationUri,
        partialPath = partialPath,
        etag = etag,
        lastModified = lastModified,
        contentType = contentType,
        error = finalError,
        retryCount = retryCount,
        createdAtEpochMillis = createdAtEpochMillis,
        updatedAtEpochMillis = updatedAtEpochMillis,
        completedAtEpochMillis = completedAtEpochMillis,
        fallbackUrls = decryptedFallbacks,
        coverUrl = coverUrl,
        pageUrl = pageUrl,
    )
}

private const val MAX_FALLBACK_URLS = 4
private const val FALLBACK_SEPARATOR = "\n"
