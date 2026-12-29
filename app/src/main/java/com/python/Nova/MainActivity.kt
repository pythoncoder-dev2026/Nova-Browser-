package com.python.Nova

import android.app.KeyguardManager
import android.app.PictureInPictureParams
import android.app.SearchManager
import android.content.BroadcastReceiver
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.view.Display
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.util.Rational
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.webkit.WebChromeClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.python.Nova.browser.BiometricHelper
import com.python.Nova.browser.UrlUtils
import com.python.Nova.download.DownloadStorageHelper
import com.python.Nova.floating.FloatingBrowserService
import com.python.Nova.model.BrowserScreen
import com.python.Nova.model.NOVA_HOME_URL
import com.python.Nova.network.NovaVpnService
import com.python.Nova.notification.NovaNotificationHelper
import com.python.Nova.perf.PerformanceMonitor
import com.python.Nova.ui.components.AppLockOverlay
import com.python.Nova.ui.components.ExitConfirmDialog
import com.python.Nova.ui.components.FindInPageBar
import com.python.Nova.ui.components.LogoVideoPlayerOverlay
import com.python.Nova.ui.components.NetworkErrorBanner
import com.python.Nova.ui.components.NovaDrawerContent
import com.python.Nova.ui.components.NovaOneHandedBottomBar
import com.python.Nova.ui.components.NovaTopBar
import com.python.Nova.ui.components.RendererCrashView
import com.python.Nova.ui.components.SitePermissionDialog
import com.python.Nova.ui.components.SslErrorDialog
import com.python.Nova.ui.screens.AboutScreen
import com.python.Nova.ui.screens.AllSettingsScreen
import com.python.Nova.ui.screens.BookmarksScreen
import com.python.Nova.ui.screens.DownloadsScreen
import com.python.Nova.ui.screens.HistoryScreen
import com.python.Nova.ui.screens.HomeScreen
import com.python.Nova.ui.screens.NetworkSettingsScreen
import com.python.Nova.ui.screens.OfflinePagesScreen
import com.python.Nova.ui.screens.PageToolsSheet
import com.python.Nova.ui.screens.QrGeneratorScreen
import com.python.Nova.ui.screens.QrScannerScreen
import com.python.Nova.ui.screens.ReaderModeScreen
import com.python.Nova.ui.screens.SiteSettingsScreen
import com.python.Nova.ui.screens.SourceViewerScreen
import com.python.Nova.ui.screens.TabSwitcherScreen
import com.python.Nova.ui.screens.UserAgentsScreen
import com.python.Nova.ui.screens.UserScriptsScreen
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.core.content.ContextCompat
import com.python.Nova.model.DEFAULT_TOOLBAR_BUTTONS
import com.python.Nova.ui.components.AutoScrollBar
import com.python.Nova.ui.components.ElementPickerBanner
import com.python.Nova.ui.components.HttpWarningDialog
import com.python.Nova.ui.components.PanicConfirmDialog
import com.python.Nova.ui.components.PasswordSavePromptDialog
import com.python.Nova.ui.components.TranslationBanner
import com.python.Nova.ui.screens.CustomToolbarScreen
import com.python.Nova.ui.screens.DataUsageScreen
import com.python.Nova.ui.screens.ElementBlockerScreen
import com.python.Nova.ui.screens.GesturesSettingsScreen
import com.python.Nova.ui.screens.MediaVaultScreen
import com.python.Nova.ui.screens.PasswordManagerScreen
import com.python.Nova.ui.screens.PdfViewerScreen
import com.python.Nova.ui.screens.SplitScreenView
import com.python.Nova.logging.DevLogger
import com.python.Nova.security.CrashReporter
import com.python.Nova.security.SecurityGuard
import com.python.Nova.ui.components.CrashReportDialog
import com.python.Nova.ui.components.RootWarningDialog
import com.python.Nova.ui.components.TamperBlockedScreen
import com.python.Nova.ui.components.WebpageDownloadDialog
import com.python.Nova.model.AppLanguage
import com.python.Nova.model.AppPermissionKind
import com.python.Nova.ui.components.PermissionRationaleDialog
import com.python.Nova.ui.screens.MyWebAppsScreen
import com.python.Nova.ui.screens.PermissionsSettingsScreen
import com.python.Nova.ui.screens.DeveloperLogsScreen
import com.python.Nova.ui.theme.LocalNovaStrings
import com.python.Nova.ui.theme.stringsFor
import com.python.Nova.ui.theme.NovaBrowserTheme
import com.python.Nova.viewmodel.BrowserViewModel
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {

    private val viewModel: BrowserViewModel by viewModels()
    private var customVideoView by mutableStateOf<View?>(null)
    private var customVideoCallback: WebChromeClient.CustomViewCallback? = null
    private var isInPipMode by mutableStateOf(false)

    private val vpnPrepareLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val granted = result.resultCode == RESULT_OK
        viewModel.markPermissionOutcome(AppPermissionKind.VPN, granted)
        viewModel.refreshAppPermissionStates(this)
        if (granted) {
            NovaVpnService.start(this, viewModel.settings.value.vpnConfigText)
        } else {
            viewModel.showMessage("VPN permission denied. Tunnel remains off.")
        }
    }

    @Volatile
    private var screenWasLockedSinceUnlock: Boolean = false

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                screenWasLockedSinceUnlock = true
                viewModel.lockSensitiveScreens()
            }
        }
    }

    private fun isDeviceCurrentlyLockedOrScreenOff(): Boolean {
        val pm = getSystemService(PowerManager::class.java)
        if (pm != null && !pm.isInteractive) return true
        val km = getSystemService(KeyguardManager::class.java)
        if (km != null && (km.isKeyguardLocked || km.isDeviceLocked)) return true
        return false
    }

    fun markAppUnlockedForScreenSession() {
        screenWasLockedSinceUnlock = false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        PerformanceMonitor.markActivityCreate()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        DevLogger.info("Lifecycle", "MainActivity.onCreate")
        runCatching {
            registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
        }

        handleIncomingIntent(intent)

        setContent {
            NovaBrowserRoot(
                activity = this,
                viewModel = viewModel,
                customVideoView = customVideoView,
                isInPipMode = isInPipMode,
                onEnterPip = { enterBrowserPip() },
                onExitFullscreenVideo = { hideFullscreenVideo() },
                onRequestVpnToggle = { enable -> toggleWireGuardVpn(enable) },
                onSetFullscreenCallbacks = { v, cb ->
                    customVideoView = v
                    customVideoCallback = cb
                }
            )
        }
        PerformanceMonitor.attachJankStats(this)
        PerformanceMonitor.registerFirstFrameListener(this) {
            (application as? NovaApplication)?.triggerDeferredSecurityAndCryptoInit()
            viewModel.onFirstFrameRendered()
        }
        applyPreferredHighRefreshRate()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private var suppressAutoLockUntilMs: Long = 0L

    fun suppressAutoLockBriefly(durationMs: Long = 15_000L) {
        suppressAutoLockUntilMs = System.currentTimeMillis() + durationMs
    }

    private fun applyPreferredHighRefreshRate() {
        runCatching {
            val dm = getSystemService(DisplayManager::class.java) ?: return
            val display = dm.getDisplay(Display.DEFAULT_DISPLAY) ?: return
            val currentMode = display.mode
            val bestMode = display.supportedModes
                .filter {
                    it.physicalWidth == currentMode.physicalWidth &&
                        it.physicalHeight == currentMode.physicalHeight
                }
                .maxByOrNull { it.refreshRate } ?: return
            if (bestMode.refreshRate > 61f) {
                val attrs = window.attributes
                if (attrs.preferredDisplayModeId != bestMode.modeId) {
                    attrs.preferredDisplayModeId = bestMode.modeId
                    window.attributes = attrs
                }
            }
        }
    }

    override fun onPause() {
        DevLogger.info("Lifecycle", "MainActivity.onPause")
        PerformanceMonitor.setJankTrackingEnabled(false)
        runCatching { viewModel.onAppPaused() }
        super.onPause()
    }

    override fun onStop() {
        DevLogger.info("Lifecycle", "MainActivity.onStop")
        super.onStop()
        // Lock again ONLY when the phone screen actually locked or turned off (never on normal app switching/minimising).
        if (!isChangingConfigurations &&
            System.currentTimeMillis() > suppressAutoLockUntilMs &&
            (screenWasLockedSinceUnlock || isDeviceCurrentlyLockedOrScreenOff())
        ) {
            screenWasLockedSinceUnlock = true
            viewModel.lockSensitiveScreens()
        }
    }

    override fun onResume() {
        super.onResume()
        suppressAutoLockUntilMs = 0L
        applyPreferredHighRefreshRate()
        PerformanceMonitor.setJankTrackingEnabled(true)
        runCatching { viewModel.onAppResumed() }
        DevLogger.info("Lifecycle", "MainActivity.onResume")
    }

    override fun onDestroy() {
        DevLogger.info("Lifecycle", "MainActivity.onDestroy")
        PerformanceMonitor.detachJankStats()
        runCatching { unregisterReceiver(screenOffReceiver) }
        super.onDestroy()
    }

    override fun onLowMemory() {
        super.onLowMemory()
        runCatching { viewModel.trimInactiveTabs(aggressive = true) }
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
                level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
                level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> {
                runCatching { viewModel.trimInactiveTabs(aggressive = true) }
            }
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> {
                runCatching { viewModel.trimInactiveTabs(aggressive = false) }
            }
        }
    }

    private fun isSafeExternalUrl(raw: String?): String? {
        if (raw.isNullOrBlank() || raw.length > 4096) return null
        if (raw.any { it.code < 0x20 || it.code == 0x7F }) return null
        val trimmed = raw.trim()
        val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        if (uri.host.isNullOrBlank()) return null
        return trimmed
    }

    private fun sanitizeSearchText(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.filter { it.code >= 0x20 && it.code != 0x7F }.trim().take(2048)
        return cleaned.ifBlank { null }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                val safeUrl = isSafeExternalUrl(intent.dataString)
                if (safeUrl != null) {
                    viewModel.openNewTab(safeUrl, isIncognito = false)
                }
            }
            Intent.ACTION_WEB_SEARCH -> {
                val query = sanitizeSearchText(intent.getStringExtra(SearchManager.QUERY))
                if (query != null) {
                    viewModel.onAddressSubmit(query)
                }
            }
            Intent.ACTION_SEND -> {
                if (intent.type?.startsWith("text/") == true) {
                    val shared = sanitizeSearchText(intent.getStringExtra(Intent.EXTRA_TEXT))
                    if (shared != null) {
                        val safeUrl = isSafeExternalUrl(shared)
                        if (safeUrl != null) {
                            viewModel.openNewTab(safeUrl, isIncognito = false)
                        } else {
                            viewModel.onAddressSubmit(shared)
                        }
                    }
                }
            }
        }
    }

    private fun enterBrowserPip() {
        if (packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            enterPictureInPictureMode(params)
        } else {
            viewModel.showMessage("Picture-in-Picture is not supported on this device.")
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipMode = isInPictureInPictureMode
    }

    private fun hideFullscreenVideo() {
        customVideoCallback?.onCustomViewHidden()
        customVideoCallback = null
        customVideoView = null
    }

    private fun toggleWireGuardVpn(enable: Boolean) {
        if (!enable) {
            NovaVpnService.stop(this)
            return
        }
        val cfg = viewModel.settings.value.vpnConfigText
        if (cfg.isBlank()) {
            viewModel.showMessage("Import or paste a WireGuard configuration first.")
            return
        }
        viewModel.requestVpnEnableWithConflictCheck {
            val prepareIntent = NovaVpnService.prepareVpnIntent(this)
            if (prepareIntent != null) {
                viewModel.showPermissionRationale(
                    kind = AppPermissionKind.VPN,
                    onAllow = {
                        suppressAutoLockBriefly(30_000L)
                        vpnPrepareLauncher.launch(prepareIntent)
                    }
                )
            } else {
                NovaVpnService.start(this, cfg)
            }
        }
    }

    fun openDefaultBrowserSettings() {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
        } else {
            Intent(Settings.ACTION_SETTINGS)
        }
        runCatching { startActivity(intent) }
    }
}

@Composable
private fun NovaBrowserRoot(
    activity: MainActivity,
    viewModel: BrowserViewModel,
    customVideoView: View?,
    isInPipMode: Boolean,
    onEnterPip: () -> Unit,
    onExitFullscreenVideo: () -> Unit,
    onRequestVpnToggle: (Boolean) -> Unit,
    onSetFullscreenCallbacks: (View?, WebChromeClient.CustomViewCallback?) -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val tabs by viewModel.tabs.collectAsStateWithLifecycle()
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val currentScreen by viewModel.currentScreen.collectAsStateWithLifecycle()
    val findInPageVisible by viewModel.findInPageVisible.collectAsStateWithLifecycle()
    val pageToolsVisible by viewModel.pageToolsVisible.collectAsStateWithLifecycle()
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val weather by viewModel.weather.collectAsStateWithLifecycle()
    val rssArticles by viewModel.rssArticles.collectAsStateWithLifecycle()
    val rssLoading by viewModel.rssLoading.collectAsStateWithLifecycle()
    val speedDials by viewModel.speedDials.collectAsStateWithLifecycle()
    val rssFeeds by viewModel.rssFeeds.collectAsStateWithLifecycle()
    val publicBookmarks by viewModel.publicBookmarks.collectAsStateWithLifecycle()
    val privateBookmarks by viewModel.privateBookmarks.collectAsStateWithLifecycle()
    val publicFolders by viewModel.publicFolders.collectAsStateWithLifecycle()
    val privateFolders by viewModel.privateFolders.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val historyTotalCount by viewModel.historyTotalCount.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val offlinePages by viewModel.offlinePages.collectAsStateWithLifecycle()
    val customUserAgents by viewModel.customUserAgents.collectAsStateWithLifecycle()
    val siteUserAgents by viewModel.siteUserAgents.collectAsStateWithLifecycle()
    val userScripts by viewModel.userScripts.collectAsStateWithLifecycle()
    val sitePermissions by viewModel.sitePermissions.collectAsStateWithLifecycle()
    val adWhitelist by viewModel.adWhitelist.collectAsStateWithLifecycle()
    val tabGroups by viewModel.tabGroups.collectAsStateWithLifecycle()
    val proxyStatus by viewModel.proxyStatus.collectAsStateWithLifecycle()
    val vpnStatus by viewModel.vpnStatus.collectAsStateWithLifecycle()
    val torStatus by viewModel.torStatus.collectAsStateWithLifecycle()
    val networkConflictPrompt by viewModel.networkConflictPrompt.collectAsStateWithLifecycle()
    val dnsHealth by viewModel.dnsHealth.collectAsStateWithLifecycle()
    val proxyHealth by viewModel.proxyHealth.collectAsStateWithLifecycle()
    val rssStatuses by viewModel.rssStatuses.collectAsStateWithLifecycle()
    val proxyTesting by viewModel.proxyTesting.collectAsStateWithLifecycle()
    val proxyTestResult by viewModel.proxyTestResult.collectAsStateWithLifecycle()
    val snackbarMsg by viewModel.snackbar.collectAsStateWithLifecycle()
    val sslErrorDialog by viewModel.sslErrorDialog.collectAsStateWithLifecycle()
    val permissionPrompt by viewModel.permissionPrompt.collectAsStateWithLifecycle()
    val pageSourceText by viewModel.pageSourceText.collectAsStateWithLifecycle()
    val readerContent by viewModel.readerContent.collectAsStateWithLifecycle()
    val appUnlocked by viewModel.appUnlocked.collectAsStateWithLifecycle()
    val privateBookmarksUnlocked by viewModel.privateBookmarksUnlocked.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val qrGeneratorContent by viewModel.qrGeneratorContent.collectAsStateWithLifecycle()
    val pendingFileCallback by viewModel.pendingFileCallback.collectAsStateWithLifecycle()

    // Turn 2 states
    val blockedElements by viewModel.blockedElements.collectAsStateWithLifecycle()
    val passwords by viewModel.passwords.collectAsStateWithLifecycle()
    val vaultItems by viewModel.vaultItems.collectAsStateWithLifecycle()
    val siteDataUsage by viewModel.siteDataUsage.collectAsStateWithLifecycle()
    val downloadSpeeds by viewModel.downloadSpeeds.collectAsStateWithLifecycle()
    val passwordsUnlocked by viewModel.passwordsUnlocked.collectAsStateWithLifecycle()
    val vaultUnlocked by viewModel.vaultUnlocked.collectAsStateWithLifecycle()
    val elementPickerActive by viewModel.elementPickerActive.collectAsStateWithLifecycle()
    val lastBlockedElement by viewModel.lastBlockedElementEvent.collectAsStateWithLifecycle()
    val httpWarning by viewModel.httpWarning.collectAsStateWithLifecycle()
    val passwordPrompt by viewModel.passwordPrompt.collectAsStateWithLifecycle()
    val detectedMedia by viewModel.detectedMedia.collectAsStateWithLifecycle()
    val autoScrollActive by viewModel.autoScrollActive.collectAsStateWithLifecycle()
    val translationState by viewModel.translationState.collectAsStateWithLifecycle()
    val translationBannerVisible by viewModel.translationBannerVisible.collectAsStateWithLifecycle()
    val pdfViewerState by viewModel.pdfViewerState.collectAsStateWithLifecycle()
    val panicDialogVisible by viewModel.panicDialogVisible.collectAsStateWithLifecycle()
    val webpageDownloadState by viewModel.webpageDownloadState.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val flightRadarState by viewModel.flightRadarState.collectAsStateWithLifecycle()
    val indiaStocksState by viewModel.indiaStocksState.collectAsStateWithLifecycle()
    val usStocksState by viewModel.usStocksState.collectAsStateWithLifecycle()
    val issRadarState by viewModel.issRadarState.collectAsStateWithLifecycle()
    val siteSettingsState by viewModel.siteSettingsState.collectAsStateWithLifecycle()
    val pendingOsPermission by viewModel.pendingOsPermission.collectAsStateWithLifecycle()
    val siteDataStoreEntries by viewModel.siteDataStoreEntries.collectAsStateWithLifecycle()
    val siteDataStoreLoading by viewModel.siteDataStoreLoading.collectAsStateWithLifecycle()
    val savedWebApps by viewModel.savedWebApps.collectAsStateWithLifecycle()
    val pendingWebAppDraft by viewModel.pendingWebAppDraft.collectAsStateWithLifecycle()
    val rationaleRequest by viewModel.rationaleRequest.collectAsStateWithLifecycle()
    val appPermissionStates by viewModel.appPermissionStates.collectAsStateWithLifecycle()
    val hideKeyboardEvent by viewModel.hideKeyboardEvent.collectAsStateWithLifecycle()
    val isHindi = settings.appLanguage == AppLanguage.HINDI

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val rootView = LocalView.current
    val addressFocusRequester = remember { FocusRequester() }
    var addressBarFocused by remember { mutableStateOf(false) }

    val hideKeyboard: () -> Unit = {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(rootView.windowToken, 0)
    }

    LaunchedEffect(hideKeyboardEvent) {
        if (hideKeyboardEvent > 0) {
            hideKeyboard()
        }
    }
    LaunchedEffect(drawerState.targetValue) {
        if (drawerState.targetValue == DrawerValue.Open) {
            hideKeyboard()
        }
    }

    LaunchedEffect(currentScreen) {
        PerformanceMonitor.setCurrentScreenState(currentScreen.name)
    }
    LaunchedEffect(addressBarFocused) {
        if (addressBarFocused) {
            viewModel.onAddressBarFocused()
        }
    }

    val novaApp = activity.application as? NovaApplication
    val securityStatusFlow = remember(novaApp) { novaApp?.securityStatusFlow }
    val securityStatus = if (securityStatusFlow != null) {
        securityStatusFlow.collectAsStateWithLifecycle().value
    } else {
        remember { SecurityGuard.SecurityStatus() }
    }
    val fastEnter = remember(settings.performanceMode) {
        if (settings.performanceMode) EnterTransition.None else fadeIn(animationSpec = tween(180))
    }
    val fastExit = remember(settings.performanceMode) {
        if (settings.performanceMode) ExitTransition.None else fadeOut(animationSpec = tween(150))
    }
    var rootWarningDismissed by remember { mutableStateOf(false) }
    var showExitDialog by remember { mutableStateOf(false) }
    var showLogoVideo by remember { mutableStateOf(false) }
    val editorOpenRequest by viewModel.editorOpenFileRequest.collectAsStateWithLifecycle()
    val editorSaveAsRequest by viewModel.editorSaveAsRequest.collectAsStateWithLifecycle()
    var pendingCrashReport by remember {
        mutableStateOf(
            if (DevLogger.isEnabled()) CrashReporter.getPendingReport(activity) else null
        )
    }

    // Apply FLAG_SECURE on password, vault, private bookmarks, incognito, and locked screens
    val shouldProtectScreen =
        currentScreen == BrowserScreen.PASSWORDS ||
            currentScreen == BrowserScreen.MEDIA_VAULT ||
            currentScreen == BrowserScreen.PRIVATE_BOOKMARKS ||
            activeTab.isIncognito ||
            (settings.appLockEnabled && !appUnlocked)
    LaunchedEffect(shouldProtectScreen) {
        if (shouldProtectScreen) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    val barAtBottom = settings.effectiveBarAtBottom

    // Track notification permission state and refresh when returning from Android Settings
    var notificationPermissionGranted by remember {
        mutableStateOf(NovaNotificationHelper.hasSystemPermission(context))
    }
    DisposableEffect(activity.lifecycle, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationPermissionGranted = NovaNotificationHelper.hasSystemPermission(context)
                viewModel.refreshAppPermissionStates(activity)
            }
        }
        activity.lifecycle.addObserver(observer)
        onDispose { activity.lifecycle.removeObserver(observer) }
    }

    // Request POST_NOTIFICATIONS on Android 13+ ONLY when user turns Notifications ON in Settings
    val notifPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationPermissionGranted = granted && NovaNotificationHelper.hasSystemPermission(context)
        viewModel.markPermissionOutcome(AppPermissionKind.NOTIFICATIONS, notificationPermissionGranted)
        viewModel.refreshAppPermissionStates(activity)
        if (!granted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            viewModel.showDeniedPermissionGuide(AppPermissionKind.NOTIFICATIONS)
        }
    }

    // Single runtime permission launcher for Settings -> Permissions screen
    var pendingSettingsPermKind by remember { mutableStateOf<AppPermissionKind?>(null) }
    val settingsPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val k = pendingSettingsPermKind
        pendingSettingsPermKind = null
        if (k != null) {
            viewModel.markPermissionOutcome(k, granted)
            if (k == AppPermissionKind.NOTIFICATIONS) {
                notificationPermissionGranted = granted && NovaNotificationHelper.hasSystemPermission(context)
            }
            if (!granted) {
                viewModel.showDeniedPermissionGuide(k)
            }
        }
        viewModel.refreshAppPermissionStates(activity)
    }

    // My Web Apps SAF import/replace/export launchers
    var replaceTargetAppId by remember { mutableStateOf<String?>(null) }
    var exportTargetAppId by remember { mutableStateOf<String?>(null) }

    val webAppImportHtmlLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val name = queryDisplayName(context, uri) ?: "My Web App"
            val rId = replaceTargetAppId
            if (rId != null) {
                replaceTargetAppId = null
                viewModel.replaceWebAppFile(rId, uri, isZip = false)
            } else {
                viewModel.importWebAppHtml(uri, name)
            }
        } else {
            replaceTargetAppId = null
        }
    }
    val webAppImportZipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val name = queryDisplayName(context, uri) ?: "My Web App"
            val rId = replaceTargetAppId
            if (rId != null) {
                replaceTargetAppId = null
                viewModel.replaceWebAppFile(rId, uri, isZip = true)
            } else {
                viewModel.importWebAppZip(uri, name)
            }
        } else {
            replaceTargetAppId = null
        }
    }
    val webAppExportZipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val id = exportTargetAppId
        exportTargetAppId = null
        if (uri != null && id != null) {
            viewModel.exportWebAppToZip(id, uri)
        }
    }

    // Text Editor SAF Open / Save As launchers
    var activeEditorOpenTabId by remember { mutableStateOf<String?>(null) }
    val editorOpenFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val tabId = activeEditorOpenTabId
        activeEditorOpenTabId = null
        if (uri != null && tabId != null) {
            val name = queryDisplayName(context, uri) ?: "opened.txt"
            viewModel.completeEditorOpenFile(tabId, uri, name)
        }
    }
    LaunchedEffect(editorOpenRequest) {
        val req = editorOpenRequest ?: return@LaunchedEffect
        viewModel.clearEditorOpenFileRequest()
        activeEditorOpenTabId = req.tabId
        activity.suppressAutoLockBriefly(60_000L)
        editorOpenFileLauncher.launch(arrayOf("text/*", "application/json", "application/javascript", "application/xml", "*/*"))
    }

    var activeEditorSaveAsReq by remember { mutableStateOf<BrowserViewModel.EditorSaveAsRequest?>(null) }
    val editorSaveAsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val req = activeEditorSaveAsReq
        activeEditorSaveAsReq = null
        if (uri != null && req != null) {
            val name = queryDisplayName(context, uri) ?: req.fileName
            viewModel.completeEditorSaveAs(req, uri, name)
        }
    }
    LaunchedEffect(editorSaveAsRequest) {
        val req = editorSaveAsRequest ?: return@LaunchedEffect
        viewModel.clearEditorSaveAsRequest()
        activeEditorSaveAsReq = req
        activity.suppressAutoLockBriefly(60_000L)
        editorSaveAsLauncher.launch(req.fileName)
    }

    // Persistent SAF folder picker for Download Location
    val downloadFolderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            viewModel.setCustomDownloadFolder(uri)
        }
    }
    val downloadFolderAccessible = remember(settings.downloadFolderUri, currentScreen) {
        settings.downloadFolderUri.isBlank() || DownloadStorageHelper.hasValidTreeAccess(context, settings.downloadFolderUri)
    }

    // Request site-triggered Android runtime permissions only after the user taps Allow
    val osPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val allGranted = results.values.isNotEmpty() && results.values.all { it }
        viewModel.onOsPermissionResult(allGranted)
    }
    LaunchedEffect(pendingOsPermission) {
        val req = pendingOsPermission ?: return@LaunchedEffect
        activity.suppressAutoLockBriefly(30_000L)
        osPermissionLauncher.launch(req.permissions.toTypedArray())
    }

    // PDF file picker for built-in PDF Viewer
    val pdfPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val name = queryDisplayName(context, uri) ?: "document.pdf"
            viewModel.openPdfUri(uri, name)
        }
    }

    // Media Vault file import picker
    val vaultImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val name = queryDisplayName(context, uri) ?: "vault_file"
            val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
            viewModel.importUriIntoVault(uri, name, mime)
        }
    }

    // Zero-permission Photo Picker for custom Home Wallpaper
    val wallpaperPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            scope.launch { viewModel.repo.updateSettings { it.copy(homeWallpaperUri = uri.toString()) } }
            viewModel.showMessage("Custom wallpaper updated.")
        }
    }

    // WebView file upload chooser
    val fileChooserLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        viewModel.clearPendingFileCallback(if (uris.isEmpty()) null else uris.toTypedArray())
    }
    LaunchedEffect(pendingFileCallback) {
        if (pendingFileCallback != null) {
            fileChooserLauncher.launch(arrayOf("*/*"))
        }
    }

    // WireGuard .conf file picker
    val wgConfigLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { text ->
                scope.launch { viewModel.repo.updateSettings { it.copy(vpnConfigText = text) } }
                viewModel.showMessage("WireGuard config imported.")
            }
        }
    }

    // Backup Export & Restore JSON
    val exportBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val json = viewModel.repo.exportBackupJson()
                    context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(json) }
                    viewModel.showMessage("Backup exported successfully.")
                }.onFailure { viewModel.showMessage("Export failed: ${it.message}") }
            }
        }
    }
    val importBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val text = runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
                if (text.isNullOrBlank()) {
                    viewModel.showMessage("Selected backup file is empty.")
                } else {
                    viewModel.repo.importBackupJson(text)
                        .onSuccess { viewModel.showMessage(it) }
                        .onFailure { viewModel.showMessage("Restore failed: ${it.message}") }
                }
            }
        }
    }

    // Voice search launcher
    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        hideKeyboard()
        val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!spoken.isNullOrBlank()) {
            viewModel.onAddressSubmit(spoken)
        }
    }
    val launchVoiceSearch: () -> Unit = {
        hideKeyboard()
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Search ${settings.searchEngine.displayName}")
        }
        runCatching { voiceLauncher.launch(intent) }
            .onFailure { viewModel.showMessage("Voice search is unavailable on this device.") }
    }

    LaunchedEffect(snackbarMsg) {
        val msg = snackbarMsg ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearMessage()
    }

    // Back button handling for address focus, drawer, fullscreen video, sub-screens, and WebView
    BackHandler(enabled = addressBarFocused || customVideoView != null || drawerState.isOpen || currentScreen != BrowserScreen.BROWSER || findInPageVisible || pageToolsVisible || activeTab.url != NOVA_HOME_URL) {
        when {
            addressBarFocused -> hideKeyboard()
            customVideoView != null -> onExitFullscreenVideo()
            drawerState.isOpen -> scope.launch { drawerState.close() }
            else -> {
                hideKeyboard()
                viewModel.goBack()
            }
        }
    }

    CompositionLocalProvider(LocalNovaStrings provides stringsFor(settings.appLanguage)) {
    NovaBrowserTheme(
        themeMode = settings.themeMode,
        scheduledDarkEnabled = settings.scheduledDarkEnabled,
        scheduledDarkStartHour = settings.scheduledDarkStartHour,
        scheduledDarkStartMinute = settings.scheduledDarkStartMinute,
        scheduledDarkEndHour = settings.scheduledDarkEndHour,
        scheduledDarkEndMinute = settings.scheduledDarkEndMinute,
        isIncognito = activeTab.isIncognito
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // App Lock check
            if (settings.appLockEnabled && !appUnlocked) {
                AppLockOverlay(
                    onUnlockClick = {
                        activity.suppressAutoLockBriefly()
                        BiometricHelper.authenticate(
                            activity = activity,
                            title = "Unlock Nova Browser",
                            subtitle = "Confirm your identity to continue",
                            onSuccess = {
                                activity.markAppUnlockedForScreenSession()
                                viewModel.unlockApp()
                            },
                            onError = { viewModel.showMessage(it) }
                        )
                    }
                )
            } else {
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    // Left drawer opens ONLY via the 3-dot button; swipe/tap outside still closes it when open.
                    gesturesEnabled = drawerState.isOpen,
                    drawerContent = {
                        NovaDrawerContent(
                            currentScreen = currentScreen,
                            adBlockedTotal = settings.totalBlockedAds,
                            showHomeItem = barAtBottom,
                            onGoHome = { viewModel.loadUrlInActiveTab(NOVA_HOME_URL) },
                            onNewTab = { viewModel.openNewTab(isIncognito = false) },
                            onNewIncognitoTab = { viewModel.openNewTab(isIncognito = true) },
                            onNavigate = { target ->
                                when (target) {
                                    BrowserScreen.PRIVATE_BOOKMARKS -> {
                                        if (settings.privateBookmarksLocked && !privateBookmarksUnlocked) {
                                            viewModel.navigateTo(target)
                                            activity.suppressAutoLockBriefly()
                                            BiometricHelper.authenticate(
                                                activity = activity,
                                                title = "Private Bookmarks",
                                                subtitle = "Authenticate to unlock",
                                                onSuccess = { viewModel.unlockPrivateBookmarks() },
                                                onError = { viewModel.showMessage(it) }
                                            )
                                        } else viewModel.navigateTo(target)
                                    }
                                    BrowserScreen.PASSWORDS -> {
                                        val evaluated = novaApp?.ensureSecurityEvaluatedSync() ?: securityStatus
                                        viewModel.navigateTo(target)
                                        if (!evaluated.blockSensitiveScreens) {
                                            if (settings.passwordManagerBiometric && !passwordsUnlocked) {
                                                activity.suppressAutoLockBriefly()
                                                BiometricHelper.authenticate(
                                                    activity = activity,
                                                    title = "Password Manager",
                                                    subtitle = "Unlock encrypted logins",
                                                    onSuccess = { viewModel.setPasswordsUnlocked(true) },
                                                    onError = { viewModel.showMessage(it) }
                                                )
                                            } else if (!settings.passwordManagerBiometric) {
                                                viewModel.setPasswordsUnlocked(true)
                                            }
                                        }
                                    }
                                    BrowserScreen.MEDIA_VAULT -> {
                                        val evaluated = novaApp?.ensureSecurityEvaluatedSync() ?: securityStatus
                                        viewModel.navigateTo(target)
                                        if (!evaluated.blockSensitiveScreens && settings.vaultUseBiometric && !vaultUnlocked) {
                                            activity.suppressAutoLockBriefly()
                                            BiometricHelper.authenticate(
                                                activity = activity,
                                                title = "Media Vault",
                                                subtitle = "Unlock hidden encrypted folder",
                                                onSuccess = { viewModel.setVaultUnlocked(true) },
                                                onError = { viewModel.showMessage(it) }
                                            )
                                        }
                                    }
                                    else -> viewModel.navigateTo(target)
                                }
                            },
                            onDownloadWebpage = { viewModel.openWebpageDownloadDialog() },
                            onOpenPageTools = { viewModel.openPageTools(true) },
                            onTranslatePage = { viewModel.translateCurrentPage() },
                            onOpenFloatingWindow = {
                                if (Settings.canDrawOverlays(context)) {
                                    val targetUrl = activeTab.url.takeIf { it != NOVA_HOME_URL && UrlUtils.isSafeNavigableUrl(it) }
                                        ?: settings.searchEngine.homeUrl()
                                    FloatingBrowserService.start(context, targetUrl)
                                    viewModel.showMessage("Floating window opened.")
                                } else {
                                    viewModel.showPermissionRationale(
                                        kind = AppPermissionKind.OVERLAY,
                                        onAllow = {
                                            activity.suppressAutoLockBriefly(30_000L)
                                            viewModel.permissionHelper.openOverlaySettings()
                                        }
                                    )
                                }
                            },
                            onOpenTextEditor = { viewModel.openTextEditor() },
                            onPanicClick = { viewModel.showPanicDialog(true) },
                            onCloseDrawer = { scope.launch { drawerState.close() } }
                        )
                    }
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        when (currentScreen) {
                            BrowserScreen.BROWSER -> {
                                Scaffold(
                                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                                    snackbarHost = {
                                        SnackbarHost(
                                            snackbarHostState,
                                            modifier = Modifier
                                                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                                                .padding(
                                                    bottom = if (!isInPipMode && customVideoView == null) {
                                                        if (barAtBottom) {
                                                            if (addressBarFocused) 58.dp else 110.dp
                                                        } else 12.dp
                                                    } else 0.dp
                                                )
                                        )
                                    },
                                    topBar = {
                                        if (!isInPipMode && customVideoView == null) {
                                            Column {
                                                if (!barAtBottom) {
                                                    NovaTopBar(
                                                        activeTab = activeTab,
                                                        tabCount = tabs.size,
                                                        suggestions = suggestions,
                                                        onMenuClick = {
                                                            hideKeyboard()
                                                            scope.launch { drawerState.open() }
                                                        },
                                                        onAddressSubmit = { viewModel.onAddressSubmit(it) },
                                                        onQueryChanged = { viewModel.onQueryChanged(it) },
                                                        onTabSwitcherClick = {
                                                            hideKeyboard()
                                                            viewModel.captureCurrentPreview()
                                                            viewModel.navigateTo(BrowserScreen.TABS)
                                                        },
                                                        onSwipeTab = { delta -> viewModel.swipeSwitchTab(delta) },
                                                        onVoiceSearchClick = launchVoiceSearch,
                                                        onQrScanClick = {
                                                            hideKeyboard()
                                                            viewModel.navigateTo(BrowserScreen.QR_SCANNER)
                                                        },
                                                        onBackClick = {
                                                            hideKeyboard()
                                                            viewModel.goBack()
                                                        },
                                                        onForwardClick = { viewModel.goForward() },
                                                        onHomeClick = { viewModel.loadUrlInActiveTab(NOVA_HOME_URL) },
                                                        onReloadOrStopClick = {
                                                            if (tabs.isEmpty() || activeTab.url == NOVA_HOME_URL) {
                                                                viewModel.refreshHomeContent()
                                                                viewModel.refreshWidgets()
                                                            } else {
                                                                viewModel.reloadOrStop()
                                                            }
                                                        },
                                                        onExitClick = { showExitDialog = true },
                                                        addressFocusRequester = addressFocusRequester,
                                                        clearFocusSignal = hideKeyboardEvent,
                                                        onAddressFocusChanged = { addressBarFocused = it }
                                                    )
                                                } else {
                                                    Spacer(modifier = Modifier.statusBarsPadding())
                                                }
                                                AnimatedVisibility(visible = findInPageVisible, enter = fastEnter, exit = fastExit) {
                                                    FindInPageBar(
                                                        onSearch = { viewModel.findInPage(it) },
                                                        onPrev = { viewModel.findNext(false) },
                                                        onNext = { viewModel.findNext(true) },
                                                        onClose = { viewModel.setFindInPageVisible(false) }
                                                    )
                                                }
                                                AnimatedVisibility(visible = elementPickerActive, enter = fastEnter, exit = fastExit) {
                                                    ElementPickerBanner(
                                                        canUndo = lastBlockedElement != null,
                                                        onUndo = { viewModel.undoLastBlockedElement() },
                                                        onDone = { viewModel.setElementPickerMode(false) }
                                                    )
                                                }
                                                AnimatedVisibility(visible = translationBannerVisible, enter = fastEnter, exit = fastExit) {
                                                    TranslationBanner(
                                                        state = translationState,
                                                        onShowOriginal = { viewModel.restoreOriginalPageTranslation() },
                                                        onDismiss = { viewModel.dismissTranslationBanner() }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                ) { innerPadding ->
                                    // WebView sits inside a fixed container when the keyboard is closed (NEVER resizes during scroll).
                                    // When the soft keyboard opens, WindowInsets.ime lifts the bottom edge above the keyboard and restores full height on close.
                                    val webContentModifier = if (!isInPipMode && customVideoView == null) {
                                        Modifier
                                            .fillMaxSize()
                                            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                                            .padding(bottom = if (barAtBottom) (if (addressBarFocused) 52.dp else 103.dp) else 0.dp)
                                    } else {
                                        Modifier.fillMaxSize()
                                    }
                                    Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                                        Box(modifier = webContentModifier) {
                                        when {
                                            tabs.isEmpty() || activeTab.url == NOVA_HOME_URL -> {
                                                HomeScreen(
                                                    isIncognito = activeTab.isIncognito,
                                                    settings = settings,
                                                    speedDials = speedDials,
                                                    weather = weather,
                                                    articles = rssArticles,
                                                    rssLoading = rssLoading,
                                                    onOpenUrl = { viewModel.loadUrlInActiveTab(it) },
                                                    onFocusSearch = { runCatching { addressFocusRequester.requestFocus() } },
                                                    onVoiceSearch = launchVoiceSearch,
                                                    onQrScan = { viewModel.navigateTo(BrowserScreen.QR_SCANNER) },
                                                    onAddSpeedDial = { t, u -> scope.launch { viewModel.repo.addSpeedDial(t, u) } },
                                                    onUpdateSpeedDial = { d -> scope.launch { viewModel.repo.updateSpeedDial(d) } },
                                                    onMoveSpeedDial = { d, delta -> scope.launch { viewModel.repo.moveCustomSpeedDial(d, delta) } },
                                                    onDeleteSpeedDial = { d -> scope.launch { viewModel.repo.deleteSpeedDial(d) } },
                                                    onRefreshHome = {
                                                        viewModel.refreshHomeContent()
                                                        viewModel.refreshWidgets()
                                                    },
                                                    onChangeCity = { viewModel.updateWeatherCity(it) },
                                                    onOpenRssSettings = { viewModel.navigateTo(BrowserScreen.SETTINGS) },
                                                    onOpenNetwork = { viewModel.navigateTo(BrowserScreen.NETWORK) },
                                                    onUpdateNotes = { viewModel.updateHomeNotes(it) },
                                                    isOnline = isOnline,
                                                    flightRadarState = flightRadarState,
                                                    indiaStocksState = indiaStocksState,
                                                    usStocksState = usStocksState,
                                                    issRadarState = issRadarState,
                                                    isOnHomeScreen = currentScreen == BrowserScreen.BROWSER && drawerState.isClosed,
                                                    onPollIss = { viewModel.pollIssRadar(forceTrack = false) },
                                                    onRefreshIss = { viewModel.pollIssRadar(forceTrack = true) },
                                                    onRefreshWidgets = { viewModel.refreshWidgets() },
                                                    onLogoClick = { showLogoVideo = true }
                                                )
                                            }
                                            activeTab.rendererCrashed -> {
                                                RendererCrashView(
                                                    onReload = { viewModel.recoverCrashedTab() },
                                                    onGoHome = { viewModel.loadUrlInActiveTab(NOVA_HOME_URL) }
                                                )
                                            }
                                            activeTab.networkError != null -> {
                                                NetworkErrorBanner(
                                                    errorText = activeTab.networkError.orEmpty(),
                                                    failClosed = proxyStatus.active || vpnStatus.isRunning,
                                                    onRetry = { viewModel.reloadOrStop() }
                                                )
                                            }
                                            else -> {
                                                // Live WebView wrapped in SwipeRefreshLayout with zero redundant re-creation/re-configuration per recomposition
                                                val callbacksWithVideo = remember(viewModel) {
                                                    viewModel.webViewCallbacks.copy(
                                                        onShowCustomView = { v, cb -> onSetFullscreenCallbacks(v, cb) },
                                                        onHideCustomView = { onExitFullscreenVideo() }
                                                    )
                                                }
                                                key(activeTab.id) {
                                                    AndroidView(
                                                        factory = { ctx ->
                                                            WebViewSwipeRefreshLayout(ctx).apply {
                                                                onScrollDismissKeyboard = { hideKeyboard() }
                                                                shouldDismissOnScroll = { addressBarFocused }
                                                                setOnRefreshListener {
                                                                    viewModel.reloadOrStop()
                                                                    isRefreshing = false
                                                                }
                                                                val wv = viewModel.webViewManager.getOrCreate(
                                                                    activeTab.id,
                                                                    activeTab.isIncognito,
                                                                    settings,
                                                                    callbacksWithVideo
                                                                )
                                                                (wv.parent as? ViewGroup)?.removeView(wv)
                                                                addView(
                                                                    wv,
                                                                    ViewGroup.LayoutParams(
                                                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                                                        ViewGroup.LayoutParams.MATCH_PARENT
                                                                    )
                                                                )
                                                                tag = activeTab.id
                                                                val currentWvUrl = runCatching { wv.url }.getOrNull()
                                                                val originalWvUrl = runCatching { wv.originalUrl }.getOrNull()
                                                                if (currentWvUrl.isNullOrBlank() &&
                                                                    originalWvUrl.isNullOrBlank() &&
                                                                    activeTab.url != NOVA_HOME_URL &&
                                                                    UrlUtils.isSafeNavigableUrl(activeTab.url)
                                                                ) {
                                                                    viewModel.webViewManager.updateTrackedPageUrl(activeTab.id, activeTab.url)
                                                                    runCatching { wv.loadUrl(activeTab.url) }
                                                                }
                                                                viewModel.webViewManager.setActiveTab(activeTab.id, settings.backgroundAudioEnabled)
                                                            }
                                                        },
                                                        update = { srl ->
                                                            srl.onScrollDismissKeyboard = { hideKeyboard() }
                                                            srl.shouldDismissOnScroll = { addressBarFocused }
                                                            val desiredEnabled = !activeTab.isLoading
                                                            if (srl.isEnabled != desiredEnabled) {
                                                                srl.isEnabled = desiredEnabled
                                                            }
                                                            if (srl.isRefreshing) {
                                                                srl.isRefreshing = false
                                                            }
                                                            if (srl.childCount == 0) {
                                                                runCatching {
                                                                    val wv = viewModel.webViewManager.getOrCreate(
                                                                        activeTab.id,
                                                                        activeTab.isIncognito,
                                                                        settings,
                                                                        callbacksWithVideo
                                                                    )
                                                                    (wv.parent as? ViewGroup)?.removeView(wv)
                                                                    srl.addView(
                                                                        wv,
                                                                        ViewGroup.LayoutParams(
                                                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                                                            ViewGroup.LayoutParams.MATCH_PARENT
                                                                        )
                                                                    )
                                                                    srl.tag = activeTab.id
                                                                }
                                                            }
                                                        },
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }
                                            }
                                        }

                                        // Optional edge-only horizontal swipe strips (OFF by default; never steal vertical or diagonal scrolls)
                                        if (settings.swipeBackForwardEnabled && !isInPipMode && customVideoView == null && tabs.isNotEmpty() && activeTab.url != NOVA_HOME_URL) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomStart)
                                                    .padding(bottom = 24.dp)
                                                    .width(14.dp)
                                                    .fillMaxHeight(0.55f)
                                                    .edgeSwipeGesture(
                                                        key = settings.gestureLeftAction,
                                                        swipeRight = true,
                                                        onTrigger = { viewModel.executeGestureAction(settings.gestureLeftAction) }
                                                    )
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .padding(bottom = 24.dp)
                                                    .width(14.dp)
                                                    .fillMaxHeight(0.55f)
                                                    .edgeSwipeGesture(
                                                        key = settings.gestureRightAction,
                                                        swipeRight = false,
                                                        onTrigger = { viewModel.executeGestureAction(settings.gestureRightAction) }
                                                    )
                                            )
                                        }
                                        }

                                        // Bottom overlay: AutoScrollBar (when active) and bottom address + nav bar (Bottom position or One-handed mode).
                                        if (!isInPipMode && customVideoView == null && (autoScrollActive || barAtBottom)) {
                                            Column(
                                                modifier = Modifier
                                                    .align(Alignment.BottomCenter)
                                                    .fillMaxWidth()
                                                    .let { if (!barAtBottom) it.navigationBarsPadding() else it }
                                            ) {
                                                AnimatedVisibility(visible = autoScrollActive, enter = fastEnter, exit = fastExit) {
                                                    AutoScrollBar(
                                                        speed = settings.autoScrollSpeed,
                                                        onSpeedChange = { s ->
                                                            scope.launch { viewModel.repo.updateSettings { it.copy(autoScrollSpeed = s) } }
                                                        },
                                                        onStop = { viewModel.stopAutoScroll() }
                                                    )
                                                }
                                                if (barAtBottom) {
                                                    NovaOneHandedBottomBar(
                                                        activeTab = activeTab,
                                                        tabCount = tabs.size,
                                                        suggestions = suggestions,
                                                        onMenuClick = {
                                                            hideKeyboard()
                                                            scope.launch { drawerState.open() }
                                                        },
                                                        onBackClick = {
                                                            hideKeyboard()
                                                            viewModel.goBack()
                                                        },
                                                        onForwardClick = { viewModel.goForward() },
                                                        onHomeClick = { viewModel.loadUrlInActiveTab(NOVA_HOME_URL) },
                                                        onReloadOrStopClick = {
                                                            if (tabs.isEmpty() || activeTab.url == NOVA_HOME_URL) {
                                                                viewModel.refreshHomeContent()
                                                                viewModel.refreshWidgets()
                                                            } else {
                                                                viewModel.reloadOrStop()
                                                            }
                                                        },
                                                        onExitClick = { showExitDialog = true },
                                                        onAddressSubmit = { viewModel.onAddressSubmit(it) },
                                                        onQueryChanged = { viewModel.onQueryChanged(it) },
                                                        onTabSwitcherClick = {
                                                            hideKeyboard()
                                                            viewModel.captureCurrentPreview()
                                                            viewModel.navigateTo(BrowserScreen.TABS)
                                                        },
                                                        onSwipeTab = { delta -> viewModel.swipeSwitchTab(delta) },
                                                        onVoiceSearchClick = launchVoiceSearch,
                                                        onQrScanClick = {
                                                            hideKeyboard()
                                                            viewModel.navigateTo(BrowserScreen.QR_SCANNER)
                                                        },
                                                        addressFocusRequester = addressFocusRequester,
                                                        clearFocusSignal = hideKeyboardEvent,
                                                        onAddressFocusChanged = { addressBarFocused = it }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            BrowserScreen.TABS -> TabSwitcherScreen(
                                tabs = tabs,
                                activeTabId = activeTab.id,
                                groups = tabGroups,
                                onSelectTab = { viewModel.selectTab(it) },
                                onCloseTab = { viewModel.closeTab(it) },
                                onNewTab = { inc, gid -> viewModel.openNewTab(isIncognito = inc, groupId = gid) },
                                onCloseAllIncognito = { viewModel.closeAllIncognitoTabs() },
                                onCreateGroup = { n, c -> viewModel.createTabGroup(n, c) },
                                onAssignGroup = { tid, gid -> viewModel.assignTabToGroup(tid, gid) },
                                onBack = { viewModel.goBackToBrowser() }
                            )

                            BrowserScreen.BOOKMARKS -> BookmarksScreen(
                                isPrivate = false,
                                isLocked = false,
                                bookmarks = publicBookmarks,
                                folders = publicFolders,
                                currentUrl = activeTab.url,
                                currentTitle = activeTab.title,
                                onUnlockRequest = {},
                                onOpenUrl = { viewModel.loadUrlInActiveTab(it) },
                                onAddBookmark = { t, u, f -> scope.launch { viewModel.repo.addBookmark(t, u, f, false) } },
                                onDeleteBookmark = { b -> scope.launch { viewModel.repo.deleteBookmark(b) } },
                                onAddFolder = { n -> scope.launch { viewModel.repo.addFolder(n, false) } },
                                onDeleteFolder = { f -> scope.launch { viewModel.repo.deleteFolder(f) } },
                                onBack = { viewModel.goBackToBrowser() }
                            )

                            BrowserScreen.PRIVATE_BOOKMARKS -> BookmarksScreen(
                                isPrivate = true,
                                isLocked = settings.privateBookmarksLocked && !privateBookmarksUnlocked,
                                bookmarks = privateBookmarks,
                                folders = privateFolders,
                                currentUrl = activeTab.url,
                                currentTitle = activeTab.title,
                                onUnlockRequest = {
                                    BiometricHelper.authenticate(
                                        activity = activity,
                                        title = "Private Bookmarks",
                                        subtitle = "Authenticate to unlock",
                                        onSuccess = { viewModel.unlockPrivateBookmarks() },
                                        onError = { viewModel.showMessage(it) }
                                    )
                                },
                                onOpenUrl = { viewModel.loadUrlInActiveTab(it) },
                                onAddBookmark = { t, u, f -> scope.launch { viewModel.repo.addBookmark(t, u, f, true) } },
                                onDeleteBookmark = { b -> scope.launch { viewModel.repo.deleteBookmark(b) } },
                                onAddFolder = { n -> scope.launch { viewModel.repo.addFolder(n, true) } },
                                onDeleteFolder = { f -> scope.launch { viewModel.repo.deleteFolder(f) } },
                                onBack = {
                                    viewModel.lockPrivateBookmarks()
                                    viewModel.goBackToBrowser()
                                }
                            )

                            BrowserScreen.HISTORY -> HistoryScreen(
                                history = history,
                                totalCount = historyTotalCount,
                                onLoadMore = { viewModel.loadMoreHistory() },
                                onOpenUrl = { viewModel.loadUrlInActiveTab(it) },
                                onDeleteItem = { item -> scope.launch { viewModel.repo.deleteHistory(item) } },
                                onClearAll = { scope.launch { viewModel.repo.clearHistory() } },
                                onBack = { viewModel.goBackToBrowser() }
                            )

                            BrowserScreen.DOWNLOADS -> DownloadsScreen(
                                downloads = downloads,
                                speedMap = downloadSpeeds,
                                wifiOnly = settings.downloadsWifiOnly,
                                onToggleWifiOnly = { v -> scope.launch { viewModel.repo.updateSettings { it.copy(downloadsWifiOnly = v) } } },
                                onEnqueueUrl = { url ->
                                    viewModel.enqueueDirectUrlDownload(url)
                                },
                                onPauseDownload = { viewModel.pauseDownload(it) },
                                onResumeDownload = {
                                    viewModel.resumeDownload(it)
                                },
                                onCancelDownload = { viewModel.cancelDownload(it) },
                                onMoveToVault = { viewModel.moveDownloadToVault(it) },
                                onOpenPdf = { file, name -> viewModel.openPdfFile(file, name) },
                                onShareDownload = { file, mime -> viewModel.shareFile(file, mime, "Share download") },
                                onDelete = { d -> scope.launch { viewModel.repo.deleteDownload(d) } },
                                onClearAll = { scope.launch { viewModel.repo.clearDownloads() } },
                                onBack = { viewModel.goBackToBrowser() }
                            )

                            BrowserScreen.OFFLINE_PAGES -> OfflinePagesScreen(
                                pages = offlinePages,
                                onOpenPage = { viewModel.loadOfflineArchive(it) },
                                onSharePage = { viewModel.shareOfflinePage(it) },
                                onDeletePage = { viewModel.deleteOfflinePage(it) },
                                onBack = { viewModel.goBackToBrowser() }
                            )

                            BrowserScreen.USER_AGENTS -> UserAgentsScreen(
                                globalUserAgentId = settings.globalUserAgentId,
                                currentPageUrl = activeTab.url,
                                customUserAgents = customUserAgents,
                                siteRules = siteUserAgents,
                                onApplyGlobal = { id, label -> viewModel.applyGlobalUserAgent(id, label) },
                                onApplySite = { h, id, ua, label -> viewModel.applySiteUserAgent(h, id, ua, label) },
                                onDeleteSiteRule = { h -> scope.launch { viewModel.repo.removeSiteUserAgent(h) } },
                                onAddCustom = { n, ua -> scope.launch { viewModel.repo.addUserAgent(n, ua) } },
                                onUpdateCustom = { ua -> scope.launch { viewModel.repo.updateUserAgent(ua) } },
                                onDeleteCustom = { ua -> scope.launch { viewModel.repo.deleteUserAgent(ua) } },
                                onResetDefault = { viewModel.resetUserAgentToDefault() },
                                onBack = { viewModel.goBackToBrowser() }
                            )

                            BrowserScreen.USER_SCRIPTS -> UserScriptsScreen(
                                scriptsEnabled = settings.userScriptsEnabled,
                                scripts = userScripts,
                                onToggleGlobal = { v -> scope.launch { viewModel.repo.updateSettings { it.copy(userScriptsEnabled = v) } } },
                                onAddScript = { n, p, c -> scope.launch { viewModel.repo.addUserScript(n, p, c, true) } },
                                onUpdateScript = { s -> scope.launch { viewModel.repo.updateUserScript(s) } },
                                onDeleteScript = { s -> scope.launch { viewModel.repo.deleteUserScript(s) } },
                                onBack = { viewModel.goBackToBrowser() }
                            )

                            BrowserScreen.NETWORK -> NetworkSettingsScreen(
                                settings = settings,
                                currentPageUrl = activeTab.url,
                                bundledHostCount = viewModel.adBlocker.bundledHostCount,
                                whitelist = adWhitelist,
                                proxyStatus = proxyStatus,
                                vpnStatus = vpnStatus,
                                torStatus = torStatus,
                                torProxyOverrideSupported = viewModel.torProxyOverrideSupported,
                                dnsHealth = dnsHealth,
                                proxyHealth = proxyHealth,
                                proxyTesting = proxyTesting,
                                proxyTestResult = proxyTestResult,
                                onUpdateSettings = { t -> scope.launch { viewModel.repo.updateSettings(t) } },
                                onToggleTor = { en -> viewModel.toggleTor(en) },
                                onSaveTorConfig = { bridge, custom, exit, auto ->
                                    viewModel.saveTorConfig(bridge, custom, exit, auto)
                                },
                                onNewTorIdentity = { viewModel.newTorIdentity() },
                                onCheckTorConnection = { viewModel.checkTorConnection() },
                                onClearTorLogs = { viewModel.clearTorLogs() },
                                onAddWhitelist = { h -> scope.launch { viewModel.repo.addWhitelistHost(h) } },
                                onRemoveWhitelist = { h -> scope.launch { viewModel.repo.removeWhitelistHost(h) } },
                                onSaveAndTestDns = { mode, url -> viewModel.saveAndTestDns(mode, url) },
                                onSaveAndTestProxy = { proto, h, p, u, pw -> viewModel.saveAndTestProxy(proto, h, p, u, pw) },
                                onTestProxy = { viewModel.testProxy() },
                                onImportWgConfigFile = { wgConfigLauncher.launch(arrayOf("text/*", "*/*")) },
                                onToggleVpn = onRequestVpnToggle,
                                onBack = { viewModel.goBackToBrowser() }
                            )

                            BrowserScreen.SETTINGS -> AllSettingsScreen(
                                settings = settings,
                                rssFeeds = rssFeeds,
                                rssStatuses = rssStatuses,
                                onUpdateSettings = { t -> scope.launch { viewModel.repo.updateSettings(t) } },
                                onAppLockToggled = { enabled ->
                                    scope.launch {
                                        viewModel.repo.updateSettings { it.copy(appLockEnabled = enabled) }
                                        if (enabled) {
                                            activity.markAppUnlockedForScreenSession()
                                            viewModel.unlockApp()
                                        }
                                    }
                                },
                                onPickWallpaper = { wallpaperPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                onClearWallpaper = { scope.launch { viewModel.repo.updateSettings { it.copy(homeWallpaperUri = "") } } },
                                onChangeWeatherCity = { viewModel.updateWeatherCity(it) },
                                onDiscoverAndAddRssFeed = { n, u -> viewModel.discoverAndAddRssFeed(n, u) },
                                onTestRssFeed = { f -> viewModel.testRssFeed(f) },
                                onToggleRssFeed = { f, en -> scope.launch { viewModel.repo.updateRssFeed(f.copy(enabled = en)); viewModel.refreshHomeContent() } },
                                onDeleteRssFeed = { f -> scope.launch { viewModel.repo.deleteRssFeed(f); viewModel.refreshHomeContent() } },
                                onUpdateHomeWidgets = { widgets -> viewModel.updateHomeWidgets(widgets) },
                                onUpdateWidgetConfig = { sk, ins, uss, wz ->
                                    viewModel.updateWidgetConfig(sk, ins, uss, wz)
                                },
                                onOpenDefaultBrowserSettings = { activity.openDefaultBrowserSettings() },
                                onOpenSitePermissions = { viewModel.navigateTo(BrowserScreen.SITE_PERMISSIONS) },
                                onOpenPermissions = {
                                    viewModel.refreshAppPermissionStates(activity)
                                    viewModel.navigateTo(BrowserScreen.PERMISSIONS)
                                },
                                onOpenPasswords = {
                                    val evaluated = novaApp?.ensureSecurityEvaluatedSync() ?: securityStatus
                                    viewModel.navigateTo(BrowserScreen.PASSWORDS)
                                    if (!evaluated.blockSensitiveScreens) {
                                        if (settings.passwordManagerBiometric && !passwordsUnlocked) {
                                            activity.suppressAutoLockBriefly()
                                            BiometricHelper.authenticate(
                                                activity = activity,
                                                title = "Password Manager",
                                                subtitle = "Unlock encrypted logins",
                                                onSuccess = { viewModel.setPasswordsUnlocked(true) },
                                                onError = { viewModel.showMessage(it) }
                                            )
                                        } else if (!settings.passwordManagerBiometric) {
                                            viewModel.setPasswordsUnlocked(true)
                                        }
                                    }
                                },
                                onOpenMediaVault = {
                                    novaApp?.ensureSecurityEvaluatedSync()
                                    viewModel.navigateTo(BrowserScreen.MEDIA_VAULT)
                                },
                                onOpenElementBlocker = { viewModel.navigateTo(BrowserScreen.ELEMENT_BLOCKER) },
                                onOpenDataUsage = { viewModel.navigateTo(BrowserScreen.DATA_USAGE) },
                                onOpenCustomToolbar = { viewModel.navigateTo(BrowserScreen.CUSTOM_TOOLBAR) },
                                onOpenGestures = { viewModel.navigateTo(BrowserScreen.GESTURES) },
                                onOpenSplitScreen = { viewModel.navigateTo(BrowserScreen.SPLIT_SCREEN) },
                                onPanicWipe = { viewModel.showPanicDialog(true) },
                                onExportBackup = { viewModel.exportBackupToConfiguredFolder() },
                                onImportBackup = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                                onClearAllData = { viewModel.clearAllData() },
                                onOpenAbout = { viewModel.navigateTo(BrowserScreen.ABOUT) },
                                onPickDownloadFolder = {
                                    activity.suppressAutoLockBriefly(30_000L)
                                    val initialUri = settings.downloadFolderUri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
                                    downloadFolderLauncher.launch(initialUri)
                                },
                                onResetDownloadFolder = { viewModel.resetDownloadFolder() },
                                downloadFolderAccessible = downloadFolderAccessible,
                                notificationPermissionGranted = notificationPermissionGranted,
                                onToggleNotificationsMaster = { enabled ->
                                    scope.launch { viewModel.repo.updateSettings { it.copy(notificationsEnabled = enabled) } }
                                    if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        val granted = NovaNotificationHelper.hasSystemPermission(context)
                                        notificationPermissionGranted = granted
                                        if (!granted) {
                                            viewModel.showPermissionRationale(
                                                kind = AppPermissionKind.NOTIFICATIONS,
                                                onAllow = {
                                                    activity.suppressAutoLockBriefly(30_000L)
                                                    notifPermLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                                                }
                                            )
                                        }
                                    } else {
                                        notificationPermissionGranted = NovaNotificationHelper.hasSystemPermission(context)
                                    }
                                },
                                onOpenNotificationSystemSettings = {
                                    activity.suppressAutoLockBriefly(30_000L)
                                    NovaNotificationHelper.openAppNotificationSettings(context)
                                },
                                onBack = { viewModel.goBackToBrowser() }
                            )

                            BrowserScreen.QR_SCANNER -> QrScannerScreen(
                                onResult = { decoded ->
                                    viewModel.onAddressSubmit(decoded)
                                    viewModel.showMessage("Scanned: $decoded")
                                },
                                onBack = { viewModel.goBackToBrowser() }
                            )

                            BrowserScreen.QR_GENERATOR -> QrGeneratorScreen(
                                initialContent = qrGeneratorContent,
                                onShareBitmapFile = { f -> viewModel.shareFile(f, "image/png", "Share QR Code") },
                                onBack = { viewModel.goBackToBrowser() }
                            )

                            BrowserScreen.SOURCE_VIEWER -> SourceViewerScreen(
                                url = activeTab.url,
                                source = pageSourceText,
                                onBack = { viewModel.goBackToBrowser() }
                            )

                            BrowserScreen.READER_MODE -> ReaderModeScreen(
                                content = readerContent,
                                isSpeaking = isSpeaking,
                                onToggleReadAloud = { viewModel.toggleReadAloud(it) },
                                onShare = { viewModel.shareText(it) },
                                onBack = { viewModel.goBackToBrowser() }
                            )

                            BrowserScreen.SITE_PERMISSIONS -> SiteSettingsScreen(
                                state = siteSettingsState,
                                dataStoreEntries = siteDataStoreEntries,
                                dataStoreLoading = siteDataStoreLoading,
                                currentPageUrl = activeTab.url,
                                onSetPermDefault = { type, def -> viewModel.setSitePermDefault(type, def) },
                                onSetSitePermRule = { host, type, v -> viewModel.setSitePermRule(host, type, v) },
                                onResetAllPermRules = { type -> viewModel.resetAllSitePermRules(type) },
                                onSetContentDefault = { type, en -> viewModel.setSiteContentDefault(type, en) },
                                onSetSiteContentOverride = { host, type, v -> viewModel.setSiteContentOverride(host, type, v) },
                                onResetAllContentRules = { type -> viewModel.resetAllSiteContentRules(type) },
                                onRefreshDataStore = { viewModel.refreshSiteDataStore() },
                                onDeleteSingleSiteData = { entry -> viewModel.deleteSingleSiteData(entry) },
                                onDeleteAllSiteData = { viewModel.deleteAllSiteDataStore() },
                                onBack = { viewModel.navigateTo(BrowserScreen.SETTINGS) }
                            )

                            BrowserScreen.ABOUT -> AboutScreen(
                                onOpenDeveloperLogs = { viewModel.navigateTo(BrowserScreen.DEVELOPER_LOGS) },
                                onRequestInstallPermission = {
                                    viewModel.showPermissionRationale(
                                        kind = AppPermissionKind.INSTALL_UPDATES,
                                        onAllow = {
                                            activity.suppressAutoLockBriefly(30_000L)
                                            viewModel.permissionHelper.openSystemSettingsFor(AppPermissionKind.INSTALL_UPDATES)
                                        }
                                    )
                                },
                                onBack = { viewModel.navigateTo(BrowserScreen.SETTINGS) }
                            )

                            BrowserScreen.DEVELOPER_LOGS -> DeveloperLogsScreen(
                                loggingEnabled = settings.devLogsEnabled,
                                onToggleLogging = { enabled ->
                                    scope.launch { viewModel.repo.updateSettings { it.copy(devLogsEnabled = enabled) } }
                                },
                                onMessage = { viewModel.showMessage(it) },
                                onBack = { viewModel.navigateTo(BrowserScreen.ABOUT) }
                            )

                            BrowserScreen.PASSWORDS -> if (securityStatus.blockSensitiveScreens) {
                                TamperBlockedScreen(
                                    title = "Password Manager",
                                    reasons = securityStatus.tamperReasons,
                                    onBack = { viewModel.goBackToBrowser() }
                                )
                            } else {
                                PasswordManagerScreen(
                                    isUnlocked = passwordsUnlocked,
                                    passwords = passwords,
                                    currentPageUrl = activeTab.url,
                                    isCurrentTabIncognito = activeTab.isIncognito,
                                    onRequestUnlock = {
                                        activity.suppressAutoLockBriefly()
                                        BiometricHelper.authenticate(
                                            activity = activity,
                                            title = "Password Manager",
                                            subtitle = "Authenticate to view & autofill logins",
                                            onSuccess = { viewModel.setPasswordsUnlocked(true) },
                                            onError = { viewModel.showMessage(it) }
                                        )
                                    },
                                    onSavePassword = { origin, u, p, t -> viewModel.saveOrUpdatePassword(origin, u, p, t) },
                                    onUpdatePassword = { entry, u, p, t -> viewModel.updateExistingPassword(entry, u, p, t) },
                                    onDeletePassword = { entry -> scope.launch { viewModel.repo.deletePasswordEntry(entry) } },
                                    onAutofillEntry = { entry -> viewModel.autofillPasswordEntry(entry) },
                                    onMessage = { viewModel.showMessage(it) },
                                    onBack = {
                                        viewModel.setPasswordsUnlocked(false)
                                        viewModel.goBackToBrowser()
                                    }
                                )
                            }

                            BrowserScreen.MEDIA_VAULT -> if (securityStatus.blockSensitiveScreens) {
                                TamperBlockedScreen(
                                    title = "Media Vault",
                                    reasons = securityStatus.tamperReasons,
                                    onBack = { viewModel.goBackToBrowser() }
                                )
                            } else {
                                MediaVaultScreen(
                                    isUnlocked = vaultUnlocked,
                                    hasPinSet = settings.vaultPinHash.isNotBlank(),
                                    items = vaultItems,
                                    onBiometricUnlock = {
                                        activity.suppressAutoLockBriefly()
                                        BiometricHelper.authenticate(
                                            activity = activity,
                                            title = "Media Vault",
                                            subtitle = "Unlock hidden encrypted folder",
                                            onSuccess = { viewModel.setVaultUnlocked(true) },
                                            onError = { viewModel.showMessage(it) }
                                        )
                                    },
                                    onVerifyPin = { pin -> viewModel.verifyVaultPin(pin) },
                                    onSetPin = { pin -> viewModel.setVaultPin(pin) },
                                    onImportFileClick = {
                                        activity.suppressAutoLockBriefly(60_000L)
                                        vaultImportLauncher.launch(arrayOf("*/*"))
                                    },
                                    onExportItem = { item -> viewModel.exportVaultItemAndShare(item) },
                                    onOpenPdfItem = { item -> viewModel.openVaultPdf(item) },
                                    onDeleteItem = { item -> viewModel.deleteVaultItem(item) },
                                    onBack = {
                                        viewModel.setVaultUnlocked(false)
                                        viewModel.goBackToBrowser()
                                    }
                                )
                            }

                            BrowserScreen.ELEMENT_BLOCKER -> ElementBlockerScreen(
                                rules = blockedElements,
                                currentHost = UrlUtils.extractHost(activeTab.url).orEmpty(),
                                onStartPickerOnCurrentSite = {
                                    viewModel.goBackToBrowser()
                                    viewModel.setElementPickerMode(true)
                                },
                                onDeleteRule = { viewModel.deleteBlockedElementRule(it) },
                                onClearHost = { viewModel.clearBlockedElementsForHost(it) },
                                onBack = { viewModel.goBackToBrowser() }
                            )

                            BrowserScreen.DATA_USAGE -> DataUsageScreen(
                                usage = siteDataUsage,
                                onClearAll = { scope.launch { viewModel.repo.clearDataUsage() } },
                                onBack = { viewModel.goBackToBrowser() }
                            )

                            BrowserScreen.SPLIT_SCREEN -> SplitScreenView(
                                initialTopUrl = activeTab.url.takeIf { it != NOVA_HOME_URL } ?: "https://www.wikipedia.org",
                                initialBottomUrl = settings.searchEngine.homeUrl(),
                                searchEngine = settings.searchEngine,
                                javaScriptEnabled = settings.javaScriptEnabled,
                                blockImages = settings.dataSaverBlockImages,
                                onBack = { viewModel.goBackToBrowser() }
                            )

                            BrowserScreen.PDF_VIEWER -> PdfViewerScreen(
                                state = pdfViewerState,
                                onPickPdfClick = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                                onShareFile = { f -> viewModel.shareFile(f, "application/pdf", "Share PDF") },
                                onBack = { viewModel.goBackToBrowser() }
                            )

                            BrowserScreen.CUSTOM_TOOLBAR -> CustomToolbarScreen(
                                currentButtons = settings.toolbarActions(),
                                onSaveButtons = { viewModel.saveCustomToolbar(it) },
                                onResetDefault = { viewModel.saveCustomToolbar(DEFAULT_TOOLBAR_BUTTONS) },
                                onBack = { viewModel.goBackToBrowser() }
                            )

                            BrowserScreen.GESTURES -> GesturesSettingsScreen(
                                settings = settings,
                                onUpdateSettings = { t -> scope.launch { viewModel.repo.updateSettings(t) } },
                                onBack = { viewModel.goBackToBrowser() }
                            )

                            BrowserScreen.MY_WEB_APPS -> MyWebAppsScreen(
                                apps = savedWebApps,
                                pendingDraft = pendingWebAppDraft,
                                isHindi = isHindi,
                                onImportHtmlClick = {
                                    replaceTargetAppId = null
                                    activity.suppressAutoLockBriefly(60_000L)
                                    webAppImportHtmlLauncher.launch(arrayOf("text/html", "application/xhtml+xml", "*/*"))
                                },
                                onImportZipClick = {
                                    replaceTargetAppId = null
                                    activity.suppressAutoLockBriefly(60_000L)
                                    webAppImportZipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*"))
                                },
                                onCreateFromPastedHtml = { html, name, emoji, color, runNow ->
                                    viewModel.createWebAppFromPastedHtml(html, name, emoji, color, runNow)
                                },
                                onSaveDraft = { draft, name, emoji, color, runAfter ->
                                    viewModel.saveWebAppDraft(draft, name, emoji, color, runAfter)
                                },
                                onRunDraftWithoutSaving = { draft -> viewModel.runWebAppDraftWithoutSaving(draft) },
                                onDiscardDraft = { draft -> viewModel.discardWebAppDraft(draft) },
                                onRunApp = { app -> viewModel.runWebApp(app) },
                                onRenameApp = { app, name, emoji, color -> viewModel.renameWebApp(app, name, emoji, color) },
                                onDuplicateApp = { app -> viewModel.duplicateWebApp(app) },
                                onReplaceAppHtml = { app ->
                                    replaceTargetAppId = app.id
                                    activity.suppressAutoLockBriefly(60_000L)
                                    webAppImportHtmlLauncher.launch(arrayOf("text/html", "application/xhtml+xml", "*/*"))
                                },
                                onReplaceAppZip = { app ->
                                    replaceTargetAppId = app.id
                                    activity.suppressAutoLockBriefly(60_000L)
                                    webAppImportZipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*"))
                                },
                                onExportAppZip = { app ->
                                    exportTargetAppId = app.id
                                    activity.suppressAutoLockBriefly(60_000L)
                                    val safeFile = app.name.replace(Regex("""[^a-zA-Z0-9._-]"""), "_").take(40).ifBlank { "webapp" }
                                    webAppExportZipLauncher.launch("$safeFile.zip")
                                },
                                onAddToSpeedDial = { app -> viewModel.addWebAppToSpeedDial(app) },
                                onAddToHomeScreen = { app -> viewModel.addWebAppToHomeScreen(app) },
                                onDeleteApp = { app -> viewModel.deleteWebApp(app) },
                                onListFiles = { id -> viewModel.listWebAppFiles(id) },
                                onReadFile = { id, path -> viewModel.readWebAppTextFile(id, path) },
                                onSaveFile = { id, path, content -> viewModel.saveWebAppTextFile(id, path, content) },
                                onBack = { viewModel.goBackToBrowser() }
                            )

                            BrowserScreen.PERMISSIONS -> {
                                LaunchedEffect(settings.downloadFolderUri, settings.notificationsEnabled) {
                                    viewModel.refreshAppPermissionStates(activity)
                                }
                                PermissionsSettingsScreen(
                                    items = appPermissionStates,
                                    isHindi = isHindi,
                                    onRefresh = { viewModel.refreshAppPermissionStates(activity) },
                                    onRequestPermission = { kind ->
                                        val manifestPerm = when (kind) {
                                            AppPermissionKind.CAMERA -> android.Manifest.permission.CAMERA
                                            AppPermissionKind.MICROPHONE -> android.Manifest.permission.RECORD_AUDIO
                                            AppPermissionKind.LOCATION -> android.Manifest.permission.ACCESS_COARSE_LOCATION
                                            AppPermissionKind.NOTIFICATIONS ->
                                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                    android.Manifest.permission.POST_NOTIFICATIONS
                                                } else null
                                            else -> null
                                        }
                                        if (manifestPerm != null) {
                                            viewModel.showPermissionRationale(
                                                kind = kind,
                                                onAllow = {
                                                    pendingSettingsPermKind = kind
                                                    activity.suppressAutoLockBriefly(30_000L)
                                                    settingsPermLauncher.launch(manifestPerm)
                                                }
                                            )
                                        } else {
                                            activity.suppressAutoLockBriefly(30_000L)
                                            viewModel.permissionHelper.openSystemSettingsFor(kind)
                                        }
                                    },
                                    onOpenSystemSettings = { kind ->
                                        activity.suppressAutoLockBriefly(30_000L)
                                        if (kind == AppPermissionKind.VPN) {
                                            onRequestVpnToggle(true)
                                        } else {
                                            viewModel.permissionHelper.openSystemSettingsFor(kind)
                                        }
                                    },
                                    onOpenSiteSettings = { viewModel.navigateTo(BrowserScreen.SITE_PERMISSIONS) },
                                    onPickDownloadFolder = {
                                        activity.suppressAutoLockBriefly(30_000L)
                                        val initialUri = settings.downloadFolderUri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
                                        downloadFolderLauncher.launch(initialUri)
                                    },
                                    onResetDownloadFolder = {
                                        viewModel.resetDownloadFolder()
                                        viewModel.refreshAppPermissionStates(activity)
                                    },
                                    onBack = { viewModel.navigateTo(BrowserScreen.SETTINGS) }
                                )
                            }
                        }
                    }
                }

                // Fullscreen HTML5 video overlay
                if (customVideoView != null) {
                    AndroidView(
                        factory = { ctx ->
                            FrameLayout(ctx).apply {
                                setBackgroundColor(android.graphics.Color.BLACK)
                            }
                        },
                        update = { container ->
                            container.removeAllViews()
                            (customVideoView.parent as? ViewGroup)?.removeView(customVideoView)
                            container.addView(
                                customVideoView,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            )
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Page Tools Bottom Sheet
                if (pageToolsVisible) {
                    val desktopStatus = remember(activeTab.id, activeTab.url, activeTab.isDesktopMode, siteSettingsState, siteUserAgents, customUserAgents, settings.globalUserAgentId) {
                        viewModel.effectiveDesktopStatus(activeTab)
                    }
                    PageToolsSheet(
                        activeTab = activeTab,
                        isSpeaking = isSpeaking,
                        autoScrollActive = autoScrollActive,
                        cookieBannerHidingEnabled = settings.cookieBannerHidingEnabled,
                        detectedMedia = detectedMedia,
                        desktopModeActive = desktopStatus.isActive,
                        desktopModeSource = desktopStatus.sourceLabel,
                        onDismiss = { viewModel.openPageTools(false) },
                        onBookmark = { viewModel.toggleBookmarkCurrentPage(false) },
                        onPrivateBookmark = { viewModel.toggleBookmarkCurrentPage(true) },
                        onToggleDesktop = { viewModel.toggleDesktopMode() },
                        onFindInPage = { viewModel.setFindInPageVisible(true) },
                        onTextZoomChange = { viewModel.setTextZoom(it) },
                        onReaderMode = { viewModel.openReaderMode() },
                        onReadAloud = { viewModel.toggleReadAloud() },
                        onSavePdf = { viewModel.savePageAsPdf(activity) },
                        onOpenPdfViewer = { viewModel.navigateTo(BrowserScreen.PDF_VIEWER) },
                        onSaveOffline = { viewModel.savePageOffline() },
                        onScreenshot = { viewModel.saveFullPageScreenshot() },
                        onViewSource = { viewModel.openSourceViewer() },
                        onQrScan = { viewModel.navigateTo(BrowserScreen.QR_SCANNER) },
                        onQrGenerate = { viewModel.openQrGenerator() },
                        onVoiceSearch = launchVoiceSearch,
                        onShare = { viewModel.shareText(activeTab.url) },
                        onAddToHome = { viewModel.addCurrentPageToHomeScreen() },
                        onPiP = onEnterPip,
                        onStartElementPicker = { viewModel.setElementPickerMode(true) },
                        onToggleCookieBannerHiding = {
                            scope.launch { viewModel.repo.updateSettings { it.copy(cookieBannerHidingEnabled = !it.cookieBannerHidingEnabled) } }
                        },
                        onTranslateToHindi = { viewModel.translateCurrentPage("hi") },
                        onTranslateToEnglish = { viewModel.translateCurrentPage("en") },
                        onShowOriginal = { viewModel.restoreOriginalPageTranslation() },
                        onToggleAutoScroll = { viewModel.toggleAutoScroll() },
                        onSplitScreen = { viewModel.navigateTo(BrowserScreen.SPLIT_SCREEN) },
                        onVideoSpeedChange = { viewModel.setActiveVideoSpeed(it) },
                        onSkipMedia = { viewModel.skipActiveMedia(it) },
                        onDownloadDetectedMedia = { media ->
                            viewModel.enqueueDownload(media.url, "", "", media.mimeType, 0L)
                        },
                        onPanicClick = { viewModel.showPanicDialog(true) }
                    )
                }

                sslErrorDialog?.let { dlg ->
                    SslErrorDialog(state = dlg, onDismiss = { viewModel.dismissSslDialog() })
                }

                networkConflictPrompt?.let { prompt ->
                    AlertDialog(
                        onDismissRequest = { viewModel.dismissNetworkConflict() },
                        title = { Text(prompt.title) },
                        text = { Text(prompt.message) },
                        confirmButton = {
                            TextButton(onClick = { viewModel.confirmNetworkConflict() }) {
                                Text("Switch")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { viewModel.dismissNetworkConflict() }) {
                                Text("Cancel")
                            }
                        }
                    )
                }

                permissionPrompt?.let { prompt ->
                    SitePermissionDialog(prompt = prompt, onResolve = { allow, remember ->
                        viewModel.resolvePermissionPrompt(allow, remember)
                    })
                }

                rationaleRequest?.let { req ->
                    PermissionRationaleDialog(
                        request = req,
                        isHindi = isHindi,
                        onAllow = { req.onAllow() },
                        onOpenSettings = { req.onOpenSettings?.invoke() },
                        onDismiss = { viewModel.dismissRationaleRequest() }
                    )
                }

                httpWarning?.let { warn ->
                    HttpWarningDialog(
                        state = warn,
                        onProceed = { viewModel.proceedHttpWarning() },
                        onCancel = { viewModel.dismissHttpWarning() }
                    )
                }

                passwordPrompt?.let { prompt ->
                    PasswordSavePromptDialog(
                        prompt = prompt,
                        onSave = { viewModel.confirmSavePasswordPrompt() },
                        onDismiss = { viewModel.dismissPasswordPrompt() }
                    )
                }

                if (panicDialogVisible) {
                    PanicConfirmDialog(
                        onConfirm = { viewModel.performPanicWipe() },
                        onDismiss = { viewModel.showPanicDialog(false) }
                    )
                }

                if (showExitDialog) {
                    ExitConfirmDialog(
                        onClearAllDataAndExit = {
                            showExitDialog = false
                            viewModel.clearAllDataForExit {
                                activity.finishAndRemoveTask()
                            }
                        },
                        onCloseOnly = {
                            showExitDialog = false
                            activity.finishAndRemoveTask()
                        },
                        onDismiss = { showExitDialog = false }
                    )
                }

                WebpageDownloadDialog(
                    state = webpageDownloadState,
                    onFileNameChange = { viewModel.updateWebpageDownloadFileName(it) },
                    onFormatSelect = { viewModel.selectWebpageDownloadFormat(it) },
                    onToggleLazyScroll = { viewModel.toggleWebpageDownloadLazyScroll(it) },
                    onConfirmSave = { viewModel.confirmStartWebpageDownload() },
                    onConfirmIncognito = { viewModel.proceedIncognitoWebpageDownload() },
                    onCancel = { viewModel.cancelWebpageDownload() }
                )

                if (securityStatus.rootedWarning && !rootWarningDismissed) {
                    RootWarningDialog(onDismiss = { rootWarningDismissed = true })
                }

                pendingCrashReport?.let { report ->
                    CrashReportDialog(
                        report = report,
                        onCopy = {
                            runCatching {
                                val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                cm?.setPrimaryClip(android.content.ClipData.newPlainText("Nova Crash Report", report))
                            }
                            viewModel.showMessage("Crash report copied")
                        },
                        onDismiss = {
                            CrashReporter.clearPendingReport(activity)
                            pendingCrashReport = null
                        }
                    )
                }
            }

            // Blue light filter warm overlay (omitted completely with zero extra layers when disabled)
            if (settings.blueLightFilterEnabled && settings.blueLightIntensity > 0f) {
                val filterColor = Color(0xFFFF8A00).copy(alpha = settings.blueLightIntensity.coerceIn(0f, 0.55f))
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind { drawRect(color = filterColor) }
                )
            }

            // Full-screen home logo video overlay (hides address bar, bottom bar, status bar, and navigation bar)
            if (showLogoVideo) {
                LogoVideoPlayerOverlay(
                    activity = activity,
                    onDismiss = { showLogoVideo = false }
                )
            }
        }
    }
    }
}

/**
 * SwipeRefreshLayout tuned for WebView:
 * - Only intercepts downward drags starting when WebView is strictly at the very top (scrollY == 0 && !canScrollVertically(-1)).
 * - Rejects normal mid-page scrolling, nested containers, slightly diagonal swipes (dx > dy * 0.5), upward scrolls, and multi-touch.
 */
private class WebViewSwipeRefreshLayout(context: android.content.Context) : SwipeRefreshLayout(context) {
    private val touchSlop = android.view.ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var imeDownY = 0f
    private var hidImeThisDrag = false
    private var gestureRejected = false

    var onScrollDismissKeyboard: (() -> Unit)? = null
    var shouldDismissOnScroll: (() -> Boolean)? = null

    init {
        isNestedScrollingEnabled = false
        setOnChildScrollUpCallback { _, _ ->
            val child = getChildAt(0) as? android.webkit.WebView
            child != null && (child.scrollY > 0 || child.canScrollVertically(-1))
        }
    }

    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        when (ev.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> {
                imeDownY = ev.y
                hidImeThisDrag = false
                if (shouldDismissOnScroll?.invoke() == true) {
                    onScrollDismissKeyboard?.invoke()
                    hidImeThisDrag = true
                }
            }
            android.view.MotionEvent.ACTION_MOVE -> {
                if (!hidImeThisDrag) {
                    val dy = kotlin.math.abs(ev.y - imeDownY)
                    if (dy > touchSlop * 2.5f) {
                        val imeVisible = ViewCompat.getRootWindowInsets(this)
                            ?.isVisible(WindowInsetsCompat.Type.ime()) == true
                        if (imeVisible || shouldDismissOnScroll?.invoke() == true) {
                            hidImeThisDrag = true
                            onScrollDismissKeyboard?.invoke()
                        }
                    }
                }
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun onInterceptTouchEvent(ev: android.view.MotionEvent): Boolean {
        val child = getChildAt(0) as? android.webkit.WebView ?: return false
        when (ev.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                gestureRejected = child.scrollY > 0 || child.canScrollVertically(-1)
                return if (gestureRejected) false else super.onInterceptTouchEvent(ev)
            }
            android.view.MotionEvent.ACTION_POINTER_DOWN -> {
                gestureRejected = true
                return false
            }
            android.view.MotionEvent.ACTION_MOVE -> {
                if (gestureRejected || child.scrollY > 0 || child.canScrollVertically(-1)) {
                    gestureRejected = true
                    return false
                }
                val dx = kotlin.math.abs(ev.x - downX)
                val dy = ev.y - downY
                // Reject upward scrolls and slightly diagonal gestures so normal scrolling is never hijacked.
                if (dy < 0f || (dy > 0f && dx > dy * 0.5f) || dx > touchSlop) {
                    gestureRejected = true
                    return false
                }
                if (dy < touchSlop * 2.5f) {
                    return false
                }
                return super.onInterceptTouchEvent(ev)
            }
            android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                val intercept = if (gestureRejected) false else super.onInterceptTouchEvent(ev)
                gestureRejected = false
                return intercept
            }
        }
        return if (gestureRejected) false else super.onInterceptTouchEvent(ev)
    }
}

private fun Modifier.edgeSwipeGesture(
    key: Any,
    swipeRight: Boolean,
    onTrigger: () -> Unit
): Modifier = this.pointerInput(key) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var totalDx = 0f
        var totalDy = 0f
        var decidedHorizontal = false
        var fired = false
        val slop = viewConfiguration.touchSlop * 1.5f
        val thresholdPx = 72f

        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed || event.changes.count { it.pressed } > 1) break
            val delta = change.positionChange()
            totalDx += delta.x
            totalDy += delta.y
            if (!decidedHorizontal) {
                val absDx = kotlin.math.abs(totalDx)
                val absDy = kotlin.math.abs(totalDy)
                // Yield immediately on vertical or slightly diagonal swipes so WebView owns scrolling.
                if (absDy > slop * 0.5f && absDy >= absDx * 0.5f) {
                    break
                }
                if (absDx > slop && absDx > absDy * 2.0f) {
                    decidedHorizontal = true
                }
            }
            if (decidedHorizontal) {
                change.consume()
                val reached = if (swipeRight) totalDx > thresholdPx else totalDx < -thresholdPx
                if (!fired && reached) {
                    fired = true
                    onTrigger()
                    break
                }
            }
        }
    }
}

private fun queryDisplayName(context: android.content.Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
}
