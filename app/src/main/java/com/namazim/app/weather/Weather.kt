package com.namazim.app.weather

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** The broad kinds of sky the pictures are coloured for. */
enum class Sky(val key: String, val title: String) {
    ACIK("acik", "Açık"),
    BULUTLU("bulutlu", "Bulutlu"),
    YAGMUR("yagmur", "Yağmurlu"),
    KAR("kar", "Karlı"),
    SIS("sis", "Sisli"),
}

/** The background colours of the weather screen. */
enum class Mood { CLEAR, PARTLY, CLOUDY, FOG, RAIN, SNOW, STORM, HOT }

/** WMO weather codes, the vocabulary of Open-Meteo (mapping as in Quarc Weather). */
object WeatherCodes {
    private class Code(val title: String, val mood: Mood)

    private val CODES = mapOf(
        0 to Code("Açık", Mood.CLEAR),
        1 to Code("Çoğunlukla açık", Mood.CLEAR),
        2 to Code("Parçalı bulutlu", Mood.PARTLY),
        3 to Code("Kapalı", Mood.CLOUDY),
        45 to Code("Sisli", Mood.FOG),
        48 to Code("Kırağılı sis", Mood.FOG),
        51 to Code("Hafif çisenti", Mood.RAIN),
        53 to Code("Çisenti", Mood.RAIN),
        55 to Code("Yoğun çisenti", Mood.RAIN),
        56 to Code("Hafif donan çisenti", Mood.SNOW),
        57 to Code("Donan çisenti", Mood.SNOW),
        61 to Code("Hafif yağmurlu", Mood.RAIN),
        63 to Code("Yağmurlu", Mood.RAIN),
        65 to Code("Kuvvetli yağmur", Mood.RAIN),
        66 to Code("Hafif donan yağmur", Mood.SNOW),
        67 to Code("Donan yağmur", Mood.SNOW),
        71 to Code("Hafif kar yağışlı", Mood.SNOW),
        73 to Code("Kar yağışlı", Mood.SNOW),
        75 to Code("Yoğun kar yağışlı", Mood.SNOW),
        77 to Code("Kar taneli", Mood.SNOW),
        80 to Code("Hafif sağanak", Mood.RAIN),
        81 to Code("Sağanak yağışlı", Mood.RAIN),
        82 to Code("Kuvvetli sağanak", Mood.STORM),
        85 to Code("Hafif kar sağanağı", Mood.SNOW),
        86 to Code("Yoğun kar sağanağı", Mood.SNOW),
        95 to Code("Gök gürültülü sağanak", Mood.STORM),
        96 to Code("Dolulu fırtına", Mood.STORM),
        99 to Code("Kuvvetli dolulu fırtına", Mood.STORM),
    )

    private val UNKNOWN = Code("Bilinmiyor", Mood.CLOUDY)

    fun title(code: Int): String = (CODES[code] ?: UNKNOWN).title

    fun mood(code: Int, temperature: Double? = null): Mood {
        val mood = (CODES[code] ?: UNKNOWN).mood
        return if (mood == Mood.CLEAR && temperature != null && temperature >= 32) Mood.HOT else mood
    }

    fun sky(code: Int): Sky = when (code) {
        0, 1, 2 -> Sky.ACIK
        45, 48 -> Sky.SIS
        in 51..67, in 80..82, in 95..99 -> Sky.YAGMUR
        in 71..77, 85, 86 -> Sky.KAR
        else -> Sky.BULUTLU
    }

    fun isStorm(code: Int) = code == 82 || code in 95..99

    /** How heavy the rain or snow is, 0..1. */
    fun intensity(code: Int): Float = when (code) {
        51, 56, 61, 66, 71, 80, 85 -> 0.4f
        53, 63, 73, 77, 81 -> 0.7f
        55, 57, 65, 67, 75, 82, 86, 95, 96, 99 -> 1f
        else -> 0f
    }
}

data class Conditions(
    val time: Long,
    val temperature: Double,
    val feelsLike: Double,
    val humidity: Int,
    val code: Int,
    val isDay: Boolean,
    val precipitation: Double,
    val cloudCover: Int,
    val pressure: Double,
    val windSpeed: Double,
    val windDirection: Int,
    val windGusts: Double,
    val visibility: Double?,
)

data class Hour(
    val time: Long,
    val temperature: Double,
    val rainChance: Int,
    val code: Int,
    val isDay: Boolean,
    val uvIndex: Double,
    val windSpeed: Double,
    /** Percent of the sky covered; null in a forecast cached before this was asked for. */
    val cloudCover: Int? = null,
)

data class Day(
    val date: LocalDate,
    val code: Int,
    val max: Double,
    val min: Double,
    val sunrise: Long,
    val sunset: Long,
    val uvMax: Double,
    val rainSum: Double,
    val rainChance: Int,
    val windMax: Double,
)

data class AirQuality(val europeanAqi: Int, val pm10: Double, val pm25: Double) {
    val title: String
        get() = when {
            europeanAqi <= 20 -> "İyi"
            europeanAqi <= 40 -> "Makul"
            europeanAqi <= 60 -> "Orta"
            europeanAqi <= 80 -> "Kötü"
            europeanAqi <= 100 -> "Çok kötü"
            else -> "Aşırı kötü"
        }
}

data class Forecast(
    val latitude: Double,
    val longitude: Double,
    val fetchedAt: Long,
    val utcOffsetSeconds: Int,
    val current: Conditions,
    val hours: List<Hour>,
    val days: List<Day>,
    val air: AirQuality?,
) {
    /** The forecast hour that [time] falls in, if the forecast reaches that far. */
    fun hourAt(time: Long): Hour? = hours.lastOrNull { it.time <= time && time - it.time < 3_600_000L }

    /** The weather at [now]: the measured values while fresh, after that the forecast for that hour. */
    fun codeAt(now: Long): Int? {
        if (now - current.time < 45 * 60_000L) return current.code
        return hourAt(now)?.code
    }

    fun temperatureAt(now: Long): Double? {
        if (now - current.time < 45 * 60_000L) return current.temperature
        return hourAt(now)?.temperature
    }

    fun cloudCoverAt(now: Long): Int? {
        if (now - current.time < 45 * 60_000L) return current.cloudCover
        return hourAt(now)?.cloudCover
    }

    fun windSpeedAt(now: Long): Double? {
        if (now - current.time < 45 * 60_000L) return current.windSpeed
        return hourAt(now)?.windSpeed
    }

    /** Whether the sun is up at [now], as far as the forecast knows. */
    fun isDayAt(now: Long): Boolean? {
        if (now - current.time < 45 * 60_000L) return current.isDay
        return hourAt(now)?.isDay
    }

    companion object {
        /** Reads Open-Meteo's answer (asked with timeformat=unixtime). */
        fun parse(
            forecast: JSONObject,
            air: JSONObject?,
            latitude: Double,
            longitude: Double,
            fetchedAt: Long,
        ): Forecast {
            val offset = forecast.optInt("utc_offset_seconds")
            val c = forecast.getJSONObject("current")
            val current = Conditions(
                time = c.getLong("time") * 1000,
                temperature = c.getDouble("temperature_2m"),
                feelsLike = c.optDouble("apparent_temperature", c.getDouble("temperature_2m")),
                humidity = c.optInt("relative_humidity_2m"),
                code = c.optInt("weather_code"),
                isDay = c.optInt("is_day", 1) == 1,
                precipitation = c.optDouble("precipitation", 0.0),
                cloudCover = c.optInt("cloud_cover"),
                pressure = c.optDouble("pressure_msl", 0.0),
                windSpeed = c.optDouble("wind_speed_10m", 0.0),
                windDirection = c.optInt("wind_direction_10m"),
                windGusts = c.optDouble("wind_gusts_10m", 0.0),
                visibility = c.optDouble("visibility").takeIf { !it.isNaN() },
            )

            val h = forecast.getJSONObject("hourly")
            val hourTimes = h.getJSONArray("time")
            val hours = (0 until hourTimes.length()).mapNotNull { i ->
                val temperature = h.numberAt("temperature_2m", i) ?: return@mapNotNull null
                Hour(
                    time = hourTimes.getLong(i) * 1000,
                    temperature = temperature,
                    rainChance = h.numberAt("precipitation_probability", i)?.toInt() ?: 0,
                    code = h.numberAt("weather_code", i)?.toInt() ?: 3,
                    isDay = (h.numberAt("is_day", i)?.toInt() ?: 1) == 1,
                    uvIndex = h.numberAt("uv_index", i) ?: 0.0,
                    windSpeed = h.numberAt("wind_speed_10m", i) ?: 0.0,
                    cloudCover = h.numberAt("cloud_cover", i)?.toInt(),
                )
            }

            val d = forecast.getJSONObject("daily")
            val dayTimes = d.getJSONArray("time")
            val days = (0 until dayTimes.length()).mapNotNull { i ->
                val max = d.numberAt("temperature_2m_max", i) ?: return@mapNotNull null
                val min = d.numberAt("temperature_2m_min", i) ?: return@mapNotNull null
                Day(
                    // Daily stamps are local midnight written as UTC: add the offset to get the date.
                    date = Instant.ofEpochSecond(dayTimes.getLong(i) + offset).atZone(ZoneOffset.UTC).toLocalDate(),
                    code = d.numberAt("weather_code", i)?.toInt() ?: 3,
                    max = max,
                    min = min,
                    sunrise = (d.numberAt("sunrise", i)?.toLong() ?: 0L) * 1000,
                    sunset = (d.numberAt("sunset", i)?.toLong() ?: 0L) * 1000,
                    uvMax = d.numberAt("uv_index_max", i) ?: 0.0,
                    rainSum = d.numberAt("precipitation_sum", i) ?: 0.0,
                    rainChance = d.numberAt("precipitation_probability_max", i)?.toInt() ?: 0,
                    windMax = d.numberAt("wind_speed_10m_max", i) ?: 0.0,
                )
            }

            val quality = air?.optJSONObject("current")?.let { a ->
                val aqi = a.optDouble("european_aqi")
                if (aqi.isNaN()) null else AirQuality(aqi.toInt(), a.optDouble("pm10", 0.0), a.optDouble("pm2_5", 0.0))
            }
            return Forecast(latitude, longitude, fetchedAt, offset, current, hours, days, quality)
        }

        private fun JSONObject.numberAt(key: String, index: Int): Double? {
            val array: JSONArray = optJSONArray(key) ?: return null
            if (array.isNull(index)) return null
            return array.optDouble(index).takeIf { !it.isNaN() }
        }
    }
}
