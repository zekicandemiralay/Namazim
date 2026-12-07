package com.namazim.app.wallpaper

import com.namazim.app.core.Timeline
import com.namazim.app.core.Vakit
import com.namazim.app.weather.Forecast
import com.namazim.app.weather.Sky
import com.namazim.app.weather.WeatherCodes
import kotlin.math.roundToInt

/** The parts of the day the picture is lit for. */
enum class TimeSlot(val title: String) {
    SEHER("Seher"),
    GUNDUZ("Gündüz"),
    AKSAM("Akşam"),
    GECE("Gece"),
}

/** What is falling from the sky. */
enum class Fall { NONE, DRIZZLE, RAIN, SLEET, SNOW, GRAINS, HAIL }

/**
 * The conditions painted onto the picture: the hour and the weather. [code] is the WMO weather code;
 * [cloud] is how much of the sky is covered, [intensity] how hard it rains or snows and [wind] how
 * strong it blows, all 0..1.
 */
data class Scene(
    val slot: TimeSlot,
    val code: Int,
    val cloud: Float,
    val fall: Fall = Fall.NONE,
    val intensity: Float = 0f,
    val wind: Float = 0f,
    /** A scorching, clear day. */
    val hot: Boolean = false,
    /** Dry and at or below freezing. */
    val frost: Boolean = false,
    /** So much dust in the air that it colours the sky. */
    val dust: Boolean = false,
) {
    val sky: Sky get() = WeatherCodes.sky(code)
    val storm: Boolean get() = WeatherCodes.isStorm(code)
    val windy: Boolean get() = wind >= WINDY

    val weatherTitle: String
        get() = WeatherCodes.title(code) + (if (windy) ", rüzgârlı" else "") + (if (hot) ", çok sıcak" else "") +
            (if (frost) ", ayaz" else "") + (if (dust) ", tozlu" else "")
    val title: String get() = "${slot.title} · $weatherTitle"

    /** The same weather at another hour. */
    fun at(slot: TimeSlot): Scene = copy(slot = slot, hot = hot && slot == TimeSlot.GUNDUZ)

    /** A weather to try out; [wind] is in km/h, [temperature] in °C, [dust] in µg/m³. */
    class Sample(val label: String, val code: Int, val wind: Double = 5.0, val temperature: Double = 20.0, val dust: Double = 0.0)

    companion object {
        private const val AFTER_SUNRISE = 45 * 60_000L
        private const val BEFORE_SUNSET = 75 * 60_000L

        /** From this [wind] on (30 km/h) the picture shows that it blows. */
        private const val WINDY = 0.6f
        private const val HOT_FROM = 32.0

        /** Coarse particles (PM10) from here on make a hazy, tan sky. */
        private const val DUSTY_FROM = 150.0

        /** The air is measured when the forecast is fetched; older readings say nothing about now. */
        private const val DUST_MEASURED_FOR = 3 * 3_600_000L

        fun slotAt(now: Long, timeline: Timeline): TimeSlot {
            val moment = timeline.at(now)
            val today = timeline.day(moment.prayerDay)
            return when {
                moment.current.vakit == Vakit.YATSI -> TimeSlot.GECE
                now < today[Vakit.GUNES] + AFTER_SUNRISE -> TimeSlot.SEHER
                now < today[Vakit.AKSAM] - BEFORE_SUNSET -> TimeSlot.GUNDUZ
                else -> TimeSlot.AKSAM
            }
        }

        /**
         * [weatherCode] is null when the weather is unknown: then the sky is taken as clear.
         * [cloudCover] (percent), [windSpeed] (km/h), [temperature] (°C) and [dust] (PM10, µg/m³) refine
         * the picture when known.
         */
        fun of(
            slot: TimeSlot,
            weatherCode: Int?,
            cloudCover: Int? = null,
            windSpeed: Double? = null,
            temperature: Double? = null,
            dust: Double? = null,
        ): Scene {
            val code = weatherCode ?: 0
            return Scene(
                slot = slot,
                code = code,
                cloud = cover(code, cloudCover),
                fall = fall(code),
                intensity = WeatherCodes.intensity(code),
                // In coarse steps, so that a breath of wind does not repaint the wallpaper.
                wind = (((windSpeed ?: 0.0) / 50.0).coerceIn(0.0, 1.0) * 5).roundToInt() / 5f,
                hot = slot == TimeSlot.GUNDUZ && code in 0..2 && temperature != null && temperature >= HOT_FROM,
                frost = fall(code) == Fall.NONE && temperature != null && temperature <= 0.0,
                dust = code in 0..3 && dust != null && dust >= DUSTY_FROM,
            )
        }

        /** The weather the [forecast] has for [now], seen at the hour [slot]. */
        fun of(slot: TimeSlot, forecast: Forecast?, now: Long): Scene = of(
            slot,
            forecast?.codeAt(now),
            forecast?.cloudCoverAt(now),
            forecast?.windSpeedAt(now),
            forecast?.temperatureAt(now),
            forecast?.takeIf { now - it.fetchedAt < DUST_MEASURED_FOR }?.air?.pm10,
        )

        fun of(slot: TimeSlot, sample: Sample): Scene =
            of(slot, sample.code, null, sample.wind, sample.temperature, sample.dust)

        /** The measured cover, held to what the weather code says: "clear" is never drawn with clouds. */
        private fun cover(code: Int, percent: Int?): Float {
            val measured = percent?.let { it / 100f }
            val value = when (code) {
                0 -> 0f
                1 -> (measured ?: 0.16f).coerceIn(0.10f, 0.25f)
                2 -> (measured ?: 0.50f).coerceIn(0.35f, 0.65f)
                45, 48 -> 0.5f
                51, 53, 55, 56, 57 -> 0.9f
                // Overcast, rain, snow and storm: no gap in the clouds.
                else -> 1f
            }
            return (value * 20).roundToInt() / 20f
        }

        private fun fall(code: Int): Fall = when (code) {
            51, 53, 55 -> Fall.DRIZZLE
            56, 57, 66, 67 -> Fall.SLEET
            61, 63, 65, 80, 81, 82, 95 -> Fall.RAIN
            71, 73, 75, 85, 86 -> Fall.SNOW
            77 -> Fall.GRAINS
            96, 99 -> Fall.HAIL
            else -> Fall.NONE
        }

        /** The weathers offered for trying out. */
        val SAMPLES = listOf(
            Sample("Açık", 0),
            Sample("Az bulutlu", 1),
            Sample("Parçalı bulutlu", 2),
            Sample("Kapalı", 3),
            Sample("Çisenti", 53),
            Sample("Yağmur", 65),
            Sample("Fırtına", 95),
            Sample("Dolu", 99),
            Sample("Donan yağmur", 67),
            Sample("Kar", 73),
            Sample("Sis", 45),
            Sample("Rüzgârlı", 2, wind = 40.0),
            Sample("Çok sıcak", 0, temperature = 36.0),
            Sample("Ayaz", 0, temperature = -6.0),
            Sample("Toz", 1, dust = 250.0),
        )
    }
}
