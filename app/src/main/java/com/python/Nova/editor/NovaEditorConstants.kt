package com.python.Nova.editor

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import androidx.webkit.WebViewAssetLoader
import java.io.ByteArrayInputStream
import java.util.Locale

/**
 * Dedicated isolated internal origin for the CodeMirror Text Editor.
 * Kept strictly separate from `.webapps.invalid`, NetScope, and external sites.
 */
object NovaEditorConstants {
    const val EDITOR_HOST = "nova-editor.androidplatform.net"
    const val EDITOR_ORIGIN = "https://$EDITOR_HOST"
    const val EDITOR_URL = "$EDITOR_ORIGIN/assets/editor.html"
    const val BRIDGE_NAME = "NovaEditorBridge"

    fun isEditorHost(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        return host.lowercase(Locale.ROOT).trimEnd('.') == EDITOR_HOST
    }

    fun isEditorUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        return uri.scheme.equals("https", ignoreCase = true) && isEditorHost(uri.host)
    }

    fun createAssetLoader(context: Context): WebViewAssetLoader {
        val delegate = WebViewAssetLoader.AssetsPathHandler(context.applicationContext)
        return WebViewAssetLoader.Builder()
            .setDomain(EDITOR_HOST)
            .setHttpAllowed(false)
            .addPathHandler("/assets/") { path ->
                // Narrow allowlist: only serve editor.html from this internal origin.
                if (path == "editor.html") {
                    delegate.handle(path)
                } else {
                    notFoundResponse()
                }
            }
            .build()
    }

    fun interceptEditorRequest(
        assetLoader: WebViewAssetLoader,
        request: WebResourceRequest
    ): WebResourceResponse? {
        val uri = request.url ?: return null
        val host = uri.host?.lowercase(Locale.ROOT)?.trimEnd('.') ?: return null
        if (host != EDITOR_HOST) return null
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            return notFoundResponse()
        }
        return assetLoader.shouldInterceptRequest(uri) ?: notFoundResponse()
    }

    private fun notFoundResponse(): WebResourceResponse = WebResourceResponse(
        "text/plain",
        "UTF-8",
        404,
        "Not Found",
        mapOf("X-Content-Type-Options" to "nosniff"),
        ByteArrayInputStream("Not found".toByteArray(Charsets.UTF_8))
    )
}
