package com.python.Nova.browser

import android.annotation.SuppressLint
import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.http.SslError
import android.os.Message
import android.os.SystemClock
import android.print.PrintAttributes
import android.print.PrintManager
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.ProfileStore
import androidx.webkit.ScriptHandler
import androidx.webkit.UserAgentMetadata
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebStorageCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import androidx.webkit.WebViewMediaIntegrityApiStatusConfig
import com.python.Nova.data.db.BlockedElementEntity
import com.python.Nova.data.db.UserScriptEntity
import com.python.Nova.editor.NovaEditorConstants
import com.python.Nova.download.FastDownloadService
import com.python.Nova.model.BlockKind
import com.python.Nova.model.DetectedMediaItem
import com.python.Nova.model.NOVA_HOME_URL
import com.python.Nova.model.NovaSettings
import com.python.Nova.model.PermDefault
import com.python.Nova.model.ReaderContent
import com.python.Nova.model.SiteContentType
import com.python.Nova.model.SitePermType
import com.python.Nova.model.SiteRuleValue
import com.python.Nova.model.SiteSettingsState
import com.python.Nova.logging.DevLogger
import com.python.Nova.network.AdBlocker
import com.python.Nova.security.CryptoHelper
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Manages live WebView instances per tab with strict security defaults:
 * - File & content access disabled
 * - SSL errors NEVER bypassed (always cancelled + surfaced to user)
 * - Incognito uses androidx.webkit ProfileStore when MULTI_PROFILE is supported
 * - Zero privileged @JavascriptInterface bridges (events come via scoped console markers)
 * - HTTPS-Only Mode guard, Cookie Banner Hider, Element Blocker picker,
 *   Video Speed (0.5x-3x) + double-tap 10s skip, Background Audio reporter,
 *   Password capture (HTTPS exact origin only, never incognito), Data Usage estimator.
 */
class WebViewManager(
    private val context: Context,
    private val adBlocker: AdBlocker
) {

    data class Callbacks(
        val onPageStarted: (tabId: String, url: String) -> Unit,
        val onPageFinished: (tabId: String, url: String, title: String) -> Unit,
        val onProgress: (tabId: String, progress: Int) -> Unit,
        val onTitleReceived: (tabId: String, title: String) -> Unit,
        val onNavStateChanged: (tabId: String, canBack: Boolean, canForward: Boolean) -> Unit,
        val onAdBlocked: (tabId: String) -> Unit,
        val onTrackerBlocked: (tabId: String) -> Unit = {},
        val onSslError: (url: String, host: String, reason: String, handler: SslErrorHandler) -> Unit,
        val onNetworkError: (tabId: String, errorText: String) -> Unit,
        val onRendererGone: (tabId: String, didCrash: Boolean) -> Unit,
        val onDownload: (url: String, userAgent: String, contentDisposition: String, mimeType: String, contentLength: Long) -> Unit,
        val onOpenNewTab: (url: String, isIncognito: Boolean) -> Unit,
        val onFileChooser: (ValueCallback<Array<android.net.Uri>>) -> Boolean,
        val onShowCustomView: (View, WebChromeClient.CustomViewCallback) -> Unit,
        val onHideCustomView: () -> Unit,
        val onPermissionRequest: (PermissionRequest) -> Unit,
        val onGeolocationPrompt: (origin: String, callback: GeolocationPermissions.Callback) -> Unit,
        val getEffectiveUserAgent: (url: String, isDesktop: Boolean) -> String,
        val getScriptsForUrl: (url: String) -> List<UserScriptEntity>,
        val onOpenExternalScheme: (url: String) -> Unit,
        // Turn 2 callbacks
        val getBlockedElementsForHost: (host: String) -> List<BlockedElementEntity> = { emptyList() },
        val onElementPicked: (tabId: String, host: String, selector: String, label: String) -> Unit = { _, _, _, _ -> },
        val onHttpWarning: (tabId: String, url: String, host: String) -> Unit = { _, _, _ -> },
        val isHttpHostAllowedOnce: (host: String) -> Boolean = { false },
        val onMediaDetected: (tabId: String, items: List<DetectedMediaItem>) -> Unit = { _, _ -> },
        val onAudioPlayingChanged: (tabId: String, isPlaying: Boolean, title: String, host: String) -> Unit = { _, _, _, _ -> },
        val onPasswordSubmitted: (tabId: String, url: String, username: String, password: String) -> Unit = { _, _, _, _ -> },
        val onDataUsageEstimated: (tabId: String, host: String, bytesReceived: Long, reqCount: Int) -> Unit = { _, _, _, _ -> },
        val getDefaultVideoSpeed: () -> Float = { 1.0f },
        // Site settings callbacks
        val onAdultSiteBlocked: (tabId: String, host: String) -> Unit = { _, _ -> },
        val onJsPermissionAsk: (tabId: String, host: String, permType: SitePermType) -> Unit = { _, _, _ -> },
        val onExternalAppRequest: (tabId: String, pageHost: String, url: String, fallbackUrl: String?) -> Unit = { _, _, _, _ -> }
    )

    private val webViews = ConcurrentHashMap<String, WebView>()
    private val incognitoProfiles = ConcurrentHashMap<String, String>()
    private val incognitoTabIds = ConcurrentHashMap.newKeySet<String>()
    private val permScriptHandlers = ConcurrentHashMap<String, MutableList<ScriptHandler>>()
    private val promptedJsPerms = ConcurrentHashMap.newKeySet<String>()
    // Thread-safe snapshots read on Chromium's background thread inside shouldInterceptRequest.
    private val currentPageUrls = ConcurrentHashMap<String, String>()
    private val currentPageHosts = ConcurrentHashMap<String, String>()
    private val tabDesktopModeById = ConcurrentHashMap<String, Boolean>()
    private val lastAppliedSettingsKey = ConcurrentHashMap<String, String>()
    private val lastInjectedUrl = ConcurrentHashMap<String, String>()
    private val pageStartTimesMs = ConcurrentHashMap<String, Long>()
    private val blockedCountsByTab = ConcurrentHashMap<String, AtomicInteger>()
    private val blockedDomainsByTab = ConcurrentHashMap<String, MutableSet<String>>()
    private val playingAudioTabIds = ConcurrentHashMap.newKeySet<String>()
    @Volatile private var activeTabId: String = ""
    @Volatile private var timersPaused: Boolean = false
    @Volatile private var currentAdBlockEnabled: Boolean = false
    @Volatile private var currentSettings: NovaSettings = NovaSettings()
    @Volatile private var currentSiteSettings: SiteSettingsState = SiteSettingsState()
    @Volatile private var warmedWebView: WebView? = null
    @Volatile var webAppInterceptor: ((WebResourceRequest, String?) -> WebResourceResponse?)? = null
    @Volatile var onEditorMessage: ((tabId: String, rawJson: String, reply: (String) -> Unit) -> Unit)? = null
    private val editorAssetLoader by lazy { NovaEditorConstants.createAssetLoader(context) }

    private val isLowRamDevice: Boolean by lazy {
        runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            am?.isLowRamDevice == true
        }.getOrDefault(false)
    }

    val isMultiProfileSupported: Boolean
        get() = runCatching {
            WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
        }.getOrDefault(false)

    private fun safeEvalJs(webView: WebView?, js: String, callback: ValueCallback<String>? = null) {
        if (webView == null) return
        runCatching { webView.evaluateJavascript(js, callback) }
    }

    fun updateTrackedPageUrl(tabId: String, url: String?) {
        if (url.isNullOrBlank()) {
            currentPageUrls.remove(tabId)
            currentPageHosts.remove(tabId)
        } else {
            currentPageUrls[tabId] = url
            val host = AdBlocker.extractHostFast(url)
            if (host != null) currentPageHosts[tabId] = host else currentPageHosts.remove(tabId)
        }
    }

    fun setTabAudioPlaying(tabId: String, isPlaying: Boolean) {
        if (isPlaying) playingAudioTabIds.add(tabId) else playingAudioTabIds.remove(tabId)
    }

    /**
     * Activates the selected tab (resumes + enables offscreen pre-raster on non-low-RAM devices)
     * and safely pauses background tabs without interrupting active background audio.
     */
    fun setActiveTab(tabId: String, backgroundAudioEnabled: Boolean) {
        activeTabId = tabId
        webViews.forEach { (id, wv) ->
            val isTarget = id == tabId
            val keepAudio = backgroundAudioEnabled && playingAudioTabIds.contains(id)
            runCatching {
                wv.settings.offscreenPreRaster = isTarget && !isLowRamDevice
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                runCatching {
                    when {
                        isTarget -> wv.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                        keepAudio -> wv.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_BOUND, false)
                        else -> wv.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_WAIVED, true)
                    }
                }
            }
            if (isTarget) {
                runCatching { wv.onResume() }
            } else if (!keepAudio) {
                runCatching { wv.onPause() }
            }
        }
    }

    /**
     * Pre-creates a single lightweight unattached WebView after the first frame so opening the
     * first normal tab is instant. Skipped on low-RAM devices or if tabs already exist.
     */
    fun precreateWarmWebView() {
        if (isLowRamDevice || webViews.isNotEmpty() || warmedWebView != null) return
        runCatching {
            val wv = WebView(context)
            wv.setLayerType(View.LAYER_TYPE_NONE, null)
            wv.isNestedScrollingEnabled = true
            wv.isFocusable = true
            wv.isFocusableInTouchMode = true
            wv.overScrollMode = View.OVER_SCROLL_ALWAYS
            wv.isVerticalScrollBarEnabled = true
            wv.isHorizontalScrollBarEnabled = false
            wv.layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            warmedWebView = wv
        }
    }

    fun trimCaches(aggressive: Boolean) {
        if (aggressive) {
            val warm = warmedWebView
            warmedWebView = null
            runCatching { warm?.destroy() }
        }
        val activeId = activeTabId
        webViews.forEach { (id, wv) ->
            if (aggressive && id != activeId && !playingAudioTabIds.contains(id)) {
                runCatching { wv.clearCache(false) }
            }
        }
    }

    fun onAppPaused(backgroundAudioEnabled: Boolean) {
        val keepAudioAlive = backgroundAudioEnabled && playingAudioTabIds.isNotEmpty()
        webViews.forEach { (id, wv) ->
            if (!keepAudioAlive || !playingAudioTabIds.contains(id)) {
                runCatching { wv.onPause() }
            }
        }
        // pauseTimers() is process-global across all WebViews; never call it while background audio is playing.
        if (!keepAudioAlive && webViews.isNotEmpty() && !timersPaused) {
            webViews.values.firstOrNull()?.let { wv ->
                runCatching {
                    wv.pauseTimers()
                    timersPaused = true
                }
            }
        }
    }

    fun onAppResumed(currentActiveTabId: String, backgroundAudioEnabled: Boolean) {
        if (timersPaused) {
            webViews.values.firstOrNull()?.let { wv ->
                runCatching {
                    wv.resumeTimers()
                    timersPaused = false
                }
            } ?: run { timersPaused = false }
        }
        setActiveTab(currentActiveTabId, backgroundAudioEnabled)
    }

    fun getOrCreate(
        tabId: String,
        isIncognito: Boolean,
        settings: NovaSettings,
        callbacks: Callbacks
    ): WebView {
        currentSettings = settings
        currentAdBlockEnabled = settings.adBlockEnabled
        webViews[tabId]?.let { existing ->
            applySettings(existing, settings, isIncognito)
            return existing
        }

        val wv = if (!isIncognito) {
            val reused = warmedWebView
            warmedWebView = null
            reused ?: WebView(context)
        } else {
            WebView(context)
        }
        // Keep window hardware acceleration enabled without forcing an extra offscreen GPU FBO or software layer.
        wv.setLayerType(View.LAYER_TYPE_NONE, null)
        wv.isNestedScrollingEnabled = true
        wv.isFocusable = true
        wv.isFocusableInTouchMode = true
        wv.overScrollMode = View.OVER_SCROLL_ALWAYS
        wv.isVerticalScrollBarEnabled = true
        wv.isHorizontalScrollBarEnabled = false
        wv.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )

        if (isIncognito) {
            incognitoTabIds.add(tabId)
        }
        if (isIncognito && isMultiProfileSupported) {
            val profileName = "incognito_$tabId"
            runCatching {
                ProfileStore.getInstance().getOrCreateProfile(profileName)
                WebViewCompat.setProfile(wv, profileName)
                incognitoProfiles[tabId] = profileName
            }
        }

        applySettings(wv, settings, isIncognito)

        // Attach narrow origin-checked message channel ONLY for the internal Text Editor origin.
        // Websites, iframes, and .webapps.invalid apps never see or reach NovaEditorBridge.
        if (runCatching { WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER) }.getOrDefault(false)) {
            runCatching {
                WebViewCompat.addWebMessageListener(
                    wv,
                    NovaEditorConstants.BRIDGE_NAME,
                    setOf(NovaEditorConstants.EDITOR_ORIGIN)
                ) { view, message, sourceOrigin, isMainFrame, replyProxy ->
                    if (!isMainFrame) return@addWebMessageListener
                    val originStr = sourceOrigin.toString().trimEnd('/')
                    if (!originStr.equals(NovaEditorConstants.EDITOR_ORIGIN, ignoreCase = true)) {
                        return@addWebMessageListener
                    }
                    val currentUrl = view.url.orEmpty()
                    if (!NovaEditorConstants.isEditorUrl(currentUrl)) return@addWebMessageListener
                    val raw = message.data ?: return@addWebMessageListener
                    onEditorMessage?.invoke(tabId, raw) { responseJson ->
                        view.post {
                            if (NovaEditorConstants.isEditorUrl(view.url)) {
                                runCatching { replyProxy.postMessage(responseJson) }
                            }
                        }
                    }
                }
            }
        }

        wv.setDownloadListener(DownloadListener { url, ua, cd, mime, len ->
            runCatching {
                callbacks.onDownload(
                    url.orEmpty(),
                    ua.orEmpty(),
                    cd.orEmpty(),
                    mime.orEmpty(),
                    len
                )
            }
        })

        wv.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                // CRITICAL: Runs on a Chromium background thread.
                // Pure in-memory lookup only: NEVER call WebView methods, DB, disk, regex, logging, or UI updates here.
                if (request == null) return null
                val reqUrl = request.url?.toString() ?: return null
                val pageHost = currentPageHosts[tabId]
                val reqHost = AdBlocker.extractHostFast(reqUrl)
                // Isolated My Web Apps: handle local .webapps.invalid origins directly before ad/LAN filters.
                webAppInterceptor?.invoke(request, pageHost)?.let { return it }
                // Isolated Text Editor: serve allowlisted editor.html via WebViewAssetLoader.
                NovaEditorConstants.interceptEditorRequest(editorAssetLoader, request)?.let { return it }
                val siteState = currentSiteSettings

                // Local Network Access guard: prevent public pages from probing localhost/LAN IPs.
                if (!reqHost.isNullOrEmpty() && !pageHost.isNullOrEmpty() &&
                    !AdBlocker.isPrivateLanHost(pageHost) && AdBlocker.isPrivateLanHost(reqHost)
                ) {
                    val lanRule = siteState.getSitePermRule(pageHost, SitePermType.LOCAL_NETWORK)
                    if (lanRule != SiteRuleValue.ALLOW) {
                        val lanDefault = siteState.getPermDefault(SitePermType.LOCAL_NETWORK)
                        if (lanRule == SiteRuleValue.DEFAULT && lanDefault == PermDefault.ASK) {
                            val key = "$tabId|$pageHost|local_network"
                            if (promptedJsPerms.add(key)) {
                                callbacks.onJsPermissionAsk(tabId, pageHost, SitePermType.LOCAL_NETWORK)
                            }
                        }
                        return adBlocker.emptyBlockedResponse()
                    }
                }

                // Embedded content guard: block cross-origin iframe sub-requests when explicitly blocked.
                if (!request.isForMainFrame && !reqHost.isNullOrEmpty() && !pageHost.isNullOrEmpty()) {
                    val embRule = siteState.getSitePermRule(pageHost, SitePermType.EMBEDDED_CONTENT)
                    if (embRule == SiteRuleValue.BLOCK) {
                        val secDest = request.requestHeaders?.get("Sec-Fetch-Dest")
                        if (secDest != null && secDest.equals("iframe", ignoreCase = true) &&
                            reqHost != pageHost && !reqHost.endsWith(".$pageHost")
                        ) {
                            return adBlocker.emptyBlockedResponse()
                        }
                    }
                }

                val match = adBlocker.matchBlockedWithPageHost(reqUrl, pageHost) ?: return null
                blockedCountsByTab.computeIfAbsent(tabId) { AtomicInteger(0) }.incrementAndGet()
                if (!isIncognito) {
                    val set = blockedDomainsByTab.computeIfAbsent(tabId) { ConcurrentHashMap.newKeySet() }
                    if (set.size < 25) set.add(match.domain)
                }
                if (match.kind == BlockKind.TRACKER) {
                    callbacks.onTrackerBlocked(tabId)
                } else {
                    callbacks.onAdBlocked(tabId)
                }
                return adBlocker.emptyBlockedResponse()
            }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                return runCatching {
                    val uri = request?.url ?: return@runCatching false
                    val scheme = uri.scheme?.lowercase().orEmpty()
                    val activeSettings = currentSettings
                    if (scheme == "http" || scheme == "https") {
                        val targetUrl = uri.toString()
                        val host = uri.host?.lowercase().orEmpty()
                        // 18+ adult site filter check on main-frame navigations
                        if (request.isForMainFrame && adBlocker.isAdultHostBlocked(targetUrl, host)) {
                            callbacks.onAdultSiteBlocked(tabId, host)
                            return@runCatching true
                        }
                        // HTTPS-Only Mode guard for main frame HTTP navigations
                        if (scheme == "http" && request.isForMainFrame && activeSettings.httpsOnlyMode && !callbacks.isHttpHostAllowedOnce(host)) {
                            if (host != "127.0.0.1" && host != "localhost") {
                                callbacks.onHttpWarning(tabId, targetUrl, host)
                                return@runCatching true
                            }
                        }
                        if (request.isForMainFrame) {
                            updateTrackedPageUrl(tabId, targetUrl)
                            if (view != null) {
                                applyHostScopedSettings(view, tabId, host, activeSettings, isIncognito)
                            }
                        }
                        val siteDesktopOverride = currentSiteSettings.getSiteContentOverride(host, SiteContentType.DESKTOP_SITE)
                        val globalDesktop = currentSiteSettings.getContentDefault(SiteContentType.DESKTOP_SITE)
                        val tabDesktop = tabDesktopModeById[tabId] == true
                        val wantDesktop = tabDesktop || (siteDesktopOverride ?: globalDesktop)
                        val effectiveUa = runCatching { callbacks.getEffectiveUserAgent(targetUrl, tabDesktop) }.getOrDefault("")
                        if (view != null) {
                            applyUserAgentAndViewport(view, effectiveUa, wantDesktop || isDesktopLikeUa(effectiveUa))
                        }
                        return@runCatching false
                    }
                    // External app links ("Apps on device"): NEVER auto-open; route through permission check/dialog.
                    val pageHost = currentPageHosts[tabId].orEmpty()
                    if (scheme == "intent") {
                        val safeFallback = runCatching {
                            val parsed = android.content.Intent.parseUri(uri.toString(), android.content.Intent.URI_INTENT_SCHEME)
                            parsed.component = null
                            parsed.selector = null
                            parsed.addCategory(android.content.Intent.CATEGORY_BROWSABLE)
                            parsed.getStringExtra("browser_fallback_url")
                        }.getOrNull()
                        callbacks.onExternalAppRequest(tabId, pageHost, uri.toString(), safeFallback)
                        return@runCatching true
                    }
                    callbacks.onExternalAppRequest(tabId, pageHost, uri.toString(), null)
                    true
                }.getOrDefault(false)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                runCatching {
                    val safeUrl = url.orEmpty()
                    if (safeUrl.isNotBlank()) updateTrackedPageUrl(tabId, safeUrl)
                    val host = AdBlocker.extractHostFast(safeUrl).orEmpty()
                    if (view != null && host.isNotBlank()) {
                        applyHostScopedSettings(view, tabId, host, currentSettings, isIncognito)
                        val siteDesktopOverride = currentSiteSettings.getSiteContentOverride(host, SiteContentType.DESKTOP_SITE)
                        val globalDesktop = currentSiteSettings.getContentDefault(SiteContentType.DESKTOP_SITE)
                        val tabDesktop = tabDesktopModeById[tabId] == true
                        val wantDesktop = tabDesktop || (siteDesktopOverride ?: globalDesktop)
                        val effectiveUa = runCatching { callbacks.getEffectiveUserAgent(safeUrl, tabDesktop) }.getOrDefault("")
                        applyUserAgentAndViewport(view, effectiveUa, wantDesktop || isDesktopLikeUa(effectiveUa))
                    }
                    pageStartTimesMs[tabId] = SystemClock.elapsedRealtime()
                    blockedCountsByTab[tabId]?.set(0)
                    blockedDomainsByTab[tabId]?.clear()
                    lastInjectedUrl.remove(tabId)
                    callbacks.onPageStarted(tabId, safeUrl)
                    view?.let { callbacks.onNavStateChanged(tabId, it.canGoBack(), it.canGoForward()) }
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                runCatching {
                    val safeUrl = url.orEmpty()
                    if (safeUrl.isNotBlank()) updateTrackedPageUrl(tabId, safeUrl)
                    val startMs = pageStartTimesMs.remove(tabId)
                    if (startMs != null && safeUrl.startsWith("http")) {
                        val elapsedMs = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(0L)
                        val blockedCount = blockedCountsByTab[tabId]?.getAndSet(0) ?: 0
                        val blockedDomains = blockedDomainsByTab[tabId]?.let { set ->
                            val snap = set.toList()
                            set.clear()
                            snap
                        }.orEmpty()
                        DevLogger.logPageLoadMetrics(
                            pageUrl = safeUrl,
                            loadTimeMs = elapsedMs,
                            blockedCount = blockedCount,
                            blockedDomains = blockedDomains,
                            isIncognito = isIncognito
                        )
                    }
                    val activeSettings = currentSettings
                    val title = runCatching { view?.title.orEmpty() }.getOrDefault("").ifBlank { UrlUtils.displayHost(safeUrl) }
                    callbacks.onPageFinished(tabId, safeUrl, title)
                    val host = UrlUtils.extractHost(safeUrl).orEmpty()
                    view?.let { w ->
                        runCatching { callbacks.onNavStateChanged(tabId, w.canGoBack(), w.canGoForward()) }
                        val jsAllowedForHost = currentSiteSettings.isContentEnabled(host, SiteContentType.JAVASCRIPT)
                        val isIsolatedWebApp = host.endsWith(com.python.Nova.model.WEB_APP_DOMAIN_SUFFIX)
                        val isInternalEditor = NovaEditorConstants.isEditorHost(host)
                        if (jsAllowedForHost &&
                            !isIsolatedWebApp &&
                            !isInternalEditor &&
                            UrlUtils.isSafeNavigableUrl(safeUrl) &&
                            lastInjectedUrl.put(tabId, safeUrl) != safeUrl
                        ) {
                            val perfMode = activeSettings.performanceMode
                            // 1. User scripts (nonessential — skipped in Performance Mode)
                            if (!perfMode && activeSettings.userScriptsEnabled) {
                                runCatching { callbacks.getScriptsForUrl(safeUrl) }.getOrDefault(emptyList()).forEach { script ->
                                    val code = script.scriptCode
                                    if (code.isNotBlank()) {
                                        val guard = "__novaUs_${script.id}"
                                        val wrapped = "(function(){if(window.$guard)return;window.$guard=1;'use strict';try{$code}catch(e){}})();"
                                        safeEvalJs(w, wrapped)
                                    }
                                }
                            }
                            // 2. Cookie consent banner hiding (CSS-only, nonessential — skipped in Performance Mode)
                            if (!perfMode && activeSettings.cookieBannerHidingEnabled) {
                                safeEvalJs(w, COOKIE_BANNER_HIDE_JS)
                            }
                            // 3. Per-site saved blocked elements (CSS-only)
                            if (host.isNotBlank()) {
                                val blocked = runCatching { callbacks.getBlockedElementsForHost(host) }.getOrDefault(emptyList())
                                if (blocked.isNotEmpty()) {
                                    runCatching { injectBlockedElementSelectors(w, blocked.map { it.cssSelector }) }
                                }
                            }
                            // 4. Data Saver autoplay guard (only when explicitly enabled by user)
                            if (activeSettings.dataSaverStopAutoplay) {
                                safeEvalJs(
                                    w,
                                    "(function(){try{document.querySelectorAll('video,audio').forEach(function(m){m.autoplay=false;m.pause();});}catch(e){}})();"
                                )
                            }
                            // 4b. Site settings fallback security guards (ALWAYS active, including Performance Mode)
                            if (!WebViewCapabilities.supportsDocumentStartScript && host.isNotBlank()) {
                                val clipRule = currentSiteSettings.effectivePerm(host, SitePermType.CLIPBOARD)
                                if (clipRule != SiteRuleValue.ALLOW) {
                                    safeEvalJs(w, buildClipboardGuardJs(askPrompt = clipRule == SiteRuleValue.DEFAULT))
                                }
                                val motionRule = currentSiteSettings.effectivePerm(host, SitePermType.MOTION_SENSORS)
                                if (motionRule != SiteRuleValue.ALLOW) {
                                    safeEvalJs(w, buildMotionGuardJs(askPrompt = motionRule == SiteRuleValue.DEFAULT))
                                }
                            }
                            if (host.isNotBlank() && currentSiteSettings.getSitePermRule(host, SitePermType.EMBEDDED_CONTENT) == SiteRuleValue.BLOCK) {
                                safeEvalJs(w, EMBEDDED_CONTENT_BLOCK_JS)
                            }
                            if (!WebViewCapabilities.supportsMuteAudio && !currentSiteSettings.isContentEnabled(host, SiteContentType.SOUND)) {
                                safeEvalJs(w, FALLBACK_MUTE_JS)
                            }
                            // 5. Media detector + double-tap 10s skip (nonessential — skipped in Performance Mode)
                            if (!perfMode) {
                                runCatching { injectMediaEnhancer(w, callbacks.getDefaultVideoSpeed()) }
                            }
                            // 6. Password save capture (STRICT: exact HTTPS origin only, NEVER in incognito)
                            if (!isIncognito && CryptoHelper.extractExactHttpsOrigin(safeUrl) != null) {
                                safeEvalJs(w, PASSWORD_CAPTURE_JS)
                            }
                            // 7. Deferred site data usage reporter (nonessential — skipped in Performance Mode)
                            if (!perfMode) {
                                safeEvalJs(w, DATA_USAGE_JS)
                            }
                        }
                        // Apply 1280px desktop viewport width when desktop mode is active on this page.
                        if (jsAllowedForHost && !isIsolatedWebApp && !isInternalEditor && UrlUtils.isSafeNavigableUrl(safeUrl)) {
                            val siteDesktopOverride = if (host.isNotBlank()) currentSiteSettings.getSiteContentOverride(host, SiteContentType.DESKTOP_SITE) else null
                            val globalDesktop = currentSiteSettings.getContentDefault(SiteContentType.DESKTOP_SITE)
                            val tabDesktop = tabDesktopModeById[tabId] == true
                            val effectiveUa = runCatching { callbacks.getEffectiveUserAgent(safeUrl, tabDesktop) }.getOrDefault("")
                            val effectiveDesktop = tabDesktop || (siteDesktopOverride ?: globalDesktop) || isDesktopLikeUa(effectiveUa)
                            if (effectiveDesktop) {
                                safeEvalJs(w, DESKTOP_VIEWPORT_JS)
                            }
                        }
                    }
                }
            }

            override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                runCatching { handler?.cancel() }
                if (handler != null) {
                    runCatching {
                        val errUrl = error?.url ?: runCatching { view?.url.orEmpty() }.getOrDefault("")
                        val host = UrlUtils.extractHost(errUrl).orEmpty()
                        val reason = when (error?.primaryError) {
                            SslError.SSL_EXPIRED -> "The website's security certificate has expired."
                            SslError.SSL_IDMISMATCH -> "The certificate hostname does not match this site."
                            SslError.SSL_NOTYETVALID -> "The certificate is not valid yet."
                            SslError.SSL_UNTRUSTED -> "The certificate authority is not trusted."
                            SslError.SSL_DATE_INVALID -> "The certificate date is invalid."
                            else -> "The TLS certificate failed verification."
                        }
                        DevLogger.warn(
                            tag = "WebViewSSL",
                            message = "SSL error code=${error?.primaryError ?: -1}: $reason",
                            urlForDomainOnly = errUrl,
                            isIncognito = isIncognito
                        )
                        callbacks.onSslError(errUrl, host, reason, handler)
                    }
                }
            }

            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                super.onReceivedError(view, request, error)
                runCatching {
                    val code = error?.errorCode ?: -1
                    val desc = error?.description?.toString() ?: "Unable to load page"
                    val isMain = request?.isForMainFrame == true
                    DevLogger.error(
                        tag = "WebView",
                        message = "Error code=$code mainFrame=$isMain desc=$desc",
                        urlForDomainOnly = request?.url?.toString(),
                        isIncognito = isIncognito
                    )
                    if (isMain) {
                        callbacks.onNetworkError(tabId, desc)
                    }
                }
            }

            override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                val crashed = runCatching { detail?.didCrash() ?: false }.getOrDefault(true)
                val lastUrl = currentPageUrls[tabId]
                DevLogger.error(
                    tag = "Renderer",
                    message = "onRenderProcessGone didCrash=$crashed",
                    urlForDomainOnly = lastUrl,
                    isIncognito = isIncognito
                )
                webViews.remove(tabId)
                currentPageUrls.remove(tabId)
                currentPageHosts.remove(tabId)
                lastAppliedSettingsKey.remove(tabId)
                lastInjectedUrl.remove(tabId)
                pageStartTimesMs.remove(tabId)
                blockedCountsByTab.remove(tabId)
                blockedDomainsByTab.remove(tabId)
                playingAudioTabIds.remove(tabId)
                val profileToDelete = incognitoProfiles.remove(tabId)
                runCatching {
                    view?.stopLoading()
                    (view?.parent as? ViewGroup)?.removeView(view)
                    view?.removeAllViews()
                    view?.destroy()
                }
                if (profileToDelete != null && isMultiProfileSupported) {
                    runCatching { ProfileStore.getInstance().deleteProfile(profileToDelete) }
                }
                runCatching { callbacks.onRendererGone(tabId, crashed) }
                return true
            }
        }

        wv.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                return runCatching {
                val msg = consoleMessage?.message().orEmpty()
                if (!msg.startsWith("__NOVA_")) {
                    return@runCatching super.onConsoleMessage(consoleMessage)
                }
                val pageUrl = runCatching { wv.url.orEmpty() }.getOrDefault(currentPageUrls[tabId].orEmpty())
                val pageTitle = runCatching { wv.title.orEmpty() }.getOrDefault("")
                val host = UrlUtils.extractHost(pageUrl).orEmpty()
                when {
                    msg.startsWith(MARKER_PICK) -> {
                        val json = msg.removePrefix(MARKER_PICK)
                        runCatching {
                            val obj = JSONObject(json)
                            val sel = obj.optString("selector")
                            val label = obj.optString("label")
                            if (sel.isNotBlank() && host.isNotBlank()) {
                                callbacks.onElementPicked(tabId, host, sel, label)
                            }
                        }
                        return true
                    }
                    msg.startsWith(MARKER_MEDIA) -> {
                        val json = msg.removePrefix(MARKER_MEDIA)
                        runCatching {
                            val arr = JSONArray(json)
                            val items = mutableListOf<DetectedMediaItem>()
                            for (i in 0 until arr.length()) {
                                val obj = arr.getJSONObject(i)
                                val mUrl = obj.optString("url")
                                if (mUrl.startsWith("http://") || mUrl.startsWith("https://")) {
                                    val mime = obj.optString("mime")
                                    val blocked = FastDownloadService.getBlockedMediaReason(mUrl, mime)
                                    items.add(
                                        DetectedMediaItem(
                                            url = mUrl,
                                            mimeType = mime.ifBlank { if (obj.optString("kind") == "audio") "audio/mpeg" else "video/mp4" },
                                            title = obj.optString("title").ifBlank { pageTitle.ifBlank { "Media file" } },
                                            kind = obj.optString("kind", "video"),
                                            blockedReason = blocked
                                        )
                                    )
                                }
                            }
                            callbacks.onMediaDetected(tabId, items)
                        }
                        return@runCatching true
                    }
                    msg.startsWith(MARKER_AUDIO) -> {
                        val json = msg.removePrefix(MARKER_AUDIO)
                        runCatching {
                            val obj = JSONObject(json)
                            callbacks.onAudioPlayingChanged(
                                tabId,
                                obj.optBoolean("playing", false),
                                pageTitle.ifBlank { host },
                                host
                            )
                        }
                        return@runCatching true
                    }
                    msg.startsWith(MARKER_PW) -> {
                        if (!isIncognito && CryptoHelper.extractExactHttpsOrigin(pageUrl) != null) {
                            val json = msg.removePrefix(MARKER_PW)
                            runCatching {
                                val obj = JSONObject(json)
                                val u = obj.optString("u")
                                val p = obj.optString("p")
                                if (p.isNotEmpty()) {
                                    callbacks.onPasswordSubmitted(tabId, pageUrl, u, p)
                                }
                            }
                        }
                        return@runCatching true
                    }
                    msg.startsWith(MARKER_PERM_ASK) -> {
                        val permId = msg.removePrefix(MARKER_PERM_ASK).trim()
                        val permType = SitePermType.entries.firstOrNull { it.id == permId }
                        if (permType != null && host.isNotBlank()) {
                            val key = "$tabId|$host|$permId"
                            if (promptedJsPerms.add(key)) {
                                callbacks.onJsPermissionAsk(tabId, host, permType)
                            }
                        }
                        return@runCatching true
                    }
                    msg.startsWith(MARKER_BYTES) -> {
                        val json = msg.removePrefix(MARKER_BYTES)
                        runCatching {
                            val obj = JSONObject(json)
                            val bytes = obj.optLong("bytes", 0L)
                            val reqs = obj.optInt("reqs", 1)
                            if (host.isNotBlank() && bytes > 0L) {
                                callbacks.onDataUsageEstimated(tabId, host, bytes, reqs)
                            }
                        }
                        return@runCatching true
                    }
                }
                super.onConsoleMessage(consoleMessage)
                }.getOrDefault(false)
            }

            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                runCatching { callbacks.onProgress(tabId, newProgress.coerceIn(0, 100)) }
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (!title.isNullOrBlank()) runCatching { callbacks.onTitleReceived(tabId, title) }
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
                // Never auto-create a new tab from popups or target=_blank; load user-initiated links in the same tab.
                // Respect Pop-ups and redirects site setting.
                return runCatching {
                    val host = currentPageHosts[tabId]
                    val popupsAllowed = currentSiteSettings.isContentEnabled(host, SiteContentType.POPUPS_REDIRECTS)
                    if (!isUserGesture && !popupsAllowed) return@runCatching false
                    val extra = view?.hitTestResult?.extra
                    if (!extra.isNullOrBlank() && UrlUtils.isSafeNavigableUrl(extra)) {
                        view.loadUrl(extra)
                        true
                    } else {
                        false
                    }
                }.getOrDefault(false)
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<android.net.Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                if (filePathCallback == null) return false
                return runCatching { callbacks.onFileChooser(filePathCallback) }.getOrDefault(false)
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (view != null && callback != null) runCatching { callbacks.onShowCustomView(view, callback) }
            }

            override fun onHideCustomView() {
                runCatching { callbacks.onHideCustomView() }
            }

            override fun onPermissionRequest(request: PermissionRequest?) {
                if (request == null) return
                if (currentSettings.torEnabled) {
                    runCatching { request.deny() }
                    return
                }
                runCatching { callbacks.onPermissionRequest(request) }
            }

            override fun onGeolocationPermissionsShowPrompt(origin: String?, callback: GeolocationPermissions.Callback?) {
                if (origin == null || callback == null) return
                if (currentSettings.torEnabled) {
                    runCatching { callback.invoke(origin, false, false) }
                    return
                }
                runCatching { callbacks.onGeolocationPrompt(origin, callback) }
            }
        }

        webViews[tabId] = wv
        lastAppliedSettingsKey[tabId] = "${settings.webSettingsKey()}|$isIncognito"
        return wv
    }

    fun updateSiteSettings(state: SiteSettingsState) {
        currentSiteSettings = state
        promptedJsPerms.clear()
        val blockAdultGlobally = !state.getContentDefault(SiteContentType.ADULT_CONTENT)
        val adsAllowed = state.sitesForContent(SiteContentType.INTRUSIVE_ADS).filterValues { it }.keys
        val adsBlocked = state.sitesForContent(SiteContentType.INTRUSIVE_ADS).filterValues { !it }.keys
        val adultAllowed = state.sitesForContent(SiteContentType.ADULT_CONTENT).filterValues { it }.keys
        val adultBlocked = state.sitesForContent(SiteContentType.ADULT_CONTENT).filterValues { !it }.keys
        adBlocker.updateSiteContentRules(
            blockAdultGlobally = blockAdultGlobally,
            intrusiveAdsAllowedSites = adsAllowed,
            intrusiveAdsBlockedSites = adsBlocked,
            adultAllowedSites = adultAllowed,
            adultBlockedSites = adultBlocked
        )
        webViews.forEach { (tabId, wv) ->
            val host = currentPageHosts[tabId].orEmpty()
            val inc = incognitoTabIds.contains(tabId) || incognitoProfiles.containsKey(tabId)
            applyHostScopedSettings(wv, tabId, host, currentSettings, inc)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun applyHostScopedSettings(
        webView: WebView,
        tabId: String,
        host: String,
        settings: NovaSettings,
        isIncognito: Boolean
    ) {
        runCatching {
            val ws = webView.settings
            val ss = currentSiteSettings
            val cleanHost = host.lowercase().trim().ifBlank { null }
            val jsEnabled = ss.isContentEnabled(cleanHost, SiteContentType.JAVASCRIPT)
            val thirdPartyCookiesAllowed = !settings.torEnabled && !isIncognito &&
                ss.isContentEnabled(cleanHost, SiteContentType.THIRD_PARTY_COOKIES)
            val popupsAllowed = ss.isContentEnabled(cleanHost, SiteContentType.POPUPS_REDIRECTS)
            val soundAllowed = ss.isContentEnabled(cleanHost, SiteContentType.SOUND)
            val siteDataAllowed = ss.isContentEnabled(cleanHost, SiteContentType.ON_DEVICE_SITE_DATA)
            val autoVerifyEnabled = ss.isContentEnabled(cleanHost, SiteContentType.AUTOMATIC_VERIFICATION)

            ws.javaScriptEnabled = jsEnabled
            ws.javaScriptCanOpenWindowsAutomatically = popupsAllowed
            ws.domStorageEnabled = siteDataAllowed
            @Suppress("DEPRECATION")
            ws.databaseEnabled = siteDataAllowed && (!isIncognito || isMultiProfileSupported)

            runCatching {
                val cm = if (isIncognito && isMultiProfileSupported) {
                    runCatching { WebViewCompat.getProfile(webView).cookieManager }.getOrElse { CookieManager.getInstance() }
                } else {
                    CookieManager.getInstance()
                }
                cm.setAcceptCookie(siteDataAllowed)
                cm.setAcceptThirdPartyCookies(webView, siteDataAllowed && thirdPartyCookiesAllowed)
            }

            if (WebViewCapabilities.supportsMuteAudio) {
                runCatching { WebViewCompat.setAudioMuted(webView, !soundAllowed) }
            }
            if (WebViewCapabilities.supportsMediaIntegrity) {
                val status = if (autoVerifyEnabled) {
                    WebViewMediaIntegrityApiStatusConfig.WEBVIEW_MEDIA_INTEGRITY_API_ENABLED_WITHOUT_APP_IDENTITY
                } else {
                    WebViewMediaIntegrityApiStatusConfig.WEBVIEW_MEDIA_INTEGRITY_API_DISABLED
                }
                runCatching {
                    WebSettingsCompat.setWebViewMediaIntegrityApiStatus(
                        ws,
                        WebViewMediaIntegrityApiStatusConfig.Builder(status).build()
                    )
                }
            }
            if (WebViewCapabilities.supportsAttributionBehavior) {
                val attrMode = if (autoVerifyEnabled) {
                    WebSettingsCompat.ATTRIBUTION_BEHAVIOR_WEB_SOURCE_AND_WEB_TRIGGER
                } else {
                    WebSettingsCompat.ATTRIBUTION_BEHAVIOR_DISABLED
                }
                runCatching { WebSettingsCompat.setAttributionRegistrationBehavior(ws, attrMode) }
            }

            // Re-install document-start guards for Clipboard & Motion sensors if WebView supports DOCUMENT_START_SCRIPT.
            if (WebViewCapabilities.supportsDocumentStartScript) {
                permScriptHandlers.remove(tabId)?.forEach { runCatching { it.remove() } }
                val installed = mutableListOf<ScriptHandler>()
                val originPatterns = if (cleanHost != null) setOf("https://$cleanHost", "http://$cleanHost") else setOf("*")
                val clipRule = if (cleanHost != null) ss.effectivePerm(cleanHost, SitePermType.CLIPBOARD) else {
                    if (ss.getPermDefault(SitePermType.CLIPBOARD) == PermDefault.BLOCK) SiteRuleValue.BLOCK else SiteRuleValue.DEFAULT
                }
                if (clipRule != SiteRuleValue.ALLOW) {
                    runCatching {
                        installed.add(
                            WebViewCompat.addDocumentStartJavaScript(
                                webView,
                                buildClipboardGuardJs(askPrompt = clipRule == SiteRuleValue.DEFAULT),
                                originPatterns
                            )
                        )
                    }
                }
                val motionRule = if (cleanHost != null) ss.effectivePerm(cleanHost, SitePermType.MOTION_SENSORS) else {
                    if (ss.getPermDefault(SitePermType.MOTION_SENSORS) == PermDefault.BLOCK) SiteRuleValue.BLOCK else SiteRuleValue.DEFAULT
                }
                if (motionRule != SiteRuleValue.ALLOW) {
                    runCatching {
                        installed.add(
                            WebViewCompat.addDocumentStartJavaScript(
                                webView,
                                buildMotionGuardJs(askPrompt = motionRule == SiteRuleValue.DEFAULT),
                                originPatterns
                            )
                        )
                    }
                }
                if (settings.torEnabled) {
                    runCatching {
                        installed.add(
                            WebViewCompat.addDocumentStartJavaScript(
                                webView,
                                WEBRTC_AND_SENSOR_BLOCK_JS,
                                setOf("*")
                            )
                        )
                    }
                }
                if (installed.isNotEmpty()) permScriptHandlers[tabId] = installed
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun applySettings(webView: WebView, settings: NovaSettings, isIncognito: Boolean) {
        currentSettings = settings
        currentAdBlockEnabled = settings.adBlockEnabled
        adBlocker.updateConfig(
            masterEnabled = settings.adBlockEnabled,
            blockAdsEnabled = settings.blockAdsEnabled,
            blockTrackersEnabled = settings.blockTrackersEnabled,
            blockerLevel = settings.blockerLevel,
            customBlockListRaw = settings.customBlockHosts,
            customAllowListRaw = settings.customAllowHosts
        )
        val key = "${settings.webSettingsKey()}|${currentSiteSettings.signature()}|$isIncognito"
        val tabKey = webViews.entries.firstOrNull { it.value === webView }?.key
        if (tabKey != null && lastAppliedSettingsKey[tabKey] == key) {
            return
        }
        runCatching {
            val ws = webView.settings
            ws.allowFileAccess = false
            ws.allowContentAccess = false
            @Suppress("DEPRECATION")
            ws.allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            ws.allowUniversalAccessFromFileURLs = false
            // Compatibility mode lets HTTPS pages render legitimate HTTP images/media without blocking them.
            ws.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            ws.loadsImagesAutomatically = !settings.dataSaverBlockImages
            ws.blockNetworkImage = settings.dataSaverBlockImages
            ws.mediaPlaybackRequiresUserGesture = settings.dataSaverStopAutoplay
            ws.setSupportMultipleWindows(true)
            ws.builtInZoomControls = true
            ws.displayZoomControls = false
            ws.setSupportZoom(true)
            ws.loadWithOverviewMode = true
            ws.useWideViewPort = true
            ws.layoutAlgorithm = WebSettings.LayoutAlgorithm.TEXT_AUTOSIZING
            ws.cacheMode = if (isIncognito && !isMultiProfileSupported) {
                WebSettings.LOAD_NO_CACHE
            } else {
                WebSettings.LOAD_DEFAULT
            }
            @Suppress("DEPRECATION")
            ws.setGeolocationEnabled(!settings.torEnabled)
            @Suppress("DEPRECATION")
            ws.savePassword = false
            @Suppress("DEPRECATION")
            ws.saveFormData = false
            if (WebViewCapabilities.supportsSafeBrowsing) {
                runCatching { WebSettingsCompat.setSafeBrowsingEnabled(ws, true) }
            }
            if (WebViewCapabilities.supportsAlgorithmicDarkening) {
                runCatching { WebSettingsCompat.setAlgorithmicDarkeningAllowed(ws, settings.forceDarkWebsites) }
            }
            runCatching {
                ws.offscreenPreRaster = tabKey != null && tabKey == activeTabId && !isLowRamDevice
            }
            val pageHost = tabKey?.let { currentPageHosts[it] }.orEmpty()
            applyHostScopedSettings(webView, tabKey.orEmpty(), pageHost, settings, isIncognito)
            if (tabKey != null) {
                lastAppliedSettingsKey[tabKey] = key
            }
        }
    }

    fun getWebView(tabId: String): WebView? = webViews[tabId]

    fun sendEditorEvent(tabId: String, payloadJson: String) {
        val wv = webViews[tabId] ?: return
        wv.post {
            if (NovaEditorConstants.isEditorUrl(wv.url)) {
                val safeQuoted = org.json.JSONObject.quote(payloadJson)
                safeEvalJs(wv, "window.__novaEditorReceive && window.__novaEditorReceive($safeQuoted);")
            }
        }
    }

    fun liveTabIds(): Set<String> = webViews.keys.toSet()

    // --- Turn 2 Engine Helpers ---

    fun setVideoSpeed(tabId: String, speed: Float) {
        val clamped = speed.coerceIn(0.5f, 3.0f)
        val js = "(function(){try{document.querySelectorAll('video,audio').forEach(function(m){m.playbackRate=$clamped;});}catch(e){}})();"
        safeEvalJs(webViews[tabId], js)
    }

    fun skipMediaSeconds(tabId: String, deltaSeconds: Int) {
        val js = "(function(){try{document.querySelectorAll('video,audio').forEach(function(m){if(!isNaN(m.duration))m.currentTime=Math.max(0,Math.min(m.duration,m.currentTime+($deltaSeconds)));else m.currentTime=Math.max(0,m.currentTime+($deltaSeconds));});}catch(e){}})();"
        safeEvalJs(webViews[tabId], js)
    }

    fun toggleMediaPlayPause(tabId: String) {
        val js = "(function(){try{var ms=document.querySelectorAll('video,audio');for(var i=0;i<ms.length;i++){if(!ms[i].paused){ms[i].pause();return;}}if(ms.length>0){ms[0].play().catch(function(){});}}catch(e){}})();"
        safeEvalJs(webViews[tabId], js)
    }

    fun pauseAllMedia(tabId: String) {
        safeEvalJs(
            webViews[tabId],
            "(function(){try{document.querySelectorAll('video,audio').forEach(function(m){m.pause();});}catch(e){}})();"
        )
    }

    fun scanPageMedia(tabId: String) {
        safeEvalJs(webViews[tabId], MEDIA_SCAN_JS)
    }

    fun setElementPickerMode(tabId: String, enabled: Boolean) {
        val js = if (enabled) ELEMENT_PICKER_ENABLE_JS else ELEMENT_PICKER_DISABLE_JS
        safeEvalJs(webViews[tabId], js)
    }

    fun injectBlockedElementSelectors(webView: WebView, selectors: List<String>) {
        val safeSelectors = selectors.filter { it.isNotBlank() }
        if (safeSelectors.isEmpty()) return
        val css = safeSelectors.joinToString(",") + " { display: none !important; visibility: hidden !important; }"
        val quoted = JSONObject.quote(css)
        val js = """
            (function(){
              try {
                var s = document.getElementById('__nova_el_block');
                if (!s) { s = document.createElement('style'); s.id = '__nova_el_block'; (document.head || document.documentElement).appendChild(s); }
                s.textContent = $quoted;
              } catch(e) {}
            })();
        """.trimIndent()
        safeEvalJs(webView, js)
    }

    fun applyBlockedElementsToTab(tabId: String, selectors: List<String>) {
        val wv = webViews[tabId] ?: return
        if (selectors.isEmpty()) {
            safeEvalJs(wv, "(function(){try{var s=document.getElementById('__nova_el_block');if(s)s.remove();}catch(e){}})();")
        } else {
            injectBlockedElementSelectors(wv, selectors)
        }
    }

    fun applyCookieBannerHiding(tabId: String, enabled: Boolean) {
        val wv = webViews[tabId] ?: return
        if (enabled) {
            safeEvalJs(wv, COOKIE_BANNER_HIDE_JS)
        } else {
            safeEvalJs(wv, "(function(){try{var s=document.getElementById('__nova_cookie_hide');if(s)s.remove();}catch(e){}})();")
        }
    }

    fun autofillCredentials(tabId: String, expectedOrigin: String, username: String, password: String) {
        val wv = webViews[tabId] ?: return
        val actualOrigin = CryptoHelper.extractExactHttpsOrigin(wv.url) ?: return
        // STRICT exact HTTPS origin verification before injecting credentials
        if (actualOrigin != expectedOrigin) return
        val qUser = JSONObject.quote(username)
        val qPass = JSONObject.quote(password)
        val js = """
            (function(){
              var u = $qUser, p = $qPass;
              var pwField = document.querySelector('input[type="password"]');
              if (!pwField) return false;
              var form = pwField.form || document;
              var userField = form.querySelector('input[type="email"], input[name*="user" i], input[name*="email" i], input[name*="login" i], input[type="text"]');
              function setVal(el, val){
                if(!el) return;
                el.focus();
                var proto = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value');
                if (proto && proto.set) proto.set.call(el, val); else el.value = val;
                el.dispatchEvent(new Event('input', {bubbles:true}));
                el.dispatchEvent(new Event('change', {bubbles:true}));
              }
              setVal(userField, u);
              setVal(pwField, p);
              return true;
            })();
        """.trimIndent()
        wv.evaluateJavascript(js, null)
    }

    fun scrollByPixels(tabId: String, dy: Int) {
        webViews[tabId]?.scrollBy(0, dy)
    }

    /**
     * RAM Saver: releases WebView memory for an inactive non-audio tab while preserving tab metadata.
     */
    fun sleepTab(tabId: String, isIncognito: Boolean) {
        destroyTab(tabId, isIncognito)
    }

    fun setTabDesktopMode(tabId: String, isDesktop: Boolean) {
        tabDesktopModeById[tabId] = isDesktop
    }

    fun isDesktopLikeUa(ua: String): Boolean {
        if (ua.isBlank()) return false
        val lower = ua.lowercase()
        val hasMobile = lower.contains("mobile") || lower.contains("android") || lower.contains("iphone")
        if (hasMobile) return false
        return lower.contains("windows nt") ||
            lower.contains("macintosh") ||
            lower.contains("x11; linux") ||
            lower.contains("cros")
    }

    fun applyUserAgentAndViewport(
        webView: WebView,
        userAgent: String,
        useDesktopLayout: Boolean,
        textZoom: Int? = null
    ) {
        runCatching {
            val ws = webView.settings
            val defaultMobileUa = WebSettings.getDefaultUserAgent(context)
            val resolvedUa = when {
                userAgent.isNotBlank() -> userAgent
                useDesktopLayout -> com.python.Nova.model.UserAgentPreset.DESKTOP_CHROME.userAgent
                else -> defaultMobileUa
            }
            ws.userAgentString = resolvedUa

            if (WebViewCapabilities.supportsUserAgentMetadata) {
                runCatching {
                    val metadata = if (useDesktopLayout) {
                        val brands = listOf(
                            UserAgentMetadata.BrandVersion.Builder()
                                .setBrand("Not A;Brand").setMajorVersion("99").setFullVersion("99.0.0.0").build(),
                            UserAgentMetadata.BrandVersion.Builder()
                                .setBrand("Chromium").setMajorVersion("131").setFullVersion("131.0.0.0").build(),
                            UserAgentMetadata.BrandVersion.Builder()
                                .setBrand("Google Chrome").setMajorVersion("131").setFullVersion("131.0.0.0").build()
                        )
                        UserAgentMetadata.Builder()
                            .setBrandVersionList(brands)
                            .setFullVersion("131.0.0.0")
                            .setPlatform("Windows")
                            .setPlatformVersion("10.0.0")
                            .setArchitecture("x86")
                            .setModel("")
                            .setMobile(false)
                            .setBitness(64)
                            .setWow64(false)
                            .build()
                    } else {
                        UserAgentMetadata.Builder()
                            .setPlatform("Android")
                            .setMobile(true)
                            .build()
                    }
                    WebSettingsCompat.setUserAgentMetadata(ws, metadata)
                }
            }

            // Mobile relies on the site's <meta name="viewport"> with wide viewport + overview mode and text reflow.
            // Desktop enables wide 1280px layout (via DESKTOP_VIEWPORT_JS), pinch zoom, and horizontal scrolling.
            ws.useWideViewPort = true
            ws.loadWithOverviewMode = true
            ws.setSupportZoom(true)
            ws.builtInZoomControls = true
            ws.displayZoomControls = false
            webView.isHorizontalScrollBarEnabled = useDesktopLayout
            if (!useDesktopLayout) {
                webView.setInitialScale(0)
            }
            if (textZoom != null) {
                ws.textZoom = textZoom
            }
        }
    }

    fun updateUserAgentAndReload(
        tabId: String,
        userAgent: String,
        isDesktop: Boolean,
        textZoom: Int,
        effectiveDesktop: Boolean = isDesktop || isDesktopLikeUa(userAgent),
        navigateToUrl: String? = null
    ) {
        tabDesktopModeById[tabId] = isDesktop
        val wv = webViews[tabId] ?: return
        applyUserAgentAndViewport(wv, userAgent, effectiveDesktop, textZoom)
        if (!navigateToUrl.isNullOrBlank() && navigateToUrl != NOVA_HOME_URL) {
            updateTrackedPageUrl(tabId, navigateToUrl)
            wv.loadUrl(navigateToUrl)
        } else {
            val current = wv.url
            if (!current.isNullOrBlank() && current != NOVA_HOME_URL) wv.reload()
        }
    }

    fun setTextZoom(tabId: String, zoom: Int) {
        webViews[tabId]?.settings?.textZoom = zoom.coerceIn(50, 200)
    }

    fun destroyTab(tabId: String, isIncognito: Boolean) {
        val wv = webViews.remove(tabId)
        permScriptHandlers.remove(tabId)?.forEach { runCatching { it.remove() } }
        promptedJsPerms.removeAll { it.startsWith("$tabId|") }
        currentPageUrls.remove(tabId)
        currentPageHosts.remove(tabId)
        tabDesktopModeById.remove(tabId)
        lastAppliedSettingsKey.remove(tabId)
        lastInjectedUrl.remove(tabId)
        pageStartTimesMs.remove(tabId)
        blockedCountsByTab.remove(tabId)
        blockedDomainsByTab.remove(tabId)
        playingAudioTabIds.remove(tabId)
        incognitoTabIds.remove(tabId)
        val profileName = incognitoProfiles.remove(tabId)
        runCatching {
            if (isIncognito) {
                runCatching { wv?.clearCache(true) }
                runCatching { wv?.clearHistory() }
                runCatching { wv?.clearFormData() }
            }
            runCatching { wv?.stopLoading() }
            runCatching { (wv?.parent as? ViewGroup)?.removeView(wv) }
            runCatching { wv?.removeAllViews() }
            runCatching { wv?.destroy() }
            // Delete incognito profile ONLY after destroying the WebView using it.
            if (isIncognito && profileName != null && isMultiProfileSupported) {
                runCatching { ProfileStore.getInstance().deleteProfile(profileName) }
            }
        }
    }

    fun fetchWebStorageOrigins(onResult: (Map<String, Pair<Long, Long>>) -> Unit) {
        runCatching {
            WebStorage.getInstance().getOrigins { rawMap ->
                val out = mutableMapOf<String, Pair<Long, Long>>()
                rawMap?.forEach { (k, v) ->
                    val origin = (k as? String).orEmpty()
                    val obj = v as? WebStorage.Origin
                    if (origin.isNotBlank() && obj != null) {
                        out[origin] = (obj.usage.coerceAtLeast(0L) to obj.quota.coerceAtLeast(0L))
                    }
                }
                onResult(out)
            }
        }.onFailure { onResult(emptyMap()) }
    }

    fun deleteSiteData(host: String, origin: String?, onDone: () -> Unit) {
        val cleanHost = host.lowercase().trim()
        val doneOnce = java.util.concurrent.atomic.AtomicBoolean(false)
        val finish = { if (doneOnce.compareAndSet(false, true)) onDone() }
        runCatching {
            // Expire cookies scoped to this host
            val cm = CookieManager.getInstance()
            val urlsToExpire = listOfNotNull(
                origin,
                "https://$cleanHost",
                "http://$cleanHost",
                "https://www.$cleanHost"
            ).distinct()
            urlsToExpire.forEach { u ->
                val cookieStr = cm.getCookie(u).orEmpty()
                if (cookieStr.isNotBlank()) {
                    cookieStr.split(";").forEach { part ->
                        val name = part.substringBefore("=").trim()
                        if (name.isNotBlank()) {
                            cm.setCookie(u, "$name=; Max-Age=0; path=/")
                            cm.setCookie(u, "$name=; Max-Age=0; domain=.$cleanHost; path=/")
                        }
                    }
                }
            }
            cm.flush()

            val ws = WebStorage.getInstance()
            if (WebViewCapabilities.supportsDeleteBrowsingData) {
                WebStorageCompat.deleteBrowsingDataForSite(ws, cleanHost) { finish() }
            } else {
                if (!origin.isNullOrBlank()) ws.deleteOrigin(origin)
                ws.deleteOrigin("https://$cleanHost/")
                ws.deleteOrigin("http://$cleanHost/")
                finish()
            }
        }.onFailure { finish() }
    }

    fun clearAllBrowsingData(onDone: (() -> Unit)? = null) {
        runCatching {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
            val ws = WebStorage.getInstance()
            if (WebViewCapabilities.supportsDeleteBrowsingData) {
                WebStorageCompat.deleteBrowsingData(ws) { onDone?.invoke() }
            } else {
                ws.deleteAllData()
                onDone?.invoke()
            }
            webViews.values.forEach {
                it.clearCache(true)
                it.clearHistory()
                it.clearFormData()
            }
        }.onFailure { onDone?.invoke() }
    }

    fun capturePreview(tabId: String): Bitmap? {
        val wv = webViews[tabId] ?: return null
        if (wv.width <= 0 || wv.height <= 0) return null
        return runCatching {
            val scale = 0.25f
            val bmp = Bitmap.createBitmap(
                (wv.width * scale).toInt().coerceAtLeast(1),
                (wv.height * scale).toInt().coerceAtLeast(1),
                Bitmap.Config.RGB_565
            )
            val canvas = Canvas(bmp)
            canvas.scale(scale, scale)
            wv.draw(canvas)
            bmp
        }.getOrNull()
    }

    fun captureFullPageScreenshot(tabId: String, outFile: File): Result<File> = runCatching {
        val wv = webViews[tabId] ?: error("No active web page")
        val contentHeightPx = (wv.contentHeight * wv.scale).toInt().coerceIn(wv.height.coerceAtLeast(1), 8000)
        val width = wv.width.coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(width, contentHeightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val oldScrollY = wv.scrollY
        wv.scrollTo(0, 0)
        wv.draw(canvas)
        wv.scrollTo(0, oldScrollY)
        FileOutputStream(outFile).use { fos -> bmp.compress(Bitmap.CompressFormat.PNG, 95, fos) }
        bmp.recycle()
        outFile
    }

    fun saveAsPdf(activity: Activity, tabId: String, title: String) {
        val wv = webViews[tabId] ?: return
        val printManager = activity.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val jobName = "Nova_${title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32)}"
        val adapter = wv.createPrintDocumentAdapter(jobName)
        printManager.print(jobName, adapter, PrintAttributes.Builder().build())
    }

    fun saveOfflineArchive(tabId: String, outFile: File, onDone: (Boolean, File) -> Unit) {
        val wv = webViews[tabId] ?: run {
            onDone(false, outFile)
            return
        }
        wv.saveWebArchive(outFile.absolutePath, false) { savedPath ->
            onDone(!savedPath.isNullOrBlank() && File(savedPath).exists(), File(savedPath ?: outFile.absolutePath))
        }
    }

    fun extractPageSource(tabId: String, onResult: (String) -> Unit) {
        val wv = webViews[tabId] ?: return onResult("")
        wv.evaluateJavascript("document.documentElement.outerHTML") { raw ->
            onResult(decodeJsString(raw))
        }
    }

    fun extractReaderContent(tabId: String, onResult: (ReaderContent?) -> Unit) {
        val wv = webViews[tabId] ?: return onResult(null)
        val js = """
            (function(){
              var title = document.title || '';
              var url = location.href || '';
              var meta = document.querySelector('meta[name="author"]');
              var byline = meta ? (meta.content || '') : '';
              var root = document.querySelector('article') || document.querySelector('main') || document.body;
              var nodes = root ? root.querySelectorAll('p, h1, h2, h3, li, blockquote') : [];
              var paras = [];
              for (var i = 0; i < nodes.length && paras.length < 120; i++) {
                var t = (nodes[i].innerText || '').trim();
                if (t.length > 25) paras.push(t);
              }
              return JSON.stringify({title:title, byline:byline, url:url, paragraphs:paras});
            })();
        """.trimIndent()
        wv.evaluateJavascript(js) { raw ->
            val decoded = decodeJsString(raw)
            val parsed = runCatching {
                val obj = JSONObject(decoded)
                val arr = obj.optJSONArray("paragraphs")
                val list = mutableListOf<String>()
                if (arr != null) for (i in 0 until arr.length()) list.add(arr.optString(i))
                if (list.isEmpty()) null else ReaderContent(
                    title = obj.optString("title"),
                    byline = obj.optString("byline"),
                    url = obj.optString("url"),
                    paragraphs = list
                )
            }.getOrNull()
            onResult(parsed)
        }
    }

    private fun decodeJsString(raw: String?): String {
        if (raw.isNullOrBlank() || raw == "null") return ""
        return runCatching { JSONObject("{\"v\":$raw}").getString("v") }.getOrDefault(raw)
    }

    private fun injectMediaEnhancer(wv: WebView, defaultSpeed: Float) {
        val js = """
            (function(){
              if(window.__novaMediaInit) return;
              window.__novaMediaInit = true;
              var defSpeed = ${defaultSpeed.coerceIn(0.5f, 3.0f)};
              function reportAudio(){
                var anyPlaying = false;
                var list = document.getElementsByTagName('video');
                for(var i = 0; i < list.length; i++){ if(!list[i].paused && !list[i].ended){ anyPlaying = true; break; } }
                if(!anyPlaying){
                  var alist = document.getElementsByTagName('audio');
                  for(var j = 0; j < alist.length; j++){ if(!alist[j].paused && !alist[j].ended){ anyPlaying = true; break; } }
                }
                console.log('$MARKER_AUDIO' + JSON.stringify({playing:anyPlaying}));
              }
              function bindMedia(m){
                if(!m || m.__novaBound) return;
                m.__novaBound = true;
                try { if(defSpeed !== 1) m.playbackRate = defSpeed; } catch(e){}
                m.addEventListener('play', reportAudio, {passive:true});
                m.addEventListener('pause', reportAudio, {passive:true});
                m.addEventListener('ended', reportAudio, {passive:true});
                if(m.tagName === 'VIDEO'){
                  var lastTap = 0;
                  m.addEventListener('touchend', function(ev){
                    var now = Date.now();
                    if(now - lastTap < 300 && ev.changedTouches && ev.changedTouches.length === 1){
                      var rect = m.getBoundingClientRect();
                      var x = ev.changedTouches[0].clientX - rect.left;
                      if(x < rect.width * 0.4){
                        m.currentTime = Math.max(0, m.currentTime - 10);
                      } else if(x > rect.width * 0.6){
                        var dur = isNaN(m.duration) ? m.currentTime + 10 : m.duration;
                        m.currentTime = Math.min(dur, m.currentTime + 10);
                      }
                    }
                    lastTap = now;
                  }, {passive:true});
                }
              }
              function scanExisting(){
                var vs = document.getElementsByTagName('video');
                for(var i = 0; i < vs.length; i++) bindMedia(vs[i]);
                var aus = document.getElementsByTagName('audio');
                for(var j = 0; j < aus.length; j++) bindMedia(aus[j]);
              }
              scanExisting();
              // No MutationObserver or polling timers: bind lazy media on passive play capture only.
              document.addEventListener('play', function(ev){
                var t = ev && ev.target;
                if(t && (t.tagName === 'VIDEO' || t.tagName === 'AUDIO')){
                  bindMedia(t);
                  reportAudio();
                }
              }, {capture:true, passive:true});
            })();
        """.trimIndent()
        safeEvalJs(wv, js)
    }

    fun destroyAll() {
        val warm = warmedWebView
        warmedWebView = null
        runCatching { warm?.destroy() }
        webViews.keys.toList().forEach { id ->
            destroyTab(id, incognitoTabIds.contains(id) || incognitoProfiles.containsKey(id))
        }
    }

    companion object {
        private const val MARKER_PICK = "__NOVA_PICK__:"
        private const val MARKER_MEDIA = "__NOVA_MEDIA__:"
        private const val MARKER_AUDIO = "__NOVA_AUDIO__:"
        private const val MARKER_PW = "__NOVA_PW__:"
        private const val MARKER_BYTES = "__NOVA_BYTES__:"

        private val COOKIE_BANNER_HIDE_JS = """
            (function(){
              if(document.getElementById('__nova_cookie_hide')) return;
              var st = document.createElement('style');
              st.id = '__nova_cookie_hide';
              st.textContent = [
                '#onetrust-consent-sdk', '#onetrust-banner-sdk', '#CybotCookiebotDialog',
                '#cookie-banner', '#cookie-consent', '#cookieNotice', '#cookie-law-info-bar',
                '#qc-cmp2-container', '#didomi-host', '.cc-window', '.cc-banner',
                '.cookie-banner', '.cookie-consent', '.cookie-notice', '.cookie-popup',
                '.gdpr-banner', '.fc-consent-root', '[id*="cookie-banner" i]',
                '[id*="cookie-consent" i]', '[class*="cookie-banner" i]',
                '[class*="cookie-consent" i]', '[aria-label*="cookie" i][role="dialog"]'
              ].join(',') + ' { display:none !important; visibility:hidden !important; pointer-events:none !important; }';
              (document.head || document.documentElement).appendChild(st);
            })();
        """.trimIndent()

        private val MEDIA_SCAN_JS = """
            (function(){
              var out = [];
              var seen = {};
              function push(url, kind, mime){
                if(!url || seen[url] || url.indexOf('blob:') === 0 || url.indexOf('data:') === 0) return;
                seen[url] = 1;
                out.push({url:url, kind:kind, mime:mime || '', title:document.title || ''});
              }
              document.querySelectorAll('video').forEach(function(v){
                push(v.currentSrc || v.src, 'video', 'video/mp4');
                v.querySelectorAll('source').forEach(function(s){ push(s.src, 'video', s.type || 'video/mp4'); });
              });
              document.querySelectorAll('audio').forEach(function(a){
                push(a.currentSrc || a.src, 'audio', 'audio/mpeg');
                a.querySelectorAll('source').forEach(function(s){ push(s.src, 'audio', s.type || 'audio/mpeg'); });
              });
              document.querySelectorAll('a[href]').forEach(function(a){
                var h = a.href || '';
                if(/\.(mp4|webm|mkv|mov|m4v)(\?|$)/i.test(h)) push(h, 'video', 'video/mp4');
                else if(/\.(mp3|m4a|aac|ogg|wav|flac)(\?|$)/i.test(h)) push(h, 'audio', 'audio/mpeg');
              });
              console.log('$MARKER_MEDIA' + JSON.stringify(out.slice(0, 20)));
            })();
        """.trimIndent()

        private val ELEMENT_PICKER_ENABLE_JS = """
            (function(){
              if(window.__novaPickerOn) return;
              window.__novaPickerOn = true;
              function buildSelector(el){
                if(!el || el.nodeType !== 1) return '';
                if(el.id && /^[a-zA-Z][\w-]*$/.test(el.id)) return '#' + el.id;
                var parts = [];
                var cur = el;
                while(cur && cur.nodeType === 1 && cur.tagName !== 'HTML' && cur.tagName !== 'BODY' && parts.length < 4){
                  var tag = cur.tagName.toLowerCase();
                  if(cur.id && /^[a-zA-Z][\w-]*$/.test(cur.id)){ parts.unshift('#' + cur.id); break; }
                  var cls = (typeof cur.className === 'string' ? cur.className : '').trim().split(/\s+/).filter(function(c){ return /^[a-zA-Z][\w-]*$/.test(c) && c.length < 28; }).slice(0,2);
                  if(cls.length > 0) tag += '.' + cls.join('.');
                  parts.unshift(tag);
                  cur = cur.parentElement;
                }
                return parts.join(' > ');
              }
              window.__novaPickerHandler = function(ev){
                if(!window.__novaPickerOn) return;
                ev.preventDefault();
                ev.stopPropagation();
                var el = ev.target;
                if(!el || el.tagName === 'HTML' || el.tagName === 'BODY') return;
                var sel = buildSelector(el);
                if(!sel) return;
                el.style.setProperty('display', 'none', 'important');
                var label = (el.tagName.toLowerCase() + (el.innerText ? ': ' + el.innerText.trim().slice(0,24) : ''));
                console.log('$MARKER_PICK' + JSON.stringify({selector:sel, label:label}));
              };
              document.addEventListener('click', window.__novaPickerHandler, true);
              document.documentElement.style.outline = '3px solid #38D4F5';
            })();
        """.trimIndent()

        private val ELEMENT_PICKER_DISABLE_JS = """
            (function(){
              window.__novaPickerOn = false;
              if(window.__novaPickerHandler){
                document.removeEventListener('click', window.__novaPickerHandler, true);
                window.__novaPickerHandler = null;
              }
              document.documentElement.style.outline = '';
            })();
        """.trimIndent()

        private val PASSWORD_CAPTURE_JS = """
            (function(){
              if(window.__novaPwHooked) return;
              window.__novaPwHooked = true;
              function capture(form){
                if(!form) return;
                var pw = form.querySelector('input[type="password"]');
                if(!pw || !pw.value) return;
                var user = form.querySelector('input[type="email"], input[name*="user" i], input[name*="email" i], input[name*="login" i], input[type="text"]');
                console.log('$MARKER_PW' + JSON.stringify({u: user ? user.value : '', p: pw.value}));
              }
              document.addEventListener('submit', function(ev){ capture(ev.target); }, {capture:true, passive:true});
              document.addEventListener('click', function(ev){
                var btn = ev.target && ev.target.closest ? ev.target.closest('button[type="submit"], input[type="submit"]') : null;
                if(btn && btn.form) capture(btn.form);
              }, {capture:true, passive:true});
            })();
        """.trimIndent()

        private val DATA_USAGE_JS = """
            (function(){
              if(window.__novaBytesSent) return;
              window.__novaBytesSent = true;
              setTimeout(function(){
                try {
                  var entries = performance.getEntriesByType('resource') || [];
                  var bytes = 0;
                  for(var i = 0; i < entries.length; i++){
                    var e = entries[i];
                    bytes += (e.transferSize || e.encodedBodySize || e.decodedBodySize || 12000);
                  }
                  var nav = performance.getEntriesByType('navigation') || [];
                  if(nav.length > 0){
                    bytes += (nav[0].transferSize || nav[0].encodedBodySize || 35000);
                  }
                  if(bytes > 0){
                    console.log('$MARKER_BYTES' + JSON.stringify({bytes: Math.round(bytes), reqs: entries.length + 1}));
                  }
                } catch(e){}
              }, 1200);
            })();
        """.trimIndent()
        private const val MARKER_PERM_ASK = "__NOVA_PERM_ASK__:"

        private fun buildClipboardGuardJs(askPrompt: Boolean): String {
            val notify = if (askPrompt) "try{console.log('${MARKER_PERM_ASK}clipboard');}catch(e){}" else ""
            return """
                (function(){
                  if(window.__novaClipGuard)return;window.__novaClipGuard=1;
                  try{
                    if(navigator.clipboard){
                      var deny=function(){ $notify return Promise.reject(new DOMException('Clipboard blocked by site settings','NotAllowedError')); };
                      navigator.clipboard.readText=deny;
                      navigator.clipboard.read=deny;
                      navigator.clipboard.writeText=deny;
                      navigator.clipboard.write=deny;
                    }
                  }catch(e){}
                })();
            """.trimIndent()
        }

        private fun buildMotionGuardJs(askPrompt: Boolean): String {
            val notify = if (askPrompt) "try{console.log('${MARKER_PERM_ASK}motion_sensors');}catch(e){}" else ""
            return """
                (function(){
                  if(window.__novaMotionGuard)return;window.__novaMotionGuard=1;
                  try{
                    var origAdd=window.addEventListener;
                    window.addEventListener=function(type,fn,opts){
                      if(type==='devicemotion'||type==='deviceorientation'||type==='deviceorientationabsolute'){
                        $notify return;
                      }
                      return origAdd.apply(this,arguments);
                    };
                    ['Accelerometer','Gyroscope','LinearAccelerationSensor','Magnetometer','AbsoluteOrientationSensor','RelativeOrientationSensor'].forEach(function(k){
                      if(k in window){
                        try{ Object.defineProperty(window,k,{get:function(){ $notify return undefined; },configurable:true}); }catch(e){}
                      }
                    });
                  }catch(e){}
                })();
            """.trimIndent()
        }

        private val EMBEDDED_CONTENT_BLOCK_JS = """
            (function(){
              if(window.__novaEmbedGuard)return;window.__novaEmbedGuard=1;
              try{
                var h=location.hostname.toLowerCase();
                document.querySelectorAll('iframe').forEach(function(f){
                  var s=f.getAttribute('src')||'';
                  if(s.indexOf('http')===0){
                    var u=new URL(s,location.href);
                    if(u.hostname.toLowerCase()!==h && !u.hostname.toLowerCase().endsWith('.'+h)){
                      f.removeAttribute('src');
                      f.style.display='none';
                    }
                  }
                });
              }catch(e){}
            })();
        """.trimIndent()

        private val FALLBACK_MUTE_JS = """
            (function(){
              if(window.__novaMuteGuard)return;window.__novaMuteGuard=1;
              try{
                document.querySelectorAll('video,audio').forEach(function(m){m.muted=true;});
                var op=HTMLMediaElement.prototype.play;
                HTMLMediaElement.prototype.play=function(){this.muted=true;return op.apply(this,arguments);};
              }catch(e){}
            })();
        """.trimIndent()

        private val WEBRTC_AND_SENSOR_BLOCK_JS = """
            (function(){
              if(window.__novaTorGuard)return;window.__novaTorGuard=1;
              try{
                var blocked=function(){throw new DOMException('Blocked in Tor mode','NotAllowedError');};
                ['RTCPeerConnection','webkitRTCPeerConnection','mozRTCPeerConnection','RTCDataChannel','RTCSessionDescription','RTCIceCandidate'].forEach(function(k){
                  if(k in window){
                    try{Object.defineProperty(window,k,{value:undefined,writable:false,configurable:false});}catch(e){}
                  }
                });
                if(navigator.mediaDevices){
                  try{navigator.mediaDevices.getUserMedia=function(){return Promise.reject(new DOMException('Blocked in Tor mode','NotAllowedError'));};}catch(e){}
                  try{navigator.mediaDevices.enumerateDevices=function(){return Promise.resolve([]);};}catch(e){}
                }
                if(navigator.getUserMedia){try{navigator.getUserMedia=function(c,s,e){if(e)e(new DOMException('Blocked in Tor mode','NotAllowedError'));};}catch(e){}}
                if(navigator.webkitGetUserMedia){try{navigator.webkitGetUserMedia=function(c,s,e){if(e)e(new DOMException('Blocked in Tor mode','NotAllowedError'));};}catch(e){}}
                if(navigator.geolocation){
                  try{
                    navigator.geolocation.getCurrentPosition=function(s,e){if(e)e({code:1,message:'Blocked in Tor mode'});};
                    navigator.geolocation.watchPosition=function(s,e){if(e)e({code:1,message:'Blocked in Tor mode'});return 0;};
                  }catch(e){}
                }
                if(typeof blocked==='function')void 0;
              }catch(e){}
            })();
        """.trimIndent()

        private val DESKTOP_VIEWPORT_JS = """
            (function(){
              try{
                var w = 1280;
                var m = document.querySelector('meta[name="viewport"]');
                if(!m){
                  m = document.createElement('meta');
                  m.name = 'viewport';
                  (document.head || document.documentElement).appendChild(m);
                }
                m.setAttribute('content', 'width=' + w + ', user-scalable=yes');
              }catch(e){}
            })();
        """.trimIndent()
    }
}
