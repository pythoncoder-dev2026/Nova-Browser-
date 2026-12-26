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
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.ProfileStore
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.python.Nova.data.db.BlockedElementEntity
import com.python.Nova.data.db.UserScriptEntity
import com.python.Nova.download.FastDownloadService
import com.python.Nova.model.DetectedMediaItem
import com.python.Nova.model.NOVA_HOME_URL
import com.python.Nova.model.NovaSettings
import com.python.Nova.model.ReaderContent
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
        val getDefaultVideoSpeed: () -> Float = { 1.0f }
    )

    private val webViews = ConcurrentHashMap<String, WebView>()
    private val incognitoProfiles = ConcurrentHashMap<String, String>()
    // Thread-safe snapshots read on Chromium's background thread inside shouldInterceptRequest.
    private val currentPageUrls = ConcurrentHashMap<String, String>()
    private val currentPageHosts = ConcurrentHashMap<String, String>()
    private val lastAppliedSettingsKey = ConcurrentHashMap<String, String>()
    private val lastInjectedUrl = ConcurrentHashMap<String, String>()
    private val pageStartTimesMs = ConcurrentHashMap<String, Long>()
    private val blockedCountsByTab = ConcurrentHashMap<String, AtomicInteger>()
    private val blockedDomainsByTab = ConcurrentHashMap<String, MutableSet<String>>()
    private val playingAudioTabIds = ConcurrentHashMap.newKeySet<String>()
    @Volatile private var activeTabId: String = ""
    @Volatile private var timersPaused: Boolean = false
    @Volatile private var currentAdBlockEnabled: Boolean = true
    @Volatile private var currentSettings: NovaSettings = NovaSettings()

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
            runCatching {
                wv.settings.offscreenPreRaster = isTarget && !isLowRamDevice
            }
            if (isTarget) {
                runCatching { wv.onResume() }
            } else if (!backgroundAudioEnabled || !playingAudioTabIds.contains(id)) {
                runCatching { wv.onPause() }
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

        val wv = WebView(context)
        // Keep window hardware acceleration enabled without forcing an extra offscreen GPU FBO or software layer.
        wv.setLayerType(View.LAYER_TYPE_NONE, null)
        wv.isNestedScrollingEnabled = true
        wv.overScrollMode = View.OVER_SCROLL_ALWAYS
        wv.isVerticalScrollBarEnabled = true
        wv.isHorizontalScrollBarEnabled = false
        wv.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )

        if (isIncognito && isMultiProfileSupported) {
            val profileName = "incognito_$tabId"
            runCatching {
                ProfileStore.getInstance().getOrCreateProfile(profileName)
                WebViewCompat.setProfile(wv, profileName)
                incognitoProfiles[tabId] = profileName
            }
        }

        applySettings(wv, settings, isIncognito)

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
                if (!currentAdBlockEnabled || request == null) return null
                val reqUrl = request.url?.toString() ?: return null
                val pageHost = currentPageHosts[tabId]
                val blockedDomain = adBlocker.matchBlockedDomainWithPageHost(reqUrl, pageHost) ?: return null
                blockedCountsByTab.computeIfAbsent(tabId) { AtomicInteger(0) }.incrementAndGet()
                if (!isIncognito) {
                    val set = blockedDomainsByTab.computeIfAbsent(tabId) { ConcurrentHashMap.newKeySet() }
                    if (set.size < 25) set.add(blockedDomain)
                }
                callbacks.onAdBlocked(tabId)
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
                        // HTTPS-Only Mode guard for main frame HTTP navigations
                        if (scheme == "http" && request.isForMainFrame && activeSettings.httpsOnlyMode && !callbacks.isHttpHostAllowedOnce(host)) {
                            if (host != "127.0.0.1" && host != "localhost") {
                                callbacks.onHttpWarning(tabId, targetUrl, host)
                                return@runCatching true
                            }
                        }
                        if (request.isForMainFrame) {
                            updateTrackedPageUrl(tabId, targetUrl)
                        }
                        val customUa = runCatching { callbacks.getEffectiveUserAgent(targetUrl, false) }.getOrDefault("")
                        runCatching {
                            view?.settings?.userAgentString = customUa.ifBlank { WebSettings.getDefaultUserAgent(context) }
                        }
                        return@runCatching false
                    }
                if (scheme == "intent") {
                    val safeFallback = runCatching {
                        val parsed = android.content.Intent.parseUri(uri.toString(), android.content.Intent.URI_INTENT_SCHEME)
                        parsed.component = null
                        parsed.selector = null
                        parsed.addCategory(android.content.Intent.CATEGORY_BROWSABLE)
                        parsed.getStringExtra("browser_fallback_url")
                    }.getOrNull()
                    if (!safeFallback.isNullOrBlank() && UrlUtils.isSafeNavigableUrl(safeFallback)) {
                        val fbUri = android.net.Uri.parse(safeFallback)
                        if (fbUri.scheme.equals("https", ignoreCase = true) ||
                            (fbUri.scheme.equals("http", ignoreCase = true) && !activeSettings.httpsOnlyMode)
                        ) {
                            runCatching { view?.loadUrl(safeFallback) }
                        } else if (fbUri.scheme.equals("http", ignoreCase = true)) {
                            callbacks.onHttpWarning(tabId, safeFallback, fbUri.host.orEmpty())
                        }
                    }
                    return@runCatching true
                }
                if (scheme in setOf("mailto", "tel", "sms", "geo")) {
                    callbacks.onOpenExternalScheme(uri.toString())
                }
                true
                }.getOrDefault(false)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                runCatching {
                    val safeUrl = url.orEmpty()
                    if (safeUrl.isNotBlank()) updateTrackedPageUrl(tabId, safeUrl)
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
                        if (activeSettings.javaScriptEnabled &&
                            UrlUtils.isSafeNavigableUrl(safeUrl) &&
                            lastInjectedUrl.put(tabId, safeUrl) != safeUrl
                        ) {
                            // 1. User scripts (each guarded to run once per document)
                            if (activeSettings.userScriptsEnabled) {
                                runCatching { callbacks.getScriptsForUrl(safeUrl) }.getOrDefault(emptyList()).forEach { script ->
                                    val code = script.scriptCode
                                    if (code.isNotBlank()) {
                                        val guard = "__novaUs_${script.id}"
                                        val wrapped = "(function(){if(window.$guard)return;window.$guard=1;'use strict';try{$code}catch(e){}})();"
                                        safeEvalJs(w, wrapped)
                                    }
                                }
                            }
                            // 2. Cookie consent banner hiding (CSS-only, guarded once)
                            if (activeSettings.cookieBannerHidingEnabled) {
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
                            // 5. Media detector + double-tap 10s skip + default playback speed + audio play state
                            runCatching { injectMediaEnhancer(w, callbacks.getDefaultVideoSpeed()) }
                            // 6. Password save capture (STRICT: exact HTTPS origin only, NEVER in incognito)
                            if (!isIncognito && CryptoHelper.extractExactHttpsOrigin(safeUrl) != null) {
                                safeEvalJs(w, PASSWORD_CAPTURE_JS)
                            }
                            // 7. Deferred site data usage reporter (never blocks load/scroll)
                            safeEvalJs(w, DATA_USAGE_JS)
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
                return runCatching {
                    if (currentSettings.blockPopups && !isUserGesture) return@runCatching false
                    val extra = view?.hitTestResult?.extra
                    if (!extra.isNullOrBlank() && UrlUtils.isSafeNavigableUrl(extra)) {
                        callbacks.onOpenNewTab(extra, isIncognito)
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
                if (request != null) runCatching { callbacks.onPermissionRequest(request) }
            }

            override fun onGeolocationPermissionsShowPrompt(origin: String?, callback: GeolocationPermissions.Callback?) {
                if (origin != null && callback != null) runCatching { callbacks.onGeolocationPrompt(origin, callback) }
            }
        }

        webViews[tabId] = wv
        lastAppliedSettingsKey[tabId] = "${settings.webSettingsKey()}|$isIncognito"
        return wv
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun applySettings(webView: WebView, settings: NovaSettings, isIncognito: Boolean) {
        currentSettings = settings
        currentAdBlockEnabled = settings.adBlockEnabled
        val key = "${settings.webSettingsKey()}|$isIncognito"
        val tabKey = webViews.entries.firstOrNull { it.value === webView }?.key
        if (tabKey != null && lastAppliedSettingsKey[tabKey] == key) {
            return
        }
        runCatching {
            val ws = webView.settings
            ws.javaScriptEnabled = settings.javaScriptEnabled
            ws.domStorageEnabled = true
            @Suppress("DEPRECATION")
            ws.databaseEnabled = !isIncognito || isMultiProfileSupported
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
            ws.javaScriptCanOpenWindowsAutomatically = !settings.blockPopups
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
            ws.setGeolocationEnabled(true)
            @Suppress("DEPRECATION")
            ws.savePassword = false
            @Suppress("DEPRECATION")
            ws.saveFormData = false
            if (runCatching { WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE) }.getOrDefault(false)) {
                runCatching { WebSettingsCompat.setSafeBrowsingEnabled(ws, true) }
            }

            runCatching {
                val cookieManager = if (isIncognito && isMultiProfileSupported) {
                    runCatching { WebViewCompat.getProfile(webView).cookieManager }.getOrElse { CookieManager.getInstance() }
                } else {
                    CookieManager.getInstance()
                }
                cookieManager.setAcceptCookie(true)
                cookieManager.setAcceptThirdPartyCookies(webView, !settings.blockThirdPartyCookies && !isIncognito)
            }

            if (runCatching { WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING) }.getOrDefault(false)) {
                runCatching { WebSettingsCompat.setAlgorithmicDarkeningAllowed(ws, settings.forceDarkWebsites) }
            }
            runCatching {
                ws.offscreenPreRaster = tabKey != null && tabKey == activeTabId && !isLowRamDevice
            }
            if (tabKey != null) {
                lastAppliedSettingsKey[tabKey] = key
            }
        }
    }

    fun getWebView(tabId: String): WebView? = webViews[tabId]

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

    fun updateUserAgentAndReload(tabId: String, userAgent: String, isDesktop: Boolean, textZoom: Int) {
        val wv = webViews[tabId] ?: return
        wv.settings.userAgentString = userAgent.ifBlank { WebSettings.getDefaultUserAgent(context) }
        wv.settings.useWideViewPort = true
        wv.settings.loadWithOverviewMode = true
        wv.settings.textZoom = textZoom
        if (isDesktop && userAgent.isBlank()) {
            wv.settings.userAgentString = com.python.Nova.model.UserAgentPreset.DESKTOP_CHROME.userAgent
        }
        val current = wv.url
        if (!current.isNullOrBlank() && current != NOVA_HOME_URL) wv.reload()
    }

    fun setTextZoom(tabId: String, zoom: Int) {
        webViews[tabId]?.settings?.textZoom = zoom.coerceIn(50, 200)
    }

    fun destroyTab(tabId: String, isIncognito: Boolean) {
        val wv = webViews.remove(tabId)
        currentPageUrls.remove(tabId)
        currentPageHosts.remove(tabId)
        lastAppliedSettingsKey.remove(tabId)
        lastInjectedUrl.remove(tabId)
        pageStartTimesMs.remove(tabId)
        blockedCountsByTab.remove(tabId)
        blockedDomainsByTab.remove(tabId)
        playingAudioTabIds.remove(tabId)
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

    fun clearAllBrowsingData() {
        runCatching {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
            android.webkit.WebStorage.getInstance().deleteAllData()
            webViews.values.forEach {
                it.clearCache(true)
                it.clearHistory()
                it.clearFormData()
            }
        }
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
        webViews.keys.toList().forEach { id ->
            destroyTab(id, incognitoProfiles.containsKey(id))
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
    }
}
