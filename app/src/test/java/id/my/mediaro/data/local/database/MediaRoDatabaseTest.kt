package id.my.mediaro.data.local.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import id.my.mediaro.data.repository.DownloadHistoryRepositoryImpl
import id.my.mediaro.domain.model.DownloadedMedia
import id.my.mediaro.domain.model.MediaType
import java.util.UUID
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MediaRoDatabaseTest {

    @Test
    fun metadataSurvivesDatabaseReopen() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "mediaro-test-${UUID.randomUUID()}.db"
        val media = DownloadedMedia(
            id = "persisted",
            displayName = "Media tetap",
            sourceHost = "example.com",
            mediaType = MediaType.AUDIO,
            mimeType = "audio/mpeg",
            contentUri = "content://media/external/audio/media/1",
            sizeBytes = 4096L,
            createdAtEpochMillis = 42L,
        )

        try {
            var database = openDatabase(context, databaseName)
            DownloadHistoryRepositoryImpl(database.downloadHistoryDao()).insert(media)
            database.close()

            database = openDatabase(context, databaseName)
            val restored = DownloadHistoryRepositoryImpl(
                database.downloadHistoryDao(),
            ).getById(media.id)
            database.close()

            assertEquals(media, restored)
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun migratesVersionTwoTasksAndNormalizesLegacyRunningStatus() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "mediaro-migration-${UUID.randomUUID()}.db"
        val databaseFile = context.getDatabasePath(databaseName)
        databaseFile.parentFile?.mkdirs()

        try {
            createVersionTwoDatabase(databaseFile)

            val database = Room.databaseBuilder(context, MediaRoDatabase::class.java, databaseName)
                .addMigrations(
                    MediaRoDatabase.MIGRATION_1_2,
                    MediaRoDatabase.MIGRATION_2_3,
                    MediaRoDatabase.MIGRATION_3_4,
                    MediaRoDatabase.MIGRATION_4_5,
                    MediaRoDatabase.MIGRATION_5_6,
                    MediaRoDatabase.MIGRATION_6_7,
                    MediaRoDatabase.MIGRATION_7_8,
                )
                .build()
            val task = kotlinx.coroutines.runBlocking {
                database.downloadTaskDao().getById("legacy-running")
            }
            database.close()

            assertEquals("DOWNLOADING", task?.status)
            assertEquals(null, task?.dedupKey)
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun migratesVersionThreeToFourAndPreservesDataAndCleanupTable() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "mediaro-migration-v3-${UUID.randomUUID()}.db"
        val databaseFile = context.getDatabasePath(databaseName)
        databaseFile.parentFile?.mkdirs()

        try {
            createVersionThreeDatabase(databaseFile)

            val database = Room.databaseBuilder(context, MediaRoDatabase::class.java, databaseName)
                .addMigrations(
                    MediaRoDatabase.MIGRATION_1_2,
                    MediaRoDatabase.MIGRATION_2_3,
                    MediaRoDatabase.MIGRATION_3_4,
                    MediaRoDatabase.MIGRATION_4_5,
                    MediaRoDatabase.MIGRATION_5_6,
                    MediaRoDatabase.MIGRATION_6_7,
                    MediaRoDatabase.MIGRATION_7_8,
                )
                .build()
            val result = kotlinx.coroutines.runBlocking {
                val task = database.downloadTaskDao().getById("legacy-running")
                val history = database.downloadHistoryDao().getById("history-v3")
                database.downloadCleanupDao().upsert(
                    DownloadCleanupEntity(
                        taskId = "task-cleanup",
                        destinationUri = "content://download/task-cleanup",
                        partialPath = "/data/partial.part",
                        deleteHistory = true,
                        deleteTask = false,
                        clearSourceUrl = true,
                        createdAtEpochMillis = 10L,
                        updatedAtEpochMillis = 20L,
                    ),
                )
                Triple(task, history, database.downloadCleanupDao().getAll())
            }
            database.close()

            assertNotNull(result.first)
            assertEquals("legacy-running", result.first?.id)
            assertNotNull(result.second)
            assertEquals("Riwayat v3", result.second?.displayName)
            assertEquals(1, result.third.size)
            assertEquals("task-cleanup", result.third.single().taskId)
            assertEquals(
                "content://download/task-cleanup",
                result.third.single().destinationUri,
            )
            assertEquals("/data/partial.part", result.third.single().partialPath)
            assertEquals(true, result.third.single().deleteHistory)
            assertEquals(false, result.third.single().deleteTask)
            assertEquals(true, result.third.single().clearSourceUrl)
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    private fun createVersionThreeDatabase(file: java.io.File) {
        createVersionTwoDatabase(file)
        SQLiteDatabase.openDatabase(
            file.absolutePath,
            null,
            SQLiteDatabase.OPEN_READWRITE,
        ).use { database ->
            database.execSQL("ALTER TABLE `download_tasks` ADD COLUMN `dedupKey` TEXT")
            database.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_download_tasks_dedupKey` " +
                    "ON `download_tasks` (`dedupKey`)",
            )
            database.execSQL(
                "UPDATE `download_tasks` SET `status` = 'DOWNLOADING' " +
                    "WHERE `status` = 'RUNNING'",
            )
            database.execSQL(
                "INSERT INTO `download_history` (" +
                    "id, displayName, sourceHost, mediaType, mimeType, contentUri, " +
                    "sizeBytes, createdAtEpochMillis" +
                    ") VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                arrayOf<Any?>(
                    "history-v3",
                    "Riwayat v3",
                    "example.com",
                    "AUDIO",
                    "audio/mpeg",
                    "content://media/audio/3",
                    4_096L,
                    3L,
                ),
            )
            database.version = 3
        }
    }

    private fun createVersionTwoDatabase(file: java.io.File) {
        SQLiteDatabase.openOrCreateDatabase(file, null).use { database ->
            database.execSQL(
                "CREATE TABLE IF NOT EXISTS `download_history` (" +
                    "`id` TEXT NOT NULL, " +
                    "`displayName` TEXT NOT NULL, " +
                    "`sourceHost` TEXT, " +
                    "`mediaType` TEXT NOT NULL, " +
                    "`mimeType` TEXT, " +
                    "`contentUri` TEXT NOT NULL, " +
                    "`sizeBytes` INTEGER, " +
                    "`createdAtEpochMillis` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`id`))",
            )
            database.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_download_history_createdAtEpochMillis` " +
                    "ON `download_history` (`createdAtEpochMillis`)",
            )
            database.execSQL(
                "CREATE TABLE IF NOT EXISTS `download_tasks` (" +
                    "`id` TEXT NOT NULL, " +
                    "`displayName` TEXT NOT NULL, " +
                    "`sourceHost` TEXT, " +
                    "`mediaType` TEXT NOT NULL, " +
                    "`format` TEXT NOT NULL, " +
                    "`mimeType` TEXT, " +
                    "`encryptedSourceUrl` TEXT NOT NULL, " +
                    "`urlIv` TEXT NOT NULL, " +
                    "`encryptionVersion` INTEGER NOT NULL, " +
                    "`status` TEXT NOT NULL, " +
                    "`totalBytes` INTEGER, " +
                    "`downloadedBytes` INTEGER NOT NULL, " +
                    "`destinationUri` TEXT, " +
                    "`partialPath` TEXT, " +
                    "`etag` TEXT, " +
                    "`lastModified` TEXT, " +
                    "`contentType` TEXT, " +
                    "`error` TEXT, " +
                    "`retryCount` INTEGER NOT NULL, " +
                    "`createdAtEpochMillis` INTEGER NOT NULL, " +
                    "`updatedAtEpochMillis` INTEGER NOT NULL, " +
                    "`completedAtEpochMillis` INTEGER, " +
                    "PRIMARY KEY(`id`))",
            )
            database.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_download_tasks_status` " +
                    "ON `download_tasks` (`status`)",
            )
            database.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_download_tasks_createdAtEpochMillis` " +
                    "ON `download_tasks` (`createdAtEpochMillis`)",
            )
            database.execSQL(
                "INSERT INTO `download_tasks` (" +
                    "id, displayName, sourceHost, mediaType, format, mimeType, " +
                    "encryptedSourceUrl, urlIv, encryptionVersion, status, totalBytes, " +
                    "downloadedBytes, destinationUri, partialPath, etag, lastModified, " +
                    "contentType, error, retryCount, createdAtEpochMillis, " +
                    "updatedAtEpochMillis, completedAtEpochMillis" +
                    ") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                arrayOf<Any?>(
                    "legacy-running",
                    "video.mp4",
                    "example.com",
                    "VIDEO",
                    "MP4",
                    "video/mp4",
                    "cipher",
                    "iv",
                    1,
                    "RUNNING",
                    null,
                    10L,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    0,
                    1L,
                    2L,
                    null,
                ),
            )
            database.version = 2
        }
    }

    private fun openDatabase(context: Context, name: String): MediaRoDatabase =
        Room.databaseBuilder(context, MediaRoDatabase::class.java, name).build()
}
