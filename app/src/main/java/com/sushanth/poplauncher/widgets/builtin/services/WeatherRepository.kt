package com.sushanth.poplauncher.widgets.builtin.services

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.roundToInt

data class WeatherData(
    val temperatureC: Double,
    val code: Int,
    val isDay: Boolean,
    val highC: Double?,
    val lowC: Double?,
    val fetchedAt: Long,
    val feelsLikeC: Double? = null,
    val humidity: Int? = null,
    val windKmh: Double? = null,
    /** Today's highest chance of rain, 0-100. */
    val rainChance: Int? = null,
    val uvMax: Double? = null,
    /** Local times like "06:58". */
    val sunrise: String? = null,
    val sunset: String? = null,
    /** From the current hour onwards, up to 24 hours. */
    val hourly: List<HourForecast> = emptyList(),
    /** Today first, up to 7 days. */
    val daily: List<DayForecast> = emptyList()
) {
    val condition: String get() = WeatherRepository.describe(code)
}

/** One hour of forecast. [hour] is 0-23 in local time. */
data class HourForecast(val hour: Int, val tempC: Double, val code: Int, val rainChance: Int?)

/** One day of forecast. [date] is "2026-10-31". */
data class DayForecast(val date: String, val highC: Double, val lowC: Double, val code: Int, val rainChance: Int?)

data class WeatherCity(val name: String, val region: String, val lat: Double, val lon: Double)

/**
 * Forecasts from Open-Meteo (free, no API key). Only a rounded latitude/longitude or a city
 * search term is sent. Results are cached for 30 minutes.
 */
object WeatherRepository {
    private const val CACHE_MS = 30 * 60_000L
    private const val PREFS = "builtin_weather"

    /** Rounds to 2 decimals (~1 km) so precise location never leaves the phone. */
    private fun round2(v: Double) = (v * 100).roundToInt() / 100.0

    suspend fun forecast(context: Context, lat: Double, lon: Double, forceRefresh: Boolean = false): WeatherData? =
        withContext(Dispatchers.IO) {
            val rLat = round2(lat)
            val rLon = round2(lon)
            // v2: full forecast (older cache entries only had current conditions).
            val key = "v2:$rLat,$rLon"
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val cached = prefs.getString(key, null)?.let(::parse)
            if (!forceRefresh && cached != null && System.currentTimeMillis() - cached.fetchedAt < CACHE_MS) {
                return@withContext cached
            }
            val url = String.format(
                Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f" +
                    "&current=temperature_2m,apparent_temperature,relative_humidity_2m,wind_speed_10m,weather_code,is_day" +
                    "&hourly=temperature_2m,weather_code,precipitation_probability" +
                    "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max,precipitation_probability_max" +
                    "&timezone=auto&forecast_days=7",
                rLat, rLon
            )
            val now = System.currentTimeMillis()
            val body = httpGet(url)
            val fresh = body?.let { parseForecast(it, now) }
            if (fresh != null) prefs.edit { putString(key, serialize(body, now)) }
            fresh ?: cached
        }

    suspend fun searchCity(query: String): List<WeatherCity> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.length < 2) return@withContext emptyList()
        val url = "https://geocoding-api.open-meteo.com/v1/search?count=6&language=en&format=json&name=" +
            URLEncoder.encode(q, "UTF-8")
        val body = httpGet(url) ?: return@withContext emptyList()
        runCatching {
            val results = JSONObject(body).optJSONArray("results") ?: return@runCatching emptyList()
            (0 until results.length()).map { i ->
                val o = results.getJSONObject(i)
                WeatherCity(
                    name = o.optString("name"),
                    region = listOf(o.optString("admin1"), o.optString("country")).filter { it.isNotBlank() }.joinToString(", "),
                    lat = o.getDouble("latitude"),
                    lon = o.getDouble("longitude")
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun httpGet(url: String): String? = runCatching {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        conn.setRequestProperty("Accept", "application/json")
        try {
            if (conn.responseCode !in 200..299) null else conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    /** Parses an Open-Meteo forecast response. Pure, so it can be unit-tested. */
    fun parseForecast(body: String, fetchedAt: Long): WeatherData? = runCatching {
        val json = JSONObject(body)
        val current = json.getJSONObject("current")
        val daily = json.optJSONObject("daily")
        val hourly = json.optJSONObject("hourly")
        fun JSONObject.doubleAt(name: String, i: Int): Double? =
            optJSONArray(name)?.optDouble(i)?.takeIf { !it.isNaN() }
        fun JSONObject.intAt(name: String, i: Int): Int? =
            optJSONArray(name)?.let { a -> if (i < a.length() && !a.isNull(i)) a.optInt(i) else null }
        fun timeOf(iso: String?) = iso?.substringAfter('T', "")?.take(5)?.takeIf { it.length == 5 }

        // Hourly data starts at midnight; keep the current hour onwards.
        val nowHourPrefix = current.optString("time").take(13) // "2026-10-31T10"
        val hours = mutableListOf<HourForecast>()
        hourly?.optJSONArray("time")?.let { times ->
            var started = false
            for (i in 0 until times.length()) {
                val t = times.optString(i)
                if (!started && t.take(13) >= nowHourPrefix) started = true
                if (!started) continue
                val temp = hourly.doubleAt("temperature_2m", i) ?: continue
                hours += HourForecast(
                    hour = t.substringAfter('T').take(2).toIntOrNull() ?: 0,
                    tempC = temp,
                    code = hourly.intAt("weather_code", i) ?: 0,
                    rainChance = hourly.intAt("precipitation_probability", i)
                )
                if (hours.size >= 24) break
            }
        }
        val days = mutableListOf<DayForecast>()
        daily?.optJSONArray("time")?.let { dates ->
            for (i in 0 until dates.length()) {
                days += DayForecast(
                    date = dates.optString(i),
                    highC = daily.doubleAt("temperature_2m_max", i) ?: continue,
                    lowC = daily.doubleAt("temperature_2m_min", i) ?: continue,
                    code = daily.intAt("weather_code", i) ?: 0,
                    rainChance = daily.intAt("precipitation_probability_max", i)
                )
            }
        }
        WeatherData(
            temperatureC = current.getDouble("temperature_2m"),
            code = current.optInt("weather_code"),
            isDay = current.optInt("is_day", 1) == 1,
            highC = daily?.doubleAt("temperature_2m_max", 0),
            lowC = daily?.doubleAt("temperature_2m_min", 0),
            fetchedAt = fetchedAt,
            feelsLikeC = current.optDouble("apparent_temperature").takeIf { !it.isNaN() },
            humidity = if (current.has("relative_humidity_2m")) current.optInt("relative_humidity_2m") else null,
            windKmh = current.optDouble("wind_speed_10m").takeIf { !it.isNaN() },
            rainChance = daily?.intAt("precipitation_probability_max", 0),
            uvMax = daily?.doubleAt("uv_index_max", 0),
            sunrise = timeOf(daily?.optJSONArray("sunrise")?.optString(0)),
            sunset = timeOf(daily?.optJSONArray("sunset")?.optString(0)),
            hourly = hours,
            daily = days
        )
    }.getOrNull()

    // The cache keeps the raw response so every field survives a restart.
    private fun serialize(raw: String, fetchedAt: Long) = JSONObject().apply { put("f", fetchedAt); put("body", raw) }.toString()

    private fun parse(stored: String): WeatherData? = runCatching {
        val o = JSONObject(stored)
        parseForecast(o.getString("body"), o.getLong("f"))
    }.getOrNull()

    /** WMO weather interpretation codes → short description. */
    fun describe(code: Int): String = when (code) {
        0 -> "Clear"
        1 -> "Mostly clear"
        2 -> "Partly cloudy"
        3 -> "Cloudy"
        45, 48 -> "Fog"
        51, 53, 55, 56, 57 -> "Drizzle"
        61, 63, 65, 66, 67 -> "Rain"
        71, 73, 75, 77 -> "Snow"
        80, 81, 82 -> "Showers"
        85, 86 -> "Snow showers"
        95, 96, 99 -> "Thunderstorm"
        else -> "—"
    }
}
