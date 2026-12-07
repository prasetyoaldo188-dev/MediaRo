package id.my.mediaro.data.library

import android.net.Uri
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
            val storedUris = storageItems.mapTo(HashSet()) { it.contentUri }

            val existingItems = historyRepository.getAll()
            for (item in existingItems) {
                if (item.contentUri in storedUris) continue
                val uri = runCatching { Uri.parse(item.contentUri) }.getOrNull() ?: continue
                if (library.availability(uri) == FileAvailability.MISSING) {
                    historyRepository.delete(item.id)
                }
            }

            val knownUris = historyRepository.getAll().mapTo(HashSet()) { it.contentUri }
            for (item in storageItems) {
                if (item.contentUri in knownUris) continue
                historyRepository.insert(item.copy(id = item.contentUri))
                knownUris += item.contentUri
            }
            true
        }
    }

    suspend fun delete(mediaId: String, contentUri: String): Boolean =
        withContext(Dispatchers.IO) {
            require(mediaId.isNotBlank()) { "ID media tidak boleh kosong." }
            val uri = runCatching { Uri.parse(contentUri) }.getOrNull() ?: return@withContext false
            val removedFromStore = library.delete(uri)
            val removedFromHistory = historyRepository.delete(mediaId)
            removedFromStore || removedFromHistory
        }
}
