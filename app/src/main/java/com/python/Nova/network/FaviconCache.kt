package com.python.Nova.network

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Memory + disk favicon cache for Speed Dial tiles.
 * Falls back cleanly to null when offline or unreachable so UI shows the first-letter badge.
 */
object FaviconCache {

    private val memoryCache = object : LruCache<String, Bitmap>(64) {}
    private val failedHosts = HashSet<String>()

    private fun hostKey(url: String): String? = AdBlocker.extractHostFast(url)?.lowercase()

    private fun cacheFile(context: Context, host: String): File {
        val dir = File(context.cacheDir, "favicons").apply { if (!exists()) mkdirs() }
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(host.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(24)
        return File(dir, "$hash.png")
    }

    fun getMemoryCached(url: String): Bitmap? {
        val host = hostKey(url) ?: return null
        return synchronized(memoryCache) { memoryCache.get(host) }
    }

    suspend fun load(context: Context, url: String): Bitmap? = withContext(Dispatchers.IO) {
        val host = hostKey(url) ?: return@withContext null
        if (host.endsWith(".webapps.invalid") || host == "nova-editor.androidplatform.net") return@withContext null

        synchronized(memoryCache) {
            memoryCache.get(host)?.let { return@withContext it }
        }

        val file = cacheFile(context, host)
        if (file.exists() && file.length() > 0L) {
            val decoded = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
            if (decoded != null) {
                synchronized(memoryCache) { memoryCache.put(host, decoded) }
                return@withContext decoded
            }
        }

        synchronized(failedHosts) {
            if (failedHosts.contains(host)) return@withContext null
        }

        val candidates = listOf(
            "https://www.google.com/s2/favicons?sz=128&domain=$host",
            "https://$host/favicon.ico"
        )

        for (endpoint in candidates) {
            val bytes = fetchBytes(endpoint)
            if (bytes != null && bytes.isNotEmpty()) {
                val bmp = runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
                if (bmp != null && bmp.width >= 16 && bmp.height >= 16) {
                    runCatching { file.writeBytes(bytes) }
                    synchronized(memoryCache) { memoryCache.put(host, bmp) }
                    return@withContext bmp
                }
            }
        }

        synchronized(failedHosts) {
            if (failedHosts.size > 200) failedHosts.clear()
            failedHosts.add(host)
        }
        null
    }

    fun clear(context: Context) {
        synchronized(memoryCache) { memoryCache.evictAll() }
        synchronized(failedHosts) { failedHosts.clear() }
        runCatching {
            File(context.cacheDir, "favicons").deleteRecursively()
        }
    }

    private fun fetchBytes(urlString: String): ByteArray? = runCatching {
        val conn = LocalProxyServer.openConnection(URL(urlString)).apply {
            connectTimeout = 5000
            readTimeout = 5000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0 NovaBrowser")
        }
        try {
            if (conn.responseCode in 200..299) {
                val bytes = conn.inputStream.use { it.readBytes() }
                if (bytes.size in 32..512_000) bytes else null
            } else {
                null
            }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()
}
