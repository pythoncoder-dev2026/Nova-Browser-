package com.python.Nova.viewmodel

import android.app.Application
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.speech.tts.TextToSpeech
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.ValueCallback
import androidx.core.content.FileProvider
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.python.Nova.MainActivity
import com.python.Nova.NovaApplication
import com.python.Nova.R
import com.python.Nova.browser.PageTranslator
import com.python.Nova.browser.UrlUtils
import com.python.Nova.browser.WebViewManager
import com.python.Nova.data.db.AdWhitelistEntity
import com.python.Nova.data.db.BlockedElementEntity
import com.python.Nova.data.db.BookmarkEntity
import com.python.Nova.data.db.BookmarkFolderEntity
import com.python.Nova.data.db.DownloadEntity
import com.python.Nova.data.db.HistoryEntity
import com.python.Nova.data.db.OfflinePageEntity
import com.python.Nova.data.db.PasswordEntryEntity
import com.python.Nova.data.db.RssFeedEntity
import com.python.Nova.data.db.SavedTabEntity
import com.python.Nova.data.db.SiteDataUsageEntity
import com.python.Nova.data.db.SitePermissionEntity
import com.python.Nova.data.db.SiteUserAgentEntity
import com.python.Nova.data.db.SpeedDialEntity
import com.python.Nova.data.db.TabGroupEntity
import com.python.Nova.data.db.UserAgentEntity
import com.python.Nova.data.db.UserScriptEntity
import com.python.Nova.data.db.VaultItemEntity
import com.python.Nova.download.FastDownloadService
import com.python.Nova.download.WebpageDownloadState
import com.python.Nova.download.WebpageDownloader
import com.python.Nova.download.WebpageFormat
import com.python.Nova.media.MediaPlaybackService
import com.python.Nova.model.BrowserScreen
import com.python.Nova.model.BrowserTab
import com.python.Nova.model.DetectedMediaItem
import com.python.Nova.model.ElementBlockEvent
import com.python.Nova.model.GestureShortcutAction
import com.python.Nova.model.HttpWarningState
import com.python.Nova.model.NOVA_HOME_URL
import com.python.Nova.model.NovaSettings
import com.python.Nova.model.PasswordPromptState
import com.python.Nova.model.PdfViewerState
import com.python.Nova.model.ProxyStatus
import com.python.Nova.model.ReaderContent
import com.python.Nova.model.RssArticle
import com.python.Nova.model.SitePermissionPrompt
import com.python.Nova.model.SslErrorDialogState
import com.python.Nova.model.ToolbarAction
import com.python.Nova.model.TranslationState
import com.python.Nova.model.UserAgentPreset
import com.python.Nova.model.VpnStatus
import com.python.Nova.model.WeatherState
import com.python.Nova.network.HomeContentClient
import com.python.Nova.network.NovaVpnService
import com.python.Nova.security.CryptoHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

class BrowserViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as NovaApplication
    val repo = app.repository
    val adBlocker = app.adBlocker
    val proxyManager = app.proxyManager
    val webViewManager = WebViewManager(application, adBlocker)

    val settings: StateFlow<NovaSettings> = repo.settings.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        NovaSettings()
    )

    val publicBookmarks: StateFlow<List<BookmarkEntity>> = repo.publicBookmarks.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val privateBookmarks: StateFlow<List<BookmarkEntity>> = repo.privateBookmarks.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val publicFolders: StateFlow<List<BookmarkFolderEntity>> = repo.publicFolders.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val privateFolders: StateFlow<List<BookmarkFolderEntity>> = repo.privateFolders.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val history: StateFlow<List<HistoryEntity>> = repo.history.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val downloads: StateFlow<List<DownloadEntity>> = repo.downloads.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val offlinePages: StateFlow<List<OfflinePageEntity>> = repo.offlinePages.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val customUserAgents: StateFlow<List<UserAgentEntity>> = repo.customUserAgents.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val siteUserAgents: StateFlow<List<SiteUserAgentEntity>> = repo.siteUserAgents.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val userScripts: StateFlow<List<UserScriptEntity>> = repo.userScripts.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val sitePermissions: StateFlow<List<SitePermissionEntity>> = repo.sitePermissions.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val adWhitelist: StateFlow<List<AdWhitelistEntity>> = repo.adWhitelist.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val speedDials: StateFlow<List<SpeedDialEntity>> = repo.speedDials.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val rssFeeds: StateFlow<List<RssFeedEntity>> = repo.rssFeeds.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val tabGroups: StateFlow<List<TabGroupEntity>> = repo.tabGroups.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val blockedElements: StateFlow<List<BlockedElementEntity>> = repo.blockedElements.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val passwords: StateFlow<List<PasswordEntryEntity>> = repo.passwords.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val vaultItems: StateFlow<List<VaultItemEntity>> = repo.vaultItems.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val siteDataUsage: StateFlow<List<SiteDataUsageEntity>> = repo.siteDataUsage.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val proxyStatus: StateFlow<ProxyStatus> = proxyManager.status
    val vpnStatus: StateFlow<VpnStatus> = NovaVpnService.vpnStatus
    val downloadSpeeds: StateFlow<Map<Long, Long>> = FastDownloadService.speedBytesPerSec

    private val _tabs = MutableStateFlow<List<BrowserTab>>(listOf(BrowserTab()))
    val tabs: StateFlow<List<BrowserTab>> = _tabs.asStateFlow()

    private val _activeTabId = MutableStateFlow(_tabs.value.first().id)
    val activeTabId: StateFlow<String> = _activeTabId.asStateFlow()

    val activeTab: StateFlow<BrowserTab> = combine(_tabs, _activeTabId) { list, id ->
        list.firstOrNull { it.id == id } ?: list.firstOrNull() ?: BrowserTab()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, _tabs.value.first())

    private val _currentScreen = MutableStateFlow(BrowserScreen.BROWSER)
    val currentScreen: StateFlow<BrowserScreen> = _currentScreen.asStateFlow()

    private val _bottomBarVisible = MutableStateFlow(true)
    val bottomBarVisible: StateFlow<Boolean> = _bottomBarVisible.asStateFlow()

    private val _findInPageVisible = MutableStateFlow(false)
    val findInPageVisible: StateFlow<Boolean> = _findInPageVisible.asStateFlow()

    private val _pageToolsVisible = MutableStateFlow(false)
    val pageToolsVisible: StateFlow<Boolean> = _pageToolsVisible.asStateFlow()

    private val _suggestions = MutableStateFlow<List<String>>(emptyList())
    val suggestions: StateFlow<List<String>> = _suggestions.asStateFlow()

    private val _weather = MutableStateFlow(WeatherState())
    val weather: StateFlow<WeatherState> = _weather.asStateFlow()

    private val _rssArticles = MutableStateFlow<List<RssArticle>>(emptyList())
    val rssArticles: StateFlow<List<RssArticle>> = _rssArticles.asStateFlow()

    private val _rssLoading = MutableStateFlow(false)
    val rssLoading: StateFlow<Boolean> = _rssLoading.asStateFlow()

    private val _snackbar = MutableStateFlow<String?>(null)
    val snackbar: StateFlow<String?> = _snackbar.asStateFlow()

    private val _sslErrorDialog = MutableStateFlow<SslErrorDialogState?>(null)
    val sslErrorDialog: StateFlow<SslErrorDialogState?> = _sslErrorDialog.asStateFlow()

    private val _permissionPrompt = MutableStateFlow<SitePermissionPrompt?>(null)
    val permissionPrompt: StateFlow<SitePermissionPrompt?> = _permissionPrompt.asStateFlow()

    private val _pageSourceText = MutableStateFlow("")
    val pageSourceText: StateFlow<String> = _pageSourceText.asStateFlow()

    private val _readerContent = MutableStateFlow<ReaderContent?>(null)
    val readerContent: StateFlow<ReaderContent?> = _readerContent.asStateFlow()

    private val _appUnlocked = MutableStateFlow(false)
    val appUnlocked: StateFlow<Boolean> = _appUnlocked.asStateFlow()

    private val _privateBookmarksUnlocked = MutableStateFlow(false)
    val privateBookmarksUnlocked: StateFlow<Boolean> = _privateBookmarksUnlocked.asStateFlow()

    private val _proxyTestResult = MutableStateFlow<String?>(null)
    val proxyTestResult: StateFlow<String?> = _proxyTestResult.asStateFlow()

    private val _proxyTesting = MutableStateFlow(false)
    val proxyTesting: StateFlow<Boolean> = _proxyTesting.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _qrGeneratorContent = MutableStateFlow("")
    val qrGeneratorContent: StateFlow<String> = _qrGeneratorContent.asStateFlow()

    private val _pendingFileCallback = MutableStateFlow<ValueCallback<Array<Uri>>?>(null)
    val pendingFileCallback: StateFlow<ValueCallback<Array<Uri>>?> = _pendingFileCallback.asStateFlow()

    // --- Turn 2 UI States ---
    private val _passwordsUnlocked = MutableStateFlow(false)
    val passwordsUnlocked: StateFlow<Boolean> = _passwordsUnlocked.asStateFlow()

    private val _vaultUnlocked = MutableStateFlow(false)
    val vaultUnlocked: StateFlow<Boolean> = _vaultUnlocked.asStateFlow()

    private val _elementPickerActive = MutableStateFlow(false)
    val elementPickerActive: StateFlow<Boolean> = _elementPickerActive.asStateFlow()

    private val _lastBlockedElementEvent = MutableStateFlow<ElementBlockEvent?>(null)
    val lastBlockedElementEvent: StateFlow<ElementBlockEvent?> = _lastBlockedElementEvent.asStateFlow()

    private val _httpWarning = MutableStateFlow<HttpWarningState?>(null)
    val httpWarning: StateFlow<HttpWarningState?> = _httpWarning.asStateFlow()

    private val _passwordPrompt = MutableStateFlow<PasswordPromptState?>(null)
    val passwordPrompt: StateFlow<PasswordPromptState?> = _passwordPrompt.asStateFlow()

    private val _detectedMedia = MutableStateFlow<List<DetectedMediaItem>>(emptyList())
    val detectedMedia: StateFlow<List<DetectedMediaItem>> = _detectedMedia.asStateFlow()

    private val _autoScrollActive = MutableStateFlow(false)
    val autoScrollActive: StateFlow<Boolean> = _autoScrollActive.asStateFlow()

    private val _translationState = MutableStateFlow(TranslationState())
    val translationState: StateFlow<TranslationState> = _translationState.asStateFlow()

    private val _translationBannerVisible = MutableStateFlow(false)
    val translationBannerVisible: StateFlow<Boolean> = _translationBannerVisible.asStateFlow()

    private val _pdfViewerState = MutableStateFlow(PdfViewerState())
    val pdfViewerState: StateFlow<PdfViewerState> = _pdfViewerState.asStateFlow()

    private val _panicDialogVisible = MutableStateFlow(false)
    val panicDialogVisible: StateFlow<Boolean> = _panicDialogVisible.asStateFlow()

    private val _webpageDownloadState = MutableStateFlow(WebpageDownloadState())
    val webpageDownloadState: StateFlow<WebpageDownloadState> = _webpageDownloadState.asStateFlow()
    private var webpageDownloadJob: Job? = null

    // Caches for synchronous WebView callbacks
    @Volatile private var cachedScripts: List<UserScriptEntity> = emptyList()
    @Volatile private var cachedSiteUas: Map<String, SiteUserAgentEntity> = emptyMap()
    @Volatile private var cachedCustomUas: List<UserAgentEntity> = emptyList()
    @Volatile private var cachedPermissions: Map<String, SitePermissionEntity> = emptyMap()
    @Volatile private var cachedBlockedElements: Map<String, List<BlockedElementEntity>> = emptyMap()
    private val allowedHttpHostsOnce = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private var activeMediaTabId: String = ""

    private var suggestionJob: Job? = null
    private var saveSessionJob: Job? = null
    private var autoScrollJob: Job? = null
    private val lastBlockedCountFlush = AtomicLong(0L)
    private val pendingBlockedDelta = AtomicLong(0L)
    private val pendingBlockedByTab = ConcurrentHashMap<String, AtomicInteger>()
    private val lastProgressByTab = ConcurrentHashMap<String, Int>()
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    init {
        viewModelScope.launch {
            repo.ensureDefaultsSeeded()
            restoreSessionTabs()
            refreshHomeContent()
        }
        viewModelScope.launch {
            repo.adWhitelist.collect { list ->
                adBlocker.updateWhitelist(list.map { it.host }.toSet())
            }
        }
        viewModelScope.launch {
            repo.userScripts.collect { cachedScripts = it }
        }
        viewModelScope.launch {
            repo.siteUserAgents.collect { list ->
                cachedSiteUas = list.associateBy { it.host.lowercase() }
            }
        }
        viewModelScope.launch {
            repo.customUserAgents.collect { cachedCustomUas = it }
        }
        viewModelScope.launch {
            repo.sitePermissions.collect { list ->
                cachedPermissions = list.associateBy { it.host.lowercase() }
            }
        }
        viewModelScope.launch {
            repo.blockedElements.collect { list ->
                cachedBlockedElements = list.groupBy { it.host.lowercase() }
            }
        }
        // Listen to Media Notification commands (Play/Pause, -10s, +10s, Stop)
        viewModelScope.launch {
            MediaPlaybackService.commands.collect { cmd ->
                val targetId = activeMediaTabId.ifBlank { _activeTabId.value }
                when (cmd) {
                    MediaPlaybackService.MediaCommand.PLAY_PAUSE -> webViewManager.toggleMediaPlayPause(targetId)
                    MediaPlaybackService.MediaCommand.REWIND_10 -> webViewManager.skipMediaSeconds(targetId, -10)
                    MediaPlaybackService.MediaCommand.FORWARD_10 -> webViewManager.skipMediaSeconds(targetId, 10)
                    MediaPlaybackService.MediaCommand.STOP -> {
                        webViewManager.pauseAllMedia(targetId)
                        updateTab(targetId) { it.copy(isPlayingAudio = false) }
                    }
                }
            }
        }
        // RAM Saver periodic loop: sleeps inactive tabs EXCEPT tabs playing audio
        viewModelScope.launch {
            while (true) {
                delay(30_000L)
                trimInactiveTabs(aggressive = false)
            }
        }
        viewModelScope.launch {
            var lastNetKey = ""
            var lastWebKey = ""
            var lastCookieHide: Boolean? = null
            settings.collect { s ->
                val netKey = "${s.dnsMode}|${s.customDohUrl}|${s.proxyProtocol}|${s.proxyHost}|${s.proxyPort}|${s.proxyUsername}|${s.proxyPassword}"
                if (netKey != lastNetKey) {
                    lastNetKey = netKey
                    runCatching {
                        proxyManager.applySettings(s) { err ->
                            if (err != null) showMessage(err)
                        }
                    }.onFailure { err ->
                        showMessage("Proxy error: ${err.message ?: "failed to apply"}")
                    }
                }
                val webKey = s.webSettingsKey()
                val cookieChanged = lastCookieHide != null && lastCookieHide != s.cookieBannerHidingEnabled
                if (webKey != lastWebKey || cookieChanged) {
                    val shouldApplyWeb = webKey != lastWebKey
                    lastWebKey = webKey
                    lastCookieHide = s.cookieBannerHidingEnabled
                    _tabs.value.forEach { tab ->
                        webViewManager.getWebView(tab.id)?.let { wv ->
                            if (shouldApplyWeb) webViewManager.applySettings(wv, s, tab.isIncognito)
                            if (cookieChanged) webViewManager.applyCookieBannerHiding(tab.id, s.cookieBannerHidingEnabled)
                        }
                    }
                }
            }
        }
        tts = TextToSpeech(application) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) tts?.language = Locale.getDefault()
        }
    }

    val webViewCallbacks = WebViewManager.Callbacks(
        onPageStarted = { tabId, url ->
            pendingBlockedByTab.remove(tabId)
            lastProgressByTab[tabId] = 10
            updateTab(tabId) {
                it.copy(url = url, isLoading = true, progress = 10, networkError = null, rendererCrashed = false, blockedCount = 0)
            }
            _bottomBarVisible.value = true
        },
        onPageFinished = { tabId, url, title ->
            val tab = _tabs.value.firstOrNull { it.id == tabId }
            val pendingTabBlocked = pendingBlockedByTab.remove(tabId)?.get() ?: 0
            lastProgressByTab[tabId] = 100
            updateTab(tabId) {
                it.copy(
                    url = url,
                    title = title.ifBlank { UrlUtils.displayHost(url) },
                    isLoading = false,
                    progress = 100,
                    blockedCount = it.blockedCount + pendingTabBlocked,
                    lastUpdated = System.currentTimeMillis()
                )
            }
            val globalDelta = pendingBlockedDelta.getAndSet(0L)
            if (globalDelta > 0L) {
                viewModelScope.launch(Dispatchers.IO) {
                    runCatching { repo.incrementBlockedAds(globalDelta) }
                }
            }
            if (tab != null && !tab.isIncognito && UrlUtils.isSafeNavigableUrl(url) && url != NOVA_HOME_URL) {
                viewModelScope.launch { repo.addHistory(title, url) }
            }
            scheduleSaveSession()
        },
        onProgress = { tabId, progress ->
            val prev = lastProgressByTab[tabId] ?: -1
            if (progress == 100 || prev == -1 || kotlin.math.abs(progress - prev) >= 5) {
                lastProgressByTab[tabId] = progress
                updateTab(tabId) { it.copy(progress = progress, isLoading = progress < 100) }
            }
        },
        onTitleReceived = { tabId, title ->
            updateTab(tabId) { it.copy(title = title) }
        },
        onNavStateChanged = { tabId, canBack, canForward ->
            updateTab(tabId) { it.copy(canGoBack = canBack, canGoForward = canForward) }
        },
        onAdBlocked = { tabId ->
            // Accumulate off the main thread without spamming Compose recompositions per subresource.
            pendingBlockedByTab.computeIfAbsent(tabId) { AtomicInteger(0) }.incrementAndGet()
            pendingBlockedDelta.incrementAndGet()
            val now = System.currentTimeMillis()
            val prev = lastBlockedCountFlush.get()
            if (now - prev > 1500L && lastBlockedCountFlush.compareAndSet(prev, now)) {
                val tabDelta = pendingBlockedByTab[tabId]?.getAndSet(0) ?: 0
                if (tabDelta > 0) {
                    updateTab(tabId) { it.copy(blockedCount = it.blockedCount + tabDelta) }
                }
                val delta = pendingBlockedDelta.getAndSet(0L)
                if (delta > 0L) {
                    viewModelScope.launch(Dispatchers.IO) {
                        runCatching { repo.incrementBlockedAds(delta) }
                    }
                }
            }
        },
        onSslError = { url, host, reason, handler ->
            _sslErrorDialog.value = SslErrorDialogState(url, host, reason, handler)
        },
        onNetworkError = { tabId, errorText ->
            updateTab(tabId) { it.copy(isLoading = false, networkError = errorText) }
        },
        onRendererGone = { tabId, _ ->
            updateTab(tabId) { it.copy(isLoading = false, rendererCrashed = true) }
        },
        onDownload = { url, ua, cd, mime, len ->
            enqueueDownload(url, ua, cd, mime, len)
        },
        onOpenNewTab = { url, isIncognito ->
            openNewTab(url, isIncognito)
        },
        onFileChooser = { callback ->
            _pendingFileCallback.value = callback
            true
        },
        onShowCustomView = { _, _ -> /* handled in MainActivity / UI holder */ },
        onHideCustomView = { /* handled in MainActivity / UI holder */ },
        onPermissionRequest = { request ->
            handleSitePermissionRequest(request)
        },
        onGeolocationPrompt = { origin, callback ->
            handleGeolocationRequest(origin, callback)
        },
        onScrollDelta = { dy ->
            if (dy > 18) _bottomBarVisible.value = false
            else if (dy < -12) _bottomBarVisible.value = true
        },
        getEffectiveUserAgent = { url, isDesktop ->
            resolveUserAgentString(url, isDesktop)
        },
        getScriptsForUrl = { url ->
            if (!settings.value.userScriptsEnabled) emptyList()
            else cachedScripts.filter {
                it.enabled && runCatching { UrlUtils.matchesPattern(it.matchPattern, url) }.getOrDefault(false)
            }
        },
        onOpenExternalScheme = { url ->
            runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                app.startActivity(intent)
            }.onFailure { showMessage("No app available to handle this link.") }
        },
        getBlockedElementsForHost = { host ->
            cachedBlockedElements[host.lowercase()].orEmpty()
        },
        onElementPicked = { tabId, host, selector, label ->
            viewModelScope.launch(Dispatchers.IO) {
                runCatching {
                    val id = repo.addBlockedElement(host, selector, label)
                    _lastBlockedElementEvent.value = ElementBlockEvent(id, host, selector, label)
                    showMessage("Hidden element on $host")
                }
            }
        },
        onHttpWarning = { tabId, url, host ->
            _httpWarning.value = HttpWarningState(tabId, url, host)
        },
        isHttpHostAllowedOnce = { host ->
            allowedHttpHostsOnce.contains(host.lowercase())
        },
        onMediaDetected = { tabId, items ->
            if (tabId == _activeTabId.value) _detectedMedia.value = items
        },
        onAudioPlayingChanged = { tabId, playing, title, host ->
            updateTab(tabId) { it.copy(isPlayingAudio = playing) }
            if (playing) {
                activeMediaTabId = tabId
                if (settings.value.backgroundAudioEnabled) {
                    runCatching { MediaPlaybackService.update(app, title, host, true) }
                }
            } else if (activeMediaTabId == tabId) {
                if (settings.value.backgroundAudioEnabled) {
                    runCatching { MediaPlaybackService.update(app, title, host, false) }
                }
            }
        },
        onPasswordSubmitted = { tabId, url, username, password ->
            val tab = _tabs.value.firstOrNull { it.id == tabId } ?: return@Callbacks
            if (tab.isIncognito) return@Callbacks
            val origin = CryptoHelper.extractExactHttpsOrigin(url) ?: return@Callbacks
            val host = UrlUtils.extractHost(url).orEmpty()
            viewModelScope.launch(Dispatchers.IO) {
                runCatching {
                    val existing = repo.findPasswordExact(origin, username)
                    _passwordPrompt.value = PasswordPromptState(
                        origin = origin,
                        host = host,
                        username = username,
                        password = password,
                        isUpdate = existing != null,
                        existingId = existing?.id ?: 0L
                    )
                }
            }
        },
        onDataUsageEstimated = { tabId, host, bytes, reqs ->
            updateTab(tabId) { it.copy(sessionBytes = it.sessionBytes + bytes) }
            viewModelScope.launch(Dispatchers.IO) {
                runCatching {
                    repo.addSiteDataUsage(host, bytesReceivedDelta = bytes, requestDelta = reqs)
                }
            }
        },
        getDefaultVideoSpeed = { settings.value.defaultVideoSpeed }
    )

    private suspend fun restoreSessionTabs() {
        val saved = repo.getSavedTabs()
        if (saved.isNotEmpty()) {
            val restored = saved.map {
                BrowserTab(
                    id = it.id,
                    url = it.url,
                    title = it.title,
                    isIncognito = false,
                    groupId = it.groupId,
                    isDesktopMode = it.isDesktopMode,
                    textZoom = it.textZoom
                )
            }
            _tabs.value = restored
            val active = saved.firstOrNull { it.isActive }?.id ?: restored.first().id
            _activeTabId.value = active
        }
    }

    private fun scheduleSaveSession() {
        saveSessionJob?.cancel()
        saveSessionJob = viewModelScope.launch {
            delay(400L)
            val normalTabs = _tabs.value.filter { !it.isIncognito }
            val entities = normalTabs.mapIndexed { idx, t ->
                SavedTabEntity(
                    id = t.id,
                    url = t.url,
                    title = t.title,
                    groupId = t.groupId,
                    isDesktopMode = t.isDesktopMode,
                    textZoom = t.textZoom,
                    sortOrder = idx,
                    isActive = t.id == _activeTabId.value
                )
            }
            repo.saveSessionTabs(entities)
        }
    }

    fun showMessage(msg: String) {
        _snackbar.value = msg
    }

    fun clearMessage() {
        _snackbar.value = null
    }

    fun navigateTo(screen: BrowserScreen) {
        if (screen == BrowserScreen.PRIVATE_BOOKMARKS && settings.value.privateBookmarksLocked && !_privateBookmarksUnlocked.value) {
            // UI triggers BiometricPrompt before unlocking
        }
        _currentScreen.value = screen
    }

    fun goBackToBrowser() {
        _currentScreen.value = BrowserScreen.BROWSER
        _pageToolsVisible.value = false
    }

    fun unlockApp() {
        _appUnlocked.value = true
    }

    fun unlockPrivateBookmarks() {
        _privateBookmarksUnlocked.value = true
        _currentScreen.value = BrowserScreen.PRIVATE_BOOKMARKS
    }

    fun lockPrivateBookmarks() {
        _privateBookmarksUnlocked.value = false
    }

    fun openPageTools(show: Boolean) {
        _pageToolsVisible.value = show
    }

    fun setFindInPageVisible(visible: Boolean) {
        _findInPageVisible.value = visible
        if (!visible) webViewManager.getWebView(_activeTabId.value)?.clearMatches()
    }

    fun findInPage(query: String) {
        webViewManager.getWebView(_activeTabId.value)?.findAllAsync(query)
    }

    fun findNext(forward: Boolean) {
        webViewManager.getWebView(_activeTabId.value)?.findNext(forward)
    }

    fun onAddressSubmit(rawInput: String) {
        val resolved = UrlUtils.resolveInput(rawInput, settings.value.searchEngine)
        loadUrlInActiveTab(resolved)
        _suggestions.value = emptyList()
    }

    fun loadUrlInActiveTab(url: String) {
        val safeUrl = if (url == NOVA_HOME_URL) NOVA_HOME_URL else UrlUtils.resolveInput(url, settings.value.searchEngine)
        // HTTPS-Only Mode guard for typed/clicked HTTP URLs
        if (safeUrl.startsWith("http://", ignoreCase = true) && settings.value.httpsOnlyMode) {
            val host = UrlUtils.extractHost(safeUrl).orEmpty()
            if (host.isNotBlank() && host != "127.0.0.1" && host != "localhost" && !allowedHttpHostsOnce.contains(host)) {
                _httpWarning.value = HttpWarningState(_activeTabId.value, safeUrl, host)
                return
            }
        }
        val tabId = _activeTabId.value
        _detectedMedia.value = emptyList()
        _translationBannerVisible.value = false
        _translationState.value = TranslationState(targetLang = settings.value.preferredTranslateTarget)
        updateTab(tabId) {
            it.copy(
                url = safeUrl,
                title = if (safeUrl == NOVA_HOME_URL) "New Tab" else UrlUtils.displayHost(safeUrl),
                networkError = null,
                rendererCrashed = false,
                blockedCount = 0,
                isSleeping = false,
                isTranslated = false,
                lastActiveAt = System.currentTimeMillis()
            )
        }
        if (safeUrl != NOVA_HOME_URL) {
            runCatching {
                val tab = activeTab.value
                webViewManager.updateTrackedPageUrl(tabId, safeUrl)
                val wv = webViewManager.getOrCreate(tabId, tab.isIncognito, settings.value, webViewCallbacks)
                val ua = resolveUserAgentString(safeUrl, tab.isDesktopMode)
                if (ua.isNotBlank()) runCatching { wv.settings.userAgentString = ua }
                runCatching { wv.settings.textZoom = tab.textZoom }
                wv.loadUrl(safeUrl)
            }.onFailure { err ->
                updateTab(tabId) { it.copy(isLoading = false, networkError = err.message ?: "Unable to load page") }
            }
        } else {
            webViewManager.updateTrackedPageUrl(tabId, null)
        }
        _currentScreen.value = BrowserScreen.BROWSER
        _bottomBarVisible.value = true
        scheduleSaveSession()
    }

    fun loadOfflineArchive(page: OfflinePageEntity) {
        val file = File(page.filePath)
        if (!file.exists()) {
            showMessage("Offline file is missing.")
            return
        }
        when (WebpageDownloader.detectFormat(page.filePath)) {
            WebpageFormat.PDF -> {
                openPdfFile(file, page.title)
            }
            WebpageFormat.ZIP -> {
                val tabId = _activeTabId.value
                val tab = activeTab.value
                val wv = webViewManager.getOrCreate(tabId, tab.isIncognito, settings.value, webViewCallbacks)
                updateTab(tabId) { it.copy(url = page.url, title = page.title, networkError = null) }
                _currentScreen.value = BrowserScreen.BROWSER
                viewModelScope.launch {
                    val html = withContext(Dispatchers.IO) {
                        WebpageDownloader.loadZipAsSelfContainedHtml(file)
                    }
                    if (html != null) {
                        wv.loadDataWithBaseURL("about:blank", html, "text/html", "UTF-8", null)
                    } else {
                        showMessage("Could not open ZIP webpage archive.")
                    }
                }
            }
            WebpageFormat.MHT -> {
                val tabId = _activeTabId.value
                val tab = activeTab.value
                val wv = webViewManager.getOrCreate(tabId, tab.isIncognito, settings.value, webViewCallbacks)
                updateTab(tabId) { it.copy(url = page.url, title = page.title, networkError = null) }
                wv.loadUrl(Uri.fromFile(file).toString())
                _currentScreen.value = BrowserScreen.BROWSER
            }
        }
    }

    fun shareOfflinePage(page: OfflinePageEntity) {
        val file = File(page.filePath)
        if (!file.exists()) {
            showMessage("Offline file is missing.")
            return
        }
        val fmt = WebpageDownloader.detectFormat(page.filePath)
        shareFile(file, fmt.mimeType, "Share saved page")
    }

    fun deleteOfflinePage(page: OfflinePageEntity) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                WebpageDownloader.deleteSavedFiles(app, page.filePath)
            }
            repo.deleteOfflinePage(page)
        }
    }

    fun onQueryChanged(query: String) {
        suggestionJob?.cancel()
        if (query.trim().isEmpty()) {
            _suggestions.value = emptyList()
            return
        }
        suggestionJob = viewModelScope.launch {
            delay(180L)
            val hist = repo.suggestHistory(query).map { it.url }
            val remote = if (activeTab.value.isIncognito) emptyList()
            else HomeContentClient.fetchSearchSuggestions(query, settings.value.searchEngine)
            _suggestions.value = (remote + hist).distinct().take(6)
        }
    }

    fun openNewTab(url: String = NOVA_HOME_URL, isIncognito: Boolean = false, groupId: Long? = null) {
        captureCurrentPreview()
        val profileInfo = if (isIncognito) {
            if (webViewManager.isMultiProfileSupported) "isolated" else null
        } else null
        val tab = BrowserTab(
            url = url,
            title = if (url == NOVA_HOME_URL) if (isIncognito) "Incognito Tab" else "New Tab" else UrlUtils.displayHost(url),
            isIncognito = isIncognito,
            groupId = groupId,
            profileName = profileInfo
        )
        _tabs.update { it + tab }
        _activeTabId.value = tab.id
        _currentScreen.value = BrowserScreen.BROWSER
        _bottomBarVisible.value = true
        if (isIncognito && !webViewManager.isMultiProfileSupported) {
            showMessage("Isolated WebView Profiles aren't supported on this device's System WebView. History won't be saved, and cookies/cache clear when closed.")
        }
        if (url != NOVA_HOME_URL) {
            val wv = webViewManager.getOrCreate(tab.id, isIncognito, settings.value, webViewCallbacks)
            wv.loadUrl(url)
        }
        scheduleSaveSession()
    }

    fun selectTab(tabId: String) {
        captureCurrentPreview()
        val target = _tabs.value.firstOrNull { it.id == tabId } ?: return
        _activeTabId.value = tabId
        _currentScreen.value = BrowserScreen.BROWSER
        _bottomBarVisible.value = true
        _detectedMedia.value = emptyList()
        updateTab(tabId) { it.copy(lastActiveAt = System.currentTimeMillis(), isSleeping = false) }
        // If tab was sleeping (RAM saver), restore its WebView transparently on tap
        if (target.isSleeping && target.url != NOVA_HOME_URL) {
            val wv = webViewManager.getOrCreate(tabId, target.isIncognito, settings.value, webViewCallbacks)
            wv.settings.textZoom = target.textZoom
            wv.loadUrl(target.url)
            showMessage("Restored sleeping tab")
        }
        scheduleSaveSession()
    }

    fun swipeSwitchTab(delta: Int) {
        val list = _tabs.value
        if (list.size < 2) return
        val idx = list.indexOfFirst { it.id == _activeTabId.value }.coerceAtLeast(0)
        val nextIdx = (idx + delta + list.size) % list.size
        selectTab(list[nextIdx].id)
    }

    fun closeTab(tabId: String) {
        val currentList = _tabs.value
        val closing = currentList.firstOrNull { it.id == tabId } ?: return
        webViewManager.destroyTab(tabId, closing.isIncognito)
        val remaining = currentList.filterNot { it.id == tabId }
        if (remaining.isEmpty()) {
            val fresh = BrowserTab()
            _tabs.value = listOf(fresh)
            _activeTabId.value = fresh.id
        } else {
            _tabs.value = remaining
            if (_activeTabId.value == tabId) {
                _activeTabId.value = remaining.last().id
            }
        }
        scheduleSaveSession()
    }

    fun closeAllIncognitoTabs() {
        val incognitoIds = _tabs.value.filter { it.isIncognito }.map { it.id }
        incognitoIds.forEach { webViewManager.destroyTab(it, isIncognito = true) }
        val remaining = _tabs.value.filterNot { it.isIncognito }
        if (remaining.isEmpty()) {
            val fresh = BrowserTab()
            _tabs.value = listOf(fresh)
            _activeTabId.value = fresh.id
        } else {
            _tabs.value = remaining
            if (_activeTabId.value in incognitoIds) {
                _activeTabId.value = remaining.last().id
            }
        }
        showMessage("Closed ${incognitoIds.size} incognito tab(s) and cleared session data.")
        scheduleSaveSession()
    }

    fun assignTabToGroup(tabId: String, groupId: Long?) {
        updateTab(tabId) { it.copy(groupId = groupId) }
        scheduleSaveSession()
    }

    fun createTabGroup(name: String, colorHex: Long) {
        if (name.isBlank()) return
        viewModelScope.launch { repo.createTabGroup(name.trim(), colorHex) }
    }

    fun deleteTabGroup(group: TabGroupEntity) {
        viewModelScope.launch {
            _tabs.update { list -> list.map { if (it.groupId == group.id) it.copy(groupId = null) else it } }
            repo.deleteTabGroup(group)
            scheduleSaveSession()
        }
    }

    fun captureCurrentPreview() {
        val id = _activeTabId.value
        val tab = _tabs.value.firstOrNull { it.id == id } ?: return
        if (tab.url == NOVA_HOME_URL) return
        val bmp = webViewManager.capturePreview(id)
        if (bmp != null) {
            updateTab(id) { it.copy(preview = bmp) }
        }
    }

    fun goBack(): Boolean {
        if (_currentScreen.value != BrowserScreen.BROWSER) {
            _currentScreen.value = BrowserScreen.BROWSER
            return true
        }
        if (_findInPageVisible.value) {
            setFindInPageVisible(false)
            return true
        }
        if (_pageToolsVisible.value) {
            _pageToolsVisible.value = false
            return true
        }
        val tab = activeTab.value
        val wv = webViewManager.getWebView(tab.id)
        if (tab.url != NOVA_HOME_URL && wv != null && wv.canGoBack()) {
            wv.goBack()
            return true
        }
        if (tab.url != NOVA_HOME_URL) {
            loadUrlInActiveTab(NOVA_HOME_URL)
            return true
        }
        return false
    }

    fun goForward() {
        val wv = webViewManager.getWebView(_activeTabId.value)
        if (wv != null && wv.canGoForward()) wv.goForward()
    }

    fun reloadOrStop() {
        val tab = activeTab.value
        if (tab.url == NOVA_HOME_URL) {
            refreshHomeContent()
            return
        }
        val wv = webViewManager.getWebView(tab.id) ?: run {
            loadUrlInActiveTab(tab.url)
            return
        }
        if (tab.isLoading) wv.stopLoading()
        else {
            updateTab(tab.id) { it.copy(networkError = null, rendererCrashed = false) }
            wv.reload()
        }
    }

    fun recoverCrashedTab() {
        val tab = activeTab.value
        updateTab(tab.id) { it.copy(rendererCrashed = false, networkError = null) }
        loadUrlInActiveTab(tab.url)
    }

    fun toggleDesktopMode() {
        val tab = activeTab.value
        val next = !tab.isDesktopMode
        updateTab(tab.id) { it.copy(isDesktopMode = next) }
        val ua = resolveUserAgentString(tab.url, next)
        webViewManager.updateUserAgentAndReload(tab.id, ua, next, tab.textZoom)
        showMessage(if (next) "Desktop mode enabled" else "Mobile mode enabled")
    }

    fun setTextZoom(zoom: Int) {
        val tab = activeTab.value
        val clamped = zoom.coerceIn(50, 200)
        updateTab(tab.id) { it.copy(textZoom = clamped) }
        webViewManager.setTextZoom(tab.id, clamped)
    }

    fun resolveUserAgentString(url: String, isDesktop: Boolean): String {
        val host = UrlUtils.extractHost(url)
        if (host != null) {
            val siteRule = cachedSiteUas[host]
            if (siteRule != null) return siteRule.userAgentString
        }
        if (isDesktop) return UserAgentPreset.DESKTOP_CHROME.userAgent
        val globalId = settings.value.globalUserAgentId
        UserAgentPreset.entries.firstOrNull { it.id == globalId }?.let { return it.userAgent }
        val customId = globalId.removePrefix("custom_").toLongOrNull()
        return customId?.let { id -> cachedCustomUas.firstOrNull { it.id == id }?.userAgent }.orEmpty()
    }

    fun applyGlobalUserAgent(uaId: String, label: String) {
        viewModelScope.launch {
            repo.updateSettings { it.copy(globalUserAgentId = uaId) }
            val tab = activeTab.value
            val uaStr = when {
                uaId.startsWith("custom_") -> {
                    val cid = uaId.removePrefix("custom_").toLongOrNull()
                    cachedCustomUas.firstOrNull { it.id == cid }?.userAgent.orEmpty()
                }
                else -> UserAgentPreset.entries.firstOrNull { it.id == uaId }?.userAgent.orEmpty()
            }
            webViewManager.updateUserAgentAndReload(tab.id, uaStr, tab.isDesktopMode, tab.textZoom)
            showMessage("Global user agent set to $label")
        }
    }

    fun applySiteUserAgent(host: String, uaId: String, uaString: String, label: String) {
        viewModelScope.launch {
            repo.setSiteUserAgent(host, uaId, uaString, label)
            val tab = activeTab.value
            if (UrlUtils.extractHost(tab.url) == host.lowercase()) {
                webViewManager.updateUserAgentAndReload(tab.id, uaString, tab.isDesktopMode, tab.textZoom)
            }
            showMessage("User agent for $host set to $label")
        }
    }

    fun resetUserAgentToDefault() {
        applyGlobalUserAgent(UserAgentPreset.ANDROID_DEFAULT.id, UserAgentPreset.ANDROID_DEFAULT.displayName)
    }

    // Tools: Reader Mode, Read Aloud (TTS), Source Viewer, Screenshot, PDF, Offline Archive, Shortcut
    fun openReaderMode() {
        val tab = activeTab.value
        if (tab.url == NOVA_HOME_URL) {
            showMessage("Open a web page first to use Reader Mode.")
            return
        }
        webViewManager.extractReaderContent(tab.id) { content ->
            if (content == null) {
                showMessage("Could not extract readable article text from this page.")
            } else {
                _readerContent.value = content
                _pageToolsVisible.value = false
                _currentScreen.value = BrowserScreen.READER_MODE
            }
        }
    }

    fun toggleReadAloud(textOverride: String? = null) {
        if (_isSpeaking.value) {
            tts?.stop()
            _isSpeaking.value = false
            return
        }
        if (!ttsReady) {
            showMessage("Text-to-speech engine is not ready.")
            return
        }
        val speakText = textOverride
        if (!speakText.isNullOrBlank()) {
            tts?.speak(speakText.take(3800), TextToSpeech.QUEUE_FLUSH, null, "nova_tts")
            _isSpeaking.value = true
            return
        }
        webViewManager.extractReaderContent(_activeTabId.value) { content ->
            val joined = content?.paragraphs?.joinToString(". ").orEmpty()
            if (joined.isBlank()) {
                showMessage("No readable text found to read aloud.")
            } else {
                tts?.speak(joined.take(3800), TextToSpeech.QUEUE_FLUSH, null, "nova_tts")
                _isSpeaking.value = true
            }
        }
    }

    fun openSourceViewer() {
        val tab = activeTab.value
        if (tab.url == NOVA_HOME_URL) {
            showMessage("Open a web page first to view source.")
            return
        }
        webViewManager.extractPageSource(tab.id) { src ->
            _pageSourceText.value = src.ifBlank { "<!-- No source available -->" }
            _pageToolsVisible.value = false
            _currentScreen.value = BrowserScreen.SOURCE_VIEWER
        }
    }

    fun saveFullPageScreenshot() {
        val tab = activeTab.value
        if (tab.url == NOVA_HOME_URL) {
            showMessage("Open a web page first to capture a screenshot.")
            return
        }
        val dir = File(app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: app.filesDir, "screenshots").apply { mkdirs() }
        val file = File(dir, "Nova_${System.currentTimeMillis()}.png")
        webViewManager.captureFullPageScreenshot(tab.id, file)
            .onSuccess { saved ->
                viewModelScope.launch {
                    repo.addDownload(
                        DownloadEntity(
                            fileName = saved.name,
                            url = tab.url,
                            mimeType = "image/png",
                            localPath = saved.absolutePath,
                            status = "Completed",
                            bytesTotal = saved.length()
                        )
                    )
                }
                shareFile(saved, "image/png", "Share full-page screenshot")
                showMessage("Full-page screenshot saved: ${saved.name}")
            }
            .onFailure { showMessage("Screenshot failed: ${it.message}") }
    }

    fun savePageAsPdf(activity: MainActivity) {
        val tab = activeTab.value
        if (tab.url == NOVA_HOME_URL) {
            showMessage("Open a web page first to save as PDF.")
            return
        }
        webViewManager.saveAsPdf(activity, tab.id, tab.title)
        _pageToolsVisible.value = false
    }

    fun savePageOffline() {
        val tab = activeTab.value
        if (tab.url == NOVA_HOME_URL) {
            showMessage("Open a web page first to save offline.")
            return
        }
        val dir = File(app.filesDir, "offline_pages").apply { mkdirs() }
        val file = File(dir, "page_${System.currentTimeMillis()}.mht")
        webViewManager.saveOfflineArchive(tab.id, file) { ok, saved ->
            if (ok) {
                viewModelScope.launch {
                    repo.addOfflinePage(
                        OfflinePageEntity(
                            title = tab.title.ifBlank { UrlUtils.displayHost(tab.url) },
                            url = tab.url,
                            filePath = saved.absolutePath,
                            sizeBytes = saved.length()
                        )
                    )
                }
                showMessage("Saved offline: ${tab.title}")
            } else {
                showMessage("Failed to save offline archive.")
            }
        }
    }

    // --- Webpage Downloader (MHT / PDF / ZIP) ---
    fun openWebpageDownloadDialog() {
        val tab = activeTab.value
        if (tab.url == NOVA_HOME_URL) {
            showMessage("Open a web page first to download.")
            return
        }
        val wv = webViewManager.getWebView(tab.id)
        if (wv == null) {
            showMessage("Page is not ready yet.")
            return
        }
        val suggested = WebpageDownloader.sanitizeBaseFileName(
            tab.title.ifBlank { UrlUtils.displayHost(tab.url) },
            fallback = "webpage"
        )
        _webpageDownloadState.value = WebpageDownloadState(
            dialogVisible = true,
            isIncognitoConfirmPending = false,
            isSaving = false,
            pageTitle = tab.title.ifBlank { UrlUtils.displayHost(tab.url) },
            pageUrl = tab.url,
            isIncognito = tab.isIncognito,
            fileNameBase = suggested,
            format = _webpageDownloadState.value.format,
            waitForLazyImages = _webpageDownloadState.value.waitForLazyImages
        )
    }

    fun updateWebpageDownloadFileName(name: String) {
        _webpageDownloadState.update { it.copy(fileNameBase = name.take(64)) }
    }

    fun selectWebpageDownloadFormat(format: WebpageFormat) {
        _webpageDownloadState.update { it.copy(format = format) }
    }

    fun toggleWebpageDownloadLazyScroll(enabled: Boolean) {
        _webpageDownloadState.update { it.copy(waitForLazyImages = enabled) }
    }

    fun confirmStartWebpageDownload() {
        val st = _webpageDownloadState.value
        if (st.isIncognito && !st.isIncognitoConfirmPending) {
            _webpageDownloadState.update { it.copy(isIncognitoConfirmPending = true) }
            return
        }
        startWebpageDownloadInternal()
    }

    fun proceedIncognitoWebpageDownload() {
        _webpageDownloadState.update { it.copy(isIncognitoConfirmPending = false) }
        startWebpageDownloadInternal()
    }

    fun cancelWebpageDownload() {
        webpageDownloadJob?.cancel()
        webpageDownloadJob = null
        _webpageDownloadState.update {
            it.copy(
                dialogVisible = false,
                isIncognitoConfirmPending = false,
                isSaving = false,
                progress = 0f,
                statusText = "",
                skippedResources = 0
            )
        }
    }

    private fun startWebpageDownloadInternal() {
        val tab = activeTab.value
        val wv = webViewManager.getWebView(tab.id)
        if (wv == null || tab.url == NOVA_HOME_URL) {
            cancelWebpageDownload()
            showMessage("Page is no longer available.")
            return
        }
        val snapshot = _webpageDownloadState.value
        val safeBase = WebpageDownloader.sanitizeBaseFileName(snapshot.fileNameBase)
        _webpageDownloadState.update {
            it.copy(
                isIncognitoConfirmPending = false,
                isSaving = true,
                fileNameBase = safeBase,
                progress = 0.04f,
                statusText = "Starting…",
                skippedResources = 0
            )
        }

        webpageDownloadJob?.cancel()
        webpageDownloadJob = viewModelScope.launch {
            val isCancelled: () -> Boolean = { webpageDownloadJob?.isActive != true }
            val onStatus: (String, Float) -> Unit = { text, prog ->
                _webpageDownloadState.update { it.copy(statusText = text, progress = prog) }
            }
            try {
                if (snapshot.waitForLazyImages) {
                    WebpageDownloader.triggerLazyImageLoad(wv, onStatus, isCancelled)
                }
                if (isCancelled()) throw CancellationException("Cancelled")

                val result = when (snapshot.format) {
                    WebpageFormat.MHT -> WebpageDownloader.saveAsMht(
                        context = app,
                        webView = wv,
                        baseName = safeBase,
                        onStatus = onStatus
                    )
                    WebpageFormat.PDF -> WebpageDownloader.saveAsPdf(
                        context = app,
                        webView = wv,
                        baseName = safeBase,
                        onStatus = onStatus,
                        isCancelled = isCancelled
                    )
                    WebpageFormat.ZIP -> WebpageDownloader.saveAsZip(
                        context = app,
                        webView = wv,
                        pageUrl = snapshot.pageUrl,
                        baseName = safeBase,
                        settings = settings.value,
                        proxyManager = proxyManager,
                        onStatus = onStatus,
                        isCancelled = isCancelled
                    )
                }

                repo.addOfflinePage(
                    OfflinePageEntity(
                        title = snapshot.pageTitle.ifBlank { safeBase },
                        url = snapshot.pageUrl,
                        filePath = result.localFile.absolutePath,
                        sizeBytes = result.sizeBytes
                    )
                )

                val summary = if (result.format == WebpageFormat.ZIP) {
                    if (result.skippedAssets > 0) {
                        "Saved ${result.displayName} (${result.savedAssets} assets, ${result.skippedAssets} skipped)"
                    } else {
                        "Saved ${result.displayName} (${result.savedAssets} assets)"
                    }
                } else {
                    "Saved ${result.displayName} to Downloads & Offline Pages"
                }
                _webpageDownloadState.update {
                    it.copy(
                        dialogVisible = false,
                        isSaving = false,
                        progress = 1f,
                        statusText = "",
                        skippedResources = result.skippedAssets
                    )
                }
                showMessage(summary)
            } catch (_: CancellationException) {
                showMessage("Webpage download cancelled.")
            } catch (e: Exception) {
                _webpageDownloadState.update {
                    it.copy(dialogVisible = false, isSaving = false, progress = 0f, statusText = "")
                }
                showMessage("Download failed: ${e.message ?: "unknown error"}")
            } finally {
                webpageDownloadJob = null
            }
        }
    }

    fun addCurrentPageToHomeScreen() {
        val tab = activeTab.value
        if (tab.url == NOVA_HOME_URL) {
            showMessage("Open a website first to pin to home screen.")
            return
        }
        if (ShortcutManagerCompat.isRequestPinShortcutSupported(app)) {
            val intent = Intent(app, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                data = Uri.parse(tab.url)
            }
            val info = ShortcutInfoCompat.Builder(app, "nova_${tab.url.hashCode()}")
                .setShortLabel(tab.title.take(24).ifBlank { UrlUtils.displayHost(tab.url) })
                .setIcon(IconCompat.createWithResource(app, R.mipmap.ic_launcher))
                .setIntent(intent)
                .build()
            ShortcutManagerCompat.requestPinShortcut(app, info, null)
            showMessage("Home screen shortcut requested.")
        } else {
            showMessage("Pinning shortcuts isn't supported by this launcher.")
        }
    }

    fun openQrGenerator(initialText: String = activeTab.value.url.takeIf { it != NOVA_HOME_URL }.orEmpty()) {
        _qrGeneratorContent.value = initialText
        _pageToolsVisible.value = false
        _currentScreen.value = BrowserScreen.QR_GENERATOR
    }

    fun shareText(text: String, title: String = "Share via Nova Browser") {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        app.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun shareFile(file: File, mimeType: String, title: String) {
        runCatching {
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            app.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { showMessage("Unable to share file: ${it.message}") }
    }

    fun enqueueDownload(url: String, userAgent: String, contentDisposition: String, mimeType: String, contentLength: Long) {
        val blocked = FastDownloadService.getBlockedMediaReason(url, mimeType)
        if (blocked != null) {
            showMessage(blocked)
            return
        }
        val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
        val localFile = File(app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: app.filesDir, fileName)
        viewModelScope.launch {
            repo.addDownload(
                DownloadEntity(
                    systemDownloadId = -1L,
                    fileName = fileName,
                    url = url,
                    mimeType = mimeType.ifBlank { "application/octet-stream" },
                    localPath = localFile.absolutePath,
                    status = "Queued",
                    bytesTotal = contentLength.coerceAtLeast(0L),
                    wifiOnly = settings.value.downloadsWifiOnly,
                    isMedia = mimeType.startsWith("video/") || mimeType.startsWith("audio/")
                )
            )
            FastDownloadService.startQueue(app)
            showMessage("Added to Fast Downloader: $fileName")
        }
    }

    fun enqueueDirectUrlDownload(url: String) {
        val trimmed = url.trim()
        val blocked = FastDownloadService.getBlockedMediaReason(trimmed)
        if (blocked != null) {
            showMessage(blocked)
            return
        }
        val mime = when {
            trimmed.lowercase().contains(".mp4") -> "video/mp4"
            trimmed.lowercase().contains(".mp3") -> "audio/mpeg"
            trimmed.lowercase().contains(".pdf") -> "application/pdf"
            else -> "application/octet-stream"
        }
        enqueueDownload(trimmed, "", "", mime, 0L)
    }

    fun pauseDownload(item: DownloadEntity) {
        FastDownloadService.pause(app, item.id)
    }

    fun resumeDownload(item: DownloadEntity) {
        FastDownloadService.resume(app, item.id)
    }

    fun cancelDownload(item: DownloadEntity) {
        FastDownloadService.cancel(app, item.id)
    }

    // Bookmarks
    fun toggleBookmarkCurrentPage(isPrivate: Boolean = false) {
        val tab = activeTab.value
        if (tab.url == NOVA_HOME_URL) return
        viewModelScope.launch {
            val list = if (isPrivate) privateBookmarks.value else publicBookmarks.value
            val existing = list.firstOrNull { it.url == tab.url }
            if (existing != null) {
                repo.deleteBookmark(existing)
                showMessage("Bookmark removed")
            } else {
                repo.addBookmark(tab.title, tab.url, null, isPrivate)
                showMessage(if (isPrivate) "Saved to private bookmarks" else "Bookmarked ${tab.title}")
            }
        }
    }

    // Site Permissions
    private fun handleSitePermissionRequest(request: PermissionRequest) {
        val host = request.origin?.host?.lowercase().orEmpty()
        val stored = cachedPermissions[host]
        val needsCamera = request.resources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)
        val needsMic = request.resources.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)
        val autoGrant = (!needsCamera || stored?.cameraAllowed == true) && (!needsMic || stored?.microphoneAllowed == true)
        val autoDeny = (needsCamera && stored?.cameraAllowed == false) || (needsMic && stored?.microphoneAllowed == false)
        when {
            autoDeny -> request.deny()
            autoGrant && (needsCamera || needsMic) -> request.grant(request.resources)
            else -> _permissionPrompt.value = SitePermissionPrompt(
                origin = host.ifBlank { "This website" },
                resources = request.resources.map {
                    when (it) {
                        PermissionRequest.RESOURCE_VIDEO_CAPTURE -> "Camera"
                        PermissionRequest.RESOURCE_AUDIO_CAPTURE -> "Microphone"
                        else -> it
                    }
                },
                webPermissionRequest = request
            )
        }
    }

    private fun handleGeolocationRequest(origin: String, callback: GeolocationPermissions.Callback) {
        val host = UrlUtils.extractHost(origin).orEmpty()
        val stored = cachedPermissions[host]
        when (stored?.locationAllowed) {
            true -> callback.invoke(origin, true, false)
            false -> callback.invoke(origin, false, false)
            null -> _permissionPrompt.value = SitePermissionPrompt(
                origin = host.ifBlank { origin },
                resources = listOf("Location"),
                isGeolocation = true,
                geoCallback = { o, allow, retain -> callback.invoke(o, allow, retain) }
            )
        }
    }

    fun resolvePermissionPrompt(allow: Boolean, remember: Boolean) {
        val prompt = _permissionPrompt.value ?: return
        _permissionPrompt.value = null
        if (prompt.isGeolocation) {
            prompt.geoCallback?.invoke(prompt.origin, allow, remember)
            if (remember) {
                viewModelScope.launch {
                    val cur = repo.getSitePermission(prompt.origin) ?: SitePermissionEntity(host = prompt.origin)
                    repo.upsertSitePermission(cur.copy(locationAllowed = allow, updatedAt = System.currentTimeMillis()))
                }
            }
        } else {
            val req = prompt.webPermissionRequest
            if (allow) req?.grant(req.resources) else req?.deny()
            if (remember && req != null) {
                viewModelScope.launch {
                    val cur = repo.getSitePermission(prompt.origin) ?: SitePermissionEntity(host = prompt.origin)
                    val cam = if (req.resources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)) allow else cur.cameraAllowed
                    val mic = if (req.resources.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)) allow else cur.microphoneAllowed
                    repo.upsertSitePermission(cur.copy(cameraAllowed = cam, microphoneAllowed = mic, updatedAt = System.currentTimeMillis()))
                }
            }
        }
    }

    fun dismissSslDialog() {
        _sslErrorDialog.value = null
    }

    fun clearPendingFileCallback(uris: Array<Uri>?) {
        _pendingFileCallback.value?.onReceiveValue(uris)
        _pendingFileCallback.value = null
    }

    fun clearAllData() {
        viewModelScope.launch {
            webViewManager.clearAllBrowsingData()
            repo.clearHistory()
            repo.clearSitePermissions()
            showMessage("Cleared cookies, cache, storage, history, and site permissions.")
        }
    }

    fun testProxy() {
        val cfg = settings.value
        _proxyTesting.value = true
        _proxyTestResult.value = null
        viewModelScope.launch {
            val result = proxyManager.localProxyServer.testProxyConnection(cfg)
            _proxyTesting.value = false
            _proxyTestResult.value = result.fold(
                onSuccess = { "OK: $it" },
                onFailure = { "FAIL (fail-closed, no direct fallback): ${it.message}" }
            )
        }
    }

    fun refreshHomeContent() {
        viewModelScope.launch {
            val s = repo.settings.first()
            if (s.weatherEnabled) {
                _weather.update { it.copy(isLoading = true, city = s.weatherCity) }
                _weather.value = HomeContentClient.fetchWeather(s.weatherCity, s.weatherLat, s.weatherLon)
            }
            if (s.rssEnabled) {
                _rssLoading.value = true
                val feeds = repo.rssFeeds.first()
                _rssArticles.value = HomeContentClient.fetchRssFeeds(feeds)
                _rssLoading.value = false
            }
        }
    }

    fun updateWeatherCity(city: String) {
        if (city.isBlank()) return
        viewModelScope.launch {
            val coords = HomeContentClient.geocodeCity(city)
            if (coords != null) {
                repo.updateSettings {
                    it.copy(weatherCity = city.trim(), weatherLat = coords.first, weatherLon = coords.second)
                }
                refreshHomeContent()
                showMessage("Weather updated to ${city.trim()}")
            } else {
                showMessage("Could not find coordinates for \"$city\".")
            }
        }
    }

    private fun updateTab(tabId: String, transform: (BrowserTab) -> BrowserTab) {
        _tabs.update { list -> list.map { if (it.id == tabId) transform(it) else it } }
    }

    // --- Turn 2 Feature Actions ---

    fun setPasswordsUnlocked(unlocked: Boolean) { _passwordsUnlocked.value = unlocked }
    fun setVaultUnlocked(unlocked: Boolean) { _vaultUnlocked.value = unlocked }
    fun showPanicDialog(show: Boolean) { _panicDialogVisible.value = show }

    fun proceedHttpWarning() {
        val warn = _httpWarning.value ?: return
        _httpWarning.value = null
        allowedHttpHostsOnce.add(warn.host.lowercase())
        loadUrlInActiveTab(warn.url)
    }

    fun dismissHttpWarning() {
        _httpWarning.value = null
    }

    // Element Blocker
    fun setElementPickerMode(enabled: Boolean) {
        val tab = activeTab.value
        if (enabled && tab.url == NOVA_HOME_URL) {
            showMessage("Open a website first to block elements.")
            return
        }
        _elementPickerActive.value = enabled
        webViewManager.setElementPickerMode(tab.id, enabled)
        if (!enabled) _lastBlockedElementEvent.value = null
    }

    fun undoLastBlockedElement() {
        val event = _lastBlockedElementEvent.value ?: return
        _lastBlockedElementEvent.value = null
        viewModelScope.launch {
            repo.deleteBlockedElementById(event.id)
            val remaining = repo.getBlockedElementsForHost(event.host).map { it.cssSelector }
            webViewManager.applyBlockedElementsToTab(_activeTabId.value, remaining)
            showMessage("Undid hidden element on ${event.host}")
        }
    }

    fun deleteBlockedElementRule(rule: BlockedElementEntity) {
        viewModelScope.launch {
            repo.deleteBlockedElement(rule)
            val remaining = repo.getBlockedElementsForHost(rule.host).map { it.cssSelector }
            webViewManager.applyBlockedElementsToTab(_activeTabId.value, remaining)
        }
    }

    fun clearBlockedElementsForHost(host: String) {
        viewModelScope.launch {
            repo.clearBlockedElementsForHost(host)
            webViewManager.applyBlockedElementsToTab(_activeTabId.value, emptyList())
        }
    }

    // Password Manager
    fun confirmSavePasswordPrompt() {
        val prompt = _passwordPrompt.value ?: return
        _passwordPrompt.value = null
        saveOrUpdatePassword(prompt.origin, prompt.username, prompt.password, prompt.host, prompt.existingId)
    }

    fun dismissPasswordPrompt() { _passwordPrompt.value = null }

    fun saveOrUpdatePassword(origin: String, username: String, password: String, title: String, existingId: Long = 0L) {
        val normalizedOrigin = CryptoHelper.extractExactHttpsOrigin(origin) ?: run {
            showMessage("Only HTTPS origins can be saved.")
            return
        }
        val host = UrlUtils.extractHost(normalizedOrigin).orEmpty()
        viewModelScope.launch {
            runCatching {
                val enc = CryptoHelper.encryptPassword(password)
                if (existingId > 0L) {
                    repo.updatePasswordEntry(
                        PasswordEntryEntity(
                            id = existingId,
                            origin = normalizedOrigin,
                            host = host,
                            username = username,
                            encryptedPassword = enc.ciphertextBase64,
                            iv = enc.ivBase64,
                            title = title.ifBlank { host },
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                    showMessage("Updated password for $host")
                } else {
                    repo.savePasswordEntry(
                        PasswordEntryEntity(
                            origin = normalizedOrigin,
                            host = host,
                            username = username,
                            encryptedPassword = enc.ciphertextBase64,
                            iv = enc.ivBase64,
                            title = title.ifBlank { host }
                        )
                    )
                    showMessage("Saved encrypted password for $host")
                }
            }.onFailure { showMessage("Encryption failed: ${it.message}") }
        }
    }

    fun updateExistingPassword(entry: PasswordEntryEntity, username: String, newPassword: String, title: String) {
        viewModelScope.launch {
            runCatching {
                val enc = CryptoHelper.encryptPassword(newPassword)
                repo.updatePasswordEntry(
                    entry.copy(
                        username = username,
                        encryptedPassword = enc.ciphertextBase64,
                        iv = enc.ivBase64,
                        title = title.ifBlank { entry.host },
                        updatedAt = System.currentTimeMillis()
                    )
                )
                showMessage("Password updated")
            }.onFailure { showMessage("Encryption failed: ${it.message}") }
        }
    }

    fun autofillPasswordEntry(entry: PasswordEntryEntity) {
        val tab = activeTab.value
        val curOrigin = CryptoHelper.extractExactHttpsOrigin(tab.url)
        if (curOrigin == null || curOrigin != entry.origin) {
            showMessage("Origin mismatch: autofill requires exact HTTPS match.")
            return
        }
        val decrypted = CryptoHelper.decryptPassword(entry.encryptedPassword, entry.iv).getOrNull() ?: run {
            showMessage("Unable to decrypt password.")
            return
        }
        webViewManager.autofillCredentials(tab.id, entry.origin, entry.username, decrypted)
        goBackToBrowser()
        showMessage("Filled login for ${entry.host}")
    }

    // Encrypted Media Vault
    fun setVaultPin(pin: String) {
        val hashed = CryptoHelper.hashPin(pin)
        viewModelScope.launch {
            repo.updateSettings { it.copy(vaultPinHash = hashed.hashBase64, vaultPinSalt = hashed.saltBase64) }
            showMessage("Vault PIN saved")
        }
    }

    fun verifyVaultPin(pin: String): Boolean {
        val s = settings.value
        val ok = CryptoHelper.verifyPin(pin, s.vaultPinHash, s.vaultPinSalt)
        if (ok) _vaultUnlocked.value = true
        return ok
    }

    fun moveDownloadToVault(item: DownloadEntity) {
        val source = File(item.localPath)
        if (!source.exists()) {
            showMessage("Downloaded file is missing.")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val vaultDir = File(app.filesDir, "nova_vault").apply { mkdirs() }
            val dest = File(vaultDir, "v_${System.currentTimeMillis()}_${item.fileName.hashCode()}.enc")
            val enc = CryptoHelper.encryptFileToVault(source, dest)
            enc.onSuccess { iv ->
                repo.addVaultItem(
                    VaultItemEntity(
                        originalFileName = item.fileName,
                        mimeType = item.mimeType,
                        encryptedFilePath = dest.absolutePath,
                        iv = iv,
                        originalSizeBytes = source.length()
                    )
                )
                source.delete()
                repo.deleteDownload(item)
                withContext(Dispatchers.Main) { showMessage("Moved & encrypted in Media Vault") }
            }.onFailure { err ->
                withContext(Dispatchers.Main) { showMessage("Vault encryption failed: ${err.message}") }
            }
        }
    }

    fun importUriIntoVault(uri: Uri, displayName: String, mimeType: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val vaultDir = File(app.filesDir, "nova_vault").apply { mkdirs() }
            val dest = File(vaultDir, "v_${System.currentTimeMillis()}.enc")
            val inp = app.contentResolver.openInputStream(uri)
            if (inp == null) {
                withContext(Dispatchers.Main) { showMessage("Unable to read selected file.") }
                return@launch
            }
            CryptoHelper.encryptStreamToVault(inp, dest).onSuccess { (iv, bytes) ->
                repo.addVaultItem(
                    VaultItemEntity(
                        originalFileName = displayName.ifBlank { "vault_item" },
                        mimeType = mimeType.ifBlank { "application/octet-stream" },
                        encryptedFilePath = dest.absolutePath,
                        iv = iv,
                        originalSizeBytes = bytes
                    )
                )
                withContext(Dispatchers.Main) { showMessage("Encrypted into Media Vault") }
            }.onFailure { err ->
                withContext(Dispatchers.Main) { showMessage("Import failed: ${err.message}") }
            }
        }
    }

    fun exportVaultItemAndShare(item: VaultItemEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val outDir = File(app.cacheDir, "vault_export").apply { mkdirs() }
            val outFile = File(outDir, item.originalFileName)
            CryptoHelper.decryptVaultFileTo(File(item.encryptedFilePath), outFile).onSuccess { plain ->
                withContext(Dispatchers.Main) {
                    shareFile(plain, item.mimeType, "Export decrypted file")
                }
            }.onFailure { err ->
                withContext(Dispatchers.Main) { showMessage("Decrypt failed: ${err.message}") }
            }
        }
    }

    fun openVaultPdf(item: VaultItemEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val outDir = File(app.cacheDir, "vault_export").apply { mkdirs() }
            val outFile = File(outDir, item.originalFileName)
            CryptoHelper.decryptVaultFileTo(File(item.encryptedFilePath), outFile).onSuccess { plain ->
                withContext(Dispatchers.Main) {
                    openPdfFile(plain, item.originalFileName)
                }
            }.onFailure { err ->
                withContext(Dispatchers.Main) { showMessage("Unable to open PDF: ${err.message}") }
            }
        }
    }

    fun deleteVaultItem(item: VaultItemEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { File(item.encryptedFilePath).delete() }
            repo.deleteVaultItem(item)
            withContext(Dispatchers.Main) { showMessage("Removed from Media Vault") }
        }
    }

    // Video Speed & Skip
    fun setActiveVideoSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 3.0f)
        val tabId = _activeTabId.value
        updateTab(tabId) { it.copy(videoSpeed = clamped) }
        webViewManager.setVideoSpeed(tabId, clamped)
    }

    fun skipActiveMedia(deltaSeconds: Int) {
        webViewManager.skipMediaSeconds(_activeTabId.value, deltaSeconds)
    }

    // Auto Scroll
    fun toggleAutoScroll() {
        if (_autoScrollActive.value) {
            stopAutoScroll()
        } else {
            if (activeTab.value.url == NOVA_HOME_URL) {
                showMessage("Open a website first to use auto scroll.")
                return
            }
            _autoScrollActive.value = true
            autoScrollJob?.cancel()
            autoScrollJob = viewModelScope.launch {
                while (_autoScrollActive.value) {
                    val speed = settings.value.autoScrollSpeed.coerceIn(0.5f, 8.0f)
                    val px = (speed * 6f).toInt().coerceAtLeast(2)
                    webViewManager.scrollByPixels(_activeTabId.value, px)
                    delay(32L)
                }
            }
        }
    }

    fun stopAutoScroll() {
        _autoScrollActive.value = false
        autoScrollJob?.cancel()
        autoScrollJob = null
    }

    // ML Kit On-Device Translation
    fun translateCurrentPage(targetLangCode: String = settings.value.preferredTranslateTarget) {
        val tab = activeTab.value
        val wv = webViewManager.getWebView(tab.id)
        if (tab.url == NOVA_HOME_URL || wv == null) {
            showMessage("Open a web page first to translate.")
            return
        }
        _translationBannerVisible.value = true
        _translationState.value = TranslationState(isTranslating = true, targetLang = targetLangCode, statusText = "Preparing translation...")
        viewModelScope.launch {
            PageTranslator.translateWebViewPage(wv, targetLangCode) { status ->
                _translationState.update { it.copy(statusText = status) }
            }.onSuccess { res ->
                updateTab(tab.id) { it.copy(isTranslated = res.translatedCount > 0) }
                _translationState.value = TranslationState(
                    isTranslating = false,
                    isTranslated = res.translatedCount > 0,
                    sourceLang = res.detectedLanguage,
                    targetLang = targetLangCode,
                    statusText = if (res.translatedCount == 0) "Already in $targetLangCode"
                    else "Translated ${res.translatedCount} sections (${res.detectedLanguage.uppercase()} → ${targetLangCode.uppercase()})"
                )
            }.onFailure { err ->
                _translationState.value = TranslationState(
                    isTranslating = false,
                    isTranslated = false,
                    targetLang = targetLangCode,
                    error = "Translation error: ${err.message}"
                )
            }
        }
    }

    fun restoreOriginalPageTranslation() {
        val tab = activeTab.value
        webViewManager.getWebView(tab.id)?.let { PageTranslator.restoreOriginalPage(it) }
        updateTab(tab.id) { it.copy(isTranslated = false) }
        _translationState.value = TranslationState(targetLang = settings.value.preferredTranslateTarget)
        _translationBannerVisible.value = false
    }

    fun dismissTranslationBanner() { _translationBannerVisible.value = false }

    // PDF Viewer
    fun openPdfFile(file: File, title: String = file.name) {
        _pdfViewerState.value = PdfViewerState(title = title, filePath = file.absolutePath)
        _currentScreen.value = BrowserScreen.PDF_VIEWER
    }

    fun openPdfUri(uri: Uri, title: String = "PDF Document") {
        _pdfViewerState.value = PdfViewerState(title = title, contentUri = uri.toString())
        _currentScreen.value = BrowserScreen.PDF_VIEWER
    }

    // Toolbar & Gestures
    fun saveCustomToolbar(actions: List<ToolbarAction>) {
        if (actions.isEmpty()) return
        viewModelScope.launch {
            repo.updateSettings { it.copy(customToolbarButtons = actions.joinToString(",") { a -> a.name }) }
        }
    }

    fun executeToolbarAction(action: ToolbarAction) {
        when (action) {
            ToolbarAction.BACK -> goBack()
            ToolbarAction.FORWARD -> goForward()
            ToolbarAction.HOME -> loadUrlInActiveTab(NOVA_HOME_URL)
            ToolbarAction.RELOAD -> reloadOrStop()
            ToolbarAction.TABS -> { captureCurrentPreview(); navigateTo(BrowserScreen.TABS) }
            ToolbarAction.BOOKMARKS -> navigateTo(BrowserScreen.BOOKMARKS)
            ToolbarAction.TRANSLATE -> translateCurrentPage()
            ToolbarAction.SPLIT_SCREEN -> navigateTo(BrowserScreen.SPLIT_SCREEN)
            ToolbarAction.AUTO_SCROLL -> toggleAutoScroll()
            ToolbarAction.DOWNLOADS -> navigateTo(BrowserScreen.DOWNLOADS)
            ToolbarAction.MEDIA -> openPageTools(true)
            ToolbarAction.SHARE -> shareText(activeTab.value.url)
            ToolbarAction.PAGE_TOOLS -> openPageTools(true)
            ToolbarAction.NIGHT_FILTER -> viewModelScope.launch {
                repo.updateSettings { it.copy(blueLightFilterEnabled = !it.blueLightFilterEnabled) }
            }
            ToolbarAction.PANIC -> showPanicDialog(true)
        }
    }

    fun executeGestureAction(action: GestureShortcutAction) {
        when (action) {
            GestureShortcutAction.NONE -> Unit
            GestureShortcutAction.GO_BACK -> goBack()
            GestureShortcutAction.GO_FORWARD -> goForward()
            GestureShortcutAction.NEW_TAB -> openNewTab(isIncognito = false)
            GestureShortcutAction.CLOSE_TAB -> closeTab(_activeTabId.value)
            GestureShortcutAction.RELOAD -> reloadOrStop()
            GestureShortcutAction.OPEN_HOME -> loadUrlInActiveTab(NOVA_HOME_URL)
            GestureShortcutAction.TOGGLE_AUTO_SCROLL -> toggleAutoScroll()
            GestureShortcutAction.TRANSLATE_PAGE -> translateCurrentPage()
            GestureShortcutAction.OPEN_TABS -> { captureCurrentPreview(); navigateTo(BrowserScreen.TABS) }
            GestureShortcutAction.OPEN_BOOKMARKS -> navigateTo(BrowserScreen.BOOKMARKS)
            GestureShortcutAction.PANIC -> showPanicDialog(true)
        }
    }

    /**
     * Panic Button:
     * Closes ALL tabs, stops audio/scroll, and clears browsing data
     * (history, cookies, cache, storage, site permissions, data usage).
     * STRICTLY PRESERVES bookmarks, saved passwords, and media vault.
     */
    fun performPanicWipe() {
        _panicDialogVisible.value = false
        stopAutoScroll()
        setElementPickerMode(false)
        MediaPlaybackService.stop(app)
        webViewManager.clearAllBrowsingData()
        webViewManager.destroyAll()
        val fresh = BrowserTab()
        _tabs.value = listOf(fresh)
        _activeTabId.value = fresh.id
        _currentScreen.value = BrowserScreen.BROWSER
        _detectedMedia.value = emptyList()
        _passwordsUnlocked.value = false
        _vaultUnlocked.value = false
        _privateBookmarksUnlocked.value = false
        allowedHttpHostsOnce.clear()
        viewModelScope.launch {
            repo.panicClearBrowsingData()
            showMessage("Panic wipe complete. Bookmarks, passwords, and vault were kept safe.")
        }
    }

    /**
     * RAM Saver: frees inactive non-audio WebViews when timed out, above the live-tab cap,
     * or when Android signals memory pressure via onTrimMemory.
     */
    fun trimInactiveTabs(aggressive: Boolean = false) {
        val s = settings.value
        if (!aggressive && !s.ramSaverEnabled) return
        val activeId = _activeTabId.value
        val now = System.currentTimeMillis()
        val cutoff = now - (s.ramSaverTimeoutMinutes.coerceAtLeast(1) * 60_000L)
        val liveIds = webViewManager.liveTabIds()
        val candidates = _tabs.value
            .filter { tab ->
                tab.id != activeId &&
                    !tab.isSleeping &&
                    !tab.isPlayingAudio &&
                    tab.url != NOVA_HOME_URL &&
                    liveIds.contains(tab.id)
            }
            .sortedBy { it.lastActiveAt }

        val maxBackgroundLive = if (aggressive) 0 else 3
        val overflowCount = (candidates.size - maxBackgroundLive).coerceAtLeast(0)

        candidates.forEachIndexed { idx, tab ->
            if (aggressive || idx < overflowCount || tab.lastActiveAt < cutoff) {
                val preview = webViewManager.capturePreview(tab.id) ?: tab.preview
                webViewManager.sleepTab(tab.id, tab.isIncognito)
                updateTab(tab.id) { it.copy(isSleeping = true, preview = preview) }
            }
        }
    }

    /**
     * Auto-locks all sensitive screens when Nova Browser moves to the background.
     */
    fun lockSensitiveScreens() {
        _passwordsUnlocked.value = false
        _vaultUnlocked.value = false
        _privateBookmarksUnlocked.value = false
        if (settings.value.appLockEnabled) {
            _appUnlocked.value = false
        }
    }

    override fun onCleared() {
        tts?.shutdown()
        stopAutoScroll()
        MediaPlaybackService.stop(app)
        webViewManager.destroyAll()
        proxyManager.localProxyServer.stop()
        super.onCleared()
    }
}
