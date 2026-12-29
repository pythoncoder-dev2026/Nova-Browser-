package com.python.Nova.network

import android.content.Context
import android.webkit.WebResourceResponse
import com.python.Nova.model.BlockKind
import com.python.Nova.model.BlockerLevel
import java.io.ByteArrayInputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.GZIPInputStream

data class BlockedMatch(
    val domain: String,
    val kind: BlockKind
)

/**
 * Fast, thread-safe ad & tracker blocker designed for zero overhead inside shouldInterceptRequest:
 * - Loads bundled host list ONCE on a background thread and classifies domains into ad vs tracker HashSets.
 * - Supports Basic / Strict levels, separate Ad & Tracker toggles, custom block/allow lists, and per-site exceptions.
 * - Zero database, disk, regex, or android.net.Uri allocations per request.
 * - Protects known image/video CDNs from false-positive blocking.
 */
class AdBlocker(context: Context) {

    private val appContext: Context = context.applicationContext

    @Volatile private var adHosts: HashSet<String> = HashSet(0)
    @Volatile private var trackerHosts: HashSet<String> = HashSet(0)
    @Volatile private var whitelistHosts: HashSet<String> = HashSet(0)
    @Volatile private var customBlockHosts: HashSet<String> = HashSet(0)
    @Volatile private var customAllowHosts: HashSet<String> = HashSet(0)
    @Volatile private var intrusiveAdsAllowedSites: HashSet<String> = HashSet(0)
    @Volatile private var intrusiveAdsBlockedSites: HashSet<String> = HashSet(0)
    @Volatile private var adultAllowedSites: HashSet<String> = HashSet(0)
    @Volatile private var adultBlockedSites: HashSet<String> = HashSet(0)

    @Volatile private var masterEnabled: Boolean = false
    @Volatile private var blockAdsEnabled: Boolean = true
    @Volatile private var blockTrackersEnabled: Boolean = true
    @Volatile private var blockAdultContentEnabled: Boolean = false
    @Volatile private var blockerLevel: BlockerLevel = BlockerLevel.BASIC

    private val blockedAdsCounter = AtomicLong(0L)
    private val blockedTrackersCounter = AtomicLong(0L)
    private val loadStarted = AtomicBoolean(false)

    /**
     * Loads bundled ad/tracker host lists lazily on a low-priority background thread.
     * Never runs on startup or while the Ad & Tracker Blocker is OFF.
     */
    private fun ensureHostsLoadedIfNeeded() {
        if (!loadStarted.compareAndSet(false, true)) return
        Thread({
            val ads = HashSet<String>(512)
            val trackers = HashSet<String>(512)
            runCatching {
                val stream = runCatching {
                    GZIPInputStream(appContext.assets.open("adblock_hosts.txt.gz"))
                }.getOrElse {
                    appContext.assets.open("adblock_hosts.txt")
                }
                stream.bufferedReader(Charsets.UTF_8).useLines { lines ->
                    lines.forEach { raw ->
                        val line = normalizeHostEntry(raw)
                        if (line != null) {
                            if (classifyAsTracker(line)) {
                                trackers.add(line)
                            } else {
                                ads.add(line)
                            }
                        }
                    }
                }
            }
            ads.addAll(CORE_AD_HOSTS)
            trackers.addAll(CORE_TRACKER_HOSTS)
            ads.removeAll(SAFE_MEDIA_CDN_HOSTS)
            trackers.removeAll(SAFE_MEDIA_CDN_HOSTS)
            adHosts = ads
            trackerHosts = trackers
        }, "NovaAdBlockLoader").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY
            start()
        }
    }

    fun updateConfig(
        masterEnabled: Boolean,
        blockAdsEnabled: Boolean,
        blockTrackersEnabled: Boolean,
        blockerLevel: BlockerLevel,
        customBlockListRaw: String,
        customAllowListRaw: String
    ) {
        this.masterEnabled = masterEnabled
        this.blockAdsEnabled = blockAdsEnabled
        this.blockTrackersEnabled = blockTrackersEnabled
        this.blockerLevel = blockerLevel
        if (masterEnabled) {
            this.customBlockHosts = parseHostList(customBlockListRaw)
            this.customAllowHosts = parseHostList(customAllowListRaw)
            ensureHostsLoadedIfNeeded()
        } else {
            this.customBlockHosts = HashSet(0)
            this.customAllowHosts = HashSet(0)
        }
    }

    fun updateSiteContentRules(
        blockAdultGlobally: Boolean,
        intrusiveAdsAllowedSites: Set<String>,
        intrusiveAdsBlockedSites: Set<String>,
        adultAllowedSites: Set<String>,
        adultBlockedSites: Set<String>
    ) {
        this.blockAdultContentEnabled = blockAdultGlobally
        this.intrusiveAdsAllowedSites = normalizeSet(intrusiveAdsAllowedSites)
        this.intrusiveAdsBlockedSites = normalizeSet(intrusiveAdsBlockedSites)
        this.adultAllowedSites = normalizeSet(adultAllowedSites)
        this.adultBlockedSites = normalizeSet(adultBlockedSites)
        if (this.intrusiveAdsBlockedSites.isNotEmpty()) {
            ensureHostsLoadedIfNeeded()
        }
    }

    private fun normalizeSet(raw: Set<String>): HashSet<String> {
        if (raw.isEmpty()) return HashSet(0)
        val out = HashSet<String>(raw.size * 2 + 1)
        for (h in raw) {
            normalizeHostEntry(h)?.let { out.add(it) }
        }
        return out
    }

    fun isAdultHostBlocked(url: String?, pageHost: String? = null): Boolean {
        val host = extractHostFast(url) ?: return false
        if (adultAllowedSites.isNotEmpty() && matchesDomainSet(host, adultAllowedSites)) return false
        if (!pageHost.isNullOrEmpty() && adultAllowedSites.isNotEmpty() && matchesDomainSet(pageHost, adultAllowedSites)) return false
        if (adultBlockedSites.isNotEmpty() && matchesDomainSet(host, adultBlockedSites)) return true
        return blockAdultContentEnabled && matchesDomainSet(host, ADULT_AD_AND_SITE_HOSTS)
    }

    fun updateWhitelist(hosts: Set<String>) {
        val copy = HashSet<String>(hosts.size * 2 + 1)
        for (h in hosts) {
            val clean = normalizeHostEntry(h)
            if (clean != null) copy.add(clean)
        }
        whitelistHosts = copy
    }

    fun isSiteWhitelisted(pageUrl: String?): Boolean {
        val pageHost = extractHostFast(pageUrl) ?: return false
        return matchesDomainSet(pageHost, whitelistHosts) ||
            matchesDomainSet(pageHost, intrusiveAdsAllowedSites)
    }

    fun sessionBlockedAds(): Long = blockedAdsCounter.get()
    fun sessionBlockedTrackers(): Long = blockedTrackersCounter.get()

    fun resetSessionCounters() {
        blockedAdsCounter.set(0L)
        blockedTrackersCounter.set(0L)
    }

    /**
     * Ultra-fast path for shouldInterceptRequest when the caller already cached the tab's page host.
     * Pure in-memory HashSet lookup: zero disk, DB, regex, logging, or URI parsing.
     */
    fun matchBlockedWithPageHost(requestUrl: String?, pageHost: String?): BlockedMatch? {
        if (!masterEnabled &&
            !blockAdultContentEnabled &&
            intrusiveAdsBlockedSites.isEmpty() &&
            adultBlockedSites.isEmpty()
        ) {
            return null
        }
        if (requestUrl.isNullOrEmpty()) return null
        val first = requestUrl[0]
        if (first != 'h' && first != 'H') return null

        val reqHost = extractHostFast(requestUrl) ?: return null

        // 18+ adult site & adult ad filter (independent of ad-blocker master toggle).
        val adultSiteAllowed = !pageHost.isNullOrEmpty() && adultAllowedSites.isNotEmpty() && matchesDomainSet(pageHost, adultAllowedSites)
        val adultReqAllowed = adultAllowedSites.isNotEmpty() && matchesDomainSet(reqHost, adultAllowedSites)
        if (!adultSiteAllowed && !adultReqAllowed) {
            val forcedAdultBlock = (!pageHost.isNullOrEmpty() && adultBlockedSites.isNotEmpty() && matchesDomainSet(pageHost, adultBlockedSites)) ||
                (adultBlockedSites.isNotEmpty() && matchesDomainSet(reqHost, adultBlockedSites))
            if (forcedAdultBlock || (blockAdultContentEnabled && matchesDomainSet(reqHost, ADULT_AD_AND_SITE_HOSTS))) {
                blockedAdsCounter.incrementAndGet()
                return BlockedMatch(reqHost, BlockKind.AD)
            }
        }

        val siteForceBlockAds = !pageHost.isNullOrEmpty() && intrusiveAdsBlockedSites.isNotEmpty() && matchesDomainSet(pageHost, intrusiveAdsBlockedSites)
        val siteForceAllowAds = !pageHost.isNullOrEmpty() && intrusiveAdsAllowedSites.isNotEmpty() && matchesDomainSet(pageHost, intrusiveAdsAllowedSites)
        if (siteForceAllowAds) return null
        if (!masterEnabled && !siteForceBlockAds) return null

        if (matchesDomainSet(reqHost, SAFE_MEDIA_CDN_HOSTS)) return null

        // Per-site exception disables blocking on that site unless explicitly overridden to block ads.
        if (!pageHost.isNullOrEmpty()) {
            val wl = whitelistHosts
            if (!siteForceBlockAds && wl.isNotEmpty() && matchesDomainSet(pageHost, wl)) return null
            if (reqHost == pageHost || reqHost.endsWith(".$pageHost")) return null
        }

        // Custom allow list always wins over block lists.
        val allowSet = customAllowHosts
        if (allowSet.isNotEmpty() && matchesDomainSet(reqHost, allowSet)) return null

        // Custom block list always blocks regardless of level.
        val blockSet = customBlockHosts
        if (blockSet.isNotEmpty() && matchesDomainSet(reqHost, blockSet)) {
            blockedAdsCounter.incrementAndGet()
            return BlockedMatch(reqHost, BlockKind.AD)
        }

        val strict = blockerLevel == BlockerLevel.STRICT

        if (blockTrackersEnabled && masterEnabled) {
            if (matchesDomainSet(reqHost, trackerHosts) || (strict && matchesDomainSet(reqHost, STRICT_TRACKER_HOSTS))) {
                blockedTrackersCounter.incrementAndGet()
                return BlockedMatch(reqHost, BlockKind.TRACKER)
            }
        }

        if (blockAdsEnabled || siteForceBlockAds) {
            if (matchesDomainSet(reqHost, adHosts) || (strict && matchesDomainSet(reqHost, STRICT_AD_HOSTS))) {
                blockedAdsCounter.incrementAndGet()
                return BlockedMatch(reqHost, BlockKind.AD)
            }
        }

        return null
    }

    fun matchBlockedDomain(requestUrl: String?, pageUrl: String?): String? =
        matchBlockedWithPageHost(requestUrl, extractHostFast(pageUrl))?.domain

    fun matchBlockedDomainWithPageHost(requestUrl: String?, pageHost: String?): String? =
        matchBlockedWithPageHost(requestUrl, pageHost)?.domain

    fun shouldBlock(requestUrl: String?, pageUrl: String?): Boolean =
        matchBlockedWithPageHost(requestUrl, extractHostFast(pageUrl)) != null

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
        get() = adHosts.size + trackerHosts.size

    val bundledAdCount: Int
        get() = adHosts.size + STRICT_AD_HOSTS.size

    val bundledTrackerCount: Int
        get() = trackerHosts.size + STRICT_TRACKER_HOSTS.size

    companion object {
        private val EMPTY_BYTES = ByteArray(0)
        private val EMPTY_HEADERS = emptyMap<String, String>()

        private val TRACKER_KEYWORDS = arrayOf(
            "analytics", "tracker", "tracking", "telemetry", "metric", "pixel",
            "beacon", "stats", "stat.", "insight", "measure", "tagmanager",
            "googletagmanager", "hotjar", "mixpanel", "amplitude", "segment",
            "fullstory", "clarity.ms", "scorecardresearch", "quantserve",
            "chartbeat", "newrelic", "sentry", "bugsnag", "braze", "appsflyer",
            "adjust", "branch.io", "kochava", "singular", "omtrdc", "demdex",
            "bluekai", "krxd", "criteo", "rlcdn", "liveramp", "tapad"
        )

        private fun classifyAsTracker(host: String): Boolean {
            for (kw in TRACKER_KEYWORDS) {
                if (host.contains(kw)) return true
            }
            return false
        }

        private val CORE_AD_HOSTS: HashSet<String> = hashSetOf(
            "doubleclick.net",
            "googlesyndication.com",
            "googleadservices.com",
            "adnxs.com",
            "adservice.google.com",
            "adsense.google.com",
            "pagead2.googlesyndication.com",
            "pubmatic.com",
            "rubiconproject.com",
            "openx.net",
            "casalemedia.com",
            "taboola.com",
            "outbrain.com",
            "mgid.com",
            "revcontent.com",
            "popads.net",
            "popcash.net",
            "propellerads.com",
            "adsterra.com",
            "exoclick.com",
            "media.net",
            "adsrvr.org",
            "amazon-adsystem.com",
            "unityads.unity3d.com",
            "applovin.com",
            "vungle.com",
            "inmobi.com",
            "ironsrc.com",
            "admob.com"
        )

        private val CORE_TRACKER_HOSTS: HashSet<String> = hashSetOf(
            "google-analytics.com",
            "googletagmanager.com",
            "connect.facebook.net",
            "analytics.twitter.com",
            "analytics.tiktok.com",
            "bat.bing.com",
            "clarity.ms",
            "hotjar.com",
            "mixpanel.com",
            "api.segment.io",
            "cdn.segment.com",
            "amplitude.com",
            "scorecardresearch.com",
            "quantserve.com",
            "omtrdc.net",
            "demdex.net",
            "criteo.com",
            "criteo.net",
            "appsflyer.com",
            "adjust.com",
            "branch.io",
            "chartbeat.com",
            "fullstory.com",
            "mouseflow.com",
            "luckyorange.com",
            "heapanalytics.com"
        )

        private val STRICT_AD_HOSTS: HashSet<String> = hashSetOf(
            "adsystem.com",
            "adform.net",
            "adcolony.com",
            "adroll.com",
            "bidswitch.net",
            "casalemedia.com",
            "contextweb.com",
            "indexww.com",
            "lijit.com",
            "moatads.com",
            "serving-sys.com",
            "sharethrough.com",
            "smartadserver.com",
            "spotxchange.com",
            "teads.tv",
            "triplelift.com",
            "yieldmo.com",
            "zemanta.com",
            "clickadu.com",
            "hilltopads.net",
            "trafficjunky.net",
            "juicyads.com",
            "admaven.com"
        )

        private val STRICT_TRACKER_HOSTS: HashSet<String> = hashSetOf(
            "events.data.microsoft.com",
            "browser.events.data.msn.com",
            "telemetry.mozilla.org",
            "incoming.telemetry.mozilla.org",
            "pixel.facebook.com",
            "tr.snapchat.com",
            "px.ads.linkedin.com",
            "snap.licdn.com",
            "ct.pinterest.com",
            "log.pinterest.com",
            "trk.pinterest.com",
            "events.reddit.com",
            "events.redditmedia.com",
            "logs-01.loggly.com",
            "js-agent.newrelic.com",
            "bam.nr-data.net",
            "stats.wp.com",
            "pixel.wp.com",
            "sb.scorecardresearch.com",
            "b.scorecardresearch.com",
            "idsync.rlcdn.com",
            "tags.tiqcdn.com",
            "tags.crwdcntrl.net",
            "dpm.demdex.net",
            "sync.crwdcntrl.net",
            "beacon.krxd.net",
            "cdn.onesignal.com",
            "sdk.iad-01.braze.com",
            "collector.github.com",
            "rum.browser-intake-datadoghq.com"
        )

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

        fun normalizeHostEntry(raw: String): String? {
            var s = raw.trim().lowercase()
            if (s.isEmpty() || s.startsWith("#")) return null
            if (s.startsWith("http://")) s = s.removePrefix("http://")
            if (s.startsWith("https://")) s = s.removePrefix("https://")
            val slash = s.indexOf('/')
            if (slash >= 0) s = s.substring(0, slash)
            val colon = s.indexOf(':')
            if (colon >= 0) s = s.substring(0, colon)
            s = s.removePrefix("*.").removePrefix("www.").trimEnd('.')
            if (s.isEmpty() || !s.contains('.') || s.contains(' ')) return null
            return s
        }

        fun parseHostList(raw: String): HashSet<String> {
            if (raw.isBlank()) return HashSet(0)
            val out = HashSet<String>()
            raw.split('\n', ',', ';', ' ').forEach { token ->
                val clean = normalizeHostEntry(token)
                if (clean != null) out.add(clean)
            }
            return out
        }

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

        /**
         * Allocation-free check for loopback, link-local, .local mDNS, and RFC1918 private LAN hosts.
         */
        fun isPrivateLanHost(rawHost: String?): Boolean {
            if (rawHost.isNullOrEmpty()) return false
            val host = rawHost.trim('[', ']').lowercase()
            if (host == "localhost" || host == "::1" || host.endsWith(".local") || host.endsWith(".localhost")) return true
            if (host.startsWith("127.") || host.startsWith("10.") || host.startsWith("192.168.") || host.startsWith("169.254.") || host.startsWith("0.")) return true
            if (host.startsWith("fc") || host.startsWith("fd") || host.startsWith("fe80:")) {
                if (host.contains(':')) return true
            }
            if (host.startsWith("172.")) {
                val secondDot = host.indexOf('.', 4)
                if (secondDot > 4) {
                    val secondOctet = host.substring(4, secondDot).toIntOrNull()
                    if (secondOctet != null && secondOctet in 16..31) return true
                }
            }
            return false
        }

        private val ADULT_AD_AND_SITE_HOSTS: HashSet<String> = hashSetOf(
            // Major adult ad networks
            "exoclick.com", "exosrv.com", "trafficjunky.com", "trafficjunky.net",
            "trafficfactory.biz", "juicyads.com", "ero-advertising.com", "plugrush.com",
            "adxpansion.com", "popads.net", "popcash.net", "propellerads.com",
            "clickadu.com", "hilltopads.com", "adsterra.com", "twinrdengine.com",
            "realsrv.com", "magsrv.com", "syndication.exosrv.com", "bongacash.com",
            "chaturbate.com", "stripchat.com", "livejasmin.com", "cam4.com",
            "camsoda.com", "myfreecams.com", "adultfriendfinder.com",
            // Well-known adult domains for the 18+ site filter
            "pornhub.com", "xvideos.com", "xnxx.com", "xhamster.com", "xhamster.desi",
            "redtube.com", "youporn.com", "tube8.com", "spankbang.com", "eporner.com",
            "beeg.com", "txxx.com", "hclips.com", "upornia.com", "hqporner.com",
            "tnaflix.com", "drtuber.com", "nuvid.com", "faphouse.com", "onlyfans.com",
            "fansly.com", "rule34.xxx", "e-hentai.org", "nhentai.net", "hanime.tv",
            "hentaihaven.xxx", "motherless.com", "youjizz.com", "keezmovies.com",
            "extremetube.com", "brazzers.com", "realitykings.com", "bangbros.com",
            "naughtyamerica.com", "mofos.com", "xvideos2.com", "xvideos3.com"
        )
    }
}
