package com.python.Nova.iss

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import androidx.webkit.WebViewAssetLoader
import com.python.Nova.network.LocalProxyServer
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Isolated internal origin and proxy-aware resource interceptor for the Leaflet ISS Radar map.
 * - Serves only assets/iss_radar.html on its own origin (no shared origin with web apps or editor).
 * - Routes Leaflet CDN assets and OpenStreetMap tiles through LocalProxyServer.okHttpProxySelector
 *   so DNS, proxy, VPN, and Tor settings are strictly enforced (fail-closed).
 */
object IssRadarMapConstants {
    const val MAP_HOST = "nova-iss-radar.androidplatform.net"
    const val MAP_ORIGIN = "https://$MAP_HOST"
    const val MAP_URL = "$MAP_ORIGIN/assets/iss_radar.html"

    private val ALLOWED_REMOTE_HOSTS = setOf(
        "cdnjs.cloudflare.com",
        "tile.openstreetmap.org",
        "a.tile.openstreetmap.org",
        "b.tile.openstreetmap.org",
        "c.tile.openstreetmap.org"
    )

    private val remoteClient: OkHttpClient = OkHttpClient.Builder()
        .proxySelector(LocalProxyServer.okHttpProxySelector)
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun createAssetLoader(context: Context): WebViewAssetLoader {
        val delegate = WebViewAssetLoader.AssetsPathHandler(context.applicationContext)
        return WebViewAssetLoader.Builder()
            .setDomain(MAP_HOST)
            .setHttpAllowed(false)
            .addPathHandler("/assets/") { path ->
                if (path == "iss_radar.html") {
                    delegate.handle(path)
                } else {
                    errorResponse(404, "Not Found")
                }
            }
            .build()
    }

    fun isMapOrigin(uri: Uri?): Boolean {
        if (uri == null) return false
        return uri.scheme.equals("https", ignoreCase = true) &&
            uri.host?.lowercase(Locale.ROOT)?.trimEnd('.') == MAP_HOST
    }

    fun interceptRequest(
        assetLoader: WebViewAssetLoader,
        request: WebResourceRequest
    ): WebResourceResponse {
        val uri = request.url ?: return errorResponse(400, "Bad Request")
        val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
        val host = uri.host?.lowercase(Locale.ROOT)?.trimEnd('.').orEmpty()

        if (scheme == "https" && host == MAP_HOST) {
            return assetLoader.shouldInterceptRequest(uri) ?: errorResponse(404, "Not Found")
        }

        if (scheme == "https" && host in ALLOWED_REMOTE_HOSTS && request.method.equals("GET", ignoreCase = true)) {
            return fetchRemoteThroughAppNetwork(uri.toString(), host)
        }

        return errorResponse(403, "Blocked")
    }

    private fun fetchRemoteThroughAppNetwork(url: String, host: String): WebResourceResponse {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "NovaBrowser/1.0 (ISS Radar)")
                .header("Accept", "*/*")
                .get()
                .build()
            val resp = remoteClient.newCall(req).execute()
            if (!resp.isSuccessful) {
                val code = resp.code
                val msg = resp.message.ifBlank { "Error" }
                resp.close()
                return errorResponse(code, msg)
            }
            val body = resp.body
            if (body == null) {
                resp.close()
                return errorResponse(502, "Empty Response")
            }
            val rawMime = body.contentType()?.let { "${it.type}/${it.subtype}" }
                ?: when {
                    url.endsWith(".css", ignoreCase = true) -> "text/css"
                    url.endsWith(".js", ignoreCase = true) -> "application/javascript"
                    url.endsWith(".png", ignoreCase = true) -> "image/png"
                    else -> "application/octet-stream"
                }
            val bytes = body.bytes()
            val charset = if (rawMime.startsWith("text/") || rawMime.contains("javascript")) "UTF-8" else null
            val headers = mutableMapOf(
                "X-Content-Type-Options" to "nosniff",
                "Access-Control-Allow-Origin" to MAP_ORIGIN
            )
            if (host.endsWith("openstreetmap.org")) {
                headers["Cache-Control"] = "public, max-age=3600"
            }
            resp.close()
            WebResourceResponse(
                rawMime,
                charset,
                200,
                "OK",
                headers,
                ByteArrayInputStream(bytes)
            )
        } catch (_: Throwable) {
            errorResponse(504, "Network Error")
        }
    }

    private fun errorResponse(code: Int, reason: String): WebResourceResponse =
        WebResourceResponse(
            "text/plain",
            "UTF-8",
            code,
            reason,
            mapOf("X-Content-Type-Options" to "nosniff"),
            ByteArrayInputStream(ByteArray(0))
        )
}
