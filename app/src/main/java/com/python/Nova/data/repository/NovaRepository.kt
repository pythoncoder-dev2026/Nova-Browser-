package com.python.Nova.data.repository

import com.python.Nova.data.db.AdWhitelistEntity
import com.python.Nova.data.db.BlockedElementEntity
import com.python.Nova.data.db.BookmarkEntity
import com.python.Nova.data.db.BookmarkFolderEntity
import com.python.Nova.data.db.DownloadEntity
import com.python.Nova.data.db.HistoryEntity
import com.python.Nova.data.db.NovaDatabase
import com.python.Nova.data.db.OfflinePageEntity
import com.python.Nova.data.db.PasswordEntryEntity
import com.python.Nova.data.db.RssFeedEntity
import com.python.Nova.data.db.SavedTabEntity
import com.python.Nova.data.db.SiteDataUsageEntity
import com.python.Nova.data.db.SitePermissionEntity
import com.python.Nova.data.db.SiteUserAgentEntity
import com.python.Nova.data.db.FixedSpeedDials
import com.python.Nova.data.db.SpeedDialEntity
import com.python.Nova.data.db.TabGroupEntity
import com.python.Nova.data.db.UserAgentEntity
import com.python.Nova.data.db.UserScriptEntity
import com.python.Nova.data.db.VaultItemEntity
import com.python.Nova.data.prefs.NovaPreferences
import com.python.Nova.model.AppLanguage
import com.python.Nova.model.BlockerLevel
import com.python.Nova.model.DnsMode
import com.python.Nova.model.NovaSettings
import com.python.Nova.model.SearchEngine
import com.python.Nova.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

class NovaRepository(
    private val db: NovaDatabase,
    private val prefs: NovaPreferences
) {
    val settings: Flow<NovaSettings> = prefs.settingsFlow

    val publicBookmarks: Flow<List<BookmarkEntity>> = db.bookmarkDao().observeBookmarks(false)
    val privateBookmarks: Flow<List<BookmarkEntity>> = db.bookmarkDao().observeBookmarks(true)
    val publicFolders: Flow<List<BookmarkFolderEntity>> = db.bookmarkDao().observeFolders(false)
    val privateFolders: Flow<List<BookmarkFolderEntity>> = db.bookmarkDao().observeFolders(true)

    val history: Flow<List<HistoryEntity>> = db.historyDao().observeHistory()
    val downloads: Flow<List<DownloadEntity>> = db.downloadDao().observeDownloads()
    val offlinePages: Flow<List<OfflinePageEntity>> = db.offlinePageDao().observeOfflinePages()
    val customUserAgents: Flow<List<UserAgentEntity>> = db.userAgentDao().observeCustomUserAgents()
    val siteUserAgents: Flow<List<SiteUserAgentEntity>> = db.userAgentDao().observeSiteUserAgents()
    val userScripts: Flow<List<UserScriptEntity>> = db.userScriptDao().observeScripts()
    val sitePermissions: Flow<List<SitePermissionEntity>> = db.privacyDao().observePermissions()
    val adWhitelist: Flow<List<AdWhitelistEntity>> = db.privacyDao().observeWhitelist()
    val speedDials: Flow<List<SpeedDialEntity>> = db.homeDao().observeSpeedDials()
        .map { FixedSpeedDials.ensureFixedFirst(it) }
    val rssFeeds: Flow<List<RssFeedEntity>> = db.homeDao().observeRssFeeds()
    val tabGroups: Flow<List<TabGroupEntity>> = db.tabSessionDao().observeGroups()

    // Turn 2 flows
    val blockedElements: Flow<List<BlockedElementEntity>> = db.elementBlockerDao().observeAll()
    val passwords: Flow<List<PasswordEntryEntity>> = db.passwordDao().observeAll()
    val vaultItems: Flow<List<VaultItemEntity>> = db.vaultDao().observeAll()
    val siteDataUsage: Flow<List<SiteDataUsageEntity>> = db.dataUsageDao().observeAll()

    suspend fun ensureFixedSpeedDialsPresent() {
        val current = db.homeDao().observeSpeedDials().first()
        val fixedSeen = mutableMapOf<String, SpeedDialEntity>()
        val customs = mutableListOf<SpeedDialEntity>()

        for (dial in current) {
            val key = FixedSpeedDials.fixedKeyForUrl(dial.url)
            if (key != null) {
                if (key in fixedSeen) {
                    // Remove duplicate of a fixed site
                    db.homeDao().deleteSpeedDial(dial)
                } else {
                    fixedSeen[key] = dial
                }
            } else {
                customs.add(dial)
            }
        }

        // Insert missing fixed sites and keep canonical title, URL, and sortOrder 0..3
        FixedSpeedDials.SPECS.forEach { spec ->
            val existing = fixedSeen[spec.key]
            if (existing == null) {
                db.homeDao().insertSpeedDial(
                    SpeedDialEntity(title = spec.title, url = spec.url, sortOrder = spec.sortOrder)
                )
            } else if (existing.title != spec.title || existing.url != spec.url || existing.sortOrder != spec.sortOrder) {
                db.homeDao().updateSpeedDial(
                    existing.copy(title = spec.title, url = spec.url, sortOrder = spec.sortOrder)
                )
            }
        }

        // Ensure all custom dials sit cleanly after the 4 fixed sites
        val baseSort = FixedSpeedDials.SPECS.size
        customs.sortedWith(compareBy<SpeedDialEntity> { it.sortOrder }.thenBy { it.id })
            .forEachIndexed { idx, dial ->
                val targetSort = baseSort + idx
                if (dial.sortOrder != targetSort) {
                    db.homeDao().updateSpeedDial(dial.copy(sortOrder = targetSort))
                }
            }
    }

    suspend fun ensureDefaultsSeeded() {
        prefs.migrateLegacyDefaultsIfNeeded()
        if (db.homeDao().anySpeedDial() == null) {
            val fixed = FixedSpeedDials.SPECS.map { spec ->
                SpeedDialEntity(title = spec.title, url = spec.url, sortOrder = spec.sortOrder)
            }
            val extras = listOf(
                SpeedDialEntity(title = "Wikipedia", url = "https://www.wikipedia.org", sortOrder = 4),
                SpeedDialEntity(title = "Hacker News", url = "https://news.ycombinator.com", sortOrder = 5),
                SpeedDialEntity(title = "MDN Docs", url = "https://developer.mozilla.org", sortOrder = 6),
                SpeedDialEntity(title = "Reddit", url = "https://www.reddit.com", sortOrder = 7),
                SpeedDialEntity(title = "BBC News", url = "https://www.bbc.com", sortOrder = 8)
            )
            (fixed + extras).forEach { db.homeDao().insertSpeedDial(it) }
        } else {
            ensureFixedSpeedDialsPresent()
        }
        if (db.homeDao().anyRssFeed() == null) {
            db.homeDao().insertRssFeed(RssFeedEntity(name = "Hacker News", url = "https://news.ycombinator.com/rss", enabled = true))
            db.homeDao().insertRssFeed(RssFeedEntity(name = "Ars Technica", url = "https://feeds.arstechnica.com/arstechnica/index", enabled = true))
            db.homeDao().insertRssFeed(RssFeedEntity(name = "BBC Technology", url = "https://feeds.bbci.co.uk/news/technology/rss.xml", enabled = true))
        }
    }

    suspend fun updateSettings(transform: (NovaSettings) -> NovaSettings) = prefs.update(transform)
    suspend fun incrementBlockedAds(delta: Long = 1L) = prefs.incrementBlockedAds(delta)
    suspend fun incrementBlockedTrackers(delta: Long = 1L) = prefs.incrementBlockedTrackers(delta)

    // Bookmarks
    fun observeIsBookmarked(url: String, isPrivate: Boolean = false): Flow<Boolean> =
        db.bookmarkDao().observeIsBookmarked(url, isPrivate)

    suspend fun addBookmark(title: String, url: String, folderId: Long?, isPrivate: Boolean) =
        db.bookmarkDao().insertBookmark(BookmarkEntity(title = title.ifBlank { url }, url = url, folderId = folderId, isPrivate = isPrivate))

    suspend fun updateBookmark(bookmark: BookmarkEntity) = db.bookmarkDao().updateBookmark(bookmark)
    suspend fun deleteBookmark(bookmark: BookmarkEntity) = db.bookmarkDao().deleteBookmark(bookmark)
    suspend fun deleteBookmarkByUrl(url: String, isPrivate: Boolean) = db.bookmarkDao().deleteByUrl(url, isPrivate)
    suspend fun addFolder(name: String, isPrivate: Boolean) = db.bookmarkDao().insertFolder(BookmarkFolderEntity(name = name, isPrivate = isPrivate))
    suspend fun deleteFolder(folder: BookmarkFolderEntity) = db.bookmarkDao().deleteFolder(folder)

    // History
    fun observeHistoryPaged(limit: Int): Flow<List<HistoryEntity>> = db.historyDao().observeHistoryPaged(limit.coerceIn(20, 2000))
    val historyCount: Flow<Int> = db.historyDao().observeHistoryCount()
    fun searchHistory(query: String): Flow<List<HistoryEntity>> =
        if (query.isBlank()) history else db.historyDao().searchHistory(query)

    suspend fun getBookmarksPaged(isPrivate: Boolean, limit: Int, offset: Int): List<BookmarkEntity> =
        db.bookmarkDao().getBookmarksPaged(isPrivate, limit, offset)

    suspend fun getDownloadsPaged(limit: Int, offset: Int): List<DownloadEntity> =
        db.downloadDao().getDownloadsPaged(limit, offset)

    suspend fun suggestHistory(query: String): List<HistoryEntity> = db.historyDao().suggestFromHistory(query)
    suspend fun addHistory(title: String, url: String) =
        db.historyDao().insert(HistoryEntity(title = title.ifBlank { url }, url = url))
    suspend fun deleteHistory(entry: HistoryEntity) = db.historyDao().delete(entry)
    suspend fun clearHistory() = db.historyDao().clearAll()

    // Downloads
    suspend fun addDownload(download: DownloadEntity): Long = db.downloadDao().insert(download)
    suspend fun getDownloadById(id: Long): DownloadEntity? = db.downloadDao().getById(id)
    suspend fun updateDownload(download: DownloadEntity) = db.downloadDao().update(download)
    suspend fun updateDownloadProgress(
        id: Long,
        downloaded: Long,
        total: Long,
        status: String,
        supportsRange: Boolean,
        parts: Int,
        error: String = ""
    ) = db.downloadDao().updateProgress(id, downloaded, total, status, supportsRange, parts, error)

    suspend fun setDownloadPaused(id: Long, paused: Boolean, status: String) =
        db.downloadDao().setPaused(id, paused, status)

    suspend fun getPendingDownloads(): List<DownloadEntity> = db.downloadDao().getPendingQueue()
    suspend fun deleteDownload(download: DownloadEntity) = db.downloadDao().delete(download)
    suspend fun clearDownloads() = db.downloadDao().clearAll()

    // Offline pages
    suspend fun addOfflinePage(page: OfflinePageEntity): Long = db.offlinePageDao().insert(page)
    suspend fun deleteOfflinePage(page: OfflinePageEntity) = db.offlinePageDao().delete(page)
    suspend fun clearOfflinePages() = db.offlinePageDao().clearAll()

    // User Agents
    suspend fun addUserAgent(name: String, userAgent: String) =
        db.userAgentDao().insert(UserAgentEntity(name = name, userAgent = userAgent))
    suspend fun updateUserAgent(ua: UserAgentEntity) = db.userAgentDao().update(ua)
    suspend fun deleteUserAgent(ua: UserAgentEntity) = db.userAgentDao().delete(ua)
    suspend fun setSiteUserAgent(host: String, uaId: String, uaString: String, label: String) =
        db.userAgentDao().upsertSiteUserAgent(SiteUserAgentEntity(host = host.lowercase(), userAgentId = uaId, userAgentString = uaString, label = label))
    suspend fun removeSiteUserAgent(host: String) = db.userAgentDao().deleteSiteUserAgent(host.lowercase())
    suspend fun getSiteUserAgent(host: String): SiteUserAgentEntity? = db.userAgentDao().getForHost(host.lowercase())

    // User Scripts
    suspend fun addUserScript(name: String, pattern: String, code: String, enabled: Boolean = true) =
        db.userScriptDao().insert(UserScriptEntity(name = name, matchPattern = pattern, scriptCode = code, enabled = enabled))
    suspend fun updateUserScript(script: UserScriptEntity) = db.userScriptDao().update(script)
    suspend fun deleteUserScript(script: UserScriptEntity) = db.userScriptDao().delete(script)
    suspend fun getEnabledScripts(): List<UserScriptEntity> = db.userScriptDao().getEnabledOnce()

    // Privacy
    suspend fun getSitePermission(host: String): SitePermissionEntity? = db.privacyDao().getPermission(host.lowercase())
    suspend fun upsertSitePermission(permission: SitePermissionEntity) = db.privacyDao().upsertPermission(permission.copy(host = permission.host.lowercase()))
    suspend fun deleteSitePermission(permission: SitePermissionEntity) = db.privacyDao().deletePermission(permission)
    suspend fun clearSitePermissions() = db.privacyDao().clearPermissions()
    suspend fun addWhitelistHost(host: String) = db.privacyDao().addWhitelist(AdWhitelistEntity(host = host.lowercase()))
    suspend fun removeWhitelistHost(host: String) = db.privacyDao().removeWhitelist(host.lowercase())

    // Element Blocker (per site)
    suspend fun addBlockedElement(host: String, selector: String, label: String): Long =
        db.elementBlockerDao().insert(
            BlockedElementEntity(
                host = host.lowercase(),
                cssSelector = selector,
                label = label.ifBlank { selector.take(40) }
            )
        )
    suspend fun getBlockedElementsForHost(host: String): List<BlockedElementEntity> =
        db.elementBlockerDao().getForHost(host.lowercase())
    suspend fun deleteBlockedElement(entity: BlockedElementEntity) = db.elementBlockerDao().delete(entity)
    suspend fun deleteBlockedElementById(id: Long) = db.elementBlockerDao().deleteById(id)
    suspend fun clearBlockedElementsForHost(host: String) = db.elementBlockerDao().clearForHost(host.lowercase())

    // Passwords (encrypted payload stored in Room; Keystore key never leaves TEE/hardware)
    suspend fun getPasswordsForExactOrigin(exactHttpsOrigin: String): List<PasswordEntryEntity> =
        db.passwordDao().getForExactOrigin(exactHttpsOrigin)
    suspend fun findPasswordExact(exactHttpsOrigin: String, username: String): PasswordEntryEntity? =
        db.passwordDao().findExact(exactHttpsOrigin, username)
    suspend fun savePasswordEntry(entry: PasswordEntryEntity): Long = db.passwordDao().insert(entry)
    suspend fun updatePasswordEntry(entry: PasswordEntryEntity) = db.passwordDao().update(entry)
    suspend fun deletePasswordEntry(entry: PasswordEntryEntity) = db.passwordDao().delete(entry)

    // Media Vault
    suspend fun addVaultItem(item: VaultItemEntity): Long = db.vaultDao().insert(item)
    suspend fun deleteVaultItem(item: VaultItemEntity) = db.vaultDao().delete(item)

    // Approximate Site Data Usage
    suspend fun addSiteDataUsage(host: String, bytesReceivedDelta: Long, bytesSentDelta: Long = 0L, requestDelta: Int = 1) {
        val cleanHost = host.lowercase().trim()
        if (cleanHost.isBlank() || (bytesReceivedDelta <= 0L && bytesSentDelta <= 0L)) return
        val existing = db.dataUsageDao().getForHost(cleanHost)
        val updated = if (existing == null) {
            SiteDataUsageEntity(
                host = cleanHost,
                bytesReceived = bytesReceivedDelta.coerceAtLeast(0L),
                bytesSent = bytesSentDelta.coerceAtLeast(0L),
                requestCount = requestDelta.coerceAtLeast(1),
                lastUpdated = System.currentTimeMillis()
            )
        } else {
            existing.copy(
                bytesReceived = existing.bytesReceived + bytesReceivedDelta.coerceAtLeast(0L),
                bytesSent = existing.bytesSent + bytesSentDelta.coerceAtLeast(0L),
                requestCount = existing.requestCount + requestDelta.coerceAtLeast(0),
                lastUpdated = System.currentTimeMillis()
            )
        }
        db.dataUsageDao().upsert(updated)
    }

    suspend fun deleteSiteDataUsage(host: String) = db.dataUsageDao().deleteForHost(host.lowercase().trim())
    suspend fun clearDataUsage() = db.dataUsageDao().clearAll()

    // Home
    suspend fun addSpeedDial(title: String, url: String) {
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty() || FixedSpeedDials.isFixedUrl(cleanUrl)) return
        val current = db.homeDao().observeSpeedDials().first()
        val duplicate = current.any { it.url.trim().trimEnd('/').equals(cleanUrl.trimEnd('/'), ignoreCase = true) }
        if (duplicate) return
        val maxSort = (current.maxOfOrNull { it.sortOrder } ?: (FixedSpeedDials.SPECS.size - 1))
            .coerceAtLeast(FixedSpeedDials.SPECS.size - 1)
        db.homeDao().insertSpeedDial(
            SpeedDialEntity(title = title.trim().ifBlank { cleanUrl }, url = cleanUrl, sortOrder = maxSort + 1)
        )
    }

    suspend fun updateSpeedDial(dial: SpeedDialEntity) {
        if (FixedSpeedDials.isFixedDial(dial) || FixedSpeedDials.isFixedUrl(dial.url)) return
        val current = db.homeDao().observeSpeedDials().first()
        val existing = current.firstOrNull { it.id == dial.id } ?: return
        if (FixedSpeedDials.isFixedDial(existing)) return
        db.homeDao().updateSpeedDial(dial.copy(sortOrder = dial.sortOrder.coerceAtLeast(FixedSpeedDials.SPECS.size)))
    }

    suspend fun deleteSpeedDial(dial: SpeedDialEntity) {
        if (FixedSpeedDials.isFixedDial(dial)) return
        val current = db.homeDao().observeSpeedDials().first()
        val existing = current.firstOrNull { it.id == dial.id } ?: return
        if (FixedSpeedDials.isFixedDial(existing)) return
        db.homeDao().deleteSpeedDial(existing)
    }

    suspend fun moveCustomSpeedDial(dial: SpeedDialEntity, delta: Int) {
        if (FixedSpeedDials.isFixedDial(dial) || delta == 0) return
        val customs = db.homeDao().observeSpeedDials().first()
            .filterNot { FixedSpeedDials.isFixedDial(it) }
            .sortedWith(compareBy<SpeedDialEntity> { it.sortOrder }.thenBy { it.id })
            .toMutableList()
        val idx = customs.indexOfFirst { it.id == dial.id }
        if (idx == -1) return
        val target = (idx + delta).coerceIn(0, customs.lastIndex)
        if (target == idx) return
        val item = customs.removeAt(idx)
        customs.add(target, item)
        val baseSort = FixedSpeedDials.SPECS.size
        customs.forEachIndexed { i, entry ->
            db.homeDao().updateSpeedDial(entry.copy(sortOrder = baseSort + i))
        }
    }

    suspend fun addRssFeed(name: String, url: String): Long = db.homeDao().insertRssFeed(RssFeedEntity(name = name, url = url, enabled = true))
    suspend fun updateRssFeed(feed: RssFeedEntity) = db.homeDao().updateRssFeed(feed)
    suspend fun deleteRssFeed(feed: RssFeedEntity) = db.homeDao().deleteRssFeed(feed)

    // Tabs / Groups
    suspend fun createTabGroup(name: String, colorHex: Long): Long = db.tabSessionDao().insertGroup(TabGroupEntity(name = name, colorHex = colorHex))
    suspend fun deleteTabGroup(group: TabGroupEntity) = db.tabSessionDao().deleteGroup(group)
    suspend fun getSavedTabs(): List<SavedTabEntity> = db.tabSessionDao().getSavedTabsOnce()
    suspend fun saveSessionTabs(tabs: List<SavedTabEntity>) {
        db.tabSessionDao().clearSavedTabs()
        if (tabs.isNotEmpty()) db.tabSessionDao().saveTabs(tabs)
    }

    /**
     * Panic wipe: clears history, site permissions, saved session tabs, and data usage.
     * STRICTLY PRESERVES bookmarks, saved passwords, media vault items, and fixed speed dials.
     */
    suspend fun panicClearBrowsingData() {
        db.historyDao().clearAll()
        db.privacyDao().clearPermissions()
        db.tabSessionDao().clearSavedTabs()
        db.dataUsageDao().clearAll()
        ensureFixedSpeedDialsPresent()
    }

    // Export Backup JSON (excludes ALL secrets: passwords, vault items, PIN hash/salt, VPN keys, proxy passwords)
    suspend fun exportBackupJson(): String {
        val currentSettings = settings.first()
        val folders = db.bookmarkDao().getAllFoldersOnce()
        val bookmarks = db.bookmarkDao().getAllBookmarksOnce()
        val scripts = db.userScriptDao().getAllOnce()
        val userAgents = db.userAgentDao().getAllOnce()

        val root = JSONObject()
        root.put("version", 2)
        root.put("app", "Nova Browser")

        val settingsObj = JSONObject().apply {
            put("themeMode", currentSettings.themeMode.name)
            put("scheduledDarkEnabled", currentSettings.scheduledDarkEnabled)
            put("scheduledDarkStartHour", currentSettings.scheduledDarkStartHour)
            put("scheduledDarkStartMinute", currentSettings.scheduledDarkStartMinute)
            put("scheduledDarkEndHour", currentSettings.scheduledDarkEndHour)
            put("scheduledDarkEndMinute", currentSettings.scheduledDarkEndMinute)
            put("forceDarkWebsites", currentSettings.forceDarkWebsites)
            put("blueLightFilterEnabled", currentSettings.blueLightFilterEnabled)
            put("blueLightIntensity", currentSettings.blueLightIntensity.toDouble())
            put("oneHandedMode", currentSettings.oneHandedMode)
            put("searchEngine", currentSettings.searchEngine.name)
            put("globalUserAgentId", currentSettings.globalUserAgentId)
            put("adBlockEnabled", currentSettings.adBlockEnabled)
            put("blockAdsEnabled", currentSettings.blockAdsEnabled)
            put("blockTrackersEnabled", currentSettings.blockTrackersEnabled)
            put("blockerLevel", currentSettings.blockerLevel.name)
            put("customBlockHosts", currentSettings.customBlockHosts)
            put("customAllowHosts", currentSettings.customAllowHosts)
            put("dataSaverBlockImages", currentSettings.dataSaverBlockImages)
            put("dataSaverStopAutoplay", currentSettings.dataSaverStopAutoplay)
            put("blockPopups", currentSettings.blockPopups)
            put("blockThirdPartyCookies", currentSettings.blockThirdPartyCookies)
            put("javaScriptEnabled", currentSettings.javaScriptEnabled)
            put("weatherCity", currentSettings.weatherCity)
            put("weatherLat", currentSettings.weatherLat)
            put("weatherLon", currentSettings.weatherLon)
            put("weatherEnabled", currentSettings.weatherEnabled)
            put("rssEnabled", currentSettings.rssEnabled)
            put("dnsMode", currentSettings.dnsMode.name)
            put("customDohUrl", currentSettings.customDohUrl)
            put("userScriptsEnabled", currentSettings.userScriptsEnabled)
            put("appLanguage", currentSettings.appLanguage.name)
            put("cookieBannerHidingEnabled", currentSettings.cookieBannerHidingEnabled)
            put("httpsOnlyMode", currentSettings.httpsOnlyMode)
            put("ramSaverEnabled", currentSettings.ramSaverEnabled)
            put("ramSaverTimeoutMinutes", currentSettings.ramSaverTimeoutMinutes)
            put("customToolbarButtons", currentSettings.customToolbarButtons)
            put("homeWidgetsOrder", currentSettings.homeWidgetsOrder)
            put("homeNotesText", currentSettings.homeNotesText)
            put("indianStockSymbols", currentSettings.indianStockSymbols)
            put("usStockSymbols", currentSettings.usStockSymbols)
            put("worldClockZones", currentSettings.worldClockZones)
            put("maxParallelDownloads", currentSettings.maxParallelDownloads)
            put("notificationsEnabled", currentSettings.notificationsEnabled)
            put("notifyDownloadProgress", currentSettings.notifyDownloadProgress)
            put("notifyDownloadComplete", currentSettings.notifyDownloadComplete)
            put("notifyOtherAlerts", currentSettings.notifyOtherAlerts)
            put("addressBarPosition", currentSettings.addressBarPosition.name)
        }
        root.put("settings", settingsObj)

        val foldersArr = JSONArray()
        folders.forEach { f ->
            foldersArr.put(JSONObject().apply {
                put("id", f.id)
                put("name", f.name)
                put("isPrivate", f.isPrivate)
            })
        }
        root.put("folders", foldersArr)

        val bookmarksArr = JSONArray()
        bookmarks.forEach { b ->
            bookmarksArr.put(JSONObject().apply {
                put("title", b.title)
                put("url", b.url)
                put("folderId", b.folderId ?: JSONObject.NULL)
                put("isPrivate", b.isPrivate)
            })
        }
        root.put("bookmarks", bookmarksArr)

        val uaArr = JSONArray()
        userAgents.forEach { u ->
            uaArr.put(JSONObject().apply {
                put("name", u.name)
                put("userAgent", u.userAgent)
            })
        }
        root.put("userAgents", uaArr)

        val scriptsArr = JSONArray()
        scripts.forEach { s ->
            scriptsArr.put(JSONObject().apply {
                put("name", s.name)
                put("matchPattern", s.matchPattern)
                put("scriptCode", s.scriptCode)
                put("enabled", s.enabled)
            })
        }
        root.put("userScripts", scriptsArr)

        return root.toString(2)
    }

    suspend fun importBackupJson(jsonText: String): Result<String> = runCatching {
        val root = JSONObject(jsonText)
        val sObj = root.optJSONObject("settings")
        if (sObj != null) {
            updateSettings { cur ->
                cur.copy(
                    themeMode = runCatching { ThemeMode.valueOf(sObj.optString("themeMode", cur.themeMode.name)) }.getOrDefault(cur.themeMode),
                    scheduledDarkEnabled = sObj.optBoolean("scheduledDarkEnabled", cur.scheduledDarkEnabled),
                    scheduledDarkStartHour = sObj.optInt("scheduledDarkStartHour", cur.scheduledDarkStartHour),
                    scheduledDarkStartMinute = sObj.optInt("scheduledDarkStartMinute", cur.scheduledDarkStartMinute),
                    scheduledDarkEndHour = sObj.optInt("scheduledDarkEndHour", cur.scheduledDarkEndHour),
                    scheduledDarkEndMinute = sObj.optInt("scheduledDarkEndMinute", cur.scheduledDarkEndMinute),
                    forceDarkWebsites = sObj.optBoolean("forceDarkWebsites", cur.forceDarkWebsites),
                    blueLightFilterEnabled = sObj.optBoolean("blueLightFilterEnabled", cur.blueLightFilterEnabled),
                    blueLightIntensity = sObj.optDouble("blueLightIntensity", cur.blueLightIntensity.toDouble()).toFloat().coerceIn(0f, 0.7f),
                    oneHandedMode = sObj.optBoolean("oneHandedMode", cur.oneHandedMode),
                    searchEngine = runCatching { SearchEngine.valueOf(sObj.optString("searchEngine", cur.searchEngine.name)) }.getOrDefault(cur.searchEngine),
                    globalUserAgentId = sObj.optString("globalUserAgentId", cur.globalUserAgentId),
                    adBlockEnabled = sObj.optBoolean("adBlockEnabled", cur.adBlockEnabled),
                    blockAdsEnabled = sObj.optBoolean("blockAdsEnabled", cur.blockAdsEnabled),
                    blockTrackersEnabled = sObj.optBoolean("blockTrackersEnabled", cur.blockTrackersEnabled),
                    blockerLevel = runCatching { BlockerLevel.valueOf(sObj.optString("blockerLevel", cur.blockerLevel.name)) }.getOrDefault(cur.blockerLevel),
                    customBlockHosts = sObj.optString("customBlockHosts", cur.customBlockHosts),
                    customAllowHosts = sObj.optString("customAllowHosts", cur.customAllowHosts),
                    dataSaverBlockImages = sObj.optBoolean("dataSaverBlockImages", cur.dataSaverBlockImages),
                    dataSaverStopAutoplay = sObj.optBoolean("dataSaverStopAutoplay", cur.dataSaverStopAutoplay),
                    blockPopups = sObj.optBoolean("blockPopups", cur.blockPopups),
                    blockThirdPartyCookies = sObj.optBoolean("blockThirdPartyCookies", cur.blockThirdPartyCookies),
                    javaScriptEnabled = sObj.optBoolean("javaScriptEnabled", cur.javaScriptEnabled),
                    weatherCity = sObj.optString("weatherCity", cur.weatherCity),
                    weatherLat = sObj.optDouble("weatherLat", cur.weatherLat),
                    weatherLon = sObj.optDouble("weatherLon", cur.weatherLon),
                    weatherEnabled = sObj.optBoolean("weatherEnabled", cur.weatherEnabled),
                    rssEnabled = sObj.optBoolean("rssEnabled", cur.rssEnabled),
                    dnsMode = runCatching { DnsMode.valueOf(sObj.optString("dnsMode", cur.dnsMode.name)) }.getOrDefault(cur.dnsMode),
                    customDohUrl = sObj.optString("customDohUrl", cur.customDohUrl),
                    userScriptsEnabled = sObj.optBoolean("userScriptsEnabled", cur.userScriptsEnabled),
                    appLanguage = runCatching { AppLanguage.valueOf(sObj.optString("appLanguage", cur.appLanguage.name)) }.getOrDefault(cur.appLanguage),
                    cookieBannerHidingEnabled = sObj.optBoolean("cookieBannerHidingEnabled", cur.cookieBannerHidingEnabled),
                    httpsOnlyMode = sObj.optBoolean("httpsOnlyMode", cur.httpsOnlyMode),
                    ramSaverEnabled = sObj.optBoolean("ramSaverEnabled", cur.ramSaverEnabled),
                    ramSaverTimeoutMinutes = sObj.optInt("ramSaverTimeoutMinutes", cur.ramSaverTimeoutMinutes).coerceIn(1, 120),
                    customToolbarButtons = sObj.optString("customToolbarButtons", cur.customToolbarButtons),
                    homeWidgetsOrder = sObj.optString("homeWidgetsOrder", cur.homeWidgetsOrder),
                    homeNotesText = sObj.optString("homeNotesText", cur.homeNotesText),
                    indianStockSymbols = sObj.optString("indianStockSymbols", cur.indianStockSymbols),
                    usStockSymbols = sObj.optString("usStockSymbols", cur.usStockSymbols),
                    worldClockZones = sObj.optString("worldClockZones", cur.worldClockZones),
                    maxParallelDownloads = sObj.optInt("maxParallelDownloads", cur.maxParallelDownloads).coerceIn(1, 6),
                    notificationsEnabled = sObj.optBoolean("notificationsEnabled", cur.notificationsEnabled),
                    notifyDownloadProgress = sObj.optBoolean("notifyDownloadProgress", cur.notifyDownloadProgress),
                    notifyDownloadComplete = sObj.optBoolean("notifyDownloadComplete", cur.notifyDownloadComplete),
                    notifyOtherAlerts = sObj.optBoolean("notifyOtherAlerts", cur.notifyOtherAlerts),
                    addressBarPosition = runCatching {
                        com.python.Nova.model.AddressBarPosition.valueOf(
                            sObj.optString("addressBarPosition", cur.addressBarPosition.name)
                        )
                    }.getOrDefault(cur.addressBarPosition)
                )
            }
        }

        val folderIdMap = mutableMapOf<Long, Long>()
        val foldersArr = root.optJSONArray("folders") ?: JSONArray()
        for (i in 0 until foldersArr.length()) {
            val f = foldersArr.getJSONObject(i)
            val oldId = f.optLong("id", -1L)
            val newId = db.bookmarkDao().insertFolder(
                BookmarkFolderEntity(
                    name = f.optString("name", "Imported"),
                    isPrivate = f.optBoolean("isPrivate", false)
                )
            )
            if (oldId != -1L) folderIdMap[oldId] = newId
        }

        var bCount = 0
        val bookmarksArr = root.optJSONArray("bookmarks") ?: JSONArray()
        for (i in 0 until bookmarksArr.length()) {
            val b = bookmarksArr.getJSONObject(i)
            val url = b.optString("url", "")
            if (url.startsWith("http://") || url.startsWith("https://")) {
                val oldFolderId = if (b.isNull("folderId")) null else b.optLong("folderId")
                db.bookmarkDao().insertBookmark(
                    BookmarkEntity(
                        title = b.optString("title", url),
                        url = url,
                        folderId = oldFolderId?.let { folderIdMap[it] },
                        isPrivate = b.optBoolean("isPrivate", false)
                    )
                )
                bCount++
            }
        }

        var uCount = 0
        val uaArr = root.optJSONArray("userAgents") ?: JSONArray()
        for (i in 0 until uaArr.length()) {
            val u = uaArr.getJSONObject(i)
            val ua = u.optString("userAgent", "")
            if (ua.isNotBlank()) {
                db.userAgentDao().insert(UserAgentEntity(name = u.optString("name", "Custom UA"), userAgent = ua))
                uCount++
            }
        }

        var sCount = 0
        val scriptsArr = root.optJSONArray("userScripts") ?: JSONArray()
        for (i in 0 until scriptsArr.length()) {
            val s = scriptsArr.getJSONObject(i)
            val code = s.optString("scriptCode", "")
            if (code.isNotBlank()) {
                db.userScriptDao().insert(
                    UserScriptEntity(
                        name = s.optString("name", "Script"),
                        matchPattern = s.optString("matchPattern", "*://*/*"),
                        scriptCode = code,
                        enabled = false // imported disabled for user review & safety
                    )
                )
                sCount++
            }
        }

        ensureFixedSpeedDialsPresent()
        "Restored $bCount bookmarks, $uCount user agents, and $sCount scripts (imported scripts start disabled for safety)."
    }
}
