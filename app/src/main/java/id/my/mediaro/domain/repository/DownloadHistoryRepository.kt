package id.my.mediaro.domain.repository

import id.my.mediaro.domain.model.DownloadedMedia
import kotlinx.coroutines.flow.Flow

interface DownloadHistoryRepository {
    fun observeAll(): Flow<List<DownloadedMedia>>

    suspend fun getAll(): List<DownloadedMedia> = emptyList()

    suspend fun getById(id: String): DownloadedMedia?

    suspend fun getByContentUri(contentUri: String): DownloadedMedia? = null

    suspend fun insert(item: DownloadedMedia)

    suspend fun update(item: DownloadedMedia): Boolean

    suspend fun delete(id: String): Boolean

    suspend fun clear()
}
