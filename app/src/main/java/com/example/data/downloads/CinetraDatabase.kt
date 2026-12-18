package com.example.data.downloads

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.localmedia.LocalMediaDao
import com.example.data.localmedia.LocalSafFolderEntity
import com.example.data.localmedia.LocalVideoEntity

@Database(
    entities = [
        DownloadedMediaEntity::class,
        SeriesWatchHistoryEntity::class,
        LocalVideoEntity::class,
        LocalSafFolderEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class CinetraDatabase : RoomDatabase() {
    abstract fun downloadsDao(): DownloadsDao
    abstract fun localMediaDao(): LocalMediaDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `local_videos` (
                        `uriString` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `folderName` TEXT NOT NULL,
                        `sourceKind` TEXT NOT NULL,
                        `folderTreeUri` TEXT,
                        `mimeType` TEXT NOT NULL,
                        `codecSummary` TEXT NOT NULL,
                        `width` INTEGER NOT NULL,
                        `height` INTEGER NOT NULL,
                        `durationMs` INTEGER NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `lastPositionMs` INTEGER NOT NULL,
                        `isFavorite` INTEGER NOT NULL,
                        `lastPlayedAtMs` INTEGER,
                        `addedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`uriString`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `local_saf_folders` (
                        `treeUriString` TEXT NOT NULL,
                        `folderName` TEXT NOT NULL,
                        `addedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`treeUriString`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `downloaded_media` ADD COLUMN `finalFilePath` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `downloaded_media` ADD COLUMN `userAgent` TEXT")
                db.execSQL("ALTER TABLE `downloaded_media` ADD COLUMN `cookieHeader` TEXT")
                db.execSQL("ALTER TABLE `downloaded_media` ADD COLUMN `referer` TEXT")
                db.execSQL("ALTER TABLE `downloaded_media` ADD COLUMN `queuedAtMs` INTEGER NOT NULL DEFAULT 0")
            }
        }

        @Volatile
        private var instance: CinetraDatabase? = null

        fun getInstance(context: Context): CinetraDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    CinetraDatabase::class.java,
                    "cinetra_downloads.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
    }
}
