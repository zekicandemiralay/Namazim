package com.namazim.app.weather

import android.content.Context
import com.namazim.app.data.Http
import com.namazim.app.data.Place
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.Locale
import kotlin.math.abs

/** Fetches the forecast from Open-Meteo and keeps the last answer for when there is no network. */
class WeatherRepository(context: Context) {
    private val file = File(context.filesDir, "weather.json")
    private val state = MutableStateFlow(readCache())
    val flow: StateFlow<Forecast?> = state.asStateFlow()

    /** The cached forecast, if it belongs to [place] and is not older than a day. */
    fun cached(place: Place): Forecast? = state.value?.takeIf {
        belongsTo(it, place) && System.currentTimeMillis() - it.fetchedAt < MAX_AGE_MS
    }

    suspend fun refresh(place: Place, force: Boolean = false): Boolean =
        withContext(Dispatchers.IO) { refreshBlocking(place, force) }

    /** Returns false only when a needed download failed. */
    @Synchronized
    fun refreshBlocking(place: Place, force: Boolean = false): Boolean {
        val have = state.value
        val fresh = have != null && belongsTo(have, place) &&
            System.currentTimeMillis() - have.fetchedAt < if (force) 60_000L else FRESH_MS
        if (fresh) return true
        return runCatching {
            // Two decimals (about 1 km) is all the forecast needs.
            val lat = String.format(Locale.ROOT, "%.2f", place.latitude)
            val lon = String.format(Locale.ROOT, "%.2f", place.longitude)
            val forecast = JSONObject(
                Http.get(
                    "https://api.open-meteo.com/v1/forecast",
                    listOf(
                        "latitude" to lat, "longitude" to lon,
                        "current" to CURRENT, "hourly" to HOURLY, "daily" to DAILY,
                        "timezone" to "auto", "forecast_days" to "10", "timeformat" to "unixtime",
                        // Until imsak the times shown are still yesterday's (see Moment.prayerDay): they need
                        // yesterday's hours, or the weather beside every one of them is blank after midnight.
                        "past_days" to "1",
                    ),
                ),
            )
            // A separate service: its failure must not take the forecast down.
            val air = runCatching {
                JSONObject(
                    Http.get(
                        "https://air-quality-api.open-meteo.com/v1/air-quality",
                        listOf("latitude" to lat, "longitude" to lon, "current" to "european_aqi,pm10,pm2_5"),
                    ),
                )
            }.getOrNull()
            val now = System.currentTimeMillis()
            val parsed = Forecast.parse(forecast, air, lat.toDouble(), lon.toDouble(), now)
            file.writeText(
                JSONObject()
                    .put("lat", lat.toDouble()).put("lon", lon.toDouble()).put("fetchedAt", now)
                    .put("forecast", forecast).put("air", air ?: JSONObject.NULL)
                    .toString(),
            )
            state.value = parsed
        }.isSuccess
    }

    private fun readCache(): Forecast? = runCatching {
        val o = JSONObject(file.readText())
        Forecast.parse(
            o.getJSONObject("forecast"), o.optJSONObject("air"),
            o.getDouble("lat"), o.getDouble("lon"), o.getLong("fetchedAt"),
        )
    }.getOrNull()

    private fun belongsTo(f: Forecast, place: Place) =
        abs(f.latitude - place.latitude) < 0.02 && abs(f.longitude - place.longitude) < 0.02

    private companion object {
        const val FRESH_MS = 25 * 60_000L
        const val MAX_AGE_MS = 24 * 3_600_000L
        const val CURRENT = "temperature_2m,relative_humidity_2m,apparent_temperature,is_day,precipitation," +
            "weather_code,cloud_cover,pressure_msl,wind_speed_10m,wind_direction_10m,wind_gusts_10m,visibility"
        const val HOURLY = "temperature_2m,precipitation_probability,weather_code,is_day,uv_index,wind_speed_10m,cloud_cover"
        const val DAILY = "weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max," +
            "precipitation_sum,precipitation_probability_max,wind_speed_10m_max"
    }
}
