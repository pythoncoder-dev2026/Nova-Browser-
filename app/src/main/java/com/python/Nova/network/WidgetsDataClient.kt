package com.python.Nova.network

import com.python.Nova.model.FlightInfo
import com.python.Nova.model.FlightRadarState
import com.python.Nova.model.StockQuote
import com.python.Nova.model.StocksState
import com.python.Nova.model.TrainStatusState
import com.python.Nova.model.WorldClockEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Real data fetcher for Home Screen widgets.
 * - World Clock uses exact device ZoneId conversions (no network required).
 * - India Flight Radar uses OpenSky Network anonymous live bounding box over India.
 * - India/US Stocks use Alpha Vantage GLOBAL_QUOTE with the user's own API key.
 * - India Train Status uses RapidAPI liveTrainStatus with the user's own API key.
 * NEVER returns fake or sample data; when keys are missing or APIs fail, returns clear errors
 * so UI can show official links (NSE/BSE/Yahoo Finance, Flightradar24, NTES/IRCTC).
 */
object WidgetsDataClient {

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

    suspend fun fetchIndiaFlightRadar(): FlightRadarState = withContext(Dispatchers.IO) {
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
            FlightRadarState(
                isLoading = false,
                activeCount = total,
                flights = parsed,
                error = null,
                updatedAt = System.currentTimeMillis()
            )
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
        defaultCurrency: String
    ): StocksState = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext StocksState(
                isLoading = false,
                needsApiKey = true,
                error = "Add your free Alpha Vantage API key in Settings to load live quotes."
            )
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
        StocksState(
            isLoading = false,
            quotes = quotes,
            error = if (quotes.isEmpty()) (lastErr ?: "No live quotes available") else null,
            needsApiKey = false,
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun fetchIndiaTrainStatus(
        apiKey: String,
        trainNoRaw: String
    ): TrainStatusState = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        val trainNo = trainNoRaw.trim().filter { it.isDigit() }
        if (cleanKey.isEmpty()) {
            return@withContext TrainStatusState(
                isLoading = false,
                trainNo = trainNo,
                needsApiKey = true,
                error = "No free unauthenticated Indian Railways live API exists. Enter your RapidAPI key in Settings or open official NTES."
            )
        }
        if (trainNo.length < 4) {
            return@withContext TrainStatusState(
                isLoading = false,
                trainNo = trainNo,
                error = "Enter a valid 5-digit Indian train number in Settings."
            )
        }
        val url = "https://irctc1.p.rapidapi.com/api/v1/liveTrainStatus?trainNo=$trainNo&startDay=1"
        val res = httpGet(
            url,
            headers = mapOf(
                "X-RapidAPI-Key" to cleanKey,
                "X-RapidAPI-Host" to "irctc1.p.rapidapi.com"
            )
        )
        if (res.isFailure) {
            return@withContext TrainStatusState(
                isLoading = false,
                trainNo = trainNo,
                error = res.exceptionOrNull()?.message ?: "Unable to fetch live train status"
            )
        }
        val raw = res.getOrNull().orEmpty()
        runCatching {
            val root = JSONObject(raw)
            val ok = root.optBoolean("status", false)
            if (!ok) {
                val msg = root.optString("message", "Train status unavailable")
                return@runCatching TrainStatusState(
                    isLoading = false,
                    trainNo = trainNo,
                    error = msg
                )
            }
            val data = root.optJSONObject("data") ?: JSONObject()
            TrainStatusState(
                isLoading = false,
                trainNo = trainNo,
                trainName = data.optString("train_name", "Train $trainNo"),
                statusSummary = data.optString("status_as_of", data.optString("new_message", "")),
                currentStation = data.optString("current_station_name", ""),
                delayText = data.optInt("delay", 0).let { mins ->
                    if (mins <= 0) "On time" else "Delayed ${mins}m"
                },
                error = null
            )
        }.getOrElse {
            TrainStatusState(
                isLoading = false,
                trainNo = trainNo,
                error = "Could not parse train status response"
            )
        }
    }

    private fun httpGet(
        urlString: String,
        headers: Map<String, String> = emptyMap()
    ): Result<String> = runCatching {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            connectTimeout = 9000
            readTimeout = 9000
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "NovaBrowser/1.0")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            val code = conn.responseCode
            if (code == 429) error("Rate limit reached — try again shortly")
            if (code !in 200..299) error("HTTP $code")
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
