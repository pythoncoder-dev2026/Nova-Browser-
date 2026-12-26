package com.python.Nova.ui.screens

import android.annotation.SuppressLint
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.python.Nova.browser.UrlUtils
import com.python.Nova.model.SearchEngine
import com.python.Nova.ui.components.SubScreenScaffoldHeader
import com.python.Nova.ui.theme.LocalNovaStrings

/**
 * Dual-pane Split Screen browser with draggable divider.
 * Adapts automatically: top/bottom on compact portrait, side-by-side on wide/landscape screens.
 */
@Composable
fun SplitScreenView(
    initialTopUrl: String,
    initialBottomUrl: String,
    searchEngine: SearchEngine,
    javaScriptEnabled: Boolean,
    blockImages: Boolean,
    onBack: () -> Unit
) {
    val strings = LocalNovaStrings.current
    var splitRatio by remember { mutableFloatStateOf(0.5f) }
    var topUrl by remember { mutableStateOf(initialTopUrl.ifBlank { "https://www.wikipedia.org" }) }
    var bottomUrl by remember { mutableStateOf(initialBottomUrl.ifBlank { searchEngine.homeUrl() }) }
    var topReloadToken by remember { mutableStateOf(0) }
    var bottomReloadToken by remember { mutableStateOf(0) }

    Scaffold(
        topBar = {
            SubScreenScaffoldHeader(
                title = strings.splitScreen,
                subtitle = "Drag the divider to resize panes",
                onBack = onBack
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            val isSideBySide = maxWidth > maxHeight
            val density = LocalDensity.current
            val totalSpanPx = with(density) { (if (isSideBySide) maxWidth else maxHeight).toPx() }.coerceAtLeast(1f)

            if (isSideBySide) {
                Row(modifier = Modifier.fillMaxSize()) {
                    SplitPane(
                        url = topUrl,
                        reloadToken = topReloadToken,
                        searchEngine = searchEngine,
                        javaScriptEnabled = javaScriptEnabled,
                        blockImages = blockImages,
                        onNavigate = { topUrl = it },
                        onReload = { topReloadToken++ },
                        modifier = Modifier.weight(splitRatio).fillMaxHeight()
                    )
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .pointerInput(totalSpanPx) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    splitRatio = (splitRatio + dragAmount.x / totalSpanPx).coerceIn(0.22f, 0.78f)
                                }
                            }
                            .testTag("split_divider"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(42.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                    SplitPane(
                        url = bottomUrl,
                        reloadToken = bottomReloadToken,
                        searchEngine = searchEngine,
                        javaScriptEnabled = javaScriptEnabled,
                        blockImages = blockImages,
                        onNavigate = { bottomUrl = it },
                        onReload = { bottomReloadToken++ },
                        modifier = Modifier.weight(1f - splitRatio).fillMaxHeight()
                    )
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    SplitPane(
                        url = topUrl,
                        reloadToken = topReloadToken,
                        searchEngine = searchEngine,
                        javaScriptEnabled = javaScriptEnabled,
                        blockImages = blockImages,
                        onNavigate = { topUrl = it },
                        onReload = { topReloadToken++ },
                        modifier = Modifier.weight(splitRatio).fillMaxWidth()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .pointerInput(totalSpanPx) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    splitRatio = (splitRatio + dragAmount.y / totalSpanPx).coerceIn(0.22f, 0.78f)
                                }
                            }
                            .testTag("split_divider"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.DragHandle,
                            contentDescription = "Drag to resize split panes",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    SplitPane(
                        url = bottomUrl,
                        reloadToken = bottomReloadToken,
                        searchEngine = searchEngine,
                        javaScriptEnabled = javaScriptEnabled,
                        blockImages = blockImages,
                        onNavigate = { bottomUrl = it },
                        onReload = { bottomReloadToken++ },
                        modifier = Modifier.weight(1f - splitRatio).fillMaxWidth()
                    )
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SplitPane(
    url: String,
    reloadToken: Int,
    searchEngine: SearchEngine,
    javaScriptEnabled: Boolean,
    blockImages: Boolean,
    onNavigate: (String) -> Unit,
    onReload: () -> Unit,
    modifier: Modifier = Modifier
) {
    var input by remember(url) { mutableStateOf(url) }
    val focusManager = LocalFocusManager.current
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                webViewRef?.stopLoading()
                webViewRef?.destroy()
            }
            webViewRef = null
        }
    }

    Column(modifier = modifier) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.weight(1f).height(34.dp)
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        BasicTextField(
                            value = input,
                            onValueChange = { input = it },
                            singleLine = true,
                            textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = androidx.compose.ui.text.input.KeyboardType.Text,
                                imeAction = ImeAction.Go
                            ),
                            keyboardActions = KeyboardActions(onGo = {
                                val resolved = UrlUtils.resolveInput(input, searchEngine)
                                onNavigate(resolved)
                                webViewRef?.loadUrl(resolved)
                                focusManager.clearFocus()
                            }),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                Spacer(Modifier.width(2.dp))
                IconButton(onClick = onReload) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Reload pane", modifier = Modifier.size(18.dp))
                }
            }
        }
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    // Keep window hardware acceleration enabled without forcing an extra offscreen GPU layer or software layer.
                    setLayerType(android.view.View.LAYER_TYPE_NONE, null)
                    isNestedScrollingEnabled = true
                    overScrollMode = android.view.View.OVER_SCROLL_ALWAYS
                    settings.javaScriptEnabled = javaScriptEnabled
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    @Suppress("DEPRECATION")
                    settings.allowFileAccessFromFileURLs = false
                    @Suppress("DEPRECATION")
                    settings.allowUniversalAccessFromFileURLs = false
                    @Suppress("DEPRECATION")
                    settings.savePassword = false
                    @Suppress("DEPRECATION")
                    settings.saveFormData = false
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.useWideViewPort = true
                    settings.loadWithOverviewMode = true
                    if (runCatching { androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.SAFE_BROWSING_ENABLE) }.getOrDefault(false)) {
                        runCatching { androidx.webkit.WebSettingsCompat.setSafeBrowsingEnabled(settings, true) }
                    }
                    settings.blockNetworkImage = blockImages
                    settings.loadsImagesAutomatically = !blockImages
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: android.webkit.WebResourceRequest?
                        ): Boolean {
                            val scheme = request?.url?.scheme?.lowercase().orEmpty()
                            return scheme != "http" && scheme != "https"
                        }
                        override fun onPageFinished(view: WebView?, loadedUrl: String?) {
                            if (!loadedUrl.isNullOrBlank()) {
                                input = loadedUrl
                            }
                        }
                        override fun onReceivedSslError(
                            view: WebView?,
                            handler: android.webkit.SslErrorHandler?,
                            error: android.net.http.SslError?
                        ) {
                            runCatching { handler?.cancel() }
                        }
                        override fun onRenderProcessGone(
                            view: WebView?,
                            detail: android.webkit.RenderProcessGoneDetail?
                        ): Boolean {
                            runCatching {
                                view?.stopLoading()
                                (view?.parent as? android.view.ViewGroup)?.removeView(view)
                                view?.destroy()
                            }
                            if (webViewRef === view) webViewRef = null
                            onReload()
                            return true
                        }
                    }
                    if (UrlUtils.isSafeNavigableUrl(url)) {
                        runCatching { loadUrl(url) }
                    }
                    webViewRef = this
                }
            },
            update = { wv ->
                wv.settings.javaScriptEnabled = javaScriptEnabled
                wv.settings.blockNetworkImage = blockImages
                wv.settings.loadsImagesAutomatically = !blockImages
                if (reloadToken > 0 && wv.tag != reloadToken) {
                    wv.tag = reloadToken
                    wv.reload()
                }
            },
            modifier = Modifier.fillMaxWidth().weight(1f)
        )
    }
}
