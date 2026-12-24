package com.python.Nova.network

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream

class AdBlocker(context: Context) {

    private val blockedHosts = HashSet<String>(1024)
    private val whitelistHosts = ConcurrentHashMap.newKeySet<String>()

    init {
        runCatching {
            val stream = runCatching {
                GZIPInputStream(context.assets.open("adblock_hosts.txt.gz"))
            }.getOrElse {
                context.assets.open("adblock_hosts.txt")
            }
            stream.bufferedReader().useLines { lines ->
                lines.forEach { raw ->
                    val line = raw.trim().lowercase()
                    if (line.isNotEmpty() && !line.startsWith("#")) {
                        blockedHosts.add(line)
                    }
                }
            }
        }
    }

    fun updateWhitelist(hosts: Set<String>) {
        whitelistHosts.clear()
        hosts.forEach { whitelistHosts.add(it.trim().lowercase()) }
    }

    fun isSiteWhitelisted(pageUrl: String?): Boolean {
        val pageHost = extractHost(pageUrl) ?: return false
        return matchesDomainSet(pageHost, whitelistHosts)
    }

    fun shouldBlock(requestUrl: String, pageUrl: String?): Boolean {
        if (pageUrl != null && isSiteWhitelisted(pageUrl)) return false
        val host = extractHost(requestUrl) ?: return false
        // Never block first-party requests to the exact same page domain
        val pageHost = extractHost(pageUrl)
        if (pageHost != null && (host == pageHost || host.endsWith(".$pageHost"))) {
            return false
        }
        return matchesDomainSet(host, blockedHosts)
    }

    fun emptyBlockedResponse(): WebResourceResponse =
        WebResourceResponse("text/plain", "UTF-8", 204, "Blocked by Nova", emptyMap(), ByteArrayInputStream(ByteArray(0)))

    val bundledHostCount: Int
        get() = blockedHosts.size

    private fun extractHost(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return runCatching { Uri.parse(url).host?.lowercase()?.trimEnd('.') }.getOrNull()
    }

    private fun matchesDomainSet(host: String, set: Set<String>): Boolean {
        var current = host
        while (true) {
            if (set.contains(current)) return true
            val dot = current.indexOf('.')
            if (dot == -1 || dot + 1 >= current.length) break
            current = current.substring(dot + 1)
        }
        return false
    }
}
