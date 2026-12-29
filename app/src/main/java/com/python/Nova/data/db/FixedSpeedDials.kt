package com.python.Nova.data.db

import android.net.Uri
import java.util.Locale

/**
 * Single source of truth for Nova Browser's four pinned Speed Dial sites.
 * These are always first, cannot be edited, moved, or deleted, and survive
 * Clear All Data, resets, and backup restores.
 */
object FixedSpeedDials {
    data class Spec(
        val key: String,
        val title: String,
        val url: String,
        val sortOrder: Int
    )

    val SPECS: List<Spec> = listOf(
        Spec(key = "google.com", title = "Google", url = "https://www.google.com", sortOrder = 0),
        Spec(key = "github.com", title = "GitHub", url = "https://github.com", sortOrder = 1),
        Spec(key = "cloudflare.com", title = "Cloudflare", url = "https://www.cloudflare.com", sortOrder = 2),
        Spec(key = "archive.org", title = "Archive", url = "https://archive.org", sortOrder = 3)
    )

    private val KEY_TO_SPEC: Map<String, Spec> = SPECS.associateBy { it.key }
    private val FIXED_KEYS: Set<String> = KEY_TO_SPEC.keys

    /**
     * Returns the canonical key when [url] refers to the root of one of the four fixed sites
     * (e.g. "https://google.com/", "http://www.google.com", "https://github.com" -> host key).
     * Deep paths like "https://github.com/myrepo" return null so user shortcuts stay editable.
     */
    fun fixedKeyForUrl(url: String): String? {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return null
        val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return null
        val rawHost = uri.host?.lowercase(Locale.ROOT)?.trimEnd('.') ?: return null
        val normalizedHost = rawHost.removePrefix("www.")
        val path = uri.path.orEmpty()
        val isRootPath = path.isEmpty() || path == "/"
        val hasNoQueryOrFragment = uri.query.isNullOrEmpty() && uri.fragment.isNullOrEmpty()
        return if (isRootPath && hasNoQueryOrFragment && normalizedHost in FIXED_KEYS) {
            normalizedHost
        } else {
            null
        }
    }

    fun isFixedUrl(url: String): Boolean = fixedKeyForUrl(url) != null

    fun isFixedDial(dial: SpeedDialEntity): Boolean = fixedKeyForUrl(dial.url) != null

    /**
     * Ensures the four fixed sites are always first in exact order with canonical title/URL,
     * removes duplicates matching them, and preserves all other custom dials afterwards.
     */
    fun ensureFixedFirst(existing: List<SpeedDialEntity>): List<SpeedDialEntity> {
        val fixedByKey = mutableMapOf<String, SpeedDialEntity>()
        val customs = mutableListOf<SpeedDialEntity>()

        for (dial in existing) {
            val key = fixedKeyForUrl(dial.url)
            if (key != null) {
                val spec = KEY_TO_SPEC.getValue(key)
                if (key !in fixedByKey) {
                    fixedByKey[key] = dial.copy(
                        title = spec.title,
                        url = spec.url,
                        sortOrder = spec.sortOrder
                    )
                }
            } else {
                customs.add(dial)
            }
        }

        val fixedOrdered = SPECS.mapIndexed { idx, spec ->
            fixedByKey[spec.key] ?: SpeedDialEntity(
                id = -(idx + 101L),
                title = spec.title,
                url = spec.url,
                sortOrder = spec.sortOrder
            )
        }
        return fixedOrdered + customs
    }
}
