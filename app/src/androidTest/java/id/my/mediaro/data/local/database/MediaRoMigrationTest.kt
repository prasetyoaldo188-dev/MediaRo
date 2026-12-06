package id.my.mediaro.data.local.database

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MediaRoMigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        MediaRoDatabase::class.java,
    )

    @Test
    fun migratesVersionOneToThreeAndPreservesHistory() {
        helper.createDatabase(DATABASE_V1, 1).apply {
            execSQL(
                "INSERT INTO download_history (" +
                    "id, displayName, sourceHost, mediaType, mimeType, contentUri, " +
                    "sizeBytes, createdAtEpochMillis" +
                    ") VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                arrayOf<Any?>(
                    "history-1",
                    "Lagu lama",
                    "example.com",
                    "AUDIO",
                    "audio/mpeg",
                    "content://media/audio/1",
                    4_096L,
                    42L,
                ),
            )
            close()
        }

        val database = helper.runMigrationsAndValidate(
            DATABASE_V1,
            3,
            true,
            MediaRoDatabase.MIGRATION_1_2,
            MediaRoDatabase.MIGRATION_2_3,
        )

        database.query(
            "SELECT displayName, contentUri FROM download_history WHERE id = ?",
            arrayOf("history-1"),
        ).use { cursor ->
            cursor.moveToFirst()
            assertEquals("Lagu lama", cursor.getString(0))
            assertEquals("content://media/audio/1", cursor.getString(1))
        }
        database.query("SELECT COUNT(*) FROM download_tasks").use { cursor ->
            cursor.moveToFirst()
            assertEquals(0, cursor.getInt(0))
        }
        database.close()
    }

    @Test
    fun migratesVersionTwoToThreeAndNormalizesLegacyStatus() {
        helper.createDatabase(DATABASE_V2, 2).apply {
            execSQL(
                "INSERT INTO download_tasks (" +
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
            close()
        }

        val database = helper.runMigrationsAndValidate(
            DATABASE_V2,
            3,
            true,
            MediaRoDatabase.MIGRATION_2_3,
        )

        database.query(
            "SELECT status, dedupKey FROM download_tasks WHERE id = ?",
            arrayOf("legacy-running"),
        ).use { cursor ->
            cursor.moveToFirst()
            assertEquals("DOWNLOADING", cursor.getString(0))
            assertNull(cursor.getString(1))
        }
        database.close()
    }

    @Test
    fun migratesVersionThreeToFourAndCreatesCleanupTable() {
        helper.createDatabase(DATABASE_V3, 3).close()

        val database = helper.runMigrationsAndValidate(
            DATABASE_V3,
            4,
            true,
            MediaRoDatabase.MIGRATION_3_4,
        )

        database.execSQL(
            "INSERT INTO download_cleanup (" +
                "taskId, destinationUri, partialPath, deleteHistory, deleteTask, " +
                "clearSourceUrl, createdAtEpochMillis, updatedAtEpochMillis" +
                ") VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
            arrayOf<Any?>(
                "task-cleanup",
                "content://media/external/downloads/9",
                "/data/partial.part",
                1,
                1,
                0,
                10L,
                20L,
            ),
        )
        database.query(
            "SELECT destinationUri, deleteHistory, deleteTask FROM download_cleanup " +
                "WHERE taskId = ?",
            arrayOf("task-cleanup"),
        ).use { cursor ->
            cursor.moveToFirst()
            assertEquals("content://media/external/downloads/9", cursor.getString(0))
            assertEquals(1, cursor.getInt(1))
            assertEquals(1, cursor.getInt(2))
        }
        database.close()
    }

    @Test
    fun migratesVersionFourToFiveAndAddsFallbackColumns() {
        helper.createDatabase(DATABASE_V4, 4).apply {
            execSQL(
                "INSERT INTO download_tasks (" +
                    "id, dedupKey, displayName, sourceHost, mediaType, format, mimeType, " +
                    "encryptedSourceUrl, urlIv, encryptionVersion, status, totalBytes, " +
                    "downloadedBytes, destinationUri, partialPath, etag, lastModified, " +
                    "contentType, error, retryCount, createdAtEpochMillis, " +
                    "updatedAtEpochMillis, completedAtEpochMillis" +
                    ") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                arrayOf<Any?>(
                    "legacy-v4",
                    null,
                    "video.mp4",
                    "example.com",
                    "VIDEO",
                    "MP4",
                    "video/mp4",
                    "cipher",
                    "iv",
                    1,
                    "DOWNLOADING",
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
            close()
        }

        val database = helper.runMigrationsAndValidate(
            DATABASE_V4,
            5,
            true,
            MediaRoDatabase.MIGRATION_4_5,
        )

        database.query(
            "SELECT encryptedFallbackUrls, fallbackUrlsIv, fallbackEncryptionVersion " +
                "FROM download_tasks WHERE id = ?",
            arrayOf("legacy-v4"),
        ).use { cursor ->
            cursor.moveToFirst()
            assertEquals("", cursor.getString(0))
            assertEquals("", cursor.getString(1))
            assertEquals(0, cursor.getInt(2))
        }
        database.close()
    }

    private companion object {
        const val DATABASE_V1 = "migration-v1.db"
        const val DATABASE_V2 = "migration-v2.db"
        const val DATABASE_V3 = "migration-v3.db"
        const val DATABASE_V4 = "migration-v4.db"
    }
}
