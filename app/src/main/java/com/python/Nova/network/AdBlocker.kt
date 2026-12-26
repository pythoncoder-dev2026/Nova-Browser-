package com.python.Nova.network

import android.content.Context
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.GZIPInputStream

/**
 * Fast, thread-safe ad & tracker blocker designed for zero overhead inside shouldInterceptRequest:
 * - Loads bundled host list ONCE on a background thread into an immutable HashSet.
 * - Zero database, disk, regex, or android.net.Uri allocations per request.
 * - Protects known image/video CDNs from false-positive blocking.
 */
class AdBlocker(context: Context) {

    @Volatile
    private var blockedHosts: HashSet<String> = HashSet(0)

    @Volatile
    private var whitelistHosts: HashSet<String> = HashSet(0)

    private val loadStarted = AtomicBoolean(false)

    init {
        val appContext = context.applicationContext
        if (loadStarted.compareAndSet(false, true)) {
            Thread({
                val loaded = HashSet<String>(512)
                runCatching {
                    val stream = runCatching {
                        GZIPInputStream(appContext.assets.open("adblock_hosts.txt.gz"))
                    }.getOrElse {
                        appContext.assets.open("adblock_hosts.txt")
                    }
                    stream.bufferedReader(Charsets.UTF_8).useLines { lines ->
                        lines.forEach { raw ->
                            val line = raw.trim().lowercase()
                            if (line.isNotEmpty() && !line.startsWith("#")) {
                                loaded.add(line)
                            }
                        }
                    }
                }
                // Remove any accidental CDN collisions
                loaded.removeAll(SAFE_MEDIA_CDN_HOSTS)
                blockedHosts = loaded
            }, "NovaAdBlockLoader").apply {
                isDaemon = true
                priority = Thread.MIN_PRIORITY
                start()
            }
        }
    }

    fun updateWhitelist(hosts: Set<String>) {
        val copy = HashSet<String>(hosts.size * 2 + 1)
        for (h in hosts) {
            val clean = h.trim().lowercase().trimEnd('.')
            if (clean.isNotEmpty()) copy.add(clean)
        }
        whitelistHosts = copy
    }

    fun isSiteWhitelisted(pageUrl: String?): Boolean {
        val pageHost = extractHostFast(pageUrl) ?: return false
        return matchesDomainSet(pageHost, whitelistHosts)
    }

    /**
     * Returns the blocked domain name if the request should be blocked, or null if allowed.
     * Safe to invoke from Chromium's background IO thread with zero allocations for common paths.
     */
    fun matchBlockedDomain(requestUrl: String?, pageUrl: String?): String? {
        if (requestUrl.isNullOrEmpty()) return null
        val first = requestUrl[0]
        if (first != 'h' && first != 'H') return null
        return matchBlockedDomainWithPageHost(requestUrl, extractHostFast(pageUrl))
    }

    /**
     * Ultra-fast path for shouldInterceptRequest when the caller already cached the tab's page host.
     * In-memory HashSet lookup only: zero disk, DB, regex, logging, or URI parsing.
     */
    fun matchBlockedDomainWithPageHost(requestUrl: String?, pageHost: String?): String? {
        if (requestUrl.isNullOrEmpty()) return null
        val first = requestUrl[0]
        if (first != 'h' && first != 'H') return null

        val hosts = blockedHosts
        if (hosts.isEmpty()) return null

        val reqHost = extractHostFast(requestUrl) ?: return null
        if (matchesDomainSet(reqHost, SAFE_MEDIA_CDN_HOSTS)) return null

        if (!pageHost.isNullOrEmpty()) {
            val wl = whitelistHosts
            if (wl.isNotEmpty() && matchesDomainSet(pageHost, wl)) return null
            if (reqHost == pageHost || reqHost.endsWith(".$pageHost")) return null
        }

        return if (matchesDomainSet(reqHost, hosts)) reqHost else null
    }

    fun shouldBlock(requestUrl: String?, pageUrl: String?): Boolean =
        matchBlockedDomain(requestUrl, pageUrl) != null

    fun emptyBlockedResponse(): WebResourceResponse =
        WebResourceResponse(
            "text/plain",
            "UTF-8",
            204,
            "Blocked by Nova",
            EMPTY_HEADERS,
            ByteArrayInputStream(EMPTY_BYTES)
        )

    val bundledHostCount: Int
        get() = blockedHosts.size

    companion object {
        private val EMPTY_BYTES = ByteArray(0)
        private val EMPTY_HEADERS = emptyMap<String, String>()

        /**
         * Explicit allowlist of legitimate image, video, font, and web asset CDNs
         * so subresource blocking never breaks page media.
         */
        private val SAFE_MEDIA_CDN_HOSTS: HashSet<String> = hashSetOf(
            "gstatic.com",
            "googleusercontent.com",
            "ggpht.com",
            "ytimg.com",
            "googlevideo.com",
            "fbcdn.net",
            "cdninstagram.com",
            "twimg.com",
            "pinimg.com",
            "licdn.com",
            "redd.it",
            "redditmedia.com",
            "imgur.com",
            "giphy.com",
            "tenor.com",
            "vimeocdn.com",
            "jwpcdn.com",
            "cloudinary.com",
            "imgix.net",
            "unsplash.com",
            "pexels.com",
            "cloudfront.net",
            "akamaized.net",
            "akamaihd.net",
            "fastly.net",
            "fastlylb.net",
            "azureedge.net",
            "edgecastcdn.net",
            "b-cdn.net",
            "bunnycdn.com",
            "cdnjs.cloudflare.com",
            "jsdelivr.net",
            "unpkg.com",
            "shopifycdn.com",
            "squarespace-cdn.com",
            "wixstatic.com",
            "i0.wp.com",
            "i1.wp.com",
            "i2.wp.com",
            "s0.wp.com",
            "tiktokcdn.com",
            "byteimg.com",
            "ibytedtos.com",
            "muscdn.com",
            "wikimedia.org",
            "sndcdn.com",
            "scdn.co",
            "spotifycdn.com",
            "nflximg.net",
            "nflxvideo.net",
            "githubassets.com",
            "githubusercontent.com",
            "media-amazon.com",
            "ssl-images-amazon.com",
            "images-amazon.com",
            "flixcart.com",
            "graph.instagram.com"
        )

        /**
         * Allocation-light URL host extraction avoiding android.net.Uri.parse() and regexes.
         */
        fun extractHostFast(url: String?): String? {
            if (url.isNullOrEmpty()) return null
            val schemeEnd = url.indexOf("://")
            val hostStart = if (schemeEnd >= 0) schemeEnd + 3 else return null
            if (hostStart >= url.length) return null

            var end = url.length
            var colonPos = -1
            var atPos = -1
            for (i in hostStart until url.length) {
                when (url[i]) {
                    '/', '?', '#' -> {
                        end = i
                        break
                    }
                    '@' -> atPos = i
                    ':' -> colonPos = i
                }
            }
            val start = if (atPos in hostStart until end) atPos + 1 else hostStart
            val hostEnd = if (colonPos in start until end && url[start] != '[') colonPos else end
            if (hostEnd <= start) return null
            var cleanEnd = hostEnd
            while (cleanEnd > start && url[cleanEnd - 1] == '.') {
                cleanEnd--
            }
            if (cleanEnd <= start) return null
            var hasUpper = false
            for (i in start until cleanEnd) {
                val c = url[i]
                if (c in 'A'..'Z') {
                    hasUpper = true
                    break
                }
            }
            val rawHost = url.substring(start, cleanEnd)
            return if (hasUpper) rawHost.lowercase() else rawHost
        }

        private fun matchesDomainSet(host: String, set: Set<String>): Boolean {
            if (set.isEmpty()) return false
            if (set.contains(host)) return true
            var dot = host.indexOf('.')
            while (dot != -1 && dot + 1 < host.length) {
                val parent = host.substring(dot + 1)
                if (set.contains(parent)) return true
                dot = host.indexOf('.', dot + 1)
            }
            return false
        }
    }
}
