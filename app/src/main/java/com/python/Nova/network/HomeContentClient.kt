package com.python.Nova.network

import android.util.Xml
import com.python.Nova.data.db.RssFeedEntity
import com.python.Nova.model.RssArticle
import com.python.Nova.model.SearchEngine
import com.python.Nova.model.WeatherState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object HomeContentClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun fetchWeather(city: String, lat: Double, lon: Double): WeatherState = withContext(Dispatchers.IO) {
        val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m&timezone=auto"
        runCatching {
            val req = Request.Builder().url(url).get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IllegalStateException("Weather HTTP ${resp.code}")
                val body = resp.body?.string() ?: throw IllegalStateException("Empty weather body")
                val current = JSONObject(body).getJSONObject("current")
                val code = current.optInt("weather_code", 0)
                WeatherState(
                    isLoading = false,
                    city = city,
                    temperatureC = current.optDouble("temperature_2m"),
                    weatherCode = code,
                    windKmh = current.optDouble("wind_speed_10m"),
                    humidity = current.optInt("relative_humidity_2m"),
                    conditionLabel = wmoCodeToLabel(code),
                    error = null
                )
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

    suspend fun fetchRssFeeds(feeds: List<RssFeedEntity>): List<RssArticle> = withContext(Dispatchers.IO) {
        val articles = mutableListOf<RssArticle>()
        feeds.filter { it.enabled && it.url.startsWith("https://") }.forEach { feed ->
            runCatching {
                val req = Request.Builder()
                    .url(feed.url)
                    .header("User-Agent", "NovaBrowser/1.0 RSS")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val xml = resp.body?.string().orEmpty()
                    articles.addAll(parseFeedXml(xml, feed.name).take(6))
                }
            }
        }
        articles.take(24)
    }

    private fun parseFeedXml(xml: String, sourceName: String): List<RssArticle> {
        val items = mutableListOf<RssArticle>()
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(StringReader(xml))

        var event = parser.eventType
        var inItem = false
        var tag = ""
        var title = ""
        var link = ""
        var pubDate = ""
        var summary = ""

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    tag = parser.name.lowercase()
                    if (tag == "item" || tag == "entry") {
                        inItem = true
                        title = ""
                        link = ""
                        pubDate = ""
                        summary = ""
                    } else if (inItem && tag == "link") {
                        val href = parser.getAttributeValue(null, "href")
                        if (!href.isNullOrBlank()) link = href
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inItem) {
                        val txt = parser.text.orEmpty()
                        when (tag) {
                            "title" -> title += txt
                            "link" -> if (link.isBlank()) link += txt
                            "pubdate", "updated", "published" -> pubDate += txt
                            "description", "summary" -> summary += txt
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val endTag = parser.name.lowercase()
                    if (endTag == "item" || endTag == "entry") {
                        val cleanLink = link.trim()
                        val cleanTitle = stripHtml(title).trim()
                        if (cleanTitle.isNotBlank() && (cleanLink.startsWith("https://") || cleanLink.startsWith("http://"))) {
                            items.add(
                                RssArticle(
                                    title = cleanTitle,
                                    link = cleanLink,
                                    source = sourceName,
                                    published = pubDate.trim().take(16),
                                    summary = stripHtml(summary).trim().take(140)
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
        return items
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
        raw.replace(Regex("<[^>]*>"), " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace(Regex("\\s+"), " ")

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
