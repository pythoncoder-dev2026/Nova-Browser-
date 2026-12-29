package com.python.Nova.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.python.Nova.model.AddressBarPosition
import com.python.Nova.model.AppLanguage
import com.python.Nova.model.BlockerLevel
import com.python.Nova.model.DEFAULT_HOME_WIDGETS
import com.python.Nova.model.DEFAULT_TOOLBAR_BUTTONS
import com.python.Nova.model.DnsMode
import com.python.Nova.model.GestureShortcutAction
import com.python.Nova.model.NovaSettings
import com.python.Nova.model.ProxyProtocol
import com.python.Nova.model.SearchEngine
import com.python.Nova.model.ThemeMode
import com.python.Nova.model.TorBridgeMode
import com.python.Nova.model.UserAgentPreset
import com.python.Nova.security.CryptoHelper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.math.abs

private val Context.novaDataStore: DataStore<Preferences> by preferencesDataStore(name = "nova_settings")

class NovaPreferences(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SCHEDULED_DARK = booleanPreferencesKey("scheduled_dark_enabled")
        val DARK_START_HOUR = intPreferencesKey("dark_start_hour")
        val DARK_START_MIN = intPreferencesKey("dark_start_min")
        val DARK_END_HOUR = intPreferencesKey("dark_end_hour")
        val DARK_END_MIN = intPreferencesKey("dark_end_min")
        val FORCE_DARK_WEB = booleanPreferencesKey("force_dark_websites")
        val BLUE_LIGHT_ENABLED = booleanPreferencesKey("blue_light_enabled")
        val BLUE_LIGHT_INTENSITY = floatPreferencesKey("blue_light_intensity")
        val SEARCH_ENGINE = stringPreferencesKey("search_engine")
        val GLOBAL_UA_ID = stringPreferencesKey("global_ua_id")
        val AD_BLOCK_ENABLED = booleanPreferencesKey("ad_block_enabled")
        val TOTAL_BLOCKED_ADS = longPreferencesKey("total_blocked_ads")
        val DATA_SAVER_IMAGES = booleanPreferencesKey("data_saver_images")
        val DATA_SAVER_AUTOPLAY = booleanPreferencesKey("data_saver_autoplay")
        val BLOCK_POPUPS = booleanPreferencesKey("block_popups")
        val BLOCK_3P_COOKIES = booleanPreferencesKey("block_3p_cookies")
        val JS_ENABLED = booleanPreferencesKey("js_enabled")
        val APP_LOCK = booleanPreferencesKey("app_lock_enabled")
        val PRIVATE_BOOKMARKS_LOCK = booleanPreferencesKey("private_bookmarks_lock")
        val HOME_WALLPAPER_URI = stringPreferencesKey("home_wallpaper_uri")
        val WEATHER_CITY = stringPreferencesKey("weather_city")
        val WEATHER_LAT = doublePreferencesKey("weather_lat")
        val WEATHER_LON = doublePreferencesKey("weather_lon")
        val WEATHER_ENABLED = booleanPreferencesKey("weather_enabled")
        val RSS_ENABLED = booleanPreferencesKey("rss_enabled")
        val DNS_MODE = stringPreferencesKey("dns_mode")
        val CUSTOM_DOH_URL = stringPreferencesKey("custom_doh_url")
        val PROXY_PROTOCOL = stringPreferencesKey("proxy_protocol")
        val PROXY_HOST = stringPreferencesKey("proxy_host")
        val PROXY_PORT = intPreferencesKey("proxy_port")
        val PROXY_USER = stringPreferencesKey("proxy_user")
        val PROXY_PASS = stringPreferencesKey("proxy_pass")
        val VPN_CONFIG = stringPreferencesKey("vpn_config_text")
        val VPN_ENABLED = booleanPreferencesKey("vpn_enabled")
        val USER_SCRIPTS_ENABLED = booleanPreferencesKey("user_scripts_enabled")

        // Turn 2 keys
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val COOKIE_BANNER_HIDING = booleanPreferencesKey("cookie_banner_hiding")
        val HTTPS_ONLY_MODE = booleanPreferencesKey("https_only_mode")
        val RAM_SAVER_ENABLED = booleanPreferencesKey("ram_saver_enabled")
        val RAM_SAVER_TIMEOUT_MIN = intPreferencesKey("ram_saver_timeout_min")
        val SWIPE_BACK_FORWARD = booleanPreferencesKey("swipe_back_forward")
        val GESTURE_LEFT_ACTION = stringPreferencesKey("gesture_left_action")
        val GESTURE_RIGHT_ACTION = stringPreferencesKey("gesture_right_action")
        val GESTURE_LONG_PRESS_ACTION = stringPreferencesKey("gesture_long_press_action")
        val AUTO_SCROLL_SPEED = floatPreferencesKey("auto_scroll_speed")
        val DOWNLOADS_WIFI_ONLY = booleanPreferencesKey("downloads_wifi_only")
        val MAX_PARALLEL_DOWNLOADS = intPreferencesKey("max_parallel_downloads")
        val BACKGROUND_AUDIO_ENABLED = booleanPreferencesKey("background_audio_enabled")
        val DEFAULT_VIDEO_SPEED = floatPreferencesKey("default_video_speed")
        val CUSTOM_TOOLBAR_BUTTONS = stringPreferencesKey("custom_toolbar_buttons")
        val VAULT_PIN_HASH = stringPreferencesKey("vault_pin_hash")
        val VAULT_PIN_SALT = stringPreferencesKey("vault_pin_salt")
        val VAULT_USE_BIOMETRIC = booleanPreferencesKey("vault_use_biometric")
        val PASSWORD_MANAGER_BIOMETRIC = booleanPreferencesKey("password_manager_biometric")
        val PREFERRED_TRANSLATE_TARGET = stringPreferencesKey("preferred_translate_target")
        val TRANSLATE_MODELS_WIFI_ONLY = booleanPreferencesKey("translate_models_wifi_only")
        val DEV_LOGS_ENABLED = booleanPreferencesKey("dev_logs_enabled")
        val ONE_HANDED_MODE = booleanPreferencesKey("one_handed_mode")
        val HOME_WIDGETS_ORDER = stringPreferencesKey("home_widgets_order")
        val HOME_NOTES_TEXT = stringPreferencesKey("home_notes_text")
        val MIGRATED_WEATHER_NEW_DELHI = booleanPreferencesKey("migrated_weather_new_delhi_v1")
        val MIGRATED_SEARCH_GOOGLE = booleanPreferencesKey("migrated_search_google_v1")
        val MIGRATED_PARALLEL_DOWNLOADS_1 = booleanPreferencesKey("migrated_parallel_downloads_1_v1")
        val MIGRATED_MOBILE_DEFAULT = booleanPreferencesKey("migrated_mobile_default_v1")
        val MIGRATED_ADBLOCK_DEFAULT_OFF = booleanPreferencesKey("migrated_adblock_default_off_v1")
        val PERFORMANCE_MODE = booleanPreferencesKey("performance_mode")
        val BLOCK_ADS_ENABLED = booleanPreferencesKey("block_ads_enabled")
        val BLOCK_TRACKERS_ENABLED = booleanPreferencesKey("block_trackers_enabled")
        val BLOCKER_LEVEL = stringPreferencesKey("blocker_level")
        val CUSTOM_BLOCK_HOSTS = stringPreferencesKey("custom_block_hosts")
        val CUSTOM_ALLOW_HOSTS = stringPreferencesKey("custom_allow_hosts")
        val TOTAL_BLOCKED_TRACKERS = longPreferencesKey("total_blocked_trackers")
        val STOCKS_API_KEY = stringPreferencesKey("stocks_api_key_enc")
        val INDIAN_STOCK_SYMBOLS = stringPreferencesKey("indian_stock_symbols")
        val US_STOCK_SYMBOLS = stringPreferencesKey("us_stock_symbols")
        val WORLD_CLOCK_ZONES = stringPreferencesKey("world_clock_zones")
        val DOWNLOAD_FOLDER_URI = stringPreferencesKey("download_folder_uri")
        val DOWNLOAD_FOLDER_LABEL = stringPreferencesKey("download_folder_label")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val NOTIFY_DOWNLOAD_PROGRESS = booleanPreferencesKey("notify_download_progress")
        val NOTIFY_DOWNLOAD_COMPLETE = booleanPreferencesKey("notify_download_complete")
        val NOTIFY_OTHER_ALERTS = booleanPreferencesKey("notify_other_alerts")
        val ADDRESS_BAR_POSITION = stringPreferencesKey("address_bar_position")
        val TOR_ENABLED = booleanPreferencesKey("tor_enabled")
        val TOR_AUTO_CONNECT = booleanPreferencesKey("tor_auto_connect")
        val TOR_BRIDGE_MODE = stringPreferencesKey("tor_bridge_mode")
        val TOR_CUSTOM_BRIDGES = stringPreferencesKey("tor_custom_bridges")
        val TOR_EXIT_COUNTRY = stringPreferencesKey("tor_exit_country")
    }

    private fun readSettings(p: Preferences): NovaSettings {
        val defaultToolbar = DEFAULT_TOOLBAR_BUTTONS.joinToString(",") { it.name }
        val defaultWidgets = DEFAULT_HOME_WIDGETS.joinToString(",") { it.name }
        val migratedParallel = p[Keys.MIGRATED_PARALLEL_DOWNLOADS_1] ?: false
        val savedParallel = p[Keys.MAX_PARALLEL_DOWNLOADS]
        val resolvedParallel = when {
            savedParallel == null -> 1
            !migratedParallel && savedParallel == 4 -> 1
            else -> savedParallel.coerceIn(1, 6)
        }
        val migratedSearch = p[Keys.MIGRATED_SEARCH_GOOGLE] ?: false
        val savedEngineName = p[Keys.SEARCH_ENGINE]
        val resolvedEngine = when {
            savedEngineName.isNullOrBlank() -> SearchEngine.GOOGLE
            !migratedSearch && savedEngineName == SearchEngine.DUCKDUCKGO.name -> SearchEngine.GOOGLE
            else -> runCatching { SearchEngine.valueOf(savedEngineName) }.getOrDefault(SearchEngine.GOOGLE)
        }

        val migratedWeather = p[Keys.MIGRATED_WEATHER_NEW_DELHI] ?: false
        val rawCity = p[Keys.WEATHER_CITY]
        val rawLat = p[Keys.WEATHER_LAT]
        val rawLon = p[Keys.WEATHER_LON]
        val isLegacySanFrancisco = (rawCity.isNullOrBlank() || rawCity.equals("San Francisco", ignoreCase = true)) &&
            (rawLat == null || rawLon == null || (abs(rawLat - 37.7749) < 0.01 && abs(rawLon - (-122.4194)) < 0.01))
        val resolvedCity: String
        val resolvedLat: Double
        val resolvedLon: Double
        if (rawCity.isNullOrBlank() || (!migratedWeather && isLegacySanFrancisco)) {
            resolvedCity = "New Delhi"
            resolvedLat = 28.6139
            resolvedLon = 77.2090
        } else {
            resolvedCity = rawCity
            resolvedLat = rawLat ?: 28.6139
            resolvedLon = rawLon ?: 77.2090
        }

        return NovaSettings(
            themeMode = runCatching { ThemeMode.valueOf(p[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name) }.getOrDefault(ThemeMode.SYSTEM),
            scheduledDarkEnabled = p[Keys.SCHEDULED_DARK] ?: false,
            scheduledDarkStartHour = p[Keys.DARK_START_HOUR] ?: 21,
            scheduledDarkStartMinute = p[Keys.DARK_START_MIN] ?: 0,
            scheduledDarkEndHour = p[Keys.DARK_END_HOUR] ?: 7,
            scheduledDarkEndMinute = p[Keys.DARK_END_MIN] ?: 0,
            forceDarkWebsites = p[Keys.FORCE_DARK_WEB] ?: false,
            blueLightFilterEnabled = p[Keys.BLUE_LIGHT_ENABLED] ?: false,
            blueLightIntensity = p[Keys.BLUE_LIGHT_INTENSITY] ?: 0.25f,
            searchEngine = resolvedEngine,
            globalUserAgentId = run {
                val migratedMobile = p[Keys.MIGRATED_MOBILE_DEFAULT] ?: false
                val savedUa = p[Keys.GLOBAL_UA_ID]
                when {
                    savedUa.isNullOrBlank() -> UserAgentPreset.ANDROID_DEFAULT.id
                    !migratedMobile && (savedUa == UserAgentPreset.DESKTOP_CHROME.id || savedUa == UserAgentPreset.DESKTOP_FIREFOX.id) ->
                        UserAgentPreset.ANDROID_DEFAULT.id
                    else -> savedUa
                }
            },
            adBlockEnabled = if (p[Keys.MIGRATED_ADBLOCK_DEFAULT_OFF] == true) {
                p[Keys.AD_BLOCK_ENABLED] ?: false
            } else {
                false
            },
            blockAdsEnabled = p[Keys.BLOCK_ADS_ENABLED] ?: true,
            blockTrackersEnabled = p[Keys.BLOCK_TRACKERS_ENABLED] ?: true,
            blockerLevel = runCatching { BlockerLevel.valueOf(p[Keys.BLOCKER_LEVEL] ?: BlockerLevel.BASIC.name) }.getOrDefault(BlockerLevel.BASIC),
            customBlockHosts = p[Keys.CUSTOM_BLOCK_HOSTS] ?: "",
            customAllowHosts = p[Keys.CUSTOM_ALLOW_HOSTS] ?: "",
            totalBlockedAds = p[Keys.TOTAL_BLOCKED_ADS] ?: 0L,
            totalBlockedTrackers = p[Keys.TOTAL_BLOCKED_TRACKERS] ?: 0L,
            dataSaverBlockImages = p[Keys.DATA_SAVER_IMAGES] ?: false,
            dataSaverStopAutoplay = p[Keys.DATA_SAVER_AUTOPLAY] ?: false,
            blockPopups = p[Keys.BLOCK_POPUPS] ?: true,
            blockThirdPartyCookies = p[Keys.BLOCK_3P_COOKIES] ?: true,
            javaScriptEnabled = p[Keys.JS_ENABLED] ?: true,
            appLockEnabled = p[Keys.APP_LOCK] ?: false,
            privateBookmarksLocked = p[Keys.PRIVATE_BOOKMARKS_LOCK] ?: true,
            homeWallpaperUri = p[Keys.HOME_WALLPAPER_URI] ?: "",
            weatherCity = resolvedCity,
            weatherLat = resolvedLat,
            weatherLon = resolvedLon,
            weatherEnabled = p[Keys.WEATHER_ENABLED] ?: true,
            rssEnabled = p[Keys.RSS_ENABLED] ?: true,
            dnsMode = runCatching { DnsMode.valueOf(p[Keys.DNS_MODE] ?: DnsMode.OFF.name) }.getOrDefault(DnsMode.OFF),
            customDohUrl = p[Keys.CUSTOM_DOH_URL] ?: "https://dns.quad9.net/dns-query",
            proxyProtocol = runCatching { ProxyProtocol.valueOf(p[Keys.PROXY_PROTOCOL] ?: ProxyProtocol.OFF.name) }.getOrDefault(ProxyProtocol.OFF),
            proxyHost = p[Keys.PROXY_HOST] ?: "",
            proxyPort = p[Keys.PROXY_PORT] ?: 8080,
            proxyUsername = p[Keys.PROXY_USER] ?: "",
            proxyPassword = decryptCached(p[Keys.PROXY_PASS] ?: ""),
            vpnConfigText = decryptCached(p[Keys.VPN_CONFIG] ?: ""),
            vpnEnabled = p[Keys.VPN_ENABLED] ?: false,
            userScriptsEnabled = p[Keys.USER_SCRIPTS_ENABLED] ?: true,
            appLanguage = runCatching { AppLanguage.valueOf(p[Keys.APP_LANGUAGE] ?: AppLanguage.ENGLISH.name) }.getOrDefault(AppLanguage.ENGLISH),
            cookieBannerHidingEnabled = p[Keys.COOKIE_BANNER_HIDING] ?: true,
            httpsOnlyMode = p[Keys.HTTPS_ONLY_MODE] ?: false,
            ramSaverEnabled = p[Keys.RAM_SAVER_ENABLED] ?: true,
            ramSaverTimeoutMinutes = (p[Keys.RAM_SAVER_TIMEOUT_MIN] ?: 10).coerceIn(1, 120),
            swipeBackForwardEnabled = p[Keys.SWIPE_BACK_FORWARD] ?: false,
            gestureLeftAction = runCatching { GestureShortcutAction.valueOf(p[Keys.GESTURE_LEFT_ACTION] ?: GestureShortcutAction.GO_BACK.name) }.getOrDefault(GestureShortcutAction.GO_BACK),
            gestureRightAction = runCatching { GestureShortcutAction.valueOf(p[Keys.GESTURE_RIGHT_ACTION] ?: GestureShortcutAction.GO_FORWARD.name) }.getOrDefault(GestureShortcutAction.GO_FORWARD),
            gestureLongPressAction = runCatching { GestureShortcutAction.valueOf(p[Keys.GESTURE_LONG_PRESS_ACTION] ?: GestureShortcutAction.OPEN_TABS.name) }.getOrDefault(GestureShortcutAction.OPEN_TABS),
            autoScrollSpeed = (p[Keys.AUTO_SCROLL_SPEED] ?: 1.5f).coerceIn(0.5f, 8.0f),
            downloadsWifiOnly = p[Keys.DOWNLOADS_WIFI_ONLY] ?: false,
            maxParallelDownloads = resolvedParallel,
            backgroundAudioEnabled = p[Keys.BACKGROUND_AUDIO_ENABLED] ?: true,
            defaultVideoSpeed = (p[Keys.DEFAULT_VIDEO_SPEED] ?: 1.0f).coerceIn(0.5f, 3.0f),
            customToolbarButtons = p[Keys.CUSTOM_TOOLBAR_BUTTONS] ?: defaultToolbar,
            vaultPinHash = p[Keys.VAULT_PIN_HASH] ?: "",
            vaultPinSalt = p[Keys.VAULT_PIN_SALT] ?: "",
            vaultUseBiometric = p[Keys.VAULT_USE_BIOMETRIC] ?: true,
            passwordManagerBiometric = p[Keys.PASSWORD_MANAGER_BIOMETRIC] ?: true,
            preferredTranslateTarget = p[Keys.PREFERRED_TRANSLATE_TARGET] ?: "hi",
            translateModelsWifiOnly = p[Keys.TRANSLATE_MODELS_WIFI_ONLY] ?: false,
            devLogsEnabled = p[Keys.DEV_LOGS_ENABLED] ?: false,
            oneHandedMode = p[Keys.ONE_HANDED_MODE] ?: false,
            homeWidgetsOrder = p[Keys.HOME_WIDGETS_ORDER] ?: defaultWidgets,
            homeNotesText = p[Keys.HOME_NOTES_TEXT] ?: "",
            stocksApiKey = decryptCached(p[Keys.STOCKS_API_KEY] ?: ""),
            indianStockSymbols = p[Keys.INDIAN_STOCK_SYMBOLS] ?: "RELIANCE.BSE,TCS.BSE,INFY.BSE",
            usStockSymbols = p[Keys.US_STOCK_SYMBOLS] ?: "AAPL,GOOGL,MSFT",
            worldClockZones = p[Keys.WORLD_CLOCK_ZONES] ?: "Asia/Kolkata,America/New_York,Europe/London,Asia/Tokyo",
            downloadFolderUri = p[Keys.DOWNLOAD_FOLDER_URI] ?: "",
            downloadFolderLabel = p[Keys.DOWNLOAD_FOLDER_LABEL] ?: "",
            notificationsEnabled = p[Keys.NOTIFICATIONS_ENABLED] ?: true,
            notifyDownloadProgress = p[Keys.NOTIFY_DOWNLOAD_PROGRESS] ?: true,
            notifyDownloadComplete = p[Keys.NOTIFY_DOWNLOAD_COMPLETE] ?: true,
            notifyOtherAlerts = p[Keys.NOTIFY_OTHER_ALERTS] ?: true,
            addressBarPosition = runCatching {
                AddressBarPosition.valueOf(p[Keys.ADDRESS_BAR_POSITION] ?: AddressBarPosition.TOP.name)
            }.getOrDefault(AddressBarPosition.TOP),
            torEnabled = p[Keys.TOR_ENABLED] ?: false,
            torAutoConnect = p[Keys.TOR_AUTO_CONNECT] ?: false,
            torBridgeMode = runCatching {
                TorBridgeMode.valueOf(p[Keys.TOR_BRIDGE_MODE] ?: TorBridgeMode.NONE.name)
            }.getOrDefault(TorBridgeMode.NONE),
            torCustomBridges = p[Keys.TOR_CUSTOM_BRIDGES] ?: "",
            torExitCountry = p[Keys.TOR_EXIT_COUNTRY] ?: "",
            performanceMode = p[Keys.PERFORMANCE_MODE] ?: false
        )
    }

    private val decryptedSecretCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    private fun decryptCached(stored: String): String {
        if (stored.isEmpty()) return ""
        decryptedSecretCache[stored]?.let { return it }
        val plain = CryptoHelper.decryptSecret(stored)
        if (decryptedSecretCache.size > 16) decryptedSecretCache.clear()
        decryptedSecretCache[stored] = plain
        return plain
    }

    val settingsFlow: Flow<NovaSettings> = context.novaDataStore.data.map { readSettings(it) }

    suspend fun migrateLegacyDefaultsIfNeeded() {
        context.novaDataStore.edit { p ->
            if (p[Keys.MIGRATED_SEARCH_GOOGLE] != true) {
                val savedEngine = p[Keys.SEARCH_ENGINE]
                if (savedEngine.isNullOrBlank() || savedEngine == SearchEngine.DUCKDUCKGO.name) {
                    p[Keys.SEARCH_ENGINE] = SearchEngine.GOOGLE.name
                }
                p[Keys.MIGRATED_SEARCH_GOOGLE] = true
            }
            if (p[Keys.MIGRATED_WEATHER_NEW_DELHI] != true) {
                val rawCity = p[Keys.WEATHER_CITY]
                val rawLat = p[Keys.WEATHER_LAT]
                val rawLon = p[Keys.WEATHER_LON]
                val isLegacySf = (rawCity.isNullOrBlank() || rawCity.equals("San Francisco", ignoreCase = true)) &&
                    (rawLat == null || rawLon == null || (abs(rawLat - 37.7749) < 0.01 && abs(rawLon - (-122.4194)) < 0.01))
                if (rawCity.isNullOrBlank() || isLegacySf) {
                    p[Keys.WEATHER_CITY] = "New Delhi"
                    p[Keys.WEATHER_LAT] = 28.6139
                    p[Keys.WEATHER_LON] = 77.2090
                }
                p[Keys.MIGRATED_WEATHER_NEW_DELHI] = true
            }
            if (p[Keys.MIGRATED_PARALLEL_DOWNLOADS_1] != true) {
                val savedParallel = p[Keys.MAX_PARALLEL_DOWNLOADS]
                if (savedParallel == null || savedParallel == 4) {
                    p[Keys.MAX_PARALLEL_DOWNLOADS] = 1
                }
                p[Keys.MIGRATED_PARALLEL_DOWNLOADS_1] = true
            }
            if (p[Keys.MIGRATED_MOBILE_DEFAULT] != true) {
                val savedUa = p[Keys.GLOBAL_UA_ID]
                if (savedUa.isNullOrBlank() ||
                    savedUa == UserAgentPreset.DESKTOP_CHROME.id ||
                    savedUa == UserAgentPreset.DESKTOP_FIREFOX.id
                ) {
                    p[Keys.GLOBAL_UA_ID] = UserAgentPreset.ANDROID_DEFAULT.id
                }
                p[Keys.MIGRATED_MOBILE_DEFAULT] = true
            }
            if (p[Keys.MIGRATED_ADBLOCK_DEFAULT_OFF] != true) {
                p[Keys.AD_BLOCK_ENABLED] = false
                p[Keys.MIGRATED_ADBLOCK_DEFAULT_OFF] = true
            }
            // Purge legacy removed train status data and widget entry.
            p.remove(stringPreferencesKey("train_api_key_enc"))
            p.remove(stringPreferencesKey("train_number_input"))
            val savedWidgets = p[Keys.HOME_WIDGETS_ORDER]
            if (!savedWidgets.isNullOrBlank() && savedWidgets.contains("TRAIN_STATUS_INDIA")) {
                val cleaned = savedWidgets.split(",")
                    .map { it.trim() }
                    .filter { it.isNotEmpty() && it != "TRAIN_STATUS_INDIA" }
                p[Keys.HOME_WIDGETS_ORDER] = if (cleaned.isEmpty()) "NONE" else cleaned.joinToString(",")
            }
        }
    }

    suspend fun update(transform: (NovaSettings) -> NovaSettings) {
        context.novaDataStore.edit { p ->
            val current = readSettings(p)
            val next = transform(current)
            if (next.searchEngine != current.searchEngine || p[Keys.SEARCH_ENGINE] == null) {
                p[Keys.MIGRATED_SEARCH_GOOGLE] = true
            }
            if (next.weatherCity != current.weatherCity ||
                next.weatherLat != current.weatherLat ||
                next.weatherLon != current.weatherLon ||
                p[Keys.WEATHER_CITY] == null
            ) {
                p[Keys.MIGRATED_WEATHER_NEW_DELHI] = true
            }
            if (next.maxParallelDownloads != current.maxParallelDownloads || p[Keys.MAX_PARALLEL_DOWNLOADS] == null) {
                p[Keys.MIGRATED_PARALLEL_DOWNLOADS_1] = true
            }
            p[Keys.THEME_MODE] = next.themeMode.name
            p[Keys.SCHEDULED_DARK] = next.scheduledDarkEnabled
            p[Keys.DARK_START_HOUR] = next.scheduledDarkStartHour
            p[Keys.DARK_START_MIN] = next.scheduledDarkStartMinute
            p[Keys.DARK_END_HOUR] = next.scheduledDarkEndHour
            p[Keys.DARK_END_MIN] = next.scheduledDarkEndMinute
            p[Keys.FORCE_DARK_WEB] = next.forceDarkWebsites
            p[Keys.BLUE_LIGHT_ENABLED] = next.blueLightFilterEnabled
            p[Keys.BLUE_LIGHT_INTENSITY] = next.blueLightIntensity
            p[Keys.SEARCH_ENGINE] = next.searchEngine.name
            p[Keys.GLOBAL_UA_ID] = next.globalUserAgentId
            if (next.adBlockEnabled != current.adBlockEnabled || p[Keys.MIGRATED_ADBLOCK_DEFAULT_OFF] != true) {
                p[Keys.MIGRATED_ADBLOCK_DEFAULT_OFF] = true
            }
            p[Keys.AD_BLOCK_ENABLED] = next.adBlockEnabled
            p[Keys.BLOCK_ADS_ENABLED] = next.blockAdsEnabled
            p[Keys.BLOCK_TRACKERS_ENABLED] = next.blockTrackersEnabled
            p[Keys.BLOCKER_LEVEL] = next.blockerLevel.name
            p[Keys.CUSTOM_BLOCK_HOSTS] = next.customBlockHosts
            p[Keys.CUSTOM_ALLOW_HOSTS] = next.customAllowHosts
            p[Keys.TOTAL_BLOCKED_ADS] = next.totalBlockedAds
            p[Keys.TOTAL_BLOCKED_TRACKERS] = next.totalBlockedTrackers
            p[Keys.DATA_SAVER_IMAGES] = next.dataSaverBlockImages
            p[Keys.DATA_SAVER_AUTOPLAY] = next.dataSaverStopAutoplay
            p[Keys.BLOCK_POPUPS] = next.blockPopups
            p[Keys.BLOCK_3P_COOKIES] = next.blockThirdPartyCookies
            p[Keys.JS_ENABLED] = next.javaScriptEnabled
            p[Keys.APP_LOCK] = next.appLockEnabled
            p[Keys.PRIVATE_BOOKMARKS_LOCK] = next.privateBookmarksLocked
            p[Keys.HOME_WALLPAPER_URI] = next.homeWallpaperUri
            p[Keys.WEATHER_CITY] = next.weatherCity
            p[Keys.WEATHER_LAT] = next.weatherLat
            p[Keys.WEATHER_LON] = next.weatherLon
            p[Keys.WEATHER_ENABLED] = next.weatherEnabled
            p[Keys.RSS_ENABLED] = next.rssEnabled
            p[Keys.DNS_MODE] = next.dnsMode.name
            p[Keys.CUSTOM_DOH_URL] = next.customDohUrl
            p[Keys.PROXY_PROTOCOL] = next.proxyProtocol.name
            p[Keys.PROXY_HOST] = next.proxyHost
            p[Keys.PROXY_PORT] = next.proxyPort
            p[Keys.PROXY_USER] = next.proxyUsername
            p[Keys.PROXY_PASS] = CryptoHelper.encryptSecret(next.proxyPassword)
            p[Keys.VPN_CONFIG] = CryptoHelper.encryptSecret(next.vpnConfigText)
            p[Keys.VPN_ENABLED] = next.vpnEnabled
            p[Keys.USER_SCRIPTS_ENABLED] = next.userScriptsEnabled
            p[Keys.APP_LANGUAGE] = next.appLanguage.name
            p[Keys.COOKIE_BANNER_HIDING] = next.cookieBannerHidingEnabled
            p[Keys.HTTPS_ONLY_MODE] = next.httpsOnlyMode
            p[Keys.RAM_SAVER_ENABLED] = next.ramSaverEnabled
            p[Keys.RAM_SAVER_TIMEOUT_MIN] = next.ramSaverTimeoutMinutes.coerceIn(1, 120)
            p[Keys.SWIPE_BACK_FORWARD] = next.swipeBackForwardEnabled
            p[Keys.GESTURE_LEFT_ACTION] = next.gestureLeftAction.name
            p[Keys.GESTURE_RIGHT_ACTION] = next.gestureRightAction.name
            p[Keys.GESTURE_LONG_PRESS_ACTION] = next.gestureLongPressAction.name
            p[Keys.AUTO_SCROLL_SPEED] = next.autoScrollSpeed.coerceIn(0.5f, 8.0f)
            p[Keys.DOWNLOADS_WIFI_ONLY] = next.downloadsWifiOnly
            p[Keys.MAX_PARALLEL_DOWNLOADS] = next.maxParallelDownloads.coerceIn(1, 6)
            p[Keys.BACKGROUND_AUDIO_ENABLED] = next.backgroundAudioEnabled
            p[Keys.DEFAULT_VIDEO_SPEED] = next.defaultVideoSpeed.coerceIn(0.5f, 3.0f)
            p[Keys.CUSTOM_TOOLBAR_BUTTONS] = next.customToolbarButtons
            p[Keys.VAULT_PIN_HASH] = next.vaultPinHash
            p[Keys.VAULT_PIN_SALT] = next.vaultPinSalt
            p[Keys.VAULT_USE_BIOMETRIC] = next.vaultUseBiometric
            p[Keys.PASSWORD_MANAGER_BIOMETRIC] = next.passwordManagerBiometric
            p[Keys.PREFERRED_TRANSLATE_TARGET] = next.preferredTranslateTarget
            p[Keys.TRANSLATE_MODELS_WIFI_ONLY] = next.translateModelsWifiOnly
            p[Keys.DEV_LOGS_ENABLED] = next.devLogsEnabled
            p[Keys.ONE_HANDED_MODE] = next.oneHandedMode
            p[Keys.HOME_WIDGETS_ORDER] = next.homeWidgetsOrder
            p[Keys.HOME_NOTES_TEXT] = next.homeNotesText
            p[Keys.STOCKS_API_KEY] = CryptoHelper.encryptSecret(next.stocksApiKey)
            p[Keys.INDIAN_STOCK_SYMBOLS] = next.indianStockSymbols
            p[Keys.US_STOCK_SYMBOLS] = next.usStockSymbols
            p[Keys.WORLD_CLOCK_ZONES] = next.worldClockZones
            p[Keys.DOWNLOAD_FOLDER_URI] = next.downloadFolderUri
            p[Keys.DOWNLOAD_FOLDER_LABEL] = next.downloadFolderLabel
            p[Keys.NOTIFICATIONS_ENABLED] = next.notificationsEnabled
            p[Keys.NOTIFY_DOWNLOAD_PROGRESS] = next.notifyDownloadProgress
            p[Keys.NOTIFY_DOWNLOAD_COMPLETE] = next.notifyDownloadComplete
            p[Keys.NOTIFY_OTHER_ALERTS] = next.notifyOtherAlerts
            p[Keys.ADDRESS_BAR_POSITION] = next.addressBarPosition.name
            p[Keys.TOR_ENABLED] = next.torEnabled
            p[Keys.TOR_AUTO_CONNECT] = next.torAutoConnect
            p[Keys.TOR_BRIDGE_MODE] = next.torBridgeMode.name
            p[Keys.TOR_CUSTOM_BRIDGES] = next.torCustomBridges
            p[Keys.TOR_EXIT_COUNTRY] = next.torExitCountry.trim().lowercase().take(2)
            p[Keys.PERFORMANCE_MODE] = next.performanceMode
        }
    }

    suspend fun incrementBlockedAds(delta: Long = 1L) {
        context.novaDataStore.edit { p ->
            val current = p[Keys.TOTAL_BLOCKED_ADS] ?: 0L
            p[Keys.TOTAL_BLOCKED_ADS] = current + delta
        }
    }

    suspend fun incrementBlockedTrackers(delta: Long = 1L) {
        context.novaDataStore.edit { p ->
            val current = p[Keys.TOTAL_BLOCKED_TRACKERS] ?: 0L
            p[Keys.TOTAL_BLOCKED_TRACKERS] = current + delta
        }
    }
}
