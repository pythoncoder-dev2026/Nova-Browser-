package com.python.Nova.iss

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import androidx.webkit.WebViewAssetLoader
import com.python.Nova.logging.DevLogger
import com.python.Nova.network.LocalProxyServer
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * Isolated internal origin and proxy-aware resource interceptor for the Leaflet ISS Radar map.
 * - Serves iss_radar.html and bundled Leaflet 1.9.4 CSS/JS directly from app/src/main/assets/
 *   (no external CDN dependency; guaranteed to work offline).
 * - Routes OpenStreetMap tiles through LocalProxyServer.okHttpProxySelector so DNS, proxy,
 *   VPN, and Tor settings are strictly enforced (fail-closed).
 * - Sends the Referer and descriptive User-Agent required by OpenStreetMap's tile usage policy.
 */
object IssRadarMapConstants {
    const val MAP_HOST = "nova-iss-radar.androidplatform.net"
    const val MAP_ORIGIN = "https://$MAP_HOST"
    const val MAP_URL = "$MAP_ORIGIN/assets/iss_radar.html"

    private const val LOG_TAG = "IssRadarMap"
    private const val OSM_USER_AGENT = "NovaBrowser/1.0 (com.python.Nova; ISS Radar)"
    private const val OSM_REFERER = "$MAP_ORIGIN/"

    private val ALLOWED_LOCAL_ASSETS = setOf(
        "iss_radar.html",
        "leaflet/leaflet.js",
        "leaflet/leaflet.css"
    )

    private val lastTileErrorLogMs = AtomicLong(0L)

    private val tileClient: OkHttpClient = OkHttpClient.Builder()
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
                val clean = path.trimStart('/')
                if (clean in ALLOWED_LOCAL_ASSETS) {
                    val resp = delegate.handle(clean)
                    if (resp != null) {
                        val mime = when {
                            clean.endsWith(".html") -> "text/html"
                            clean.endsWith(".js") -> "application/javascript"
                            clean.endsWith(".css") -> "text/css"
                            else -> resp.mimeType
                        }
                        WebResourceResponse(
                            mime,
                            "UTF-8",
                            200,
                            "OK",
                            mapOf(
                                "X-Content-Type-Options" to "nosniff",
                                "Cache-Control" to "public, max-age=86400"
                            ),
                            resp.data
                        )
                    } else {
                        DevLogger.error(LOG_TAG, "Missing bundled asset: $clean")
                        errorResponse(404, "Not Found")
                    }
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

    private fun isAllowedOsmTileHost(host: String): Boolean {
        return host == "tile.openstreetmap.org" ||
            host == "a.tile.openstreetmap.org" ||
            host == "b.tile.openstreetmap.org" ||
            host == "c.tile.openstreetmap.org"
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

        if (scheme == "https" && isAllowedOsmTileHost(host) && request.method.equals("GET", ignoreCase = true)) {
            return fetchOsmTile(uri.toString())
        }

        return errorResponse(403, "Blocked")
    }

    private fun fetchOsmTile(url: String): WebResourceResponse {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", OSM_USER_AGENT)
                .header("Referer", OSM_REFERER)
                .header("Accept", "image/png,image/webp,image/*;q=0.8,*/*;q=0.5")
                .get()
                .build()
            tileClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    logTileErrorRateLimited("OSM tile HTTP ${resp.code} for $url")
                    return errorResponse(resp.code, resp.message.ifBlank { "Tile Error" })
                }
                val bytes = resp.body?.bytes()
                if (bytes == null || bytes.isEmpty()) {
                    logTileErrorRateLimited("Empty OSM tile body for $url")
                    return errorResponse(502, "Empty Tile")
                }
                val mime = resp.body?.contentType()?.let { "${it.type}/${it.subtype}" } ?: "image/png"
                val headers = mapOf(
                    "X-Content-Type-Options" to "nosniff",
                    "Access-Control-Allow-Origin" to MAP_ORIGIN,
                    "Cache-Control" to "public, max-age=86400"
                )
                WebResourceResponse(mime, null, 200, "OK", headers, ByteArrayInputStream(bytes))
            }
        } catch (err: Throwable) {
            logTileErrorRateLimited("OSM tile fetch failed: ${err.javaClass.simpleName}: ${err.message}", err)
            errorResponse(504, "Network Error")
        }
    }

    private fun logTileErrorRateLimited(message: String, throwable: Throwable? = null) {
        val now = System.currentTimeMillis()
        val prev = lastTileErrorLogMs.get()
        if (now - prev >= 10_000L && lastTileErrorLogMs.compareAndSet(prev, now)) {
            DevLogger.warn(LOG_TAG, message, throwable = throwable)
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
