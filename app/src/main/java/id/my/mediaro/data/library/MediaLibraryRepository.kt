package id.my.mediaro.data.library

import android.net.Uri
import id.my.mediaro.data.local.database.mediaStoreRowId
import id.my.mediaro.domain.repository.DownloadHistoryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class MediaLibraryRepository(
    private val library: MediaStoreLibrary,
    private val historyRepository: DownloadHistoryRepository,
) {
    private val syncMutex = Mutex()

    suspend fun observeAll() = historyRepository.observeAll()

    suspend fun syncStorageWithDatabase(): Boolean = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            val storageItems = library.queryMediaRoMedia() ?: return@withLock false
            val storedRowIds = storageItems.mapNotNullTo(HashSet()) {
                canonicalMediaKey(it.contentUri)
            }

            val existingItems = historyRepository.getAll()
            for (item in existingItems) {
                val rowId = canonicalMediaKey(item.contentUri)
                if (rowId != null && rowId in storedRowIds) continue
                val uri = runCatching { Uri.parse(item.contentUri) }.getOrNull() ?: continue
                if (library.availability(uri) == FileAvailability.MISSING) {
                    historyRepository.delete(item.id)
                }
            }

            val historyByRowId = historyRepository.getAll()
                .mapNotNull { item ->
                    canonicalMediaKey(item.contentUri)?.let { rowId -> rowId to item }
                }
                .toMap()
            val knownRowIds = historyByRowId.keys.toMutableSet()
            for (item in storageItems) {
                val rowId = canonicalMediaKey(item.contentUri) ?: continue
                if (rowId in knownRowIds) continue
                historyRepository.insert(item.copy(id = item.contentUri))
                knownRowIds += rowId
            }
            true
        }
    }

    private fun canonicalMediaKey(uri: String): String? = mediaStoreRowId(uri)

    suspend fun delete(mediaId: String, contentUri: String): Boolean =
        withContext(Dispatchers.IO) {
            require(mediaId.isNotBlank()) { "ID media tidak boleh kosong." }
            val uri = runCatching { Uri.parse(contentUri) }.getOrNull() ?: return@withContext false
            val removedFromStore = library.delete(uri)
            val removedFromHistory = historyRepository.delete(mediaId)
            removedFromStore || removedFromHistory
        }
}
