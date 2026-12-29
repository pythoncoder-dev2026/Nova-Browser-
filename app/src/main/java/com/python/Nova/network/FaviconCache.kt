package com.python.Nova.network

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Memory + disk favicon cache for Speed Dial tiles.
 * - Uses pooled OkHttpClient routed through LocalProxyServer with strict timeouts.
 * - Caps decoded bitmaps to 128px max dimension and prunes stale disk files (> 7 days or > 200 files).
 * - Falls back cleanly to null when offline or unreachable so UI shows the first-letter badge.
 */
object FaviconCache {

    private const val DISK_TTL_MS = 7L * 24L * 60L * 60L * 1000L
    private const val MAX_DISK_FILES = 200
    private const val MAX_ICON_PX = 128
    private const val MAX_BYTES = 512_000

    private val client: OkHttpClient = OkHttpClient.Builder()
        .proxySelector(LocalProxyServer.okHttpProxySelector)
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .callTimeout(7, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val memoryCache = object : LruCache<String, Bitmap>(64) {}
    private val failedHosts = HashSet<String>()
    private val writesSincePrune = AtomicInteger(0)

    private fun hostKey(url: String): String? = AdBlocker.extractHostFast(url)?.lowercase()

    private fun cacheDir(context: Context): File =
        File(context.cacheDir, "favicons").apply { if (!exists()) mkdirs() }

    private fun cacheFile(context: Context, host: String): File {
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(host.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(24)
        return File(cacheDir(context), "$hash.png")
    }

    fun getMemoryCached(url: String): Bitmap? {
        val host = hostKey(url) ?: return null
        return synchronized(memoryCache) { memoryCache.get(host) }
    }

    fun trimMemory() {
        synchronized(memoryCache) { memoryCache.trimToSize(16) }
    }

    suspend fun load(context: Context, url: String): Bitmap? = withContext(Dispatchers.IO) {
        val host = hostKey(url) ?: return@withContext null
        if (host.endsWith(".webapps.invalid") ||
            host == "nova-editor.androidplatform.net" ||
            host == "nova-iss-radar.androidplatform.net"
        ) {
            return@withContext null
        }

        synchronized(memoryCache) {
            memoryCache.get(host)?.let { return@withContext it }
        }

        val file = cacheFile(context, host)
        val now = System.currentTimeMillis()
        if (file.exists() && file.length() > 0L && (now - file.lastModified()) < DISK_TTL_MS) {
            val decoded = runCatching { decodeSampledFile(file) }.getOrNull()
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
                val bmp = runCatching { decodeSampledBytes(bytes) }.getOrNull()
                if (bmp != null && bmp.width >= 16 && bmp.height >= 16) {
                    runCatching {
                        file.writeBytes(bytes)
                        file.setLastModified(now)
                        if (writesSincePrune.incrementAndGet() >= 25) {
                            writesSincePrune.set(0)
                            pruneDiskCache(cacheDir(context), now)
                        }
                    }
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

    private fun decodeSampledBytes(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = calculateSampleSize(bounds.outWidth, bounds.outHeight, MAX_ICON_PX)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    private fun decodeSampledFile(file: File): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = calculateSampleSize(bounds.outWidth, bounds.outHeight, MAX_ICON_PX)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(file.absolutePath, opts)
    }

    private fun calculateSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var sample = 1
        var w = width
        var h = height
        while (w > maxDim * 2 || h > maxDim * 2) {
            sample *= 2
            w /= 2
            h /= 2
        }
        return sample
    }

    private fun pruneDiskCache(dir: File, now: Long) {
        val files = dir.listFiles() ?: return
        val kept = mutableListOf<File>()
        for (f in files) {
            if ((now - f.lastModified()) > DISK_TTL_MS) {
                runCatching { f.delete() }
            } else {
                kept.add(f)
            }
        }
        if (kept.size > MAX_DISK_FILES) {
            kept.sortBy { it.lastModified() }
            val excess = kept.size - MAX_DISK_FILES
            for (i in 0 until excess) {
                runCatching { kept[i].delete() }
            }
        }
    }

    private fun fetchBytes(urlString: String): ByteArray? = runCatching {
        val req = Request.Builder()
            .url(urlString)
            .header("User-Agent", "Mozilla/5.0 NovaBrowser")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val body = resp.body ?: return@use null
            val declared = body.contentLength()
            if (declared > MAX_BYTES) return@use null
            val bytes = body.bytes()
            if (bytes.size in 32..MAX_BYTES) bytes else null
        }
    }.getOrNull()
}
