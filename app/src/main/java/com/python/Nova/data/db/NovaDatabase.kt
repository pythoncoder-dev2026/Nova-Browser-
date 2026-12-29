package com.python.Nova.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        BookmarkFolderEntity::class,
        BookmarkEntity::class,
        HistoryEntity::class,
        DownloadEntity::class,
        OfflinePageEntity::class,
        UserAgentEntity::class,
        SiteUserAgentEntity::class,
        UserScriptEntity::class,
        SitePermissionEntity::class,
        AdWhitelistEntity::class,
        SpeedDialEntity::class,
        RssFeedEntity::class,
        TabGroupEntity::class,
        SavedTabEntity::class,
        // Turn 2 entities
        BlockedElementEntity::class,
        PasswordEntryEntity::class,
        VaultItemEntity::class,
        SiteDataUsageEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class NovaDatabase : RoomDatabase() {
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun historyDao(): HistoryDao
    abstract fun downloadDao(): DownloadDao
    abstract fun offlinePageDao(): OfflinePageDao
    abstract fun userAgentDao(): UserAgentDao
    abstract fun userScriptDao(): UserScriptDao
    abstract fun privacyDao(): PrivacyDao
    abstract fun homeDao(): HomeDao
    abstract fun tabSessionDao(): TabSessionDao
    abstract fun elementBlockerDao(): ElementBlockerDao
    abstract fun passwordDao(): PasswordDao
    abstract fun vaultDao(): VaultDao
    abstract fun dataUsageDao(): DataUsageDao

    companion object {
        @Volatile
        private var INSTANCE: NovaDatabase? = null

        /**
         * Preserves all v1 user data when upgrading to v2:
         * - Adds fast-downloader columns to downloads table with safe defaults
         * - Creates blocked_elements, password_entries, vault_items, and site_data_usage tables
         */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE downloads ADD COLUMN downloadedBytes INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE downloads ADD COLUMN supportsRange INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE downloads ADD COLUMN partCount INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE downloads ADD COLUMN isPaused INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE downloads ADD COLUMN wifiOnly INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE downloads ADD COLUMN errorMessage TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE downloads ADD COLUMN isMedia INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE downloads ADD COLUMN queueOrder INTEGER NOT NULL DEFAULT 0")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS blocked_elements (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        host TEXT NOT NULL,
                        cssSelector TEXT NOT NULL,
                        label TEXT NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_blocked_elements_host ON blocked_elements (host)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS password_entries (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        origin TEXT NOT NULL,
                        host TEXT NOT NULL,
                        username TEXT NOT NULL,
                        encryptedPassword TEXT NOT NULL,
                        iv TEXT NOT NULL,
                        title TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_password_entries_origin ON password_entries (origin)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_password_entries_host ON password_entries (host)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS vault_items (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        originalFileName TEXT NOT NULL,
                        mimeType TEXT NOT NULL,
                        encryptedFilePath TEXT NOT NULL,
                        iv TEXT NOT NULL,
                        originalSizeBytes INTEGER NOT NULL,
                        addedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS site_data_usage (
                        host TEXT NOT NULL PRIMARY KEY,
                        bytesReceived INTEGER NOT NULL,
                        bytesSent INTEGER NOT NULL,
                        requestCount INTEGER NOT NULL,
                        lastUpdated INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        /**
         * Adds performance indexes without modifying or deleting any existing user data.
         */
        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS index_bookmarks_isPrivate_createdAt ON bookmarks (isPrivate, createdAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_downloads_status_isPaused ON downloads (status, isPaused)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_downloads_queueOrder_createdAt ON downloads (queueOrder, createdAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_offline_pages_savedAt ON offline_pages (savedAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_user_scripts_enabled ON user_scripts (enabled)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_user_scripts_createdAt ON user_scripts (createdAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_speed_dials_sortOrder ON speed_dials (sortOrder)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_saved_tabs_sortOrder ON saved_tabs (sortOrder)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_vault_items_addedAt ON vault_items (addedAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_site_data_usage_lastUpdated ON site_data_usage (lastUpdated)")
            }
        }

        fun getInstance(context: Context): NovaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NovaDatabase::class.java,
                    "nova_browser.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
