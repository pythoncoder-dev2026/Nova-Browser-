package com.python.Nova.network

import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import com.python.Nova.logging.DevLogger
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
            runCatching { localProxyServer.updateConfig(settings) }
            onApplied(null)
            return
        }

        val isSupported = runCatching {
            WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)
        }.getOrDefault(false)
        _supported.value = isSupported
        if (!isSupported) {
            runCatching { localProxyServer.stop() }
            if (shouldProxy) {
                val msg = "WebView ProxyController override is not supported on this device's System WebView."
                DevLogger.warn("Proxy", msg)
                onApplied(msg)
            } else {
                onApplied(null)
            }
            return
        }

        val cfgError = runCatching {
            localProxyServer.updateConfig(settings)
        }.exceptionOrNull()
        if (cfgError != null && shouldProxy) {
            val msg = "Local proxy failed to start: ${cfgError.message ?: "unknown error"}"
            DevLogger.error("Proxy", msg, throwable = cfgError)
            onApplied(msg)
            return
        }

        if (shouldProxy) {
            val port = localProxyServer.listenPort
            if (port !in 1..65535) {
                val msg = "Local proxy did not bind a valid port."
                DevLogger.error("Proxy", msg)
                onApplied(msg)
                return
            }
            runCatching {
                val proxyConfig = ProxyConfig.Builder()
                    // No .addDirect() fallback: fail closed when local proxy cannot reach DoH or upstream proxy.
                    .addProxyRule("http://127.0.0.1:$port")
                    .build()
                ProxyController.getInstance().setProxyOverride(proxyConfig, executor) {
                    overrideApplied = true
                    onApplied(null)
                }
            }.onFailure { err ->
                val msg = "Failed to apply proxy override: ${err.message ?: "unsupported WebView"}"
                DevLogger.error("Proxy", msg, throwable = err)
                onApplied(msg)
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
