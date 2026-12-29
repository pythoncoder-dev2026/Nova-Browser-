package com.python.Nova.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmark_folders WHERE isPrivate = :isPrivate ORDER BY name ASC")
    fun observeFolders(isPrivate: Boolean): Flow<List<BookmarkFolderEntity>>

    @Query("SELECT * FROM bookmarks WHERE isPrivate = :isPrivate ORDER BY createdAt DESC")
    fun observeBookmarks(isPrivate: Boolean): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE isPrivate = :isPrivate ORDER BY createdAt DESC LIMIT :limit OFFSET :offset")
    suspend fun getBookmarksPaged(isPrivate: Boolean, limit: Int, offset: Int): List<BookmarkEntity>

    @Query("SELECT * FROM bookmarks ORDER BY createdAt DESC")
    suspend fun getAllBookmarksOnce(): List<BookmarkEntity>

    @Query("SELECT * FROM bookmark_folders ORDER BY name ASC")
    suspend fun getAllFoldersOnce(): List<BookmarkFolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFolder(folder: BookmarkFolderEntity): Long

    @Delete
    suspend fun deleteFolder(folder: BookmarkFolderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: BookmarkEntity): Long

    @Update
    suspend fun updateBookmark(bookmark: BookmarkEntity)

    @Delete
    suspend fun deleteBookmark(bookmark: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE url = :url AND isPrivate = :isPrivate")
    suspend fun deleteByUrl(url: String, isPrivate: Boolean)

    @Query("SELECT EXISTS(SELECT 1 FROM bookmarks WHERE url = :url AND isPrivate = :isPrivate)")
    fun observeIsBookmarked(url: String, isPrivate: Boolean = false): Flow<Boolean>

    @Query("DELETE FROM bookmarks")
    suspend fun clearAll()
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history ORDER BY timestamp DESC LIMIT 500")
    fun observeHistory(): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history ORDER BY timestamp DESC LIMIT :limit")
    fun observeHistoryPaged(limit: Int): Flow<List<HistoryEntity>>

    @Query("SELECT COUNT(*) FROM history")
    fun observeHistoryCount(): Flow<Int>

    @Query("SELECT * FROM history WHERE title LIKE '%' || :query || '%' OR url LIKE '%' || :query || '%' ORDER BY timestamp DESC LIMIT 100")
    fun searchHistory(query: String): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history WHERE title LIKE '%' || :query || '%' OR url LIKE '%' || :query || '%' ORDER BY timestamp DESC LIMIT 6")
    suspend fun suggestFromHistory(query: String): List<HistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: HistoryEntity)

    @Delete
    suspend fun delete(entry: HistoryEntity)

    @Query("DELETE FROM history")
    suspend fun clearAll()
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY queueOrder ASC, createdAt DESC")
    fun observeDownloads(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads ORDER BY queueOrder ASC, createdAt DESC LIMIT :limit OFFSET :offset")
    suspend fun getDownloadsPaged(limit: Int, offset: Int): List<DownloadEntity>

    @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): DownloadEntity?

    @Query("SELECT * FROM downloads WHERE status IN ('Queued', 'Downloading') AND isPaused = 0 ORDER BY queueOrder ASC, createdAt ASC")
    suspend fun getPendingQueue(): List<DownloadEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(download: DownloadEntity): Long

    @Update
    suspend fun update(download: DownloadEntity)

    @Query("UPDATE downloads SET downloadedBytes = :downloaded, bytesTotal = :total, status = :status, supportsRange = :supportsRange, partCount = :parts, errorMessage = :error WHERE id = :id")
    suspend fun updateProgress(
        id: Long,
        downloaded: Long,
        total: Long,
        status: String,
        supportsRange: Boolean,
        parts: Int,
        error: String = ""
    )

    @Query("UPDATE downloads SET isPaused = :paused, status = :status WHERE id = :id")
    suspend fun setPaused(id: Long, paused: Boolean, status: String)

    @Delete
    suspend fun delete(download: DownloadEntity)

    @Query("DELETE FROM downloads")
    suspend fun clearAll()
}

@Dao
interface OfflinePageDao {
    @Query("SELECT * FROM offline_pages ORDER BY savedAt DESC")
    fun observeOfflinePages(): Flow<List<OfflinePageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(page: OfflinePageEntity): Long

    @Delete
    suspend fun delete(page: OfflinePageEntity)

    @Query("DELETE FROM offline_pages")
    suspend fun clearAll()
}

@Dao
interface UserAgentDao {
    @Query("SELECT * FROM user_agents ORDER BY createdAt DESC")
    fun observeCustomUserAgents(): Flow<List<UserAgentEntity>>

    @Query("SELECT * FROM user_agents ORDER BY createdAt DESC")
    suspend fun getAllOnce(): List<UserAgentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(ua: UserAgentEntity): Long

    @Update
    suspend fun update(ua: UserAgentEntity)

    @Delete
    suspend fun delete(ua: UserAgentEntity)

    @Query("SELECT * FROM site_user_agents ORDER BY host ASC")
    fun observeSiteUserAgents(): Flow<List<SiteUserAgentEntity>>

    @Query("SELECT * FROM site_user_agents WHERE host = :host LIMIT 1")
    suspend fun getForHost(host: String): SiteUserAgentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSiteUserAgent(entry: SiteUserAgentEntity)

    @Query("DELETE FROM site_user_agents WHERE host = :host")
    suspend fun deleteSiteUserAgent(host: String)

    @Query("DELETE FROM site_user_agents")
    suspend fun clearSiteUserAgents()
}

@Dao
interface UserScriptDao {
    @Query("SELECT * FROM user_scripts ORDER BY createdAt DESC")
    fun observeScripts(): Flow<List<UserScriptEntity>>

    @Query("SELECT * FROM user_scripts WHERE enabled = 1")
    suspend fun getEnabledOnce(): List<UserScriptEntity>

    @Query("SELECT * FROM user_scripts")
    suspend fun getAllOnce(): List<UserScriptEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(script: UserScriptEntity): Long

    @Update
    suspend fun update(script: UserScriptEntity)

    @Delete
    suspend fun delete(script: UserScriptEntity)
}

@Dao
interface PrivacyDao {
    @Query("SELECT * FROM site_permissions ORDER BY host ASC")
    fun observePermissions(): Flow<List<SitePermissionEntity>>

    @Query("SELECT * FROM site_permissions WHERE host = :host LIMIT 1")
    suspend fun getPermission(host: String): SitePermissionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPermission(permission: SitePermissionEntity)

    @Delete
    suspend fun deletePermission(permission: SitePermissionEntity)

    @Query("DELETE FROM site_permissions")
    suspend fun clearPermissions()

    @Query("SELECT * FROM ad_whitelist ORDER BY host ASC")
    fun observeWhitelist(): Flow<List<AdWhitelistEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addWhitelist(entry: AdWhitelistEntity)

    @Query("DELETE FROM ad_whitelist WHERE host = :host")
    suspend fun removeWhitelist(host: String)
}

@Dao
interface HomeDao {
    @Query("SELECT * FROM speed_dials ORDER BY sortOrder ASC, id ASC")
    fun observeSpeedDials(): Flow<List<SpeedDialEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSpeedDial(dial: SpeedDialEntity): Long

    @Update
    suspend fun updateSpeedDial(dial: SpeedDialEntity)

    @Delete
    suspend fun deleteSpeedDial(dial: SpeedDialEntity)

    @Query("SELECT * FROM rss_feeds ORDER BY id ASC")
    fun observeRssFeeds(): Flow<List<RssFeedEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRssFeed(feed: RssFeedEntity): Long

    @Update
    suspend fun updateRssFeed(feed: RssFeedEntity)

    @Delete
    suspend fun deleteRssFeed(feed: RssFeedEntity)

    @Query("SELECT * FROM speed_dials LIMIT 1")
    suspend fun anySpeedDial(): SpeedDialEntity?

    @Query("SELECT * FROM rss_feeds LIMIT 1")
    suspend fun anyRssFeed(): RssFeedEntity?
}

@Dao
interface TabSessionDao {
    @Query("SELECT * FROM tab_groups ORDER BY id ASC")
    fun observeGroups(): Flow<List<TabGroupEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGroup(group: TabGroupEntity): Long

    @Update
    suspend fun updateGroup(group: TabGroupEntity)

    @Delete
    suspend fun deleteGroup(group: TabGroupEntity)

    @Query("SELECT * FROM saved_tabs ORDER BY sortOrder ASC")
    suspend fun getSavedTabsOnce(): List<SavedTabEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveTabs(tabs: List<SavedTabEntity>)

    @Query("DELETE FROM saved_tabs")
    suspend fun clearSavedTabs()
}

// --- Turn 2 New DAOs ---

@Dao
interface ElementBlockerDao {
    @Query("SELECT * FROM blocked_elements ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<BlockedElementEntity>>

    @Query("SELECT * FROM blocked_elements WHERE host = :host ORDER BY createdAt ASC")
    suspend fun getForHost(host: String): List<BlockedElementEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: BlockedElementEntity): Long

    @Delete
    suspend fun delete(entity: BlockedElementEntity)

    @Query("DELETE FROM blocked_elements WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM blocked_elements WHERE host = :host")
    suspend fun clearForHost(host: String)
}

@Dao
interface PasswordDao {
    @Query("SELECT * FROM password_entries ORDER BY host ASC, username ASC")
    fun observeAll(): Flow<List<PasswordEntryEntity>>

    @Query("SELECT * FROM password_entries WHERE origin = :origin ORDER BY updatedAt DESC")
    suspend fun getForExactOrigin(origin: String): List<PasswordEntryEntity>

    @Query("SELECT * FROM password_entries WHERE origin = :origin AND username = :username LIMIT 1")
    suspend fun findExact(origin: String, username: String): PasswordEntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: PasswordEntryEntity): Long

    @Update
    suspend fun update(entry: PasswordEntryEntity)

    @Delete
    suspend fun delete(entry: PasswordEntryEntity)
}

@Dao
interface VaultDao {
    @Query("SELECT * FROM vault_items ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<VaultItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: VaultItemEntity): Long

    @Delete
    suspend fun delete(item: VaultItemEntity)
}

@Dao
interface DataUsageDao {
    @Query("SELECT * FROM site_data_usage ORDER BY bytesReceived + bytesSent DESC")
    fun observeAll(): Flow<List<SiteDataUsageEntity>>

    @Query("SELECT * FROM site_data_usage WHERE host = :host LIMIT 1")
    suspend fun getForHost(host: String): SiteDataUsageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: SiteDataUsageEntity)

    @Query("DELETE FROM site_data_usage WHERE host = :host")
    suspend fun deleteForHost(host: String)

    @Query("DELETE FROM site_data_usage")
    suspend fun clearAll()
}
