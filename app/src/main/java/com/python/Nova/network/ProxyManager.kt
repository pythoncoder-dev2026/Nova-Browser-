package com.python.Nova.network

import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import com.python.Nova.model.NovaSettings
import com.python.Nova.model.ProxyStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executor

/**
 * Applies Nova's local loopback proxy (127.0.0.1) to all WebViews via androidx.webkit ProxyController.
 * STRICT FAIL-CLOSED: Deliberately omits .addDirect() so WebView NEVER silently bypasses a failed proxy or DoH.
 *
 * Lazily initializes ProxyController only when DoH or an upstream proxy is actually enabled,
 * avoiding unnecessary Chromium engine startup on cold launch.
 */
class ProxyManager(val localProxyServer: LocalProxyServer) {

    private val _supported = MutableStateFlow(false)
    val supported: StateFlow<Boolean> = _supported.asStateFlow()

    val status: StateFlow<ProxyStatus> = localProxyServer.status

    private val executor = Executor { it.run() }

    @Volatile
    private var overrideApplied = false

    fun applySettings(settings: NovaSettings, onApplied: (String?) -> Unit = {}) {
        val shouldProxy = localProxyServer.shouldBeActive(settings)

        // Avoid waking up Android System WebView / Chromium on startup when no proxy or DoH is active
        // and no previous override needs clearing.
        if (!shouldProxy && !overrideApplied) {
            localProxyServer.updateConfig(settings)
            onApplied(null)
            return
        }

        val isSupported = WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)
        _supported.value = isSupported
        if (!isSupported) {
            if (shouldProxy) {
                onApplied("WebView ProxyController override is not supported on this device's System WebView.")
            } else {
                onApplied(null)
            }
            return
        }

        localProxyServer.updateConfig(settings)

        if (shouldProxy) {
            val port = localProxyServer.listenPort
            val proxyConfig = ProxyConfig.Builder()
                // No .addDirect() fallback: fail closed when local proxy cannot reach DoH or upstream proxy.
                .addProxyRule("http://127.0.0.1:$port")
                .build()
            runCatching {
                ProxyController.getInstance().setProxyOverride(proxyConfig, executor) {
                    overrideApplied = true
                    onApplied(null)
                }
            }.onFailure { err ->
                onApplied("Failed to apply proxy override: ${err.message}")
            }
        } else {
            runCatching {
                ProxyController.getInstance().clearProxyOverride(executor) {
                    overrideApplied = false
                    onApplied(null)
                }
            }.onFailure {
                overrideApplied = false
                onApplied(null)
            }
        }
    }
}
