package com.python.Nova.network

import android.util.Xml
import com.python.Nova.data.db.RssFeedEntity
import com.python.Nova.model.FeedDiscoveryResult
import com.python.Nova.model.RssArticle
import com.python.Nova.model.RssConnectionState
import com.python.Nova.model.SearchEngine
import com.python.Nova.model.WeatherState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.net.UnknownHostException
import java.nio.charset.Charset
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

object HomeContentClient {

    private const val RSS_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Mobile) NovaBrowser/1.0 FeedReader"

    private val client = OkHttpClient.Builder()
        .proxySelector(LocalProxyServer.okHttpProxySelector)
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val rssClient = OkHttpClient.Builder()
        .proxySelector(LocalProxyServer.okHttpProxySelector)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .callTimeout(16, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val COMMON_FEED_PATHS = listOf(
        "/feed",
        "/rss",
        "/rss.xml",
        "/atom.xml",
        "/feed.xml",
        "/index.xml",
        "/feeds/posts/default"
    )

    private val LINK_TAG_REGEX = Regex(
        """<link\b[^>]*>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val ATTR_REGEX = Regex(
        """([a-zA-Z_:][\w:.-]*)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'=<>`]+))""",
        setOf(RegexOption.IGNORE_CASE)
    )
    private val XML_ENCODING_REGEX = Regex(
        """encoding\s*=\s*["']([A-Za-z0-9._-]+)["']""",
        setOf(RegexOption.IGNORE_CASE)
    )
    private val NUMERIC_ENTITY_HEX = Regex("""&#x([0-9a-fA-F]+);""")
    private val NUMERIC_ENTITY_DEC = Regex("""&#([0-9]+);""")
    private val HTML_TAG_REGEX = Regex("""<[^>]*>""")
    private val WHITESPACE_REGEX = Regex("""\s+""")
    private val HTML_TITLE_REGEX = Regex(
        """<title[^>]*>(.*?)</title>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    private const val WEATHER_CACHE_TTL_MS = 15L * 60L * 1000L
    private const val RSS_CACHE_TTL_MS = 10L * 60L * 1000L

    @Volatile private var weatherCacheKey: String = ""
    @Volatile private var weatherCacheAtMs: Long = 0L
    @Volatile private var weatherCacheValue: WeatherState? = null

    @Volatile private var rssCacheKey: String = ""
    @Volatile private var rssCacheAtMs: Long = 0L
    @Volatile private var rssCacheValue: Pair<List<RssArticle>, Map<Long, RssConnectionState>>? = null

    @Volatile private var lastPreconnectHost: String = ""
    @Volatile private var lastPreconnectAtMs: Long = 0L

    /**
     * Warms DNS/TLS connection to the user's selected search engine when the address bar is focused.
     * Callers MUST skip this in Tor or incognito mode.
     */
    suspend fun preconnect(engine: SearchEngine) = withContext(Dispatchers.IO) {
        if (LocalProxyServer.isTorActive()) return@withContext
        val targetUrl = engine.homeUrl()
        val host = targetUrl.toHttpUrlOrNull()?.host ?: return@withContext
        val now = System.currentTimeMillis()
        if (host == lastPreconnectHost && (now - lastPreconnectAtMs) < 30_000L) return@withContext
        lastPreconnectHost = host
        lastPreconnectAtMs = now
        runCatching {
            val req = Request.Builder()
                .url(targetUrl)
                .head()
                .header("User-Agent", RSS_USER_AGENT)
                .build()
            client.newCall(req).execute().use { /* warm socket pool only */ }
        }
    }

    fun clearCaches() {
        weatherCacheValue = null
        weatherCacheAtMs = 0L
        rssCacheValue = null
        rssCacheAtMs = 0L
    }

    suspend fun fetchWeather(
        city: String,
        lat: Double,
        lon: Double,
        forceRefresh: Boolean = false
    ): WeatherState = withContext(Dispatchers.IO) {
        val cacheKey = "${city.trim().lowercase()}|$lat|$lon"
        val now = System.currentTimeMillis()
        val cached = weatherCacheValue
        if (!forceRefresh && cached != null && cacheKey == weatherCacheKey && (now - weatherCacheAtMs) < WEATHER_CACHE_TTL_MS) {
            return@withContext cached
        }
        val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m&timezone=auto"
        runCatching {
            val req = Request.Builder().url(url).get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IllegalStateException("Weather HTTP ${resp.code}")
                val body = resp.body?.string() ?: throw IllegalStateException("Empty weather body")
                val current = JSONObject(body).getJSONObject("current")
                val code = current.optInt("weather_code", 0)
                val state = WeatherState(
                    isLoading = false,
                    city = city,
                    temperatureC = current.optDouble("temperature_2m"),
                    weatherCode = code,
                    windKmh = current.optDouble("wind_speed_10m"),
                    humidity = current.optInt("relative_humidity_2m"),
                    conditionLabel = wmoCodeToLabel(code),
                    error = null
                )
                weatherCacheKey = cacheKey
                weatherCacheAtMs = System.currentTimeMillis()
                weatherCacheValue = state
                state
            }
        }.getOrElse { err ->
            WeatherState(
                isLoading = false,
                city = city,
                conditionLabel = "Offline",
                error = err.message ?: "Weather unavailable"
            )
        }
    }

    suspend fun geocodeCity(city: String): Pair<Double, Double>? = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(city.trim(), "UTF-8")
        val url = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&language=en&format=json"
        runCatching {
            val req = Request.Builder().url(url).get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val json = JSONObject(resp.body?.string() ?: return@use null)
                val first = json.optJSONArray("results")?.optJSONObject(0) ?: return@use null
                first.getDouble("latitude") to first.getDouble("longitude")
            }
        }.getOrNull()
    }

    /**
     * Tests a user-entered RSS/Atom URL or plain website URL.
     * Supports http://, https://, bare domains, redirects, auto-discovery, and UTF-8 / Hindi text.
     */
    suspend fun discoverAndTestFeed(
        rawInput: String,
        preferredName: String? = null
    ): Result<FeedDiscoveryResult> = withContext(Dispatchers.IO) {
        val cleaned = rawInput.trim()
        if (cleaned.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Enter a website or RSS/Atom URL."))
        }

        val candidates = buildInitialUrls(cleaned)
        if (candidates.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Invalid URL format."))
        }

        var lastError: String = "Could not connect to feed."
        for (startUrl in candidates) {
            val fetchRes = runCatching { fetchTextWithRedirects(startUrl) }
            if (fetchRes.isFailure) {
                lastError = readableNetworkError(fetchRes.exceptionOrNull())
                continue
            }
            val page = fetchRes.getOrThrow()
            if (looksLikeFeed(page.body, page.contentType)) {
                val parsed = parseFeed(page.body, preferredName.orEmpty(), page.finalUrl)
                if (parsed.isValidFeed) {
                    val finalName = preferredName?.trim().takeUnless { it.isNullOrBlank() }
                        ?: parsed.feedTitle.ifBlank { defaultFeedName(page.finalUrl) }
                    return@withContext Result.success(
                        FeedDiscoveryResult(
                            name = finalName,
                            url = page.finalUrl,
                            articles = parsed.articles.map { it.copy(source = finalName) }
                        )
                    )
                } else {
                    lastError = parsed.error ?: "Invalid RSS/Atom XML"
                }
            }

            // Not directly a feed: try auto-discovery from HTML <link rel="alternate" ...>
            val discoveredLinks = extractFeedLinks(page.body, page.finalUrl)
            val fallbackTitle = preferredName?.trim().takeUnless { it.isNullOrBlank() }
                ?: extractHtmlTitle(page.body).ifBlank { defaultFeedName(page.finalUrl) }

            for (feedLink in discoveredLinks) {
                val feedTry = runCatching { fetchTextWithRedirects(feedLink) }.getOrNull() ?: continue
                if (!looksLikeFeed(feedTry.body, feedTry.contentType)) continue
                val parsed = parseFeed(feedTry.body, fallbackTitle, feedTry.finalUrl)
                if (parsed.isValidFeed) {
                    val finalName = preferredName?.trim().takeUnless { it.isNullOrBlank() }
                        ?: parsed.feedTitle.ifBlank { fallbackTitle }
                    return@withContext Result.success(
                        FeedDiscoveryResult(
                            name = finalName,
                            url = feedTry.finalUrl,
                            articles = parsed.articles.map { it.copy(source = finalName) }
                        )
                    )
                }
            }

            // Probe common RSS/Atom paths on the same origin
            val baseHttpUrl = page.finalUrl.toHttpUrlOrNull()
            if (baseHttpUrl != null) {
                val originPrefix = "${baseHttpUrl.scheme}://${baseHttpUrl.host}" +
                    if (baseHttpUrl.port != HttpUrl.defaultPort(baseHttpUrl.scheme)) ":${baseHttpUrl.port}" else ""
                val pathTrimmed = baseHttpUrl.encodedPath.trimEnd('/')
                val probeUrls = linkedSetOf<String>()
                if (pathTrimmed.isNotEmpty() && pathTrimmed != "/") {
                    probeUrls.add("$originPrefix$pathTrimmed/feed")
                    probeUrls.add("$originPrefix$pathTrimmed/rss")
                    probeUrls.add("$originPrefix$pathTrimmed/rss.xml")
                }
                COMMON_FEED_PATHS.forEach { probeUrls.add("$originPrefix$it") }

                for (probeUrl in probeUrls) {
                    val probeTry = runCatching { fetchTextWithRedirects(probeUrl) }.getOrNull() ?: continue
                    if (!looksLikeFeed(probeTry.body, probeTry.contentType)) continue
                    val parsed = parseFeed(probeTry.body, fallbackTitle, probeTry.finalUrl)
                    if (parsed.isValidFeed) {
                        val finalName = preferredName?.trim().takeUnless { it.isNullOrBlank() }
                            ?: parsed.feedTitle.ifBlank { fallbackTitle }
                        return@withContext Result.success(
                            FeedDiscoveryResult(
                                name = finalName,
                                url = probeTry.finalUrl,
                                articles = parsed.articles.map { it.copy(source = finalName) }
                            )
                        )
                    }
                }
            }

            lastError = "No RSS or Atom feed found at this URL."
        }

        Result.failure(IllegalStateException(lastError))
    }

    suspend fun testSingleFeed(feed: RssFeedEntity): Result<List<RssArticle>> = withContext(Dispatchers.IO) {
        if (!feed.url.startsWith("https://", ignoreCase = true) && !feed.url.startsWith("http://", ignoreCase = true)) {
            return@withContext Result.failure(IllegalArgumentException("Feed URL must start with http:// or https://"))
        }
        runCatching {
            val page = fetchTextWithRedirects(feed.url)
            if (!looksLikeFeed(page.body, page.contentType)) {
                throw IllegalStateException("URL did not return an RSS or Atom feed.")
            }
            val parsed = parseFeed(page.body, feed.name, page.finalUrl)
            if (!parsed.isValidFeed) {
                throw IllegalStateException(parsed.error ?: "Could not parse feed XML.")
            }
            parsed.articles.take(8)
        }.recoverCatching { err ->
            throw IllegalStateException(readableNetworkError(err), err)
        }
    }

    suspend fun fetchRssFeedsWithStatus(
        feeds: List<RssFeedEntity>,
        forceRefresh: Boolean = false
    ): Pair<List<RssArticle>, Map<Long, RssConnectionState>> = withContext(Dispatchers.IO) {
        val enabledFeeds = feeds.filter { it.enabled }
        val cacheKey = enabledFeeds.joinToString("|") { "${it.id}:${it.url}" }
        val now = System.currentTimeMillis()
        val cached = rssCacheValue
        if (!forceRefresh && cached != null && cacheKey == rssCacheKey && (now - rssCacheAtMs) < RSS_CACHE_TTL_MS) {
            return@withContext cached
        }
        val articles = mutableListOf<RssArticle>()
        val statusMap = mutableMapOf<Long, RssConnectionState>()
        enabledFeeds.forEach { feed ->
            val lower = feed.url.trim().lowercase()
            if (!lower.startsWith("https://") && !lower.startsWith("http://")) {
                statusMap[feed.id] = RssConnectionState.Failed("URL must start with http:// or https://")
                return@forEach
            }
            val res = testSingleFeed(feed)
            res.onSuccess { list ->
                statusMap[feed.id] = RssConnectionState.Connected
                articles.addAll(list.take(6))
            }.onFailure { err ->
                statusMap[feed.id] = RssConnectionState.Failed(readableNetworkError(err))
            }
        }
        val result = articles.take(30) to statusMap
        if (articles.isNotEmpty()) {
            rssCacheKey = cacheKey
            rssCacheAtMs = System.currentTimeMillis()
            rssCacheValue = result
        }
        result
    }

    private data class FetchedPage(
        val finalUrl: String,
        val contentType: String,
        val body: String
    )

    private fun fetchTextWithRedirects(url: String): FetchedPage {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", RSS_USER_AGENT)
            .header("Accept", "application/rss+xml, application/atom+xml, application/xml, text/xml, text/html;q=0.9, */*;q=0.8")
            .header("Accept-Charset", "utf-8")
            .get()
            .build()
        rssClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException(httpErrorLabel(resp.code, resp.message))
            }
            val contentType = resp.header("Content-Type").orEmpty()
            val bytes = resp.body?.bytes() ?: throw IllegalStateException("Empty response body.")
            val body = decodeBytesPreservingUnicode(bytes, resp, contentType)
            return FetchedPage(
                finalUrl = resp.request.url.toString(),
                contentType = contentType,
                body = body
            )
        }
    }

    private fun decodeBytesPreservingUnicode(bytes: ByteArray, resp: Response, contentType: String): String {
        val headerCharset = runCatching { resp.body?.contentType()?.charset(null) }.getOrNull()
        val sampleAscii = String(bytes, 0, minOf(bytes.size, 320), Charsets.ISO_8859_1)
        val xmlDeclared = XML_ENCODING_REGEX.find(sampleAscii)?.groupValues?.getOrNull(1)
        val xmlCharset = xmlDeclared?.let { enc -> runCatching { Charset.forName(enc) }.getOrNull() }
        val chosen = when {
            xmlCharset != null -> xmlCharset
            headerCharset != null && !contentType.contains("iso-8859-1", ignoreCase = true) -> headerCharset
            else -> Charsets.UTF_8
        }
        return String(bytes, chosen).removePrefix("\uFEFF")
    }

    private fun looksLikeFeed(body: String, contentType: String): Boolean {
        val ct = contentType.lowercase()
        if (ct.contains("rss+xml") || ct.contains("atom+xml") || ct.contains("text/xml") || ct.contains("application/xml")) {
            val head = body.take(2048).lowercase()
            if (head.contains("<rss") || head.contains("<feed") || head.contains("<rdf:rdf") || head.contains("<channel")) {
                return true
            }
        }
        val head = body.trimStart().take(2048).lowercase()
        if (head.startsWith("<!doctype html") || head.startsWith("<html")) return false
        return head.contains("<rss") ||
            head.contains("<feed") ||
            head.contains("<rdf:rdf") ||
            (head.contains("<?xml") && (head.contains("<channel") || head.contains("<entry") || head.contains("<item")))
    }

    private fun extractFeedLinks(html: String, baseUrl: String): List<String> {
        val base = baseUrl.toHttpUrlOrNull() ?: return emptyList()
        val links = linkedSetOf<String>()
        LINK_TAG_REGEX.findAll(html).forEach { match ->
            val attrs = mutableMapOf<String, String>()
            ATTR_REGEX.findAll(match.value).forEach { attr ->
                val key = attr.groupValues[1].lowercase()
                val valStr = attr.groupValues[2].ifEmpty {
                    attr.groupValues[3].ifEmpty { attr.groupValues[4] }
                }
                attrs[key] = decodeEntities(valStr).trim()
            }
            val rel = attrs["rel"].orEmpty().lowercase()
            val type = attrs["type"].orEmpty().lowercase()
            val href = attrs["href"].orEmpty()
            val isFeedType = type.contains("rss") || type.contains("atom") ||
                type.contains("feed") || type.contains("xml")
            if (rel.contains("alternate") && isFeedType && href.isNotBlank()) {
                base.resolve(href)?.toString()?.let { resolved ->
                    if (resolved.startsWith("http://") || resolved.startsWith("https://")) {
                        links.add(resolved)
                    }
                }
            }
        }
        return links.toList()
    }

    private fun extractHtmlTitle(html: String): String {
        val raw = HTML_TITLE_REGEX.find(html)?.groupValues?.getOrNull(1).orEmpty()
        return stripHtml(raw).trim().take(48)
    }

    private data class ParsedFeed(
        val isValidFeed: Boolean,
        val feedTitle: String = "",
        val articles: List<RssArticle> = emptyList(),
        val error: String? = null
    )

    private fun parseFeed(xml: String, fallbackSource: String, feedBaseUrl: String): ParsedFeed {
        return runCatching {
            val baseHttp = feedBaseUrl.toHttpUrlOrNull()
            val cleanedXml = sanitizeXml(xml)
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(StringReader(cleanedXml))

            var event = parser.eventType
            var rootSeen = false
            var inItem = false
            var tag = ""
            var feedTitle = ""
            var title = ""
            var link = ""
            var linkFallback = ""
            var pubDate = ""
            var summary = ""
            val items = mutableListOf<RssArticle>()

            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val rawName = parser.name.orEmpty().lowercase()
                        val localName = rawName.substringAfter(':')
                        tag = localName
                        if (localName == "rss" || localName == "feed" || localName == "rdf" || localName == "channel") {
                            rootSeen = true
                        }
                        if (localName == "item" || localName == "entry") {
                            inItem = true
                            title = ""
                            link = ""
                            linkFallback = ""
                            pubDate = ""
                            summary = ""
                        } else if (inItem && localName == "link") {
                            val href = parser.getAttributeValue(null, "href")?.trim().orEmpty()
                            val rel = parser.getAttributeValue(null, "rel")?.trim()?.lowercase().orEmpty()
                            if (href.isNotBlank()) {
                                if (rel.isBlank() || rel == "alternate") {
                                    link = href
                                } else if (linkFallback.isBlank()) {
                                    linkFallback = href
                                }
                            }
                        }
                    }
                    XmlPullParser.TEXT, XmlPullParser.CDSECT -> {
                        val txt = parser.text.orEmpty()
                        if (inItem) {
                            when (tag) {
                                "title" -> title += txt
                                "link" -> if (link.isBlank()) link += txt
                                "guid" -> if (linkFallback.isBlank() && (txt.trim().startsWith("http://") || txt.trim().startsWith("https://"))) {
                                    linkFallback = txt.trim()
                                }
                                "pubdate", "updated", "published", "date" -> if (pubDate.isBlank()) pubDate += txt
                                "description", "summary", "content", "encoded" -> {
                                    if (summary.length < 300) summary += txt
                                }
                            }
                        } else if (rootSeen && tag == "title" && feedTitle.length < 80) {
                            feedTitle += txt
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val localName = parser.name.orEmpty().lowercase().substringAfter(':')
                        if (localName == "item" || localName == "entry") {
                            val rawLink = link.trim().ifBlank { linkFallback.trim() }
                            val resolvedLink = if (rawLink.startsWith("http://") || rawLink.startsWith("https://")) {
                                rawLink
                            } else {
                                baseHttp?.resolve(rawLink)?.toString().orEmpty()
                            }
                            val cleanTitle = stripHtml(title).trim()
                            if (cleanTitle.isNotBlank() && (resolvedLink.startsWith("https://") || resolvedLink.startsWith("http://"))) {
                                items.add(
                                    RssArticle(
                                        title = cleanTitle,
                                        link = resolvedLink,
                                        source = fallbackSource.ifBlank { stripHtml(feedTitle).trim() }.ifBlank { defaultFeedName(feedBaseUrl) },
                                        published = pubDate.trim().take(22),
                                        summary = stripHtml(summary).trim().take(160)
                                    )
                                )
                            }
                            inItem = false
                        }
                        tag = ""
                    }
                }
                event = parser.next()
            }

            if (!rootSeen) {
                ParsedFeed(isValidFeed = false, error = "Response is not a valid RSS or Atom feed.")
            } else {
                ParsedFeed(
                    isValidFeed = true,
                    feedTitle = stripHtml(feedTitle).trim().take(60),
                    articles = items
                )
            }
        }.getOrElse { err ->
            ParsedFeed(isValidFeed = false, error = "XML parse error: ${err.message?.take(80) ?: "malformed feed"}")
        }
    }

    private fun sanitizeXml(raw: String): String {
        val trimmed = raw.removePrefix("\uFEFF").trimStart()
        return trimmed.replace("&nbsp;", "&#160;")
    }

    private fun buildInitialUrls(raw: String): List<String> {
        val trimmed = raw.trim()
        if (trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true)) {
            return if (trimmed.toHttpUrlOrNull() != null) listOf(trimmed) else emptyList()
        }
        val httpsCandidate = "https://$trimmed"
        val httpCandidate = "http://$trimmed"
        return buildList {
            if (httpsCandidate.toHttpUrlOrNull() != null) add(httpsCandidate)
            if (httpCandidate.toHttpUrlOrNull() != null) add(httpCandidate)
        }
    }

    private fun defaultFeedName(url: String): String {
        return url.toHttpUrlOrNull()?.host?.removePrefix("www.") ?: "RSS Feed"
    }

    private fun httpErrorLabel(code: Int, message: String): String = when (code) {
        401 -> "HTTP 401: Unauthorized"
        403 -> "HTTP 403: Access blocked"
        404 -> "HTTP 404: Feed not found"
        429 -> "HTTP 429: Too many requests"
        in 500..599 -> "HTTP $code: Server error"
        else -> "HTTP $code ${message.ifBlank { "" }}".trim()
    }

    private fun readableNetworkError(err: Throwable?): String = when (err) {
        is UnknownHostException -> "Host not found (check link or internet)"
        is SocketTimeoutException -> "Connection timed out"
        is SSLException -> "SSL/TLS error: ${err.message?.take(60) ?: "certificate failed"}"
        else -> err?.message?.take(90) ?: "Connection failed"
    }

    suspend fun fetchSearchSuggestions(query: String, engine: SearchEngine): List<String> = withContext(Dispatchers.IO) {
        if (query.trim().length < 2) return@withContext emptyList()
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val url = engine.suggestUrlTemplate.format(encoded)
        runCatching {
            val req = Request.Builder().url(url).get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val text = resp.body?.string().orEmpty()
                val arr = JSONArray(text)
                val list = mutableListOf<String>()
                val suggestions = arr.optJSONArray(1) ?: return@use emptyList()
                for (i in 0 until minOf(suggestions.length(), 6)) {
                    val s = suggestions.optString(i)
                    if (s.isNotBlank()) list.add(s)
                }
                list
            }
        }.getOrDefault(emptyList())
    }

    private fun stripHtml(raw: String): String =
        decodeEntities(raw.replace(HTML_TAG_REGEX, " "))
            .replace(WHITESPACE_REGEX, " ")

    private fun decodeEntities(input: String): String {
        var text = input
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
            .replace("&#160;", " ")
        text = NUMERIC_ENTITY_HEX.replace(text) { m ->
            val cp = m.groupValues[1].toIntOrNull(16)
            if (cp != null && Character.isValidCodePoint(cp)) String(Character.toChars(cp)) else m.value
        }
        text = NUMERIC_ENTITY_DEC.replace(text) { m ->
            val cp = m.groupValues[1].toIntOrNull()
            if (cp != null && Character.isValidCodePoint(cp)) String(Character.toChars(cp)) else m.value
        }
        return text
    }

    private fun wmoCodeToLabel(code: Int): String = when (code) {
        0 -> "Clear sky"
        1, 2 -> "Partly cloudy"
        3 -> "Overcast"
        45, 48 -> "Foggy"
        51, 53, 55 -> "Drizzle"
        61, 63, 65 -> "Rain"
        66, 67 -> "Freezing rain"
        71, 73, 75 -> "Snow"
        80, 81, 82 -> "Showers"
        95, 96, 99 -> "Thunderstorm"
        else -> "Variable"
    }
}
