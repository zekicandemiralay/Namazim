package com.namazim.app.wallpaper

import com.namazim.app.core.Timeline
import com.namazim.app.core.Vakit
import com.namazim.app.weather.Sky
import com.namazim.app.weather.WeatherCodes

/** The parts of the day the picture is lit for. */
enum class TimeSlot(val title: String) {
    SEHER("Seher"),
    GUNDUZ("Gündüz"),
    AKSAM("Akşam"),
    GECE("Gece"),
}

/**
 * The conditions painted onto the picture: the hour and the weather.
 * [intensity] is how hard it rains or snows, [cloud] how much of the sky is covered, both 0..1.
 */
data class Scene(val slot: TimeSlot, val sky: Sky, val storm: Boolean, val intensity: Float, val cloud: Float) {
    val weatherTitle: String get() = if (storm) "Fırtınalı" else sky.title
    val title: String get() = "${slot.title} · $weatherTitle"

    companion object {
        private const val AFTER_SUNRISE = 45 * 60_000L
        private const val BEFORE_SUNSET = 75 * 60_000L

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

        /** [weatherCode] is null when the weather is unknown: then the sky is taken as clear. */
        fun of(slot: TimeSlot, weatherCode: Int?): Scene {
            val code = weatherCode ?: 0
            val sky = WeatherCodes.sky(code)
            val cloud = when (sky) {
                Sky.ACIK -> when (code) {
                    1 -> 0.25f
                    2 -> 0.55f
                    else -> 0f
                }
                Sky.BULUTLU -> 0.85f
                Sky.YAGMUR -> 0.95f
                Sky.KAR -> 0.75f
                Sky.SIS -> 0.5f
            }
            return Scene(slot, sky, WeatherCodes.isStorm(code), WeatherCodes.intensity(code), cloud)
        }

        /** One weather code for each look of the sky, for trying things out. */
        val SAMPLE_CODES = listOf(1, 3, 63, 73, 45, 95)
    }
}
