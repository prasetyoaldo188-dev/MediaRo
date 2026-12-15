package id.my.mediaro.data.local.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        DownloadCleanupEntity::class,
        DownloadHistoryEntity::class,
        DownloadTaskEntity::class,
    ],
    version = 8,
    exportSchema = true,
)
@TypeConverters(MediaTypeConverter::class)
abstract class MediaRoDatabase : RoomDatabase() {
    abstract fun downloadCleanupDao(): DownloadCleanupDao

    abstract fun downloadHistoryDao(): DownloadHistoryDao

    abstract fun downloadTaskDao(): DownloadTaskDao

    companion object {
        const val DATABASE_NAME = "mediaro_local.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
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
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "ALTER TABLE `download_tasks` ADD COLUMN `dedupKey` TEXT",
                )
                database.execSQL(
                    "UPDATE `download_tasks` SET `status` = 'DOWNLOADING' " +
                        "WHERE `status` = 'RUNNING'",
                )
                database.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_download_tasks_dedupKey` " +
                        "ON `download_tasks` (`dedupKey`)",
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "CREATE TABLE IF NOT EXISTS `download_cleanup` (" +
                        "`taskId` TEXT NOT NULL, " +
                        "`destinationUri` TEXT, " +
                        "`partialPath` TEXT, " +
                        "`deleteHistory` INTEGER NOT NULL, " +
                        "`deleteTask` INTEGER NOT NULL, " +
                        "`clearSourceUrl` INTEGER NOT NULL, " +
                        "`createdAtEpochMillis` INTEGER NOT NULL, " +
                        "`updatedAtEpochMillis` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`taskId`))",
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_download_cleanup_createdAtEpochMillis` " +
                        "ON `download_cleanup` (`createdAtEpochMillis`)",
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "ALTER TABLE `download_tasks` ADD COLUMN " +
                        "`encryptedFallbackUrls` TEXT NOT NULL DEFAULT ''",
                )
                database.execSQL(
                    "ALTER TABLE `download_tasks` ADD COLUMN " +
                        "`fallbackUrlsIv` TEXT NOT NULL DEFAULT ''",
                )
                database.execSQL(
                    "ALTER TABLE `download_tasks` ADD COLUMN " +
                        "`fallbackEncryptionVersion` INTEGER NOT NULL DEFAULT 0",
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "ALTER TABLE `download_tasks` ADD COLUMN `coverUrl` TEXT",
                )
                database.execSQL(
                    "ALTER TABLE `download_history` ADD COLUMN `coverUrl` TEXT",
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "ALTER TABLE `download_tasks` ADD COLUMN `pageUrl` TEXT",
                )
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "ALTER TABLE `download_history` ADD COLUMN `rowId` TEXT",
                )
                val rows = mutableListOf<Pair<String, String>>()
                database.query(
                    "SELECT `id`, `contentUri` FROM `download_history`",
                ).use { cursor ->
                    val idIndex = cursor.getColumnIndexOrThrow("id")
                    val uriIndex = cursor.getColumnIndexOrThrow("contentUri")
                    while (cursor.moveToNext()) {
                        rows += cursor.getString(idIndex) to cursor.getString(uriIndex)
                    }
                }
                for ((id, contentUri) in rows) {
                    val rowId = mediaStoreRowId(contentUri) ?: continue
                    database.execSQL(
                        "UPDATE `download_history` SET `rowId` = ? WHERE `id` = ?",
                        arrayOf(rowId, id),
                    )
                }
                database.execSQL(
                    "DELETE FROM `download_history` " +
                        "WHERE `rowId` IS NOT NULL AND rowid NOT IN (" +
                        "SELECT MAX(rowid) FROM `download_history` " +
                        "WHERE `rowId` IS NOT NULL GROUP BY `rowId`)",
                )
                database.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS " +
                        "`index_download_history_rowId` " +
                        "ON `download_history` (`rowId`)",
                )
            }
        }

        fun create(
            context: Context,
            name: String = DATABASE_NAME,
        ): MediaRoDatabase = Room.databaseBuilder(
            context.applicationContext,
            MediaRoDatabase::class.java,
            name,
        )
            .addMigrations(
                MIGRATION_1_2,
                MIGRATION_2_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
                MIGRATION_7_8,
            )
            .build()
    }
}
