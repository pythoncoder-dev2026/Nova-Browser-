package com.python.Nova.browser

import android.net.Uri
import com.python.Nova.model.NOVA_HOME_URL
import com.python.Nova.model.SearchEngine
import java.net.URLEncoder

object UrlUtils {

    private val BLOCKED_SCHEMES = setOf("javascript", "vbscript", "file", "content", "data")

    fun resolveInput(raw: String, searchEngine: SearchEngine): String {
        val input = raw.trim()
        if (input.isEmpty()) return NOVA_HOME_URL
        if (input.equals(NOVA_HOME_URL, ignoreCase = true)) return NOVA_HOME_URL

        val lower = input.lowercase()
        // Refuse dangerous schemes from address bar / external intents
        val colon = lower.indexOf(':')
        if (colon > 0) {
            val scheme = lower.substring(0, colon)
            if (scheme in BLOCKED_SCHEMES) {
                return searchEngine.searchUrlTemplate.format(URLEncoder.encode(input, "UTF-8"))
            }
            if (scheme == "http" || scheme == "https") {
                return input
            }
        }

        // Looks like a domain or IPv4?
        val looksLikeUrl = !input.contains(" ") && (
            input.contains(".") && Regex("""^[a-zA-Z0-9-]+(\.[a-zA-Z0-9-]+)+(:\d+)?(/.*)?$""").matches(input) ||
                lower.startsWith("localhost")
            )
        return if (looksLikeUrl) {
            val hostPart = input.substringBefore('/').substringBefore(':').lowercase()
            if (lower.startsWith("localhost") || hostPart.endsWith(".onion")) "http://$input" else "https://$input"
        } else {
            searchEngine.searchUrlTemplate.format(URLEncoder.encode(input, "UTF-8"))
        }
    }

    fun isSafeNavigableUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        if (url == NOVA_HOME_URL || url == "about:blank") return true
        val scheme = runCatching { Uri.parse(url).scheme?.lowercase() }.getOrNull() ?: return false
        return scheme == "http" || scheme == "https"
    }

    fun extractHost(url: String?): String? {
        if (url.isNullOrBlank() || url == NOVA_HOME_URL) return null
        return runCatching { Uri.parse(url).host?.lowercase()?.trimEnd('.') }.getOrNull()
    }

    fun displayHost(url: String): String {
        if (url == NOVA_HOME_URL) return "Nova Home"
        return extractHost(url)?.removePrefix("www.") ?: url
    }

    fun isHttps(url: String): Boolean = url.startsWith("https://", ignoreCase = true)

    /**
     * Converts common mobile-subdomain URLs (m.example.com, mobile.example.com)
     * to their desktop counterpart (example.com). Returns null if already desktop or non-http(s).
     */
    fun toDesktopUrl(url: String?): String? {
        if (url.isNullOrBlank() || url == NOVA_HOME_URL) return null
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        val host = uri.host ?: return null
        val lowerHost = host.lowercase()
        val desktopHost = when {
            lowerHost.startsWith("mobile.") && lowerHost.count { it == '.' } >= 2 -> host.substring(7)
            lowerHost.startsWith("m.") && lowerHost.count { it == '.' } >= 2 -> host.substring(2)
            else -> return null
        }
        return uri.buildUpon().authority(
            if (uri.port != -1) "$desktopHost:${uri.port}" else desktopHost
        ).build().toString()
    }

    /**
     * Supports simple WebExtension-style URL match patterns
     * (wildcards matching scheme, subdomain, host, and path).
     */
    fun matchesPattern(pattern: String, url: String): Boolean {
        val cleanPattern = pattern.trim()
        if (cleanPattern.isEmpty() || cleanPattern == "*" || cleanPattern == "<all_urls>") return true
        val regexStr = buildString {
            append("^")
            cleanPattern.forEach { ch ->
                when (ch) {
                    '*' -> append(".*")
                    '.', '?', '+', '^', '$', '(', ')', '[', ']', '{', '}', '|', '\\' -> {
                        append('\\')
                        append(ch)
                    }
                    else -> append(ch)
                }
            }
            append("$")
        }
        return runCatching { Regex(regexStr, RegexOption.IGNORE_CASE).matches(url) }.getOrDefault(false)
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return "%.1f KB".format(kb)
        val mb = kb / 1024.0
        if (mb < 1024) return "%.1f MB".format(mb)
        return "%.2f GB".format(mb / 1024.0)
    }
}
