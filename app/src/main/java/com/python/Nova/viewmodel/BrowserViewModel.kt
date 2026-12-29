package com.python.Nova.viewmodel

import android.app.Application
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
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
import com.python.Nova.download.DownloadStorageHelper
import com.python.Nova.download.FastDownloadService
import com.python.Nova.download.WebpageDownloadState
import com.python.Nova.download.WebpageDownloader
import com.python.Nova.download.WebpageFormat
import com.python.Nova.editor.NovaEditorConstants
import com.python.Nova.media.MediaPlaybackService
import org.json.JSONObject
import com.python.Nova.notification.NovaNotificationHelper
import com.python.Nova.model.BrowserScreen
import com.python.Nova.model.BrowserTab
import com.python.Nova.model.ConnectionHealth
import com.python.Nova.model.DetectedMediaItem
import com.python.Nova.model.DnsMode
import com.python.Nova.model.ElementBlockEvent
import com.python.Nova.model.FeedDiscoveryResult
import com.python.Nova.model.GestureShortcutAction
import com.python.Nova.model.HealthStatus
import com.python.Nova.model.HomeWidgetType
import com.python.Nova.model.HttpWarningState
import com.python.Nova.model.NOVA_HOME_URL
import com.python.Nova.model.NovaSettings
import com.python.Nova.model.PasswordPromptState
import com.python.Nova.model.PdfViewerState
import com.python.Nova.model.ProxyProtocol
import com.python.Nova.model.ProxyStatus
import com.python.Nova.model.ReaderContent
import com.python.Nova.model.RssArticle
import com.python.Nova.model.RssConnectionState
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.python.Nova.data.prefs.SiteSettingsStore
import com.python.Nova.model.PendingOsPermissionRequest
import com.python.Nova.model.PermDefault
import com.python.Nova.model.SiteContentType
import com.python.Nova.model.SiteDataStoreEntry
import com.python.Nova.model.SitePermType
import com.python.Nova.model.SitePermissionPrompt
import com.python.Nova.model.SiteRuleValue
import com.python.Nova.model.SiteSettingsState
import com.python.Nova.model.SslErrorDialogState
import androidx.webkit.WebViewFeature
import com.python.Nova.model.ToolbarAction
import com.python.Nova.model.TorBridgeMode
import com.python.Nova.model.TorConnectionPhase
import com.python.Nova.model.TorStatus
import com.python.Nova.model.TranslationState
import com.python.Nova.model.BlockerLevel
import com.python.Nova.model.FlightRadarState
import com.python.Nova.model.IssPoint
import com.python.Nova.model.IssRadarState
import com.python.Nova.model.StocksState
import com.python.Nova.model.UserAgentPreset
import com.python.Nova.model.VpnStatus
import com.python.Nova.model.WeatherState
import com.python.Nova.network.FaviconCache
import com.python.Nova.network.HomeContentClient
import com.python.Nova.network.NovaVpnService
import com.python.Nova.network.WidgetsDataClient
import com.python.Nova.permissions.AppPermissionHelper
import com.python.Nova.model.AppLanguage
import com.python.Nova.model.AppPermissionItemState
import com.python.Nova.model.AppPermissionKind
import com.python.Nova.model.PermissionRationaleRequest
import com.python.Nova.model.WebAppEntry
import com.python.Nova.model.WebAppFileInfo
import com.python.Nova.logging.DevLogger
import com.python.Nova.security.CryptoHelper
import com.python.Nova.webapps.WebAppManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

class BrowserViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as NovaApplication
    val repo = app.repository
    val adBlocker = app.adBlocker
    val proxyManager = app.proxyManager
    val webViewManager = WebViewManager(application, adBlocker)
    val siteSettingsStore = SiteSettingsStore(application)
    val webAppManager = WebAppManager(application)
    val permissionHelper = AppPermissionHelper(application)

    val savedWebApps: StateFlow<List<WebAppEntry>> = webAppManager.apps

    val settings: StateFlow<NovaSettings> = repo.settings.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        NovaSettings()
    )

    val siteSettingsState: StateFlow<SiteSettingsState> = siteSettingsStore.stateFlow.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        SiteSettingsState()
    )

    val publicBookmarks: StateFlow<List<BookmarkEntity>> = repo.publicBookmarks.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val privateBookmarks: StateFlow<List<BookmarkEntity>> = repo.privateBookmarks.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val publicFolders: StateFlow<List<BookmarkFolderEntity>> = repo.publicFolders.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val privateFolders: StateFlow<List<BookmarkFolderEntity>> = repo.privateFolders.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private val historyLimit = MutableStateFlow(100)
    @OptIn(ExperimentalCoroutinesApi::class)
    val history: StateFlow<List<HistoryEntity>> = historyLimit
        .flatMapLatest { limit -> repo.observeHistoryPaged(limit) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val historyTotalCount: StateFlow<Int> = repo.historyCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    fun loadMoreHistory() {
        historyLimit.update { (it + 100).coerceAtMost(2000) }
    }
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

    private val torManager = app.torManager
    val torStatus: StateFlow<TorStatus> = torManager.status
    val proxyStatus: StateFlow<ProxyStatus> = proxyManager.status
    val vpnStatus: StateFlow<VpnStatus> = NovaVpnService.vpnStatus
    val downloadSpeeds: StateFlow<Map<Long, Long>> = FastDownloadService.speedBytesPerSec

    val torProxyOverrideSupported: Boolean
        get() = runCatching { WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE) }.getOrDefault(false)

    private val _tabs = MutableStateFlow<List<BrowserTab>>(emptyList())
    val tabs: StateFlow<List<BrowserTab>> = _tabs.asStateFlow()

    private val _activeTabId = MutableStateFlow("")
    val activeTabId: StateFlow<String> = _activeTabId.asStateFlow()

    val activeTab: StateFlow<BrowserTab> = combine(_tabs, _activeTabId) { list, id ->
        list.firstOrNull { it.id == id } ?: list.firstOrNull() ?: BrowserTab(id = "", url = NOVA_HOME_URL, title = "New Tab")
    }.stateIn(viewModelScope, SharingStarted.Eagerly, BrowserTab(id = "", url = NOVA_HOME_URL, title = "New Tab"))

    private val _currentScreen = MutableStateFlow(BrowserScreen.BROWSER)
    val currentScreen: StateFlow<BrowserScreen> = _currentScreen.asStateFlow()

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

    private val _rssStatuses = MutableStateFlow<Map<Long, RssConnectionState>>(emptyMap())
    val rssStatuses: StateFlow<Map<Long, RssConnectionState>> = _rssStatuses.asStateFlow()

    private val _dnsHealth = MutableStateFlow(ConnectionHealth(HealthStatus.OFF, "Off"))
    val dnsHealth: StateFlow<ConnectionHealth> = _dnsHealth.asStateFlow()

    private val _proxyHealth = MutableStateFlow(ConnectionHealth(HealthStatus.OFF, "Off"))
    val proxyHealth: StateFlow<ConnectionHealth> = _proxyHealth.asStateFlow()

    private val _flightRadarState = MutableStateFlow(FlightRadarState())
    val flightRadarState: StateFlow<FlightRadarState> = _flightRadarState.asStateFlow()

    private val _indiaStocksState = MutableStateFlow(StocksState())
    val indiaStocksState: StateFlow<StocksState> = _indiaStocksState.asStateFlow()

    private val _usStocksState = MutableStateFlow(StocksState())
    val usStocksState: StateFlow<StocksState> = _usStocksState.asStateFlow()

    private val _issRadarState = MutableStateFlow(IssRadarState())
    val issRadarState: StateFlow<IssRadarState> = _issRadarState.asStateFlow()
    private var lastIssTrackFetchMs: Long = 0L
    private var issPollInFlight: Boolean = false

    private val _isOnline = MutableStateFlow(false)
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _snackbar = MutableStateFlow<String?>(null)
    val snackbar: StateFlow<String?> = _snackbar.asStateFlow()

    private val _sslErrorDialog = MutableStateFlow<SslErrorDialogState?>(null)
    val sslErrorDialog: StateFlow<SslErrorDialogState?> = _sslErrorDialog.asStateFlow()

    private val _permissionPrompt = MutableStateFlow<SitePermissionPrompt?>(null)
    val permissionPrompt: StateFlow<SitePermissionPrompt?> = _permissionPrompt.asStateFlow()

    private val _pendingOsPermission = MutableStateFlow<PendingOsPermissionRequest?>(null)
    val pendingOsPermission: StateFlow<PendingOsPermissionRequest?> = _pendingOsPermission.asStateFlow()

    private val _rationaleRequest = MutableStateFlow<PermissionRationaleRequest?>(null)
    val rationaleRequest: StateFlow<PermissionRationaleRequest?> = _rationaleRequest.asStateFlow()

    private val _appPermissionStates = MutableStateFlow<List<AppPermissionItemState>>(emptyList())
    val appPermissionStates: StateFlow<List<AppPermissionItemState>> = _appPermissionStates.asStateFlow()

    private val _pendingWebAppDraft = MutableStateFlow<WebAppEntry?>(null)
    val pendingWebAppDraft: StateFlow<WebAppEntry?> = _pendingWebAppDraft.asStateFlow()

    private val _siteDataStoreEntries = MutableStateFlow<List<SiteDataStoreEntry>>(emptyList())
    val siteDataStoreEntries: StateFlow<List<SiteDataStoreEntry>> = _siteDataStoreEntries.asStateFlow()

    private val _siteDataStoreLoading = MutableStateFlow(false)
    val siteDataStoreLoading: StateFlow<Boolean> = _siteDataStoreLoading.asStateFlow()

    // In-memory only decisions for Incognito tabs (NEVER written to disk)
    private val incognitoSessionPermDecisions = ConcurrentHashMap<String, SiteRuleValue>()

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

    data class NetworkConflictPrompt(
        val title: String,
        val message: String,
        val onConfirm: () -> Unit
    )

    private val _networkConflictPrompt = MutableStateFlow<NetworkConflictPrompt?>(null)
    val networkConflictPrompt: StateFlow<NetworkConflictPrompt?> = _networkConflictPrompt.asStateFlow()

    private val _hideKeyboardEvent = MutableStateFlow(0)
    val hideKeyboardEvent: StateFlow<Int> = _hideKeyboardEvent.asStateFlow()

    fun requestHideKeyboard() {
        _hideKeyboardEvent.update { it + 1 }
    }

    private var torAutoConnectChecked = false
    private val firstFrameBootstrapped = AtomicBoolean(false)
    private val _appForeground = MutableStateFlow(true)

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _qrGeneratorContent = MutableStateFlow("")
    val qrGeneratorContent: StateFlow<String> = _qrGeneratorContent.asStateFlow()

    private val _pendingFileCallback = MutableStateFlow<ValueCallback<Array<Uri>>?>(null)
    val pendingFileCallback: StateFlow<ValueCallback<Array<Uri>>?> = _pendingFileCallback.asStateFlow()

    data class EditorOpenFileRequest(val tabId: String)
    data class EditorSaveAsRequest(
        val tabId: String,
        val fileName: String,
        val mimeType: String,
        val content: String
    )
    private val _editorOpenFileRequest = MutableStateFlow<EditorOpenFileRequest?>(null)
    val editorOpenFileRequest: StateFlow<EditorOpenFileRequest?> = _editorOpenFileRequest.asStateFlow()
    private val _editorSaveAsRequest = MutableStateFlow<EditorSaveAsRequest?>(null)
    val editorSaveAsRequest: StateFlow<EditorSaveAsRequest?> = _editorSaveAsRequest.asStateFlow()
    private val editorUnsavedTabs = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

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
    private val pendingBlockedDelta = AtomicLong(0L)
    private val pendingTrackerDelta = AtomicLong(0L)
    private val pendingBlockedByTab = ConcurrentHashMap<String, AtomicInteger>()
    private val lastProgressByTab = ConcurrentHashMap<String, Int>()
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var ttsInitializing = false
    private var pendingTtsSpeakText: String? = null
    private var dnsTestJob: Job? = null
    private var proxyTestJob: Job? = null
    private val connectivityManager =
        application.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private fun checkIsOnline(): Boolean {
        val cm = connectivityManager ?: return false
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _isOnline.value = true
            val s = settings.value
            if (s.dnsMode != DnsMode.OFF) runDnsConnectionTest(s)
            if (s.proxyProtocol != ProxyProtocol.OFF) runProxyConnectionTest(s)
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            _isOnline.value = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }

        override fun onLost(network: Network) {
            val stillConnected = checkIsOnline()
            _isOnline.value = stillConnected
            if (!stillConnected) {
                val s = settings.value
                if (s.dnsMode != DnsMode.OFF) {
                    _dnsHealth.value = ConnectionHealth(HealthStatus.FAILED, "Network disconnected")
                }
                if (s.proxyProtocol != ProxyProtocol.OFF) {
                    _proxyHealth.value = ConnectionHealth(HealthStatus.FAILED, "Network disconnected")
                }
            }
        }
    }

    init {
        _isOnline.value = checkIsOnline()
        webViewManager.webAppInterceptor = { req, pageHost ->
            webAppManager.interceptRequest(req, pageHost)
        }
        webViewManager.onEditorMessage = { tabId, rawJson, reply ->
            handleEditorBridgeMessage(tabId, rawJson, reply)
        }
        viewModelScope.launch {
            webAppManager.initAndCleanup()
        }
        // Defer DB seeding, migrations, Tor auto-connect, warm WebView creation, and home/widget network fetches until after first frame.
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
            siteSettingsState.collect { ss ->
                webViewManager.updateSiteSettings(ss)
            }
        }
        viewModelScope.launch {
            repo.blockedElements.collect { list ->
                cachedBlockedElements = list.groupBy { it.host.lowercase() }
            }
        }
        viewModelScope.launch {
            FastDownloadService.warnings.collect { warning ->
                showMessage(warning)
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
                        webViewManager.setTabAudioPlaying(targetId, false)
                        updateTab(targetId) { it.copy(isPlayingAudio = false) }
                    }
                }
            }
        }
        // RAM Saver periodic loop: sleeps inactive tabs EXCEPT tabs playing audio, and flushes batched ad-block counts.
        viewModelScope.launch {
            while (true) {
                delay(30_000L)
                trimInactiveTabs(aggressive = false)
                val delta = pendingBlockedDelta.getAndSet(0L)
                if (delta > 0L) {
                    runCatching { repo.incrementBlockedAds(delta) }
                }
                val tDelta = pendingTrackerDelta.getAndSet(0L)
                if (tDelta > 0L) {
                    runCatching { repo.incrementBlockedTrackers(tDelta) }
                }
            }
        }
        viewModelScope.launch {
            var lastNetKey = ""
            var lastWebKey = ""
            var lastCookieHide: Boolean? = null
            settings.collect { s ->
                // Tor auto-connect is deferred to onFirstFrameRendered() so startup renders immediately.
                val netKey = "${s.torEnabled}|${s.dnsMode}|${s.customDohUrl}|${s.proxyProtocol}|${s.proxyHost}|${s.proxyPort}|${s.proxyUsername}|${s.proxyPassword}"
                if (netKey != lastNetKey) {
                    lastNetKey = netKey
                    runCatching {
                        proxyManager.applySettings(s) { err ->
                            if (err != null) {
                                showMessage(err)
                                if (s.dnsMode != DnsMode.OFF) {
                                    _dnsHealth.value = ConnectionHealth(HealthStatus.FAILED, err)
                                }
                                if (s.proxyProtocol != ProxyProtocol.OFF) {
                                    _proxyHealth.value = ConnectionHealth(HealthStatus.FAILED, err)
                                }
                            }
                        }
                    }.onFailure { err ->
                        val msg = "Proxy error: ${err.message ?: "failed to apply"}"
                        showMessage(msg)
                        if (s.proxyProtocol != ProxyProtocol.OFF) {
                            _proxyHealth.value = ConnectionHealth(HealthStatus.FAILED, msg)
                        }
                    }
                    if (s.dnsMode == DnsMode.OFF) {
                        _dnsHealth.value = ConnectionHealth(HealthStatus.OFF, "Off")
                    } else {
                        runDnsConnectionTest(s)
                    }
                    if (s.proxyProtocol == ProxyProtocol.OFF) {
                        _proxyHealth.value = ConnectionHealth(HealthStatus.OFF, "Off")
                        _proxyTestResult.value = null
                    } else {
                        runProxyConnectionTest(s)
                    }
                }
                adBlocker.updateConfig(
                    masterEnabled = s.adBlockEnabled,
                    blockAdsEnabled = s.blockAdsEnabled,
                    blockTrackersEnabled = s.blockTrackersEnabled,
                    blockerLevel = s.blockerLevel,
                    customBlockListRaw = s.customBlockHosts,
                    customAllowListRaw = s.customAllowHosts
                )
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
        // TextToSpeech is initialized lazily on first toggleReadAloud() call to keep cold start fast.
        runCatching { connectivityManager?.registerDefaultNetworkCallback(networkCallback) }
        viewModelScope.launch {
            proxyManager.localProxyServer.status.collect { st ->
                val err = st.lastError
                if (!err.isNullOrBlank()) {
                    val s = settings.value
                    if (s.proxyProtocol != ProxyProtocol.OFF && err.contains("proxy", ignoreCase = true) ||
                        s.proxyProtocol != ProxyProtocol.OFF && err.contains("SOCKS", ignoreCase = true)
                    ) {
                        _proxyHealth.value = ConnectionHealth(HealthStatus.FAILED, err)
                    }
                    if (s.dnsMode != DnsMode.OFF && err.contains("DoH", ignoreCase = true)) {
                        _dnsHealth.value = ConnectionHealth(HealthStatus.FAILED, err)
                    }
                }
            }
        }
    }

    val webViewCallbacks = WebViewManager.Callbacks(
        onPageStarted = { tabId, url ->
            pendingBlockedByTab.remove(tabId)
            lastProgressByTab[tabId] = 10
            updateTab(tabId) {
                it.copy(url = url, isLoading = true, progress = 10, networkError = null, rendererCrashed = false, blockedCount = 0)
            }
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
            val trackerDelta = pendingTrackerDelta.getAndSet(0L)
            if (trackerDelta > 0L) {
                viewModelScope.launch(Dispatchers.IO) {
                    runCatching { repo.incrementBlockedTrackers(trackerDelta) }
                }
            }
            if (tab != null && !tab.isIncognito && !settings.value.torEnabled && UrlUtils.isSafeNavigableUrl(url) && url != NOVA_HOME_URL) {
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
            // Pure in-memory atomic increment only (zero disk, DB, logging, coroutine launch, or UI update on IO thread).
            pendingBlockedByTab.computeIfAbsent(tabId) { AtomicInteger(0) }.incrementAndGet()
            pendingBlockedDelta.incrementAndGet()
        },
        onTrackerBlocked = { tabId ->
            pendingBlockedByTab.computeIfAbsent(tabId) { AtomicInteger(0) }.incrementAndGet()
            pendingTrackerDelta.incrementAndGet()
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
            handleExternalAppRequest(_activeTabId.value, UrlUtils.extractHost(activeTab.value.url).orEmpty(), url, null)
        },
        onAdultSiteBlocked = { _, host ->
            showMessage("Blocked by 18+ filter: $host")
        },
        onJsPermissionAsk = { tabId, host, permType ->
            handleJsPermissionAsk(tabId, host, permType)
        },
        onExternalAppRequest = { tabId, pageHost, url, fallbackUrl ->
            handleExternalAppRequest(tabId, pageHost, url, fallbackUrl)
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
            webViewManager.setTabAudioPlaying(tabId, playing)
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
        requestHideKeyboard()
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
        if (show) {
            requestHideKeyboard()
            webViewManager.scanPageMedia(_activeTabId.value)
        }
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
        requestHideKeyboard()
        val resolved = UrlUtils.resolveInput(rawInput, settings.value.searchEngine)
        loadUrlInActiveTab(resolved)
        _suggestions.value = emptyList()
    }

    fun loadUrlInActiveTab(url: String) {
        val safeUrl = if (url == NOVA_HOME_URL) NOVA_HOME_URL else UrlUtils.resolveInput(url, settings.value.searchEngine)
        // Zero tabs + going home keeps zero tabs without creating one automatically.
        if (safeUrl == NOVA_HOME_URL && (_tabs.value.isEmpty() || _activeTabId.value.isBlank())) {
            _currentScreen.value = BrowserScreen.BROWSER
            return
        }
        // HTTPS-Only Mode guard for typed/clicked HTTP URLs
        if (safeUrl.startsWith("http://", ignoreCase = true) && settings.value.httpsOnlyMode) {
            val host = UrlUtils.extractHost(safeUrl).orEmpty()
            if (host.isNotBlank() && host != "127.0.0.1" && host != "localhost" && !allowedHttpHostsOnce.contains(host)) {
                _httpWarning.value = HttpWarningState(_activeTabId.value, safeUrl, host)
                return
            }
        }
        // Zero tabs + user searches or opens a link/shortcut => create a tab explicitly now.
        if (_tabs.value.isEmpty() || _activeTabId.value.isBlank()) {
            openNewTab(safeUrl, isIncognito = false)
            return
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
                webViewManager.setTabDesktopMode(tabId, tab.isDesktopMode)
                val wv = webViewManager.getOrCreate(tabId, tab.isIncognito, settings.value, webViewCallbacks)
                val ua = resolveUserAgentString(safeUrl, tab.isDesktopMode)
                val status = effectiveDesktopStatus(tab.copy(url = safeUrl))
                webViewManager.applyUserAgentAndViewport(wv, ua, status.isActive, tab.textZoom)
                wv.loadUrl(safeUrl)
            }.onFailure { err ->
                updateTab(tabId) { it.copy(isLoading = false, networkError = err.message ?: "Unable to load page") }
            }
        } else {
            webViewManager.updateTrackedPageUrl(tabId, null)
        }
        _currentScreen.value = BrowserScreen.BROWSER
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
        requestHideKeyboard()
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
        if (isIncognito && !webViewManager.isMultiProfileSupported) {
            showMessage("Isolated WebView Profiles aren't supported on this device's System WebView. History won't be saved, and cookies/cache clear when closed.")
        }
        if (url != NOVA_HOME_URL) {
            val wv = webViewManager.getOrCreate(tab.id, isIncognito, settings.value, webViewCallbacks)
            wv.loadUrl(url)
        }
        webViewManager.setActiveTab(tab.id, settings.value.backgroundAudioEnabled)
        scheduleSaveSession()
    }

    fun selectTab(tabId: String) {
        requestHideKeyboard()
        captureCurrentPreview()
        val target = _tabs.value.firstOrNull { it.id == tabId } ?: return
        _activeTabId.value = tabId
        _currentScreen.value = BrowserScreen.BROWSER
        _detectedMedia.value = emptyList()
        updateTab(tabId) { it.copy(lastActiveAt = System.currentTimeMillis(), isSleeping = false) }
        // If tab was sleeping (RAM saver), restore its WebView transparently on tap
        if (target.isSleeping && target.url != NOVA_HOME_URL) {
            val wv = webViewManager.getOrCreate(tabId, target.isIncognito, settings.value, webViewCallbacks)
            wv.settings.textZoom = target.textZoom
            wv.loadUrl(target.url)
            showMessage("Restored sleeping tab")
        }
        webViewManager.setActiveTab(tabId, settings.value.backgroundAudioEnabled)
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
            _tabs.value = emptyList()
            _activeTabId.value = ""
        } else {
            _tabs.value = remaining
            if (_activeTabId.value == tabId) {
                _activeTabId.value = remaining.last().id
            }
            webViewManager.setActiveTab(_activeTabId.value, settings.value.backgroundAudioEnabled)
        }
        scheduleSaveSession()
    }

    fun closeAllIncognitoTabs() {
        val incognitoIds = _tabs.value.filter { it.isIncognito }.map { it.id }
        incognitoIds.forEach { webViewManager.destroyTab(it, isIncognito = true) }
        val remaining = _tabs.value.filterNot { it.isIncognito }
        if (remaining.isEmpty()) {
            _tabs.value = emptyList()
            _activeTabId.value = ""
        } else {
            _tabs.value = remaining
            if (_activeTabId.value in incognitoIds) {
                _activeTabId.value = remaining.last().id
            }
            webViewManager.setActiveTab(_activeTabId.value, settings.value.backgroundAudioEnabled)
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
        requestHideKeyboard()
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

    data class DesktopModeStatus(
        val isActive: Boolean,
        val tabToggleOn: Boolean,
        val sourceLabel: String? = null
    )

    fun effectiveDesktopStatus(tab: BrowserTab): DesktopModeStatus {
        val host = UrlUtils.extractHost(tab.url)
        val siteRule = host?.let { cachedSiteUas[it] }
        if (siteRule != null) {
            val isSiteUaDesktop = webViewManager.isDesktopLikeUa(siteRule.userAgentString)
            return DesktopModeStatus(
                isActive = isSiteUaDesktop || tab.isDesktopMode,
                tabToggleOn = tab.isDesktopMode,
                sourceLabel = if (isSiteUaDesktop) "Custom UA" else if (tab.isDesktopMode) "ON" else null
            )
        }
        val ss = siteSettingsState.value
        val siteDesktopOverride = if (!host.isNullOrBlank()) ss.getSiteContentOverride(host, SiteContentType.DESKTOP_SITE) else null
        if (siteDesktopOverride == true) {
            return DesktopModeStatus(isActive = true, tabToggleOn = tab.isDesktopMode, sourceLabel = "Site")
        }
        if (tab.isDesktopMode) {
            return DesktopModeStatus(isActive = true, tabToggleOn = true, sourceLabel = "ON")
        }
        val globalDesktop = if (siteDesktopOverride == null) ss.getContentDefault(SiteContentType.DESKTOP_SITE) else false
        if (globalDesktop) {
            return DesktopModeStatus(isActive = true, tabToggleOn = false, sourceLabel = "Default")
        }
        val globalUa = resolveUserAgentString(tab.url, false)
        if (webViewManager.isDesktopLikeUa(globalUa)) {
            return DesktopModeStatus(isActive = true, tabToggleOn = false, sourceLabel = "Custom UA")
        }
        return DesktopModeStatus(isActive = false, tabToggleOn = false, sourceLabel = null)
    }

    fun toggleDesktopMode() {
        val tab = activeTab.value
        val next = !tab.isDesktopMode
        val targetDesktopUrl = if (next) UrlUtils.toDesktopUrl(tab.url) else null
        val updatedUrl = targetDesktopUrl ?: tab.url
        updateTab(tab.id) {
            it.copy(
                isDesktopMode = next,
                url = updatedUrl,
                title = if (targetDesktopUrl != null) UrlUtils.displayHost(updatedUrl) else it.title
            )
        }
        val ua = resolveUserAgentString(updatedUrl, next)
        val status = effectiveDesktopStatus(tab.copy(isDesktopMode = next, url = updatedUrl))
        webViewManager.updateUserAgentAndReload(
            tabId = tab.id,
            userAgent = ua,
            isDesktop = next,
            textZoom = tab.textZoom,
            effectiveDesktop = status.isActive,
            navigateToUrl = targetDesktopUrl
        )
        val message = when {
            next && targetDesktopUrl != null -> "Desktop mode enabled (switched to desktop address)"
            next -> "Desktop mode enabled for this tab"
            status.isActive && status.sourceLabel == "Site" -> "Tab switch off • Per-site Desktop setting is still active"
            status.isActive && status.sourceLabel == "Custom UA" -> "Tab switch off • Custom desktop user agent is still active"
            else -> "Mobile mode enabled"
        }
        showMessage(message)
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
        val ss = siteSettingsState.value
        val desktopOverride = if (!host.isNullOrBlank()) ss.getSiteContentOverride(host, SiteContentType.DESKTOP_SITE) else null
        val wantDesktop = isDesktop || (desktopOverride ?: ss.getContentDefault(SiteContentType.DESKTOP_SITE))
        if (wantDesktop) return UserAgentPreset.DESKTOP_CHROME.userAgent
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

    /**
     * Runs once after the first home screen frame renders so startup is never blocked by disk,
     * WebView creation, Tor bootstrapping, or widget network calls.
     */
    fun onFirstFrameRendered() {
        if (!firstFrameBootstrapped.compareAndSet(false, true)) return
        webViewManager.precreateWarmWebView()
        viewModelScope.launch {
            repo.ensureDefaultsSeeded()
            siteSettingsStore.migrateMobileDefaultIfNeeded()
            val s = repo.settings.first()
            if (!torAutoConnectChecked) {
                torAutoConnectChecked = true
                if (s.torEnabled && s.torAutoConnect) {
                    if (torProxyOverrideSupported) {
                        torManager.startTor(s)
                    } else {
                        repo.updateSettings { it.copy(torEnabled = false) }
                        showMessage("Tor requires WebView PROXY_OVERRIDE, which is unsupported on this device.")
                    }
                }
            }
            if (!s.performanceMode) {
                refreshHomeContent(forceRefresh = false)
                refreshWidgets(forceRefresh = false)
            }
        }
    }

    /**
     * Preconnects to the selected search engine when the address bar gains focus.
     * Strictly disabled in Tor mode, incognito tabs, or when offline.
     */
    fun onAddressBarFocused() {
        val s = settings.value
        if (s.torEnabled || torStatus.value.isActiveOrConnecting || activeTab.value.isIncognito || !_isOnline.value) {
            return
        }
        viewModelScope.launch {
            HomeContentClient.preconnect(s.searchEngine)
        }
    }

    private fun ensureTtsInitialized(textToSpeakOnceReady: String? = null) {
        if (ttsReady && tts != null) {
            if (!textToSpeakOnceReady.isNullOrBlank()) {
                tts?.speak(textToSpeakOnceReady.take(3800), TextToSpeech.QUEUE_FLUSH, null, "nova_tts")
                _isSpeaking.value = true
            }
            return
        }
        if (!textToSpeakOnceReady.isNullOrBlank()) {
            pendingTtsSpeakText = textToSpeakOnceReady
        }
        if (ttsInitializing) return
        ttsInitializing = true
        tts = TextToSpeech(app) { status ->
            ttsInitializing = false
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) {
                tts?.language = Locale.getDefault()
                val queued = pendingTtsSpeakText
                pendingTtsSpeakText = null
                if (!queued.isNullOrBlank()) {
                    tts?.speak(queued.take(3800), TextToSpeech.QUEUE_FLUSH, null, "nova_tts")
                    _isSpeaking.value = true
                }
            } else {
                pendingTtsSpeakText = null
                showMessage("Text-to-speech engine is not available.")
            }
        }
    }

    fun toggleReadAloud(textOverride: String? = null) {
        if (_isSpeaking.value) {
            pendingTtsSpeakText = null
            tts?.stop()
            _isSpeaking.value = false
            return
        }
        val speakText = textOverride
        if (!speakText.isNullOrBlank()) {
            ensureTtsInitialized(speakText)
            return
        }
        webViewManager.extractReaderContent(_activeTabId.value) { content ->
            val joined = content?.paragraphs?.joinToString(". ").orEmpty()
            if (joined.isBlank()) {
                showMessage("No readable text found to read aloud.")
            } else {
                ensureTtsInitialized(joined)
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
                    val currentSettings = settings.value
                    val saveRes = withContext(Dispatchers.IO) {
                        DownloadStorageHelper.saveFileToConfiguredFolder(
                            context = app,
                            source = saved,
                            displayName = saved.name,
                            mimeType = "image/png",
                            customTreeUri = currentSettings.downloadFolderUri
                        )
                    }
                    DownloadStorageHelper.rememberSavedUri(app, saved.absolutePath, saveRes.uri)
                    repo.addDownload(
                        DownloadEntity(
                            fileName = saveRes.savedDisplayName,
                            url = tab.url,
                            mimeType = "image/png",
                            localPath = saved.absolutePath,
                            status = "Completed",
                            bytesTotal = saved.length(),
                            errorMessage = saveRes.warningMessage.orEmpty()
                        )
                    )
                    val dest = DownloadStorageHelper.describeSaveDestination(
                        currentSettings.downloadFolderUri,
                        currentSettings.downloadFolderLabel,
                        saveRes.usedFallback
                    )
                    if (!saveRes.warningMessage.isNullOrBlank()) {
                        showMessage(saveRes.warningMessage)
                    } else {
                        showMessage("Screenshot saved: ${saveRes.savedDisplayName} ($dest)")
                    }
                    NovaNotificationHelper.postOtherAlert(
                        context = app,
                        settings = currentSettings,
                        notificationId = 4101,
                        title = "Screenshot saved",
                        body = "${saveRes.savedDisplayName} • $dest"
                    )
                }
                shareFile(saved, "image/png", "Share full-page screenshot")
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

                val currentSettings = settings.value
                val result = when (snapshot.format) {
                    WebpageFormat.MHT -> WebpageDownloader.saveAsMht(
                        context = app,
                        webView = wv,
                        baseName = safeBase,
                        customTreeUri = currentSettings.downloadFolderUri,
                        onStatus = onStatus
                    )
                    WebpageFormat.PDF -> WebpageDownloader.saveAsPdf(
                        context = app,
                        webView = wv,
                        baseName = safeBase,
                        customTreeUri = currentSettings.downloadFolderUri,
                        onStatus = onStatus,
                        isCancelled = isCancelled
                    )
                    WebpageFormat.ZIP -> WebpageDownloader.saveAsZip(
                        context = app,
                        webView = wv,
                        pageUrl = snapshot.pageUrl,
                        baseName = safeBase,
                        settings = currentSettings,
                        proxyManager = proxyManager,
                        customTreeUri = currentSettings.downloadFolderUri,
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

                val destLabel = DownloadStorageHelper.describeSaveDestination(
                    customTreeUri = currentSettings.downloadFolderUri,
                    customLabel = currentSettings.downloadFolderLabel,
                    usedFallback = result.usedFallback
                )
                val summary = if (!result.warningMessage.isNullOrBlank()) {
                    result.warningMessage
                } else if (result.format == WebpageFormat.ZIP) {
                    if (result.skippedAssets > 0) {
                        "Saved ${result.displayName} to $destLabel (${result.savedAssets} assets, ${result.skippedAssets} skipped)"
                    } else {
                        "Saved ${result.displayName} to $destLabel (${result.savedAssets} assets)"
                    }
                } else {
                    "Saved ${result.displayName} to $destLabel & Offline Pages"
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
                NovaNotificationHelper.postOtherAlert(
                    context = app,
                    settings = currentSettings,
                    notificationId = 4102,
                    title = "Webpage saved",
                    body = "${result.displayName} • $destLabel"
                )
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

    fun setCustomDownloadFolder(treeUri: Uri) {
        val persisted = DownloadStorageHelper.persistTreePermission(app, treeUri)
        if (!persisted) {
            showMessage("Could not save permission for that folder. Using default Downloads folder.")
            return
        }
        val oldUri = settings.value.downloadFolderUri
        if (oldUri.isNotBlank() && oldUri != treeUri.toString()) {
            DownloadStorageHelper.releaseTreePermission(app, oldUri)
        }
        val label = DownloadStorageHelper.formatTreeUriLabel(treeUri)
        viewModelScope.launch {
            repo.updateSettings {
                it.copy(
                    downloadFolderUri = treeUri.toString(),
                    downloadFolderLabel = label
                )
            }
            showMessage("Download folder set to $label")
        }
    }

    fun resetDownloadFolder() {
        val oldUri = settings.value.downloadFolderUri
        if (oldUri.isNotBlank()) {
            DownloadStorageHelper.releaseTreePermission(app, oldUri)
        }
        viewModelScope.launch {
            repo.updateSettings {
                it.copy(
                    downloadFolderUri = "",
                    downloadFolderLabel = ""
                )
            }
            showMessage("Download folder reset to ${DownloadStorageHelper.DEFAULT_FOLDER_LABEL}")
        }
    }

    fun exportBackupToConfiguredFolder() {
        viewModelScope.launch {
            runCatching {
                val currentSettings = settings.value
                val json = repo.exportBackupJson()
                val fileName = "nova_browser_backup_${System.currentTimeMillis()}.json"
                val saveRes = withContext(Dispatchers.IO) {
                    DownloadStorageHelper.saveTextToConfiguredFolder(
                        context = app,
                        text = json,
                        displayName = fileName,
                        mimeType = "application/json",
                        customTreeUri = currentSettings.downloadFolderUri
                    )
                }
                val dest = DownloadStorageHelper.describeSaveDestination(
                    customTreeUri = currentSettings.downloadFolderUri,
                    customLabel = currentSettings.downloadFolderLabel,
                    usedFallback = saveRes.usedFallback
                )
                if (!saveRes.warningMessage.isNullOrBlank()) {
                    showMessage(saveRes.warningMessage)
                } else {
                    showMessage("Backup exported: ${saveRes.savedDisplayName} ($dest)")
                }
                NovaNotificationHelper.postOtherAlert(
                    context = app,
                    settings = currentSettings,
                    notificationId = 4103,
                    title = "Backup exported",
                    body = "${saveRes.savedDisplayName} • $dest"
                )
            }.onFailure { err ->
                showMessage("Export failed: ${err.message}")
            }
        }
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

    // Site Settings & Runtime Permissions (NEVER auto-grant; Incognito decisions are never saved)
    private fun hasAndroidPermissions(perms: List<String>): Boolean =
        perms.all { ContextCompat.checkSelfPermission(app, it) == PackageManager.PERMISSION_GRANTED }

    private fun handleSitePermissionRequest(request: PermissionRequest) {
        if (settings.value.torEnabled) {
            runCatching { request.deny() }
            showMessage("Blocked camera/microphone permission while Tor is enabled.")
            return
        }
        val host = request.origin?.host?.lowercase().orEmpty()
        val tab = activeTab.value
        val isInc = tab.isIncognito
        val ss = siteSettingsState.value
        val resources = request.resources.toList()

        // Protected DRM Media ID request
        if (resources.contains(PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID) && resources.size == 1) {
            val contentOverride = ss.getSiteContentOverride(host, SiteContentType.PROTECTED_CONTENT)
            val enabledGlobal = ss.getContentDefault(SiteContentType.PROTECTED_CONTENT)
            when {
                contentOverride == false || (contentOverride == null && !enabledGlobal) -> request.deny()
                contentOverride == true -> request.grant(request.resources)
                else -> _permissionPrompt.value = SitePermissionPrompt(
                    origin = host.ifBlank { "This website" },
                    resources = listOf("Protected content (DRM)"),
                    webPermissionRequest = request,
                    isIncognito = isInc,
                    allowRemember = !isInc
                )
            }
            return
        }

        val needsCamera = resources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)
        val needsMic = resources.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)
        if (!needsCamera && !needsMic) {
            request.deny()
            return
        }

        val camRule = if (needsCamera) ss.effectivePerm(host, SitePermType.CAMERA) else SiteRuleValue.DEFAULT
        val micRule = if (needsMic) ss.effectivePerm(host, SitePermType.MICROPHONE) else SiteRuleValue.DEFAULT
        val incCam = if (isInc && needsCamera) incognitoSessionPermDecisions["${tab.id}|$host|camera"] else null
        val incMic = if (isInc && needsMic) incognitoSessionPermDecisions["${tab.id}|$host|microphone"] else null

        val denied = (needsCamera && (incCam == SiteRuleValue.BLOCK || (incCam == null && camRule == SiteRuleValue.BLOCK))) ||
            (needsMic && (incMic == SiteRuleValue.BLOCK || (incMic == null && micRule == SiteRuleValue.BLOCK)))
        if (denied) {
            request.deny()
            return
        }

        val allowedBySite = (!needsCamera || incCam == SiteRuleValue.ALLOW || (!isInc && ss.getSitePermRule(host, SitePermType.CAMERA) == SiteRuleValue.ALLOW)) &&
            (!needsMic || incMic == SiteRuleValue.ALLOW || (!isInc && ss.getSitePermRule(host, SitePermType.MICROPHONE) == SiteRuleValue.ALLOW))
        val neededOs = buildList {
            if (needsCamera) add(android.Manifest.permission.CAMERA)
            if (needsMic) add(android.Manifest.permission.RECORD_AUDIO)
        }

        if (allowedBySite) {
            if (hasAndroidPermissions(neededOs)) {
                request.grant(request.resources)
            } else {
                requestOsPermissionWithRationale(
                    kind = if (needsCamera) AppPermissionKind.CAMERA else AppPermissionKind.MICROPHONE,
                    req = PendingOsPermissionRequest(
                        permissions = neededOs,
                        origin = host,
                        permType = if (needsCamera) SitePermType.CAMERA else SitePermType.MICROPHONE,
                        remember = false,
                        isIncognito = isInc,
                        onResult = { ok ->
                            if (ok) request.grant(request.resources) else {
                                request.deny()
                                showMessage("Android permission denied for ${host.ifBlank { "this site" }}.")
                            }
                        }
                    )
                )
            }
            return
        }

        _permissionPrompt.value = SitePermissionPrompt(
            origin = host.ifBlank { "This website" },
            resources = resources.map {
                when (it) {
                    PermissionRequest.RESOURCE_VIDEO_CAPTURE -> "Camera"
                    PermissionRequest.RESOURCE_AUDIO_CAPTURE -> "Microphone"
                    PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID -> "Protected content (DRM)"
                    else -> it
                }
            },
            webPermissionRequest = request,
            isIncognito = isInc,
            permType = if (needsCamera) SitePermType.CAMERA else SitePermType.MICROPHONE,
            allowRemember = !isInc
        )
    }

    private fun handleGeolocationRequest(origin: String, callback: GeolocationPermissions.Callback) {
        if (settings.value.torEnabled) {
            callback.invoke(origin, false, false)
            showMessage("Blocked location permission while Tor is enabled.")
            return
        }
        val host = UrlUtils.extractHost(origin).orEmpty()
        val tab = activeTab.value
        val isInc = tab.isIncognito
        val ss = siteSettingsState.value
        val incDecision = if (isInc) incognitoSessionPermDecisions["${tab.id}|$host|location"] else null
        val savedRule = if (isInc) incDecision ?: SiteRuleValue.DEFAULT else ss.getSitePermRule(host, SitePermType.LOCATION)
        val effRule = if (savedRule != SiteRuleValue.DEFAULT) savedRule else {
            if (ss.getPermDefault(SitePermType.LOCATION) == PermDefault.BLOCK) SiteRuleValue.BLOCK else SiteRuleValue.DEFAULT
        }
        val osPerms = SitePermType.LOCATION.androidPermissions

        when {
            effRule == SiteRuleValue.BLOCK -> callback.invoke(origin, false, false)
            savedRule == SiteRuleValue.ALLOW -> {
                if (hasAndroidPermissions(osPerms)) {
                    callback.invoke(origin, true, false)
                } else {
                    requestOsPermissionWithRationale(
                        kind = AppPermissionKind.LOCATION,
                        req = PendingOsPermissionRequest(
                            permissions = osPerms,
                            origin = host.ifBlank { origin },
                            permType = SitePermType.LOCATION,
                            remember = false,
                            isIncognito = isInc,
                            onResult = { ok ->
                                callback.invoke(origin, ok, false)
                                if (!ok) showMessage("Location permission denied.")
                            }
                        )
                    )
                }
            }
            else -> _permissionPrompt.value = SitePermissionPrompt(
                origin = host.ifBlank { origin },
                resources = listOf("Location"),
                isGeolocation = true,
                geoCallback = { o, allow, retain -> callback.invoke(o, allow, retain) },
                isIncognito = isInc,
                permType = SitePermType.LOCATION,
                allowRemember = !isInc
            )
        }
    }

    private fun handleJsPermissionAsk(tabId: String, host: String, permType: SitePermType) {
        val tab = _tabs.value.firstOrNull { it.id == tabId } ?: return
        val isInc = tab.isIncognito
        if (isInc && incognitoSessionPermDecisions.containsKey("$tabId|$host|${permType.id}")) return
        if (_permissionPrompt.value != null) return
        _permissionPrompt.value = SitePermissionPrompt(
            origin = host,
            resources = listOf(permType.displayName),
            isIncognito = isInc,
            permType = permType,
            titleOverride = "${permType.displayName} request",
            messageOverride = "$host requested access to ${permType.displayName}. ${if (isInc) "Incognito choices are not saved." else "Allowing will save for this site and reload."}",
            allowRemember = !isInc,
            reloadOnAllow = true
        )
    }

    private fun handleExternalAppRequest(tabId: String, pageHost: String, url: String, fallbackUrl: String?) {
        val tab = _tabs.value.firstOrNull { it.id == tabId } ?: activeTab.value
        val isInc = tab.isIncognito
        val host = pageHost.lowercase().trim()
        val ss = siteSettingsState.value
        val incRule = if (isInc) incognitoSessionPermDecisions["$tabId|$host|apps_on_device"] else null
        val savedRule = if (isInc) incRule ?: SiteRuleValue.DEFAULT else ss.getSitePermRule(host, SitePermType.APPS_ON_DEVICE)
        val effRule = if (savedRule != SiteRuleValue.DEFAULT) savedRule else {
            if (ss.getPermDefault(SitePermType.APPS_ON_DEVICE) == PermDefault.BLOCK) SiteRuleValue.BLOCK else SiteRuleValue.DEFAULT
        }
        when {
            effRule == SiteRuleValue.BLOCK -> {
                showMessage("Blocked opening external app.")
                if (!fallbackUrl.isNullOrBlank() && UrlUtils.isSafeNavigableUrl(fallbackUrl)) {
                    loadUrlInActiveTab(fallbackUrl)
                }
            }
            savedRule == SiteRuleValue.ALLOW -> launchExternalUrlSafely(url)
            else -> _permissionPrompt.value = SitePermissionPrompt(
                origin = host.ifBlank { "This website" },
                resources = listOf("Apps on device"),
                isIncognito = isInc,
                permType = SitePermType.APPS_ON_DEVICE,
                pendingExternalUrl = url,
                titleOverride = "Open external app?",
                messageOverride = "${host.ifBlank { "This website" }} wants to open an external app:\n${url.take(120)}",
                allowRemember = !isInc
            )
        }
    }

    private fun launchExternalUrlSafely(url: String) {
        runCatching {
            val intent = if (url.startsWith("intent://", ignoreCase = true)) {
                Intent.parseUri(url, Intent.URI_INTENT_SCHEME).apply {
                    component = null
                    selector = null
                    addCategory(Intent.CATEGORY_BROWSABLE)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            } else {
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            app.startActivity(intent)
        }.onFailure {
            showMessage("No app available to handle this link.")
        }
    }

    fun onOsPermissionResult(granted: Boolean) {
        val pending = _pendingOsPermission.value ?: return
        _pendingOsPermission.value = null
        val kind = when (pending.permType) {
            SitePermType.CAMERA -> AppPermissionKind.CAMERA
            SitePermType.MICROPHONE -> AppPermissionKind.MICROPHONE
            SitePermType.LOCATION -> AppPermissionKind.LOCATION
            else -> null
        }
        if (kind != null) {
            viewModelScope.launch {
                permissionHelper.markDenied(kind, denied = !granted)
            }
        }
        pending.onResult(granted)
    }

    fun showPermissionRationale(
        kind: AppPermissionKind,
        onAllow: () -> Unit,
        onDismiss: () -> Unit = {}
    ) {
        _rationaleRequest.value = permissionHelper.buildRationale(
            kind = kind,
            onAllow = {
                _rationaleRequest.value = null
                viewModelScope.launch { permissionHelper.markAsked(kind) }
                onAllow()
            },
            onDismiss = {
                _rationaleRequest.value = null
                viewModelScope.launch { permissionHelper.markDenied(kind, denied = true) }
                onDismiss()
            }
        )
    }

    fun showDeniedPermissionGuide(kind: AppPermissionKind) {
        _rationaleRequest.value = permissionHelper.buildDeniedGuide(
            kind = kind,
            onOpenSettings = {
                _rationaleRequest.value = null
                permissionHelper.openSystemSettingsFor(kind)
            },
            onDismiss = { _rationaleRequest.value = null }
        )
    }

    fun dismissRationaleRequest() {
        val req = _rationaleRequest.value
        _rationaleRequest.value = null
        req?.onDismiss?.invoke()
    }

    fun refreshAppPermissionStates(activity: android.app.Activity?) {
        viewModelScope.launch {
            _appPermissionStates.value = permissionHelper.buildAllStates(activity, settings.value)
        }
    }

    fun markPermissionOutcome(kind: AppPermissionKind, granted: Boolean) {
        viewModelScope.launch {
            permissionHelper.markDenied(kind, denied = !granted)
        }
    }

    private fun requestOsPermissionWithRationale(
        kind: AppPermissionKind,
        req: PendingOsPermissionRequest
    ) {
        val isHindi = settings.value.appLanguage == AppLanguage.HINDI
        viewModelScope.launch {
            val deniedPreviously = permissionHelper.wasUserDenied(kind)
            if (deniedPreviously && !req.permissions.all { permissionHelper.isRuntimeGranted(it) }) {
                showDeniedPermissionGuide(kind)
                req.onResult(false)
                return@launch
            }
            _rationaleRequest.value = permissionHelper.buildRationale(
                kind = kind,
                onAllow = {
                    _rationaleRequest.value = null
                    viewModelScope.launch { permissionHelper.markAsked(kind) }
                    _pendingOsPermission.value = req
                },
                onDismiss = {
                    _rationaleRequest.value = null
                    viewModelScope.launch { permissionHelper.markDenied(kind, denied = true) }
                    req.onResult(false)
                    showMessage(if (isHindi) "अनुमति नहीं दी गई।" else "Permission not granted.")
                }
            )
        }
    }

    fun resolvePermissionPrompt(allow: Boolean, remember: Boolean) {
        val prompt = _permissionPrompt.value ?: return
        _permissionPrompt.value = null
        val shouldPersist = remember && !prompt.isIncognito
        val host = prompt.origin.lowercase().trim()
        val tabId = _activeTabId.value

        if (prompt.pendingExternalUrl != null) {
            if (allow) launchExternalUrlSafely(prompt.pendingExternalUrl)
            if (prompt.isIncognito && host.isNotBlank()) {
                incognitoSessionPermDecisions["$tabId|$host|apps_on_device"] = if (allow) SiteRuleValue.ALLOW else SiteRuleValue.BLOCK
            } else if (shouldPersist && host.isNotBlank() && host != "this website") {
                viewModelScope.launch {
                    siteSettingsStore.setSitePermRule(host, SitePermType.APPS_ON_DEVICE, if (allow) SiteRuleValue.ALLOW else SiteRuleValue.BLOCK)
                }
            }
            return
        }

        if (prompt.isGeolocation) {
            val osPerms = SitePermType.LOCATION.androidPermissions
            if (allow && !hasAndroidPermissions(osPerms)) {
                requestOsPermissionWithRationale(
                    kind = AppPermissionKind.LOCATION,
                    req = PendingOsPermissionRequest(
                        permissions = osPerms,
                        origin = host,
                        permType = SitePermType.LOCATION,
                        remember = shouldPersist,
                        isIncognito = prompt.isIncognito,
                        onResult = { ok ->
                            prompt.geoCallback?.invoke(prompt.origin, ok, shouldPersist && ok)
                            if (prompt.isIncognito) {
                                incognitoSessionPermDecisions["$tabId|$host|location"] = if (ok) SiteRuleValue.ALLOW else SiteRuleValue.BLOCK
                            } else if (shouldPersist && host.isNotBlank()) {
                                viewModelScope.launch {
                                    siteSettingsStore.setSitePermRule(host, SitePermType.LOCATION, if (ok) SiteRuleValue.ALLOW else SiteRuleValue.BLOCK)
                                    val cur = repo.getSitePermission(host) ?: SitePermissionEntity(host = host)
                                    repo.upsertSitePermission(cur.copy(locationAllowed = ok, updatedAt = System.currentTimeMillis()))
                                }
                            }
                            if (!ok) showMessage("Location permission denied.")
                        }
                    )
                )
            } else {
                prompt.geoCallback?.invoke(prompt.origin, allow, shouldPersist && allow)
                if (prompt.isIncognito && host.isNotBlank()) {
                    incognitoSessionPermDecisions["$tabId|$host|location"] = if (allow) SiteRuleValue.ALLOW else SiteRuleValue.BLOCK
                } else if (shouldPersist && host.isNotBlank()) {
                    viewModelScope.launch {
                        siteSettingsStore.setSitePermRule(host, SitePermType.LOCATION, if (allow) SiteRuleValue.ALLOW else SiteRuleValue.BLOCK)
                        val cur = repo.getSitePermission(host) ?: SitePermissionEntity(host = host)
                        repo.upsertSitePermission(cur.copy(locationAllowed = allow, updatedAt = System.currentTimeMillis()))
                    }
                }
            }
            return
        }

        val req = prompt.webPermissionRequest
        if (req != null) {
            val resources = req.resources.toList()
            val needsCamera = resources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)
            val needsMic = resources.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)
            val needsProtected = resources.contains(PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID)
            val neededOs = buildList {
                if (needsCamera) add(android.Manifest.permission.CAMERA)
                if (needsMic) add(android.Manifest.permission.RECORD_AUDIO)
            }
            val commitWebChoice: (Boolean) -> Unit = { finalAllow ->
                if (finalAllow) req.grant(req.resources) else req.deny()
                if (prompt.isIncognito && host.isNotBlank()) {
                    if (needsCamera) incognitoSessionPermDecisions["$tabId|$host|camera"] = if (finalAllow) SiteRuleValue.ALLOW else SiteRuleValue.BLOCK
                    if (needsMic) incognitoSessionPermDecisions["$tabId|$host|microphone"] = if (finalAllow) SiteRuleValue.ALLOW else SiteRuleValue.BLOCK
                } else if (shouldPersist && host.isNotBlank() && host != "this website") {
                    viewModelScope.launch {
                        if (needsCamera) siteSettingsStore.setSitePermRule(host, SitePermType.CAMERA, if (finalAllow) SiteRuleValue.ALLOW else SiteRuleValue.BLOCK)
                        if (needsMic) siteSettingsStore.setSitePermRule(host, SitePermType.MICROPHONE, if (finalAllow) SiteRuleValue.ALLOW else SiteRuleValue.BLOCK)
                        if (needsProtected) siteSettingsStore.setSiteContentOverride(host, SiteContentType.PROTECTED_CONTENT, finalAllow)
                        if (needsCamera || needsMic) {
                            val cur = repo.getSitePermission(host) ?: SitePermissionEntity(host = host)
                            repo.upsertSitePermission(
                                cur.copy(
                                    cameraAllowed = if (needsCamera) finalAllow else cur.cameraAllowed,
                                    microphoneAllowed = if (needsMic) finalAllow else cur.microphoneAllowed,
                                    updatedAt = System.currentTimeMillis()
                                )
                            )
                        }
                    }
                }
            }
            if (allow && neededOs.isNotEmpty() && !hasAndroidPermissions(neededOs)) {
                requestOsPermissionWithRationale(
                    kind = if (needsCamera) AppPermissionKind.CAMERA else AppPermissionKind.MICROPHONE,
                    req = PendingOsPermissionRequest(
                        permissions = neededOs,
                        origin = host,
                        permType = if (needsCamera) SitePermType.CAMERA else SitePermType.MICROPHONE,
                        remember = shouldPersist,
                        isIncognito = prompt.isIncognito,
                        onResult = { ok ->
                            commitWebChoice(ok)
                            if (!ok) showMessage("Android permission denied.")
                        }
                    )
                )
            } else {
                commitWebChoice(allow)
            }
            return
        }

        // JS-triggered permission ask (Clipboard, Motion sensors, Local network)
        val permType = prompt.permType
        if (permType != null && host.isNotBlank()) {
            if (prompt.isIncognito) {
                incognitoSessionPermDecisions["$tabId|$host|${permType.id}"] = if (allow) SiteRuleValue.ALLOW else SiteRuleValue.BLOCK
            } else if (shouldPersist) {
                viewModelScope.launch {
                    siteSettingsStore.setSitePermRule(host, permType, if (allow) SiteRuleValue.ALLOW else SiteRuleValue.BLOCK)
                    if (allow && prompt.reloadOnAllow) {
                        webViewManager.getWebView(tabId)?.reload()
                    }
                }
            }
            if (!prompt.isIncognito && allow && !shouldPersist) {
                showMessage("Allowing ${permType.displayName} once requires enabling 'Remember' for $host.")
            }
        }
    }

    // Site Settings Actions
    fun setSitePermDefault(type: SitePermType, default: PermDefault) {
        viewModelScope.launch { siteSettingsStore.setPermDefault(type, default) }
    }

    fun setSitePermRule(host: String, type: SitePermType, value: SiteRuleValue) {
        viewModelScope.launch {
            siteSettingsStore.setSitePermRule(host, type, value)
            if (type == SitePermType.CAMERA || type == SitePermType.MICROPHONE || type == SitePermType.LOCATION) {
                val clean = host.lowercase().trim()
                val cur = repo.getSitePermission(clean) ?: SitePermissionEntity(host = clean)
                val boolVal = when (value) {
                    SiteRuleValue.ALLOW -> true
                    SiteRuleValue.BLOCK -> false
                    SiteRuleValue.DEFAULT -> null
                }
                val updated = when (type) {
                    SitePermType.CAMERA -> cur.copy(cameraAllowed = boolVal, updatedAt = System.currentTimeMillis())
                    SitePermType.MICROPHONE -> cur.copy(microphoneAllowed = boolVal, updatedAt = System.currentTimeMillis())
                    SitePermType.LOCATION -> cur.copy(locationAllowed = boolVal, updatedAt = System.currentTimeMillis())
                    else -> cur
                }
                if (updated.cameraAllowed == null && updated.microphoneAllowed == null && updated.locationAllowed == null) {
                    repo.deleteSitePermission(cur)
                } else {
                    repo.upsertSitePermission(updated)
                }
            }
        }
    }

    fun resetAllSitePermRules(type: SitePermType) {
        viewModelScope.launch { siteSettingsStore.resetAllPermRules(type) }
    }

    fun setSiteContentDefault(type: SiteContentType, enabled: Boolean) {
        viewModelScope.launch {
            siteSettingsStore.setContentDefault(type, enabled)
            when (type) {
                SiteContentType.JAVASCRIPT -> repo.updateSettings { it.copy(javaScriptEnabled = enabled) }
                SiteContentType.THIRD_PARTY_COOKIES -> repo.updateSettings { it.copy(blockThirdPartyCookies = !enabled) }
                SiteContentType.POPUPS_REDIRECTS -> repo.updateSettings { it.copy(blockPopups = !enabled) }
                SiteContentType.INTRUSIVE_ADS -> repo.updateSettings { it.copy(adBlockEnabled = !enabled, blockAdsEnabled = !enabled) }
                else -> Unit
            }
        }
    }

    fun setSiteContentOverride(host: String, type: SiteContentType, enabled: Boolean?) {
        viewModelScope.launch {
            siteSettingsStore.setSiteContentOverride(host, type, enabled)
            if (type == SiteContentType.INTRUSIVE_ADS) {
                val clean = host.lowercase().trim()
                if (enabled == true) repo.addWhitelistHost(clean)
                else repo.removeWhitelistHost(clean)
            }
        }
    }

    fun resetAllSiteContentRules(type: SiteContentType) {
        viewModelScope.launch { siteSettingsStore.resetAllContentRules(type) }
    }

    // Site Data Store
    fun refreshSiteDataStore() {
        _siteDataStoreLoading.value = true
        webViewManager.fetchWebStorageOrigins { origins ->
            viewModelScope.launch {
                val usageList = runCatching { repo.siteDataUsage.first() }.getOrDefault(emptyList())
                val merged = mutableMapOf<String, SiteDataStoreEntry>()
                usageList.forEach { u ->
                    val h = u.host.lowercase().trim()
                    if (h.isNotBlank()) {
                        merged[h] = SiteDataStoreEntry(
                            host = h,
                            origin = "https://$h/",
                            storageBytes = 0L,
                            trackedBytes = (u.bytesReceived + u.bytesSent).coerceAtLeast(0L),
                            quotaBytes = 0L,
                            hasWebStorage = false
                        )
                    }
                }
                origins.forEach { (origin, pair) ->
                    val host = UrlUtils.extractHost(origin)?.lowercase() ?: origin.lowercase()
                    val existing = merged[host]
                    merged[host] = SiteDataStoreEntry(
                        host = host,
                        origin = origin,
                        storageBytes = (existing?.storageBytes ?: 0L) + pair.first,
                        trackedBytes = existing?.trackedBytes ?: 0L,
                        quotaBytes = maxOf(existing?.quotaBytes ?: 0L, pair.second),
                        hasWebStorage = true
                    )
                }
                _siteDataStoreEntries.value = merged.values.sortedByDescending { it.displayBytes }
                _siteDataStoreLoading.value = false
            }
        }
    }

    fun deleteSingleSiteData(entry: SiteDataStoreEntry) {
        webViewManager.deleteSiteData(entry.host, entry.origin) {
            viewModelScope.launch {
                repo.deleteSiteDataUsage(entry.host)
                refreshSiteDataStore()
                showMessage("Deleted stored data for ${entry.host}")
            }
        }
    }

    fun deleteAllSiteDataStore() {
        webViewManager.clearAllBrowsingData {
            viewModelScope.launch {
                repo.clearDataUsage()
                withContext(Dispatchers.IO) { runCatching { FaviconCache.clear(app) } }
                refreshSiteDataStore()
                showMessage("Deleted all stored site data and cookies.")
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
            repo.clearDataUsage()
            repo.ensureFixedSpeedDialsPresent()
            siteSettingsStore.clearAllPerSiteDecisions()
            incognitoSessionPermDecisions.clear()
            showMessage("Cleared cookies, cache, storage, history, and site permissions.")
        }
    }

    fun dismissNetworkConflict() {
        _networkConflictPrompt.value = null
    }

    fun confirmNetworkConflict() {
        val action = _networkConflictPrompt.value?.onConfirm
        _networkConflictPrompt.value = null
        action?.invoke()
    }

    private fun activeOtherNetworkModes(s: NovaSettings): List<String> = buildList {
        if (s.dnsMode != DnsMode.OFF) add("Private DNS")
        if (s.proxyProtocol != ProxyProtocol.OFF) add("Proxy")
        if (s.vpnEnabled || vpnStatus.value.isRunning || vpnStatus.value.isConnecting) add("WireGuard VPN")
    }

    fun requestVpnEnableWithConflictCheck(onProceed: () -> Unit) {
        val s = settings.value
        val conflicts = buildList {
            if (s.torEnabled || torStatus.value.isActiveOrConnecting) add("Tor")
            if (s.dnsMode != DnsMode.OFF) add("Private DNS")
            if (s.proxyProtocol != ProxyProtocol.OFF) add("Proxy")
        }
        if (conflicts.isEmpty()) {
            onProceed()
            return
        }
        _networkConflictPrompt.value = NetworkConflictPrompt(
            title = "Switch to WireGuard VPN?",
            message = "WireGuard VPN cannot run together with ${conflicts.joinToString(", ")}. Turn them off and start WireGuard VPN?",
            onConfirm = {
                torManager.stopTor()
                viewModelScope.launch {
                    repo.updateSettings {
                        it.copy(
                            torEnabled = false,
                            dnsMode = DnsMode.OFF,
                            proxyProtocol = ProxyProtocol.OFF
                        )
                    }
                    _dnsHealth.value = ConnectionHealth(HealthStatus.OFF, "Off")
                    _proxyHealth.value = ConnectionHealth(HealthStatus.OFF, "Off")
                    onProceed()
                }
            }
        )
    }

    fun toggleTor(enable: Boolean) {
        if (!enable) {
            torManager.stopTor()
            viewModelScope.launch {
                repo.updateSettings { it.copy(torEnabled = false) }
            }
            return
        }
        if (!torProxyOverrideSupported) {
            showMessage("Tor cannot be enabled: this device's WebView does not support PROXY_OVERRIDE.")
            return
        }
        val s = settings.value
        val conflicts = activeOtherNetworkModes(s)
        if (conflicts.isNotEmpty()) {
            _networkConflictPrompt.value = NetworkConflictPrompt(
                title = "Switch to built-in Tor?",
                message = "Tor cannot run together with ${conflicts.joinToString(", ")}. Turn them off and connect through Tor?",
                onConfirm = { enableTorNow() }
            )
        } else {
            enableTorNow()
        }
    }

    private fun enableTorNow() {
        runCatching { NovaVpnService.stop(app) }
        viewModelScope.launch {
            repo.updateSettings {
                it.copy(
                    torEnabled = true,
                    dnsMode = DnsMode.OFF,
                    proxyProtocol = ProxyProtocol.OFF,
                    vpnEnabled = false
                )
            }
            _dnsHealth.value = ConnectionHealth(HealthStatus.OFF, "Off")
            _proxyHealth.value = ConnectionHealth(HealthStatus.OFF, "Off")
            val updated = settings.value.copy(
                torEnabled = true,
                dnsMode = DnsMode.OFF,
                proxyProtocol = ProxyProtocol.OFF,
                vpnEnabled = false
            )
            // Apply kill switch immediately BEFORE Tor starts bootstrapping
            runCatching { proxyManager.applySettings(updated) }
            torManager.startTor(updated)
        }
    }

    fun saveTorConfig(
        bridgeMode: TorBridgeMode,
        customBridges: String,
        exitCountry: String,
        autoConnect: Boolean
    ) {
        val cleanCountry = exitCountry.trim().lowercase().take(2)
        viewModelScope.launch {
            repo.updateSettings {
                it.copy(
                    torBridgeMode = bridgeMode,
                    torCustomBridges = customBridges,
                    torExitCountry = cleanCountry,
                    torAutoConnect = autoConnect
                )
            }
            if (settings.value.torEnabled || torStatus.value.isActiveOrConnecting) {
                val updated = settings.value.copy(
                    torEnabled = true,
                    torBridgeMode = bridgeMode,
                    torCustomBridges = customBridges,
                    torExitCountry = cleanCountry,
                    torAutoConnect = autoConnect
                )
                torManager.stopTor()
                delay(300)
                torManager.startTor(updated)
            } else {
                showMessage("Tor settings saved")
            }
        }
    }

    fun checkTorConnection() {
        viewModelScope.launch {
            torManager.checkTorConnection()
        }
    }

    fun newTorIdentity() {
        viewModelScope.launch {
            val res = torManager.newIdentity()
            webViewManager.clearAllBrowsingData()
            val tabId = _activeTabId.value
            if (tabId.isNotBlank()) {
                webViewManager.getWebView(tabId)?.reload()
            }
            res.fold(
                onSuccess = { showMessage("New Tor identity active. Cookies, cache, and site data cleared.") },
                onFailure = { showMessage(it.message ?: "Cleared site data; Tor identity switch failed.") }
            )
        }
    }

    fun clearTorLogs() {
        torManager.clearLogs()
    }

    fun saveAndTestDns(mode: DnsMode, customUrl: String) {
        val s = settings.value
        val conflicts = if (mode != DnsMode.OFF) buildList {
            if (s.torEnabled || torStatus.value.isActiveOrConnecting) add("Tor")
            if (s.proxyProtocol != ProxyProtocol.OFF) add("Proxy")
            if (s.vpnEnabled || vpnStatus.value.isRunning || vpnStatus.value.isConnecting) add("WireGuard VPN")
        } else emptyList()
        if (conflicts.isNotEmpty()) {
            _networkConflictPrompt.value = NetworkConflictPrompt(
                title = "Switch to Private DNS?",
                message = "Private DNS cannot run together with ${conflicts.joinToString(", ")}. Turn them off and enable Private DNS?",
                onConfirm = { applyDnsInternal(mode, customUrl) }
            )
            return
        }
        applyDnsInternal(mode, customUrl)
    }

    private fun applyDnsInternal(mode: DnsMode, customUrl: String) {
        if (mode != DnsMode.OFF) {
            torManager.stopTor()
            runCatching { NovaVpnService.stop(app) }
        }
        viewModelScope.launch {
            repo.updateSettings {
                it.copy(
                    torEnabled = if (mode != DnsMode.OFF) false else it.torEnabled,
                    proxyProtocol = if (mode != DnsMode.OFF) ProxyProtocol.OFF else it.proxyProtocol,
                    vpnEnabled = if (mode != DnsMode.OFF) false else it.vpnEnabled,
                    dnsMode = mode,
                    customDohUrl = if (customUrl.isNotBlank()) customUrl.trim() else it.customDohUrl
                )
            }
            val updated = settings.value.copy(
                torEnabled = if (mode != DnsMode.OFF) false else settings.value.torEnabled,
                proxyProtocol = if (mode != DnsMode.OFF) ProxyProtocol.OFF else settings.value.proxyProtocol,
                vpnEnabled = if (mode != DnsMode.OFF) false else settings.value.vpnEnabled,
                dnsMode = mode,
                customDohUrl = if (customUrl.isNotBlank()) customUrl.trim() else settings.value.customDohUrl
            )
            if (mode == DnsMode.OFF) {
                dnsTestJob?.cancel()
                _dnsHealth.value = ConnectionHealth(HealthStatus.OFF, "Off")
            } else {
                _proxyHealth.value = ConnectionHealth(HealthStatus.OFF, "Off")
                runDnsConnectionTest(updated)
            }
        }
    }

    private fun runDnsConnectionTest(cfg: NovaSettings) {
        val targetUrl = when (cfg.dnsMode) {
            DnsMode.AUTOMATIC -> DnsMode.AUTOMATIC.defaultUrl
            DnsMode.CUSTOM -> cfg.customDohUrl.trim()
            DnsMode.OFF -> {
                _dnsHealth.value = ConnectionHealth(HealthStatus.OFF, "Off")
                return
            }
        }
        dnsTestJob?.cancel()
        _dnsHealth.value = ConnectionHealth(HealthStatus.TESTING, "Testing DoH…")
        dnsTestJob = viewModelScope.launch {
            val res = proxyManager.localProxyServer.testDohConnection(targetUrl)
            _dnsHealth.value = res.fold(
                onSuccess = { ConnectionHealth(HealthStatus.CONNECTED, it) },
                onFailure = { ConnectionHealth(HealthStatus.FAILED, it.message ?: "DoH connection failed") }
            )
        }
    }

    fun saveAndTestProxy(
        protocol: ProxyProtocol,
        host: String,
        port: Int,
        username: String,
        password: String
    ) {
        val s = settings.value
        val conflicts = if (protocol != ProxyProtocol.OFF) buildList {
            if (s.torEnabled || torStatus.value.isActiveOrConnecting) add("Tor")
            if (s.dnsMode != DnsMode.OFF) add("Private DNS")
            if (s.vpnEnabled || vpnStatus.value.isRunning || vpnStatus.value.isConnecting) add("WireGuard VPN")
        } else emptyList()
        if (conflicts.isNotEmpty()) {
            _networkConflictPrompt.value = NetworkConflictPrompt(
                title = "Switch to Proxy?",
                message = "Proxy cannot run together with ${conflicts.joinToString(", ")}. Turn them off and enable Proxy?",
                onConfirm = { applyProxyInternal(protocol, host, port, username, password) }
            )
            return
        }
        applyProxyInternal(protocol, host, port, username, password)
    }

    private fun applyProxyInternal(
        protocol: ProxyProtocol,
        host: String,
        port: Int,
        username: String,
        password: String
    ) {
        if (protocol != ProxyProtocol.OFF) {
            torManager.stopTor()
            runCatching { NovaVpnService.stop(app) }
        }
        val cleanPort = port.coerceIn(1, 65535)
        viewModelScope.launch {
            repo.updateSettings {
                it.copy(
                    torEnabled = if (protocol != ProxyProtocol.OFF) false else it.torEnabled,
                    dnsMode = if (protocol != ProxyProtocol.OFF) DnsMode.OFF else it.dnsMode,
                    vpnEnabled = if (protocol != ProxyProtocol.OFF) false else it.vpnEnabled,
                    proxyProtocol = protocol,
                    proxyHost = host.trim(),
                    proxyPort = cleanPort,
                    proxyUsername = username,
                    proxyPassword = password
                )
            }
            val updated = settings.value.copy(
                torEnabled = if (protocol != ProxyProtocol.OFF) false else settings.value.torEnabled,
                dnsMode = if (protocol != ProxyProtocol.OFF) DnsMode.OFF else settings.value.dnsMode,
                vpnEnabled = if (protocol != ProxyProtocol.OFF) false else settings.value.vpnEnabled,
                proxyProtocol = protocol,
                proxyHost = host.trim(),
                proxyPort = cleanPort,
                proxyUsername = username,
                proxyPassword = password
            )
            if (protocol == ProxyProtocol.OFF) {
                proxyTestJob?.cancel()
                _proxyTesting.value = false
                _proxyTestResult.value = null
                _proxyHealth.value = ConnectionHealth(HealthStatus.OFF, "Off")
            } else {
                _dnsHealth.value = ConnectionHealth(HealthStatus.OFF, "Off")
                runProxyConnectionTest(updated)
            }
        }
    }

    fun testProxy() {
        runProxyConnectionTest(settings.value)
    }

    private fun runProxyConnectionTest(cfg: NovaSettings) {
        if (cfg.proxyProtocol == ProxyProtocol.OFF) {
            _proxyTesting.value = false
            _proxyHealth.value = ConnectionHealth(HealthStatus.OFF, "Off")
            _proxyTestResult.value = null
            return
        }
        proxyTestJob?.cancel()
        _proxyTesting.value = true
        _proxyTestResult.value = null
        _proxyHealth.value = ConnectionHealth(HealthStatus.TESTING, "Testing proxy…")
        proxyTestJob = viewModelScope.launch {
            val result = proxyManager.localProxyServer.testProxyConnection(cfg)
            _proxyTesting.value = false
            result.onSuccess { msg ->
                _proxyHealth.value = ConnectionHealth(HealthStatus.CONNECTED, msg)
                _proxyTestResult.value = "OK: $msg"
            }.onFailure { err ->
                val reason = err.message ?: "Connection failed"
                _proxyHealth.value = ConnectionHealth(HealthStatus.FAILED, reason)
                _proxyTestResult.value = "FAIL (fail-closed, no direct fallback): $reason"
            }
        }
    }

    suspend fun discoverAndAddRssFeed(name: String, rawUrl: String): Result<FeedDiscoveryResult> {
        val result = HomeContentClient.discoverAndTestFeed(rawUrl, name)
        result.onSuccess { discovered ->
            val insertedId = repo.addRssFeed(discovered.name, discovered.url)
            _rssStatuses.update { it + (insertedId to RssConnectionState.Connected) }
            if (discovered.articles.isNotEmpty()) {
                _rssArticles.update { existing ->
                    (discovered.articles.take(6) + existing).distinctBy { "${it.source}-${it.link}" }.take(30)
                }
            }
            refreshHomeContent()
            showMessage("Connected to ${discovered.name}")
        }
        return result
    }

    fun testRssFeed(feed: RssFeedEntity) {
        _rssStatuses.update { it + (feed.id to RssConnectionState.Connecting) }
        viewModelScope.launch {
            val res = HomeContentClient.testSingleFeed(feed)
            res.onSuccess { items ->
                _rssStatuses.update { it + (feed.id to RssConnectionState.Connected) }
                if (items.isNotEmpty()) {
                    _rssArticles.update { existing ->
                        (items.take(6) + existing.filterNot { it.source == feed.name })
                            .distinctBy { "${it.source}-${it.link}" }
                            .take(30)
                    }
                }
            }.onFailure { err ->
                _rssStatuses.update {
                    it + (feed.id to RssConnectionState.Failed(err.message ?: "Connection failed"))
                }
            }
        }
    }

    fun updateHomeWidgets(widgets: List<HomeWidgetType>) {
        val serialized = if (widgets.isEmpty()) "NONE" else widgets.joinToString(",") { it.name }
        viewModelScope.launch {
            repo.updateSettings { cur ->
                cur.copy(
                    homeWidgetsOrder = serialized,
                    weatherEnabled = if (HomeWidgetType.WEATHER in widgets) true else cur.weatherEnabled,
                    rssEnabled = if (HomeWidgetType.RSS in widgets) true else cur.rssEnabled
                )
            }
            refreshHomeContent()
            refreshWidgets()
        }
    }

    fun updateHomeNotes(text: String) {
        viewModelScope.launch {
            repo.updateSettings { it.copy(homeNotesText = text) }
        }
    }

    fun updateBlockerSettings(
        masterEnabled: Boolean? = null,
        blockAds: Boolean? = null,
        blockTrackers: Boolean? = null,
        level: BlockerLevel? = null,
        customBlockHosts: String? = null,
        customAllowHosts: String? = null
    ) {
        viewModelScope.launch {
            repo.updateSettings { cur ->
                cur.copy(
                    adBlockEnabled = masterEnabled ?: cur.adBlockEnabled,
                    blockAdsEnabled = blockAds ?: cur.blockAdsEnabled,
                    blockTrackersEnabled = blockTrackers ?: cur.blockTrackersEnabled,
                    blockerLevel = level ?: cur.blockerLevel,
                    customBlockHosts = customBlockHosts ?: cur.customBlockHosts,
                    customAllowHosts = customAllowHosts ?: cur.customAllowHosts
                )
            }
        }
    }

    fun updateWidgetConfig(
        stocksApiKey: String? = null,
        indianStockSymbols: String? = null,
        usStockSymbols: String? = null,
        worldClockZones: String? = null
    ) {
        viewModelScope.launch {
            repo.updateSettings { cur ->
                cur.copy(
                    stocksApiKey = stocksApiKey ?: cur.stocksApiKey,
                    indianStockSymbols = indianStockSymbols ?: cur.indianStockSymbols,
                    usStockSymbols = usStockSymbols ?: cur.usStockSymbols,
                    worldClockZones = worldClockZones ?: cur.worldClockZones
                )
            }
            refreshWidgets()
        }
    }

    fun pollIssRadar(forceTrack: Boolean = false) {
        if (settings.value.performanceMode || !_appForeground.value) return
        if (issPollInFlight) return
        issPollInFlight = true
        viewModelScope.launch {
            try {
                if (!_isOnline.value) {
                    _issRadarState.update {
                        it.copy(
                            isLoading = false,
                            isOffline = true,
                            error = "Offline — connect to the internet or check DNS/Proxy/VPN/Tor settings."
                        )
                    }
                    return@launch
                }
                _issRadarState.update {
                    if (!it.hasData) it.copy(isLoading = true, error = null, isOffline = false)
                    else it.copy(isOffline = false)
                }
                val liveRes = WidgetsDataClient.fetchIssPosition()
                if (liveRes.isFailure) {
                    val msg = liveRes.exceptionOrNull()?.message ?: "Unable to fetch live ISS data."
                    _issRadarState.update { cur ->
                        cur.copy(isLoading = false, error = msg)
                    }
                    return@launch
                }
                val live = liveRes.getOrThrow()
                val nowMs = System.currentTimeMillis()
                val needTrack = forceTrack ||
                    _issRadarState.value.predictedPath.isEmpty() ||
                    _issRadarState.value.recentPath.size < 4 ||
                    (nowMs - lastIssTrackFetchMs) >= 180_000L

                var recentPath = _issRadarState.value.recentPath
                var predictedPath = _issRadarState.value.predictedPath
                if (needTrack) {
                    lastIssTrackFetchMs = nowMs
                    val baseSec = live.timestampSec
                    // Real past track (~45 min behind in 5-min steps, 9 points) + current
                    val pastTimestamps = (9 downTo 1).map { step -> baseSec - step * 300L }
                    val pastPoints = WidgetsDataClient.fetchIssTrackPositions(pastTimestamps)
                    if (pastPoints.isNotEmpty()) {
                        val merged = (pastPoints + recentPath).distinctBy { it.timestampSec }.sortedBy { it.timestampSec }
                        recentPath = merged.takeLast(120)
                    }
                    // Real predicted track (~45 min ahead in 5-min steps, 9 points) + current
                    val futureTimestamps = (1..9).map { step -> baseSec + step * 300L }
                    val futurePoints = WidgetsDataClient.fetchIssTrackPositions(futureTimestamps)
                    if (futurePoints.isNotEmpty()) {
                        predictedPath = (listOf(IssPoint(live.latitude, live.longitude, live.timestampSec)) + futurePoints)
                            .distinctBy { it.timestampSec }
                            .sortedBy { it.timestampSec }
                    }
                }
                val currentPoint = IssPoint(live.latitude, live.longitude, live.timestampSec)
                val updatedRecent = if (recentPath.lastOrNull()?.timestampSec == currentPoint.timestampSec) {
                    recentPath
                } else {
                    (recentPath + currentPoint).takeLast(120)
                }
                _issRadarState.value = live.copy(
                    recentPath = updatedRecent,
                    predictedPath = predictedPath,
                    error = null,
                    isOffline = false
                )
            } finally {
                issPollInFlight = false
            }
        }
    }

    fun refreshWidgets(forceRefresh: Boolean = true) {
        viewModelScope.launch {
            val s = repo.settings.first()
            if (s.performanceMode) return@launch
            val enabled = s.homeWidgets()
            if (HomeWidgetType.FLIGHT_RADAR_INDIA in enabled) {
                _flightRadarState.update { it.copy(isLoading = true, error = null) }
                _flightRadarState.value = WidgetsDataClient.fetchIndiaFlightRadar(forceRefresh = forceRefresh)
            }
            if (HomeWidgetType.STOCKS_INDIA in enabled) {
                _indiaStocksState.update { it.copy(isLoading = true, error = null) }
                _indiaStocksState.value = WidgetsDataClient.fetchStocksAlphaVantage(
                    apiKey = s.stocksApiKey,
                    symbolsRaw = s.indianStockSymbols,
                    defaultCurrency = "₹",
                    forceRefresh = forceRefresh
                )
            }
            if (HomeWidgetType.STOCKS_US in enabled) {
                _usStocksState.update { it.copy(isLoading = true, error = null) }
                _usStocksState.value = WidgetsDataClient.fetchStocksAlphaVantage(
                    apiKey = s.stocksApiKey,
                    symbolsRaw = s.usStockSymbols,
                    defaultCurrency = "$",
                    forceRefresh = forceRefresh
                )
            }
            if (HomeWidgetType.ISS_RADAR in enabled && _appForeground.value) {
                pollIssRadar(forceTrack = forceRefresh)
            }
        }
    }

    fun refreshHomeContent(forceRefresh: Boolean = true) {
        viewModelScope.launch {
            val s = repo.settings.first()
            if (s.performanceMode) return@launch
            if (s.weatherEnabled) {
                _weather.update { it.copy(isLoading = true, city = s.weatherCity) }
                _weather.value = HomeContentClient.fetchWeather(s.weatherCity, s.weatherLat, s.weatherLon, forceRefresh = forceRefresh)
            }
            if (s.rssEnabled) {
                _rssLoading.value = true
                val feeds = repo.rssFeeds.first()
                _rssStatuses.update { prev ->
                    val next = prev.toMutableMap()
                    feeds.filter { it.enabled }.forEach { f -> next[f.id] = RssConnectionState.Connecting }
                    next
                }
                val (articles, statuses) = HomeContentClient.fetchRssFeedsWithStatus(feeds, forceRefresh = forceRefresh)
                _rssArticles.value = articles
                _rssStatuses.value = statuses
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
        val wifiOnly = settings.value.translateModelsWifiOnly
        val isHindi = settings.value.appLanguage == AppLanguage.HINDI
        viewModelScope.launch {
            PageTranslator.translateWebViewPage(
                webView = wv,
                targetLangCode = targetLangCode,
                wifiOnly = wifiOnly,
                isIncognito = tab.isIncognito
            ) { status ->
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
                    error = PageTranslator.friendlyErrorMessage(err, isHindi = isHindi)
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
        _tabs.value = emptyList()
        _activeTabId.value = ""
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
     * Exit dialog "Clear all data":
     * Clears history, all tabs, cookies, site data, permissions, data usage, cached images and files.
     * STRICTLY KEEPS bookmarks, saved passwords, media vault, and settings.
     */
    fun clearAllDataForExit(onDone: () -> Unit) {
        stopAutoScroll()
        setElementPickerMode(false)
        MediaPlaybackService.stop(app)
        webViewManager.clearAllBrowsingData()
        webViewManager.destroyAll()
        _tabs.value = emptyList()
        _activeTabId.value = ""
        _detectedMedia.value = emptyList()
        allowedHttpHostsOnce.clear()
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching { FaviconCache.clear(app) }
                runCatching {
                    app.cacheDir.listFiles()?.forEach { child ->
                        if (child.name != "nova_dev_logs") {
                            child.deleteRecursively()
                        }
                    }
                }
                repo.panicClearBrowsingData()
                siteSettingsStore.clearAllPerSiteDecisions()
                incognitoSessionPermDecisions.clear()
            }
            onDone()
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
        if (aggressive) {
            FaviconCache.trimMemory()
            webViewManager.trimCaches(aggressive = true)
            DevLogger.flushNow()
        }
    }

    fun onAppPaused() {
        _appForeground.value = false
        DevLogger.flushNow()
        webViewManager.onAppPaused(settings.value.backgroundAudioEnabled)
    }

    fun onAppResumed() {
        _appForeground.value = true
        webViewManager.onAppResumed(_activeTabId.value, settings.value.backgroundAudioEnabled)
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

    // --- My Web Apps (Isolated HTTPS Origins) ---

    fun importWebAppHtml(uri: Uri, displayName: String) {
        viewModelScope.launch {
            webAppManager.importHtmlFileToDraft(uri, displayName)
                .onSuccess { draft -> _pendingWebAppDraft.value = draft }
                .onFailure { showMessage("HTML import failed: ${it.message}") }
        }
    }

    fun importWebAppZip(uri: Uri, displayName: String) {
        viewModelScope.launch {
            webAppManager.importZipFileToDraft(uri, displayName)
                .onSuccess { draft -> _pendingWebAppDraft.value = draft }
                .onFailure { showMessage("ZIP import failed: ${it.message}") }
        }
    }

    fun createWebAppFromPastedHtml(
        html: String,
        name: String,
        iconEmoji: String,
        iconColorArgb: Long,
        runImmediately: Boolean
    ) {
        viewModelScope.launch {
            webAppManager.importPastedHtmlToDraft(html, name, iconEmoji, iconColorArgb)
                .onSuccess { draft ->
                    if (runImmediately) {
                        runWebApp(draft)
                    } else {
                        saveWebAppDraft(draft, name, iconEmoji, iconColorArgb, runAfterSave = false)
                    }
                }
                .onFailure { showMessage("Failed to create app: ${it.message}") }
        }
    }

    fun saveWebAppDraft(
        draft: WebAppEntry,
        name: String,
        iconEmoji: String,
        iconColorArgb: Long,
        runAfterSave: Boolean
    ) {
        _pendingWebAppDraft.value = null
        viewModelScope.launch {
            webAppManager.saveDraftAsPermanent(draft, name, iconEmoji, iconColorArgb)
                .onSuccess { saved ->
                    showMessage("Saved \"${saved.name}\"")
                    if (runAfterSave) runWebApp(saved)
                }
                .onFailure { showMessage("Save failed: ${it.message}") }
        }
    }

    fun runWebAppDraftWithoutSaving(draft: WebAppEntry) {
        _pendingWebAppDraft.value = null
        runWebApp(draft)
    }

    fun discardWebAppDraft(draft: WebAppEntry) {
        _pendingWebAppDraft.value = null
        viewModelScope.launch {
            webAppManager.discardDraft(draft.id)
        }
    }

    fun runWebApp(entry: WebAppEntry) {
        openNewTab(entry.launchUrl, isIncognito = false)
        _currentScreen.value = BrowserScreen.BROWSER
    }

    fun renameWebApp(entry: WebAppEntry, newName: String, iconEmoji: String, iconColorArgb: Long) {
        viewModelScope.launch {
            webAppManager.renameApp(entry.id, newName, iconEmoji, iconColorArgb)
                .onSuccess { showMessage("Updated \"${it.name}\"") }
                .onFailure { showMessage("Rename failed: ${it.message}") }
        }
    }

    fun duplicateWebApp(entry: WebAppEntry) {
        viewModelScope.launch {
            webAppManager.duplicateApp(entry.id)
                .onSuccess { showMessage("Duplicated as \"${it.name}\"") }
                .onFailure { showMessage("Duplicate failed: ${it.message}") }
        }
    }

    fun replaceWebAppFile(appId: String, uri: Uri, isZip: Boolean) {
        viewModelScope.launch {
            webAppManager.replaceAppWithFile(appId, uri, isZip)
                .onSuccess { updated ->
                    showMessage("Replaced files for \"${updated.name}\"")
                    // Reload any open tab pointing at this app.
                    _tabs.value.filter { it.url.contains(updated.host, ignoreCase = true) }.forEach { tab ->
                        webViewManager.getWebView(tab.id)?.reload()
                    }
                }
                .onFailure { showMessage("Replace failed: ${it.message}") }
        }
    }

    fun exportWebAppToZip(appId: String, destUri: Uri) {
        viewModelScope.launch {
            webAppManager.exportAppToZip(appId, destUri)
                .onSuccess { showMessage("Web app exported as ZIP.") }
                .onFailure { showMessage("Export failed: ${it.message}") }
        }
    }

    suspend fun listWebAppFiles(appId: String): List<WebAppFileInfo> = webAppManager.listAppFiles(appId)

    suspend fun readWebAppTextFile(appId: String, relPath: String): Result<String> =
        webAppManager.readAppTextFile(appId, relPath)

    suspend fun saveWebAppTextFile(appId: String, relPath: String, content: String): Result<WebAppEntry> =
        webAppManager.writeAppTextFile(appId, relPath, content).onSuccess { updated ->
            _tabs.value.filter { it.url.contains(updated.host, ignoreCase = true) }.forEach { tab ->
                webViewManager.getWebView(tab.id)?.reload()
            }
        }

    fun addWebAppToSpeedDial(entry: WebAppEntry) {
        viewModelScope.launch {
            repo.addSpeedDial(entry.name, entry.launchUrl)
            showMessage("Added \"${entry.name}\" to Speed Dial.")
        }
    }

    fun addWebAppToHomeScreen(entry: WebAppEntry) {
        if (ShortcutManagerCompat.isRequestPinShortcutSupported(app)) {
            val intent = Intent(app, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                data = Uri.parse(entry.launchUrl)
            }
            val info = ShortcutInfoCompat.Builder(app, "nova_webapp_${entry.id}")
                .setShortLabel(entry.name.take(24).ifBlank { "Web App" })
                .setIcon(IconCompat.createWithResource(app, R.mipmap.ic_launcher))
                .setIntent(intent)
                .build()
            ShortcutManagerCompat.requestPinShortcut(app, info, null)
            showMessage("Home screen shortcut requested for \"${entry.name}\".")
        } else {
            showMessage("Pinning shortcuts isn't supported by this launcher.")
        }
    }

    fun deleteWebApp(entry: WebAppEntry) {
        viewModelScope.launch {
            webAppManager.deleteApp(entry.id)
                .onSuccess {
                    // Close tabs pointing to the deleted web app.
                    _tabs.value.filter { it.url.contains(entry.host, ignoreCase = true) }.forEach { tab ->
                        closeTab(tab.id)
                    }
                    // Delete stored site data (cookies, localStorage, IndexedDB) and per-origin permissions.
                    webViewManager.deleteSiteData(entry.host, entry.originUrl) {}
                    siteSettingsStore.resetSite(entry.host)
                    repo.getSitePermission(entry.host)?.let { repo.deleteSitePermission(it) }
                    showMessage("Deleted \"${entry.name}\" and its stored data.")
                }
                .onFailure { showMessage("Delete failed: ${it.message}") }
        }
    }

    // --- Online CodeMirror Text Editor ---

    fun openTextEditor() {
        _currentScreen.value = BrowserScreen.BROWSER
        if (_tabs.value.isEmpty() || _activeTabId.value.isBlank()) {
            openNewTab(url = NovaEditorConstants.EDITOR_URL, isIncognito = false)
        } else {
            loadUrlInActiveTab(NovaEditorConstants.EDITOR_URL)
        }
    }

    fun clearEditorOpenFileRequest() {
        _editorOpenFileRequest.value = null
    }

    fun clearEditorSaveAsRequest() {
        _editorSaveAsRequest.value = null
    }

    fun completeEditorOpenFile(tabId: String, uri: Uri, displayName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val maxBytes = 10L * 1024L * 1024L
                val bytes = app.contentResolver.openInputStream(uri)?.use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > maxBytes) error("File is larger than 10 MB.")
                        out.write(buf, 0, n)
                    }
                    out.toByteArray()
                } ?: error("Could not read selected file.")
                val text = bytes.toString(Charsets.UTF_8)
                val payload = JSONObject()
                    .put("type", "fileOpened")
                    .put("fileName", displayName.ifBlank { "opened.txt" })
                    .put("content", text)
                    .toString()
                webViewManager.sendEditorEvent(tabId, payload)
            }.onFailure { err ->
                showMessage("Open failed: ${err.message}")
            }
        }
    }

    fun completeEditorSaveAs(req: EditorSaveAsRequest, uri: Uri, displayName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val bytes = req.content.toByteArray(Charsets.UTF_8)
                app.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                    out.write(bytes)
                    out.flush()
                } ?: error("Could not write to selected location.")
                val savedName = displayName.ifBlank { req.fileName }
                val payload = JSONObject()
                    .put("type", "savedAs")
                    .put("fileName", savedName)
                    .put("location", "Selected folder")
                    .put("uri", uri.toString())
                    .toString()
                webViewManager.sendEditorEvent(req.tabId, payload)
            }.onFailure { err ->
                showMessage("Save As failed: ${err.message}")
            }
        }
    }

    private fun handleEditorBridgeMessage(tabId: String, rawJson: String, reply: (String) -> Unit) {
        val obj = runCatching { JSONObject(rawJson) }.getOrNull() ?: return
        val id = obj.optString("id", "")
        val action = obj.optString("action", "")
        val s = settings.value

        when (action) {
            "getEditorState" -> {
                val dest = DownloadStorageHelper.describeSaveDestination(
                    s.downloadFolderUri, s.downloadFolderLabel, usedFallback = false
                )
                val payload = JSONObject()
                    .put("type", "editorInit")
                    .put("downloadFolderLabel", dest)
                    .put("isHindi", s.appLanguage == com.python.Nova.model.AppLanguage.HINDI)
                    .put("darkTheme", s.themeMode != com.python.Nova.model.ThemeMode.LIGHT)
                    .toString()
                webViewManager.sendEditorEvent(tabId, payload)
            }
            "notifyUnsavedState" -> {
                editorUnsavedTabs[tabId] = obj.optBoolean("hasUnsaved", false)
            }
            "openFile" -> {
                _editorOpenFileRequest.value = EditorOpenFileRequest(tabId)
            }
            "saveAs" -> {
                val fileName = DownloadStorageHelper.sanitizeDisplayName(
                    obj.optString("fileName", "index.html").ifBlank { "index.html" }
                )
                val mimeType = obj.optString("mimeType", "text/plain").ifBlank { "text/plain" }
                val content = obj.optString("content", "")
                _editorSaveAsRequest.value = EditorSaveAsRequest(tabId, fileName, mimeType, content)
            }
            "saveToDownloads" -> {
                val rawName = obj.optString("fileName", "index.html").ifBlank { "index.html" }
                val fileName = DownloadStorageHelper.sanitizeDisplayName(rawName)
                val content = obj.optString("content", "")
                val mimeType = obj.optString("mimeType", "text/html").ifBlank { "text/plain" }
                val mode = obj.optString("mode", "check")
                viewModelScope.launch(Dispatchers.IO) {
                    val resJson = runCatching {
                        val destLabel = DownloadStorageHelper.describeSaveDestination(
                            s.downloadFolderUri, s.downloadFolderLabel, usedFallback = false
                        )
                        if (mode == "check" && DownloadStorageHelper.fileExistsInConfiguredFolder(app, fileName, s.downloadFolderUri)) {
                            JSONObject()
                                .put("id", id)
                                .put("status", "exists")
                                .put("location", destLabel)
                        } else {
                            val replace = mode == "replace"
                            val saved = DownloadStorageHelper.saveTextWithConflictMode(
                                context = app,
                                text = content,
                                displayName = fileName,
                                mimeType = mimeType,
                                customTreeUri = s.downloadFolderUri,
                                replaceExisting = replace
                            )
                            val finalLoc = DownloadStorageHelper.describeSaveDestination(
                                s.downloadFolderUri, s.downloadFolderLabel, saved.usedFallback
                            )
                            JSONObject()
                                .put("id", id)
                                .put("status", "saved")
                                .put("fileName", saved.savedDisplayName)
                                .put("location", finalLoc)
                                .put("uri", saved.uri.orEmpty())
                                .put("warning", saved.warningMessage.orEmpty())
                        }
                    }.getOrElse { err ->
                        JSONObject()
                            .put("id", id)
                            .put("status", "error")
                            .put("message", err.message ?: "Save failed")
                    }
                    reply(resJson.toString())
                }
            }
            "openSavedFile" -> {
                val uriStr = obj.optString("uri", "")
                if (uriStr.isNotBlank()) {
                    viewModelScope.launch(Dispatchers.Main) {
                        runCatching {
                            val parsed = Uri.parse(uriStr)
                            val openUri = if (parsed.scheme == "file" && !parsed.path.isNullOrBlank()) {
                                FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", File(parsed.path!!))
                            } else parsed
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(openUri, app.contentResolver.getType(openUri) ?: "text/*")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            app.startActivity(intent)
                        }.onFailure {
                            showMessage("No app available to open this file.")
                        }
                    }
                }
            }
            "saveToMyWebApps" -> {
                val rawFileName = obj.optString("fileName", "index.html").ifBlank { "index.html" }
                val appName = obj.optString("appName", "").trim()
                    .ifBlank { rawFileName.substringBeforeLast('.').ifBlank { "My Web App" } }
                    .take(60)
                val content = obj.optString("content", "")
                viewModelScope.launch(Dispatchers.IO) {
                    val resJson = runCatching {
                        val draft = webAppManager.importPastedHtmlToDraft(
                            html = content,
                            name = appName,
                            iconEmoji = "🌐",
                            iconColorArgb = com.python.Nova.model.WEB_APP_ICON_COLORS.first()
                        ).getOrThrow()
                        val saved = webAppManager.saveDraftAsPermanent(
                            draft = draft,
                            name = appName,
                            iconEmoji = draft.iconEmoji,
                            iconColorArgb = draft.iconColorArgb
                        ).getOrThrow()
                        JSONObject()
                            .put("id", id)
                            .put("status", "saved")
                            .put("appId", saved.id)
                            .put("name", saved.name)
                            .put("launchUrl", saved.launchUrl)
                    }.getOrElse { err ->
                        JSONObject()
                            .put("id", id)
                            .put("status", "error")
                            .put("message", err.message ?: "Could not save web app")
                    }
                    reply(resJson.toString())
                }
            }
        }
    }

    override fun onCleared() {
        runCatching { connectivityManager?.unregisterNetworkCallback(networkCallback) }
        dnsTestJob?.cancel()
        proxyTestJob?.cancel()
        tts?.shutdown()
        stopAutoScroll()
        MediaPlaybackService.stop(app)
        webViewManager.destroyAll()
        proxyManager.localProxyServer.stop()
        super.onCleared()
    }
}
