package com.python.Nova.model

import android.graphics.Bitmap
import android.webkit.PermissionRequest
import android.webkit.SslErrorHandler
import java.util.UUID

const val NOVA_HOME_URL = "nova://home"

enum class AppLanguage(val code: String, val displayName: String) {
    ENGLISH("en", "English"),
    HINDI("hi", "हिन्दी (Hindi)")
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
    AMOLED("AMOLED Black")
}

enum class SearchEngine(
    val displayName: String,
    val searchUrlTemplate: String,
    val suggestUrlTemplate: String
) {
    GOOGLE(
        "Google",
        "https://www.google.com/search?q=%s",
        "https://suggestqueries.google.com/complete/search?client=firefox&q=%s"
    ),
    BING(
        "Bing",
        "https://www.bing.com/search?q=%s",
        "https://api.bing.com/osjson.aspx?query=%s"
    ),
    DUCKDUCKGO(
        "DuckDuckGo",
        "https://duckduckgo.com/?q=%s",
        "https://duckduckgo.com/ac/?q=%s&type=list"
    ),
    BRAVE(
        "Brave",
        "https://search.brave.com/search?q=%s",
        "https://search.brave.com/api/suggest?q=%s"
    );

    fun homeUrl(): String = when (this) {
        GOOGLE -> "https://www.google.com"
        BING -> "https://www.bing.com"
        DUCKDUCKGO -> "https://duckduckgo.com"
        BRAVE -> "https://search.brave.com"
    }
}

enum class DnsMode(val label: String, val defaultUrl: String) {
    OFF("Off", ""),
    AUTOMATIC("Automatic (Cloudflare)", "https://cloudflare-dns.com/dns-query"),
    CUSTOM("Custom DoH", "")
}

enum class ProxyProtocol(val label: String) {
    OFF("Off"),
    HTTP("HTTP"),
    HTTPS("HTTPS"),
    SOCKS5("SOCKS5")
}

enum class BlockerLevel(val label: String) {
    BASIC("Basic"),
    STRICT("Strict")
}

enum class BlockKind {
    AD,
    TRACKER
}


enum class UserAgentPreset(val id: String, val displayName: String, val userAgent: String) {
    ANDROID_DEFAULT(
        "preset_android",
        "Android Default",
        "" // empty signals system WebView default
    ),
    DESKTOP_CHROME(
        "preset_desktop_chrome",
        "Desktop Chrome",
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    ),
    DESKTOP_FIREFOX(
        "preset_desktop_firefox",
        "Desktop Firefox",
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:133.0) Gecko/20100101 Firefox/133.0"
    ),
    IPHONE_SAFARI(
        "preset_iphone_safari",
        "iPhone Safari",
        "Mozilla/5.0 (iPhone; CPU iPhone OS 18_2 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.2 Mobile/15E148 Safari/604.1"
    ),
    IPAD(
        "preset_ipad",
        "iPad",
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.2 Safari/605.1.15"
    )
}

enum class ToolbarAction(val label: String) {
    BACK("Back"),
    FORWARD("Forward"),
    HOME("Home"),
    RELOAD("Reload"),
    TABS("Tabs"),
    BOOKMARKS("Bookmarks"),
    TRANSLATE("Translate"),
    SPLIT_SCREEN("Split screen"),
    AUTO_SCROLL("Auto scroll"),
    DOWNLOADS("Downloads"),
    MEDIA("Media"),
    SHARE("Share"),
    PAGE_TOOLS("Page tools"),
    NIGHT_FILTER("Blue light filter"),
    PANIC("Panic")
}

val DEFAULT_TOOLBAR_BUTTONS = listOf(
    ToolbarAction.BACK,
    ToolbarAction.FORWARD,
    ToolbarAction.HOME,
    ToolbarAction.RELOAD
)

enum class GestureShortcutAction(val label: String) {
    NONE("None"),
    GO_BACK("Go back"),
    GO_FORWARD("Go forward"),
    NEW_TAB("New tab"),
    CLOSE_TAB("Close tab"),
    RELOAD("Reload page"),
    OPEN_HOME("Go to home"),
    TOGGLE_AUTO_SCROLL("Toggle auto scroll"),
    TRANSLATE_PAGE("Translate page"),
    OPEN_TABS("Open tab switcher"),
    OPEN_BOOKMARKS("Open bookmarks"),
    PANIC("Panic wipe")
}

enum class BrowserScreen {
    BROWSER,
    TABS,
    BOOKMARKS,
    PRIVATE_BOOKMARKS,
    HISTORY,
    DOWNLOADS,
    OFFLINE_PAGES,
    USER_SCRIPTS,
    USER_AGENTS,
    NETWORK,
    SETTINGS,
    QR_SCANNER,
    QR_GENERATOR,
    SOURCE_VIEWER,
    READER_MODE,
    SITE_PERMISSIONS,
    ABOUT,
    PASSWORDS,
    MEDIA_VAULT,
    ELEMENT_BLOCKER,
    DATA_USAGE,
    SPLIT_SCREEN,
    PDF_VIEWER,
    CUSTOM_TOOLBAR,
    GESTURES,
    DEVELOPER_LOGS,
    MY_WEB_APPS,
    PERMISSIONS
}

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val url: String = NOVA_HOME_URL,
    val title: String = "New Tab",
    val isIncognito: Boolean = false,
    val groupId: Long? = null,
    val progress: Int = 0,
    val isLoading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isDesktopMode: Boolean = false,
    val textZoom: Int = 100,
    val blockedCount: Int = 0,
    val preview: Bitmap? = null,
    val profileName: String? = null,
    val rendererCrashed: Boolean = false,
    val networkError: String? = null,
    val lastUpdated: Long = System.currentTimeMillis(),
    val lastActiveAt: Long = System.currentTimeMillis(),
    val isSleeping: Boolean = false,
    val isPlayingAudio: Boolean = false,
    val videoSpeed: Float = 1.0f,
    val sessionBytes: Long = 0L,
    val isTranslated: Boolean = false
)

data class DetectedMediaItem(
    val url: String,
    val mimeType: String,
    val title: String,
    val kind: String, // "video" or "audio"
    val blockedReason: String? = null
)

data class HttpWarningState(
    val tabId: String,
    val url: String,
    val host: String
)

data class PasswordPromptState(
    val origin: String,
    val host: String,
    val username: String,
    val password: String,
    val isUpdate: Boolean = false,
    val existingId: Long = 0L
)

data class ElementBlockEvent(
    val id: Long,
    val host: String,
    val cssSelector: String,
    val label: String
)

data class TranslationState(
    val isTranslating: Boolean = false,
    val isTranslated: Boolean = false,
    val sourceLang: String = "",
    val targetLang: String = "hi",
    val statusText: String = "",
    val error: String? = null
)

data class PdfViewerState(
    val title: String = "",
    val filePath: String? = null,
    val contentUri: String? = null,
    val sourceUrl: String? = null
)

data class MediaPlaybackState(
    val isPlaying: Boolean = false,
    val title: String = "",
    val host: String = "",
    val tabId: String = ""
)

data class WeatherState(
    val isLoading: Boolean = false,
    val city: String = "New Delhi",
    val temperatureC: Double? = null,
    val weatherCode: Int = 0,
    val windKmh: Double? = null,
    val humidity: Int? = null,
    val conditionLabel: String = "Unavailable",
    val error: String? = null
)

data class RssArticle(
    val title: String,
    val link: String,
    val source: String,
    val published: String,
    val summary: String = ""
)

data class SslErrorDialogState(
    val url: String,
    val host: String,
    val reason: String,
    val handler: SslErrorHandler
)

data class SitePermissionPrompt(
    val origin: String,
    val resources: List<String>,
    val webPermissionRequest: PermissionRequest? = null,
    val isGeolocation: Boolean = false,
    val geoCallback: ((String, Boolean, Boolean) -> Unit)? = null,
    val isIncognito: Boolean = false,
    val permType: SitePermType? = null,
    val pendingExternalUrl: String? = null,
    val titleOverride: String? = null,
    val messageOverride: String? = null,
    val allowRemember: Boolean = true,
    val reloadOnAllow: Boolean = false
)

data class ProxyStatus(
    val active: Boolean = false,
    val listenPort: Int = 0,
    val modeLabel: String = "Direct",
    val lastError: String? = null,
    val failClosed: Boolean = false
)

data class VpnStatus(
    val isRunning: Boolean = false,
    val isConnecting: Boolean = false,
    val statusText: String = "Disconnected",
    val endpoint: String = "",
    val rxBytes: Long = 0L,
    val txBytes: Long = 0L,
    val error: String? = null
)

data class ReaderContent(
    val title: String,
    val byline: String,
    val url: String,
    val paragraphs: List<String>
)

enum class HomeWidgetType(val displayName: String) {
    CLOCK_DATE("Local Clock"),
    WORLD_CLOCK("World Clock"),
    WEATHER("Weather"),
    STOCKS_INDIA("India Stocks"),
    STOCKS_US("US Stocks"),
    FLIGHT_RADAR_INDIA("India Flight Radar"),
    ISS_RADAR("ISS Radar"),
    NOTES("Notes"),
    SPEED_DIAL("Speed Dial"),
    RSS("RSS Feed")
}

val DEFAULT_HOME_WIDGETS: List<HomeWidgetType> = listOf(
    HomeWidgetType.SPEED_DIAL,
    HomeWidgetType.WEATHER,
    HomeWidgetType.RSS
)

data class WorldClockEntry(
    val zoneId: String,
    val cityLabel: String,
    val timeText: String,
    val dateText: String,
    val offsetLabel: String
)

data class FlightInfo(
    val callsign: String,
    val originCountry: String,
    val altitudeMeters: Int?,
    val speedKmh: Int?,
    val onGround: Boolean
)

data class FlightRadarState(
    val isLoading: Boolean = false,
    val activeCount: Int = 0,
    val flights: List<FlightInfo> = emptyList(),
    val error: String? = null,
    val updatedAt: Long = 0L
)

data class StockQuote(
    val symbol: String,
    val priceText: String,
    val changeText: String,
    val changePercent: String,
    val isPositive: Boolean,
    val currency: String
)

data class StocksState(
    val isLoading: Boolean = false,
    val quotes: List<StockQuote> = emptyList(),
    val error: String? = null,
    val needsApiKey: Boolean = false,
    val updatedAt: Long = 0L
)

data class IssPoint(
    val latitude: Double,
    val longitude: Double,
    val timestampSec: Long = 0L
)

data class IssRadarState(
    val isLoading: Boolean = false,
    val hasData: Boolean = false,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val altitudeKm: Double = 0.0,
    val velocityKmh: Double = 0.0,
    val visibility: String = "",
    val footprintKm: Double = 0.0,
    val timestampSec: Long = 0L,
    val updatedAtMillis: Long = 0L,
    val recentPath: List<IssPoint> = emptyList(),
    val predictedPath: List<IssPoint> = emptyList(),
    val error: String? = null,
    val isOffline: Boolean = false
)

sealed class RssConnectionState {
    data object Connecting : RssConnectionState()
    data object Connected : RssConnectionState()
    data class Failed(val reason: String) : RssConnectionState()
}

data class FeedDiscoveryResult(
    val name: String,
    val url: String,
    val articles: List<RssArticle>
)

enum class HealthStatus {
    OFF,
    TESTING,
    CONNECTED,
    FAILED
}

data class ConnectionHealth(
    val status: HealthStatus = HealthStatus.OFF,
    val detail: String = ""
)

enum class AddressBarPosition(val label: String) {
    TOP("Top"),
    BOTTOM("Bottom")
}

enum class TorBridgeMode(val label: String, val requiresPtBinary: Boolean = false) {
    NONE("None"),
    OBFS4("obfs4", requiresPtBinary = true),
    SNOWFLAKE("Snowflake", requiresPtBinary = true),
    CUSTOM("Custom")
}

enum class TorConnectionPhase {
    OFF,
    CONNECTING,
    VERIFYING,
    CONNECTED,
    ERROR
}

data class TorStatus(
    val phase: TorConnectionPhase = TorConnectionPhase.OFF,
    val bootstrapPercent: Int = 0,
    val summary: String = "Off",
    val verified: Boolean = false,
    val socksPort: Int = 0,
    val exitIp: String = "",
    val exitCountry: String = "",
    val error: String? = null,
    val logs: List<String> = emptyList(),
    val checkingConnection: Boolean = false,
    val checkResult: String? = null
) {
    val isActiveOrConnecting: Boolean
        get() = phase == TorConnectionPhase.CONNECTING ||
            phase == TorConnectionPhase.VERIFYING ||
            phase == TorConnectionPhase.CONNECTED
}

data class NovaSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val scheduledDarkEnabled: Boolean = false,
    val scheduledDarkStartHour: Int = 21,
    val scheduledDarkStartMinute: Int = 0,
    val scheduledDarkEndHour: Int = 7,
    val scheduledDarkEndMinute: Int = 0,
    val forceDarkWebsites: Boolean = false,
    val blueLightFilterEnabled: Boolean = false,
    val blueLightIntensity: Float = 0.25f,
    val searchEngine: SearchEngine = SearchEngine.GOOGLE,
    val globalUserAgentId: String = UserAgentPreset.ANDROID_DEFAULT.id,
    val adBlockEnabled: Boolean = false,
    val blockAdsEnabled: Boolean = true,
    val blockTrackersEnabled: Boolean = true,
    val blockerLevel: BlockerLevel = BlockerLevel.BASIC,
    val customBlockHosts: String = "",
    val customAllowHosts: String = "",
    val totalBlockedAds: Long = 0L,
    val totalBlockedTrackers: Long = 0L,
    val dataSaverBlockImages: Boolean = false,
    val dataSaverStopAutoplay: Boolean = false,
    val blockPopups: Boolean = true,
    val blockThirdPartyCookies: Boolean = true,
    val javaScriptEnabled: Boolean = true,
    val appLockEnabled: Boolean = false,
    val privateBookmarksLocked: Boolean = true,
    val homeWallpaperUri: String = "",
    val weatherCity: String = "New Delhi",
    val weatherLat: Double = 28.6139,
    val weatherLon: Double = 77.2090,
    val weatherEnabled: Boolean = true,
    val rssEnabled: Boolean = true,
    val dnsMode: DnsMode = DnsMode.OFF,
    val customDohUrl: String = "https://dns.quad9.net/dns-query",
    val proxyProtocol: ProxyProtocol = ProxyProtocol.OFF,
    val proxyHost: String = "",
    val proxyPort: Int = 8080,
    val proxyUsername: String = "",
    val proxyPassword: String = "",
    val vpnConfigText: String = "",
    val vpnEnabled: Boolean = false,
    val userScriptsEnabled: Boolean = true,
    // Turn 2 additions
    val appLanguage: AppLanguage = AppLanguage.ENGLISH,
    val cookieBannerHidingEnabled: Boolean = true,
    val httpsOnlyMode: Boolean = false,
    val ramSaverEnabled: Boolean = true,
    val ramSaverTimeoutMinutes: Int = 10,
    val swipeBackForwardEnabled: Boolean = false,
    val gestureLeftAction: GestureShortcutAction = GestureShortcutAction.GO_BACK,
    val gestureRightAction: GestureShortcutAction = GestureShortcutAction.GO_FORWARD,
    val gestureLongPressAction: GestureShortcutAction = GestureShortcutAction.OPEN_TABS,
    val autoScrollSpeed: Float = 1.5f,
    val downloadsWifiOnly: Boolean = false,
    val maxParallelDownloads: Int = 1,
    val backgroundAudioEnabled: Boolean = true,
    val defaultVideoSpeed: Float = 1.0f,
    val customToolbarButtons: String = DEFAULT_TOOLBAR_BUTTONS.joinToString(",") { it.name },
    val vaultPinHash: String = "",
    val vaultPinSalt: String = "",
    val vaultUseBiometric: Boolean = true,
    val passwordManagerBiometric: Boolean = true,
    val preferredTranslateTarget: String = "hi",
    val translateModelsWifiOnly: Boolean = false,
    val devLogsEnabled: Boolean = false,
    val oneHandedMode: Boolean = false,
    val homeWidgetsOrder: String = DEFAULT_HOME_WIDGETS.joinToString(",") { it.name },
    val homeNotesText: String = "",
    val stocksApiKey: String = "",
    val indianStockSymbols: String = "RELIANCE.BSE,TCS.BSE,INFY.BSE",
    val usStockSymbols: String = "AAPL,GOOGL,MSFT",
    val worldClockZones: String = "Asia/Kolkata,America/New_York,Europe/London,Asia/Tokyo",
    val downloadFolderUri: String = "",
    val downloadFolderLabel: String = "",
    val notificationsEnabled: Boolean = true,
    val notifyDownloadProgress: Boolean = true,
    val notifyDownloadComplete: Boolean = true,
    val notifyOtherAlerts: Boolean = true,
    val addressBarPosition: AddressBarPosition = AddressBarPosition.TOP,
    val torEnabled: Boolean = false,
    val torAutoConnect: Boolean = false,
    val torBridgeMode: TorBridgeMode = TorBridgeMode.NONE,
    val torCustomBridges: String = "",
    val torExitCountry: String = "",
    val performanceMode: Boolean = false
) {
    val effectiveBarAtBottom: Boolean
        get() = oneHandedMode || addressBarPosition == AddressBarPosition.BOTTOM

    fun toolbarActions(): List<ToolbarAction> {
        val parsed = customToolbarButtons.split(",")
            .mapNotNull { name -> runCatching { ToolbarAction.valueOf(name.trim()) }.getOrNull() }
        return if (parsed.isEmpty()) DEFAULT_TOOLBAR_BUTTONS else parsed
    }

    fun homeWidgets(): List<HomeWidgetType> {
        if (homeWidgetsOrder.isBlank()) return emptyList()
        if (homeWidgetsOrder == "NONE") return emptyList()
        return homeWidgetsOrder.split(",")
            .mapNotNull { name -> runCatching { HomeWidgetType.valueOf(name.trim()) }.getOrNull() }
            .distinct()
    }

    fun webSettingsKey(): String =
        "$javaScriptEnabled|$dataSaverBlockImages|$dataSaverStopAutoplay|$blockPopups|$blockThirdPartyCookies|$forceDarkWebsites|$adBlockEnabled|$blockAdsEnabled|$blockTrackersEnabled|$blockerLevel|$torEnabled|$performanceMode"
}
