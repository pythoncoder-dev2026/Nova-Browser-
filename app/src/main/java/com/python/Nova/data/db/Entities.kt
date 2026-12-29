package com.python.Nova.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "bookmark_folders")
data class BookmarkFolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val isPrivate: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "bookmarks",
    indices = [
        Index(value = ["url"]),
        Index(value = ["folderId"]),
        Index(value = ["isPrivate", "createdAt"])
    ]
)
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val url: String,
    val folderId: Long? = null,
    val isPrivate: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "history", indices = [Index(value = ["timestamp"]), Index(value = ["url"])])
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val url: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "downloads",
    indices = [
        Index(value = ["status", "isPaused"]),
        Index(value = ["queueOrder", "createdAt"])
    ]
)
data class DownloadEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val systemDownloadId: Long = -1L,
    val fileName: String,
    val url: String,
    val mimeType: String = "application/octet-stream",
    val localPath: String = "",
    val status: String = "Queued",
    val bytesTotal: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    // Turn 2 fast downloader columns (migrated via MIGRATION_1_2)
    val downloadedBytes: Long = 0L,
    val supportsRange: Boolean = false,
    val partCount: Int = 1,
    val isPaused: Boolean = false,
    val wifiOnly: Boolean = false,
    val errorMessage: String = "",
    val isMedia: Boolean = false,
    val queueOrder: Int = 0
)

@Entity(tableName = "offline_pages", indices = [Index(value = ["savedAt"])])
data class OfflinePageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val url: String,
    val filePath: String,
    val sizeBytes: Long = 0L,
    val savedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "user_agents")
data class UserAgentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val userAgent: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "site_user_agents", indices = [Index(value = ["host"], unique = true)])
data class SiteUserAgentEntity(
    @PrimaryKey val host: String,
    val userAgentId: String,
    val userAgentString: String,
    val label: String
)

@Entity(tableName = "user_scripts", indices = [Index(value = ["enabled"]), Index(value = ["createdAt"])])
data class UserScriptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val matchPattern: String,
    val scriptCode: String,
    val enabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "site_permissions", indices = [Index(value = ["host"], unique = true)])
data class SitePermissionEntity(
    @PrimaryKey val host: String,
    val cameraAllowed: Boolean? = null,
    val microphoneAllowed: Boolean? = null,
    val locationAllowed: Boolean? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "ad_whitelist")
data class AdWhitelistEntity(
    @PrimaryKey val host: String,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "speed_dials", indices = [Index(value = ["sortOrder"])])
data class SpeedDialEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val url: String,
    val sortOrder: Int = 0
)

@Entity(tableName = "rss_feeds")
data class RssFeedEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val url: String,
    val enabled: Boolean = true
)

@Entity(tableName = "tab_groups")
data class TabGroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val colorHex: Long = 0xFF38D4F5
)

@Entity(tableName = "saved_tabs", indices = [Index(value = ["sortOrder"])])
data class SavedTabEntity(
    @PrimaryKey val id: String,
    val url: String,
    val title: String,
    val groupId: Long? = null,
    val isDesktopMode: Boolean = false,
    val textZoom: Int = 100,
    val sortOrder: Int = 0,
    val isActive: Boolean = false
)

// --- Turn 2 New Entities ---

@Entity(tableName = "blocked_elements", indices = [Index(value = ["host"])])
data class BlockedElementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val host: String,
    val cssSelector: String,
    val label: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "password_entries", indices = [Index(value = ["origin"]), Index(value = ["host"])])
data class PasswordEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val origin: String, // Exact HTTPS origin: https://example.com or https://example.com:8443
    val host: String,
    val username: String,
    val encryptedPassword: String, // Base64 AES-256-GCM ciphertext
    val iv: String,                // Base64 12-byte IV
    val title: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "vault_items", indices = [Index(value = ["addedAt"])])
data class VaultItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val originalFileName: String,
    val mimeType: String,
    val encryptedFilePath: String,
    val iv: String = "",
    val originalSizeBytes: Long = 0L,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "site_data_usage", indices = [Index(value = ["lastUpdated"])])
data class SiteDataUsageEntity(
    @PrimaryKey val host: String,
    val bytesReceived: Long = 0L,
    val bytesSent: Long = 0L,
    val requestCount: Int = 0,
    val lastUpdated: Long = System.currentTimeMillis()
)
