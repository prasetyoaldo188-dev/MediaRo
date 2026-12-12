package id.my.mediaro.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import id.my.mediaro.data.download.crypto.EncryptedUrl
import id.my.mediaro.data.download.crypto.UrlCipher
import id.my.mediaro.data.local.database.MediaRoDatabase
import id.my.mediaro.domain.model.DownloadRequest
import id.my.mediaro.domain.model.DownloadStatus
import id.my.mediaro.domain.model.MediaFormat
import id.my.mediaro.domain.model.MediaType
import java.util.Base64
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DownloadTaskRepositoryTest {
    private lateinit var database: MediaRoDatabase
    private lateinit var repository: DownloadTaskRepositoryImpl

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            MediaRoDatabase::class.java,
        ).build()
        repository = DownloadTaskRepositoryImpl(
            dao = database.downloadTaskDao(),
            urlCipher = FakeUrlCipher(),
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun createEncryptsSourceUrlAndReturnsDomainTask() = runTest {
        val request = request()

        val task = repository.create(request)
        val stored = database.downloadTaskDao().getById(task.id)

        assertNotNull(stored)
        assertFalse(stored!!.encryptedSourceUrl.contains("token"))
        assertFalse(stored.encryptedSourceUrl == request.sourceUrl)
        assertEquals(request.sourceUrl, task.sourceUrl)
        assertEquals(DownloadStatus.QUEUED, task.status)
        assertEquals("Video Contoh.mp4", task.displayName)
    }

    @Test
    fun createEncryptsFallbackUrlsAndRestoresThem() = runTest {
        val fallbackUrl = "https://cdn.example.com/video-alt.mp4?token=alt"
        val request = request().copy(fallbackUrls = listOf(fallbackUrl))

        val task = repository.create(request)
        val stored = database.downloadTaskDao().getById(task.id)

        assertNotNull(stored)
        assertTrue(stored!!.encryptedFallbackUrls.isNotBlank())
        assertFalse(stored.encryptedFallbackUrls.contains("token"))
        assertFalse(stored.encryptedFallbackUrls.contains("video-alt"))
        assertEquals(1, stored.fallbackEncryptionVersion)
        assertEquals(listOf(fallbackUrl), task.fallbackUrls)
    }

    @Test
    fun duplicateCreateReturnsExistingTask() = runTest {
        val first = repository.create(request())
        val second = repository.create(request())

        assertEquals(first.id, second.id)
        assertEquals(1, repository.observeAll().first().size)
    }

    @Test
    fun duplicateCreateMergesNewFallbackUrlsIntoExistingTask() = runTest {
        val firstFallback = "https://cdn.example.com/video-alt-1.mp4?token=one"
        val secondFallback = "https://cdn.example.com/video-alt-2.mp4?token=two"
        val first = repository.create(request().copy(fallbackUrls = listOf(firstFallback)))

        val duplicate = repository.createIfAbsent(
            request().copy(fallbackUrls = listOf(secondFallback, firstFallback)),
        )

        assertEquals(first.id, duplicate.task.id)
        assertFalse(duplicate.created)
        assertEquals(listOf(firstFallback, secondFallback), duplicate.task.fallbackUrls)
        assertEquals(
            listOf(firstFallback, secondFallback),
            repository.getById(first.id)?.fallbackUrls,
        )
    }

    @Test
    fun duplicateWithoutFallbacksKeepsExistingFallbacks() = runTest {
        val fallback = "https://cdn.example.com/video-alt-1.mp4?token=one"
        val first = repository.create(request().copy(fallbackUrls = listOf(fallback)))

        val duplicate = repository.createIfAbsent(request())

        assertEquals(first.id, duplicate.task.id)
        assertEquals(listOf(fallback), duplicate.task.fallbackUrls)
        assertEquals(listOf(fallback), repository.getById(first.id)?.fallbackUrls)
    }

    @Test
    fun duplicateMergeExcludesSourceUrlAndRespectsLimit() = runTest {
        val existing = "https://cdn.example.com/existing.mp4"
        val first = repository.create(request().copy(fallbackUrls = listOf(existing)))

        val extra = (1..6).map { "https://cdn.example.com/extra-$it.mp4" }
        val duplicate = repository.createIfAbsent(
            request(
                url = "https://cdn.example.com/video.mp4?token=abc",
            ).copy(fallbackUrls = listOf(request().sourceUrl) + extra),
        )

        assertEquals(first.id, duplicate.task.id)
        assertEquals(listOf(existing) + extra.take(3), duplicate.task.fallbackUrls)
        assertFalse(duplicate.task.fallbackUrls.contains(request().sourceUrl))
    }

    @Test
    fun completedTaskIsReturnedForTheSameRequest() = runTest {
        val first = repository.create(request())
        repository.updateStatus(
            id = first.id,
            status = DownloadStatus.DOWNLOADING,
            error = null,
            retryCount = 0,
            updatedAtEpochMillis = 2L,
        )
        repository.complete(
            id = first.id,
            destinationUri = "content://media/external/downloads/1",
            displayName = first.displayName,
            sizeBytes = 10L,
            contentType = "video/mp4",
            etag = null,
            lastModified = null,
            completedAtEpochMillis = 3L,
        )

        val second = repository.create(request())

        assertEquals(first.id, second.id)
        assertEquals(1, repository.observeAll().first().size)
    }

    @Test
    fun invalidTransitionIsRejected() = runTest {
        val task = repository.create(request())

        val updated = repository.updateStatus(
            id = task.id,
            status = DownloadStatus.COMPLETED,
            error = null,
            retryCount = 0,
            updatedAtEpochMillis = 4L,
        )

        assertFalse(updated)
        assertEquals(DownloadStatus.QUEUED, repository.getById(task.id)?.status)
    }

    @Test
    fun completeClearsSourceUrlAndStoresDestination() = runTest {
        val task = repository.create(
            request().copy(fallbackUrls = listOf("https://cdn.example.com/alt.mp4")),
        )
        assertTrue(
            repository.updateStatus(
                id = task.id,
                status = DownloadStatus.DOWNLOADING,
                error = null,
                retryCount = 0,
                updatedAtEpochMillis = 5L,
            ),
        )

        val completed = repository.complete(
            id = task.id,
            destinationUri = "content://media/external/downloads/1",
            displayName = "Video Contoh.mp4",
            sizeBytes = 4_096L,
            contentType = "video/mp4",
            etag = "\"etag\"",
            lastModified = "Wed, 21 Oct 2015 07:28:00 GMT",
            completedAtEpochMillis = 99L,
        )

        assertTrue(completed)
        val stored = repository.getById(task.id)
        assertNotNull(stored)
        assertEquals(DownloadStatus.COMPLETED, stored!!.status)
        assertEquals("", stored.sourceUrl)
        assertTrue(stored.fallbackUrls.isEmpty())
        assertEquals("content://media/external/downloads/1", stored.destinationUri)
        assertEquals(4_096L, stored.downloadedBytes)
        assertEquals(99L, stored.completedAtEpochMillis)
    }

    @Test
    fun recoverInterruptedReturnsQueuedAndDownloadingTasks() = runTest {
        val queued = repository.create(request())
        val downloading = repository.create(request(url = "https://cdn.example.com/audio.mp3"))
        repository.updateStatus(
            id = downloading.id,
            status = DownloadStatus.DOWNLOADING,
            error = null,
            retryCount = 0,
            updatedAtEpochMillis = 10L,
        )

        val recovered = repository.recoverInterrupted(updatedAtEpochMillis = 20L)

        assertEquals(setOf(queued.id, downloading.id), recovered.map { it.id }.toSet())
    }

    @Test
    fun clearSourceUrlRemovesEncryptedPayload() = runTest {
        val task = repository.create(
            request().copy(fallbackUrls = listOf("https://cdn.example.com/alt.mp4")),
        )

        assertTrue(repository.clearSourceUrl(task.id, updatedAtEpochMillis = 10L))

        val stored = repository.getById(task.id)
        assertNotNull(stored)
        assertEquals("", stored!!.sourceUrl)
        assertTrue(stored.fallbackUrls.isEmpty())
        val entity = database.downloadTaskDao().getById(task.id)
        assertEquals("", entity!!.encryptedSourceUrl)
        assertEquals("", entity.urlIv)
        assertEquals(0, entity.encryptionVersion)
        assertEquals("", entity.encryptedFallbackUrls)
        assertEquals("", entity.fallbackUrlsIv)
        assertEquals(0, entity.fallbackEncryptionVersion)
    }

    @Test
    fun deleteRemovesTask() = runTest {
        val task = repository.create(request())

        assertTrue(repository.delete(task.id))

        assertNull(repository.getById(task.id))
    }

    private fun request(
        url: String = "https://cdn.example.com/video.mp4?token=abc",
    ) = DownloadRequest(
        sourceUrl = url,
        displayName = "Video Contoh",
        sourceHost = "cdn.example.com",
        mediaType = MediaType.VIDEO,
        format = MediaFormat.MP4,
        mimeType = "video/mp4",
    )

    private class FakeUrlCipher : UrlCipher {
        override fun encrypt(plaintext: String): EncryptedUrl = EncryptedUrl(
            ciphertext = Base64.getEncoder().encodeToString(plaintext.toByteArray()),
            iv = "iv",
            version = 1,
        )

        override fun decrypt(ciphertext: String, iv: String, version: Int): String =
            String(Base64.getDecoder().decode(ciphertext))
    }
}
