package com.python.Nova.network

import com.python.Nova.model.FlightInfo
import com.python.Nova.model.FlightRadarState
import com.python.Nova.model.IssPoint
import com.python.Nova.model.IssRadarState
import com.python.Nova.model.StockQuote
import com.python.Nova.model.StocksState
import com.python.Nova.model.WorldClockEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Real data fetcher for Home Screen widgets.
 * - World Clock uses exact device ZoneId conversions (no network required).
 * - India Flight Radar uses OpenSky Network anonymous live bounding box over India.
 * - ISS Radar uses WhereTheISS.at live satellite 25544 API (no API key).
 * - India/US Stocks use Alpha Vantage GLOBAL_QUOTE with the user's own API key.
 * All requests follow Nova DNS, proxy, VPN, and Tor settings via LocalProxyServer.
 * NEVER returns fake or sample data; when keys are missing or APIs fail, returns clear errors.
 */
object WidgetsDataClient {

    private const val ISS_SAT_ENDPOINT = "https://api.wheretheiss.at/v1/satellites/25544"
    private const val ISS_POSITIONS_ENDPOINT = "https://api.wheretheiss.at/v1/satellites/25544/positions"

    private val issClient: OkHttpClient = OkHttpClient.Builder()
        .proxySelector(LocalProxyServer.okHttpProxySelector)
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
    private val dateFmt = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault())

    fun buildWorldClocks(zonesRaw: String): List<WorldClockEntry> {
        val tokens = zonesRaw.split(",", "\n", ";")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .ifEmpty { listOf("Asia/Kolkata", "America/New_York", "Europe/London", "Asia/Tokyo") }
        return tokens.mapNotNull { id ->
            runCatching {
                val zone = ZoneId.of(id)
                val now = ZonedDateTime.now(zone)
                val city = id.substringAfterLast('/').replace('_', ' ')
                val offset = now.offset.id.let { if (it == "Z") "UTC" else "UTC$it" }
                WorldClockEntry(
                    zoneId = id,
                    cityLabel = city,
                    timeText = now.format(timeFmt),
                    dateText = now.format(dateFmt),
                    offsetLabel = offset
                )
            }.getOrNull()
        }
    }

    private const val FLIGHT_CACHE_TTL_MS = 30_000L
    private const val STOCK_CACHE_TTL_MS = 60_000L

    @Volatile private var flightCache: FlightRadarState? = null
    @Volatile private var flightCacheAtMs: Long = 0L
    private val stockCache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, StocksState>>()

    suspend fun fetchIndiaFlightRadar(forceRefresh: Boolean = false): FlightRadarState = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val cached = flightCache
        if (!forceRefresh && cached != null && cached.error == null && (now - flightCacheAtMs) < FLIGHT_CACHE_TTL_MS) {
            return@withContext cached
        }
        val endpoint = "https://opensky-network.org/api/states/all?lamin=6.0&lomin=68.0&lamax=37.5&lomax=97.5"
        val res = httpGet(endpoint)
        if (res.isFailure) {
            return@withContext FlightRadarState(
                isLoading = false,
                error = res.exceptionOrNull()?.message ?: "Unable to reach OpenSky Network"
            )
        }
        val body = res.getOrNull().orEmpty()
        runCatching {
            val root = JSONObject(body)
            val states = root.optJSONArray("states")
            if (states == null) {
                return@runCatching FlightRadarState(
                    isLoading = false,
                    activeCount = 0,
                    flights = emptyList(),
                    error = "No live flight data returned right now",
                    updatedAt = System.currentTimeMillis()
                )
            }
            val parsed = mutableListOf<FlightInfo>()
            val total = states.length()
            for (i in 0 until total) {
                val arr = states.optJSONArray(i) ?: continue
                val callsign = arr.optString(1, "").trim()
                val origin = arr.optString(2, "Unknown").trim().ifBlank { "Unknown" }
                val onGround = arr.optBoolean(8, false)
                val velocityMs = if (arr.isNull(9)) null else arr.optDouble(9)
                val baroAlt = if (arr.isNull(7)) null else arr.optDouble(7)
                if (callsign.isNotBlank() && !onGround && parsed.size < 6) {
                    parsed.add(
                        FlightInfo(
                            callsign = callsign,
                            originCountry = origin,
                            altitudeMeters = baroAlt?.roundToInt(),
                            speedKmh = velocityMs?.let { (it * 3.6).roundToInt() },
                            onGround = onGround
                        )
                    )
                }
            }
            val state = FlightRadarState(
                isLoading = false,
                activeCount = total,
                flights = parsed,
                error = null,
                updatedAt = System.currentTimeMillis()
            )
            flightCache = state
            flightCacheAtMs = System.currentTimeMillis()
            state
        }.getOrElse {
            FlightRadarState(
                isLoading = false,
                error = "Could not parse live OpenSky response"
            )
        }
    }

    suspend fun fetchStocksAlphaVantage(
        apiKey: String,
        symbolsRaw: String,
        defaultCurrency: String,
        forceRefresh: Boolean = false
    ): StocksState = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext StocksState(
                isLoading = false,
                needsApiKey = true,
                error = "Add your free Alpha Vantage API key in Settings to load live quotes."
            )
        }
        val cacheKey = "${symbolsRaw.trim().uppercase()}|$defaultCurrency"
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            stockCache[cacheKey]?.let { (ts, cached) ->
                if (cached.quotes.isNotEmpty() && (now - ts) < STOCK_CACHE_TTL_MS) {
                    return@withContext cached
                }
            }
        }
        val symbols = symbolsRaw.split(",", "\n", ";")
            .map { it.trim().uppercase() }
            .filter { it.isNotEmpty() }
            .take(5)
        if (symbols.isEmpty()) {
            return@withContext StocksState(
                isLoading = false,
                error = "No stock symbols configured in Settings."
            )
        }

        val quotes = mutableListOf<StockQuote>()
        var lastErr: String? = null
        for (sym in symbols) {
            val encodedSym = URLEncoder.encode(sym, "UTF-8")
            val encodedKey = URLEncoder.encode(cleanKey, "UTF-8")
            val url = "https://www.alphavantage.co/query?function=GLOBAL_QUOTE&symbol=$encodedSym&apikey=$encodedKey"
            val res = httpGet(url)
            if (res.isFailure) {
                lastErr = res.exceptionOrNull()?.message ?: "Network error"
                continue
            }
            val raw = res.getOrNull().orEmpty()
            runCatching {
                val root = JSONObject(raw)
                val note = root.optString("Note", "")
                val info = root.optString("Information", "")
                if (note.isNotBlank() || info.isNotBlank()) {
                    lastErr = note.ifBlank { info }
                    return@runCatching
                }
                val q = root.optJSONObject("Global Quote")
                if (q == null || q.length() == 0) {
                    lastErr = "No quote returned for $sym"
                    return@runCatching
                }
                val price = q.optString("05. price", "").toDoubleOrNull() ?: return@runCatching
                val change = q.optString("09. change", "0").toDoubleOrNull() ?: 0.0
                val pct = q.optString("10. change percent", "0%").trim()
                val currency = if (sym.endsWith(".BSE") || sym.endsWith(".NS")) "₹" else defaultCurrency
                quotes.add(
                    StockQuote(
                        symbol = sym,
                        priceText = String.format(Locale.US, "%.2f", price),
                        changeText = String.format(Locale.US, "%+.2f", change),
                        changePercent = pct,
                        isPositive = change >= 0.0,
                        currency = currency
                    )
                )
            }.onFailure {
                lastErr = "Invalid quote response"
            }
        }
        val state = StocksState(
            isLoading = false,
            quotes = quotes,
            error = if (quotes.isEmpty()) (lastErr ?: "No live quotes available") else null,
            needsApiKey = false,
            updatedAt = System.currentTimeMillis()
        )
        if (quotes.isNotEmpty()) {
            stockCache[cacheKey] = System.currentTimeMillis() to state
        }
        state
    }

    suspend fun fetchIssPosition(): Result<IssRadarState> = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("$ISS_SAT_ENDPOINT?units=kilometers")
                .header("Accept", "application/json")
                .header("User-Agent", "NovaBrowser/1.0 (ISS Radar)")
                .get()
                .build()
            issClient.newCall(req).execute().use { resp ->
                if (resp.code == 429) {
                    return@withContext Result.failure(IllegalStateException("ISS API rate limit reached. Waiting before retrying."))
                }
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("ISS service returned HTTP ${resp.code}"))
                }
                val body = resp.body?.string()
                    ?: return@withContext Result.failure(IllegalStateException("Empty response from ISS service"))
                val json = JSONObject(body)
                val lat = json.optDouble("latitude", Double.NaN)
                val lon = json.optDouble("longitude", Double.NaN)
                val alt = json.optDouble("altitude", Double.NaN)
                val vel = json.optDouble("velocity", Double.NaN)
                val footprint = json.optDouble("footprint", Double.NaN)
                if (lat.isNaN() || lon.isNaN() || alt.isNaN() || vel.isNaN()) {
                    return@withContext Result.failure(IllegalStateException("Incomplete ISS telemetry received"))
                }
                val visibility = json.optString("visibility", "").trim().lowercase(Locale.ROOT)
                val tsSec = json.optLong("timestamp", System.currentTimeMillis() / 1000L)
                Result.success(
                    IssRadarState(
                        isLoading = false,
                        hasData = true,
                        latitude = lat,
                        longitude = lon,
                        altitudeKm = alt,
                        velocityKmh = vel,
                        visibility = visibility,
                        footprintKm = if (footprint.isNaN()) 0.0 else footprint.coerceAtLeast(0.0),
                        timestampSec = tsSec,
                        updatedAtMillis = System.currentTimeMillis(),
                        error = null,
                        isOffline = false
                    )
                )
            }
        } catch (uhe: UnknownHostException) {
            Result.failure(
                IllegalStateException(
                    if (LocalProxyServer.isTorActive()) "Cannot reach ISS API through Tor. Check Tor connection."
                    else "Offline or DNS lookup failed for ISS service.",
                    uhe
                )
            )
        } catch (ste: SocketTimeoutException) {
            Result.failure(IllegalStateException("Connection timed out reaching ISS service.", ste))
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    /**
     * Fetches real historical or predicted ISS ground-track points using WhereTheISS.at batch endpoint.
     * Supports up to 10 timestamps per call (API limit). Returns empty list on failure — never fake points.
     */
    suspend fun fetchIssTrackPositions(timestampsSec: List<Long>): List<IssPoint> = withContext(Dispatchers.IO) {
        val batch = timestampsSec.distinct().take(10)
        if (batch.isEmpty()) return@withContext emptyList()
        val param = batch.joinToString(",")
        runCatching {
            val req = Request.Builder()
                .url("$ISS_POSITIONS_ENDPOINT?timestamps=$param&units=kilometers")
                .header("Accept", "application/json")
                .header("User-Agent", "NovaBrowser/1.0 (ISS Radar)")
                .get()
                .build()
            issClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val body = resp.body?.string() ?: return@use emptyList()
                val arr = JSONArray(body)
                val out = mutableListOf<IssPoint>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val lat = obj.optDouble("latitude", Double.NaN)
                    val lon = obj.optDouble("longitude", Double.NaN)
                    val ts = obj.optLong("timestamp", 0L)
                    if (!lat.isNaN() && !lon.isNaN()) {
                        out.add(IssPoint(latitude = lat, longitude = lon, timestampSec = ts))
                    }
                }
                out.sortedBy { it.timestampSec }
            }
        }.getOrDefault(emptyList())
    }

    /** Great-circle surface distance in kilometers between two coordinates using the Haversine formula. */
    fun haversineDistanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
        return r * c
    }

    private fun httpGet(
        urlString: String,
        headers: Map<String, String> = emptyMap()
    ): Result<String> = runCatching {
        val builder = Request.Builder()
            .url(urlString)
            .header("Accept", "application/json")
            .header("User-Agent", "NovaBrowser/1.0")
            .get()
        headers.forEach { (k, v) -> builder.header(k, v) }
        issClient.newCall(builder.build()).execute().use { resp ->
            if (resp.code == 429) error("Rate limit reached — try again shortly")
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            resp.body?.string().orEmpty()
        }
    }
}
