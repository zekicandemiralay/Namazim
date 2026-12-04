package com.namazim.app.core

import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/** One calendar day's times as epoch milliseconds, indexed by [Vakit.ordinal]. */
class DayTimes(val date: LocalDate, private val times: LongArray) {
    operator fun get(v: Vakit): Long = times[v.ordinal]
}

/**
 * Prayer times with the method of Diyanet İşleri Başkanlığı, computed on the phone:
 * fajr 18°, isha 17°, asr-ı evvel, plus Diyanet's "temkin" minutes
 * (güneş −7, öğle +5, ikindi +4, akşam +7), rounded to the nearest minute.
 *
 * The sun's position is taken at 00:00 UT of the day. That is what reproduces Diyanet's
 * published tables: taking it at the moment of each event drifts the afternoon times by
 * up to two minutes with the seasons. PrayerCalcTest compares a year of five cities.
 */
object PrayerCalc {
    private const val FAJR_ANGLE = 18.0
    private const val ISHA_ANGLE = 17.0
    private const val HORIZON = 0.833 // refraction + the sun's radius

    private val TEMKIN = intArrayOf(0, -7, 5, 4, 7, 0)

    fun compute(
        date: LocalDate,
        latitude: Double,
        longitude: Double,
        adjustMinutes: Map<Vakit, Int> = emptyMap(),
    ): DayTimes {
        // Inside the polar circles the sun may not rise or set at all; use the nearest latitude where it does.
        val lat = latitude.coerceIn(-65.0, 65.0)
        val phi = rad(lat)
        val midnightUt = date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
        val sun = sunAt(date.toEpochDay() + 2440587.5)

        // Minutes after 00:00 UT.
        val noon = 720.0 - 4.0 * longitude - sun.equationOfTime

        /** Minutes between noon and the sun standing at [altitude] degrees; null if it never does. */
        fun hourAngle(altitude: Double): Double? {
            val x = (sin(rad(altitude)) - sin(phi) * sin(sun.declination)) / (cos(phi) * cos(sun.declination))
            return if (x < -1.0 || x > 1.0) null else 4.0 * deg(acos(x))
        }

        val toHorizon = hourAngle(-HORIZON) ?: 360.0
        val sunrise = noon - toHorizon
        val sunset = noon + toHorizon

        // Asr: an object's shadow is its noon shadow plus its own length.
        val asrAltitude = deg(atan(1.0 / (1.0 + tan(abs(phi - sun.declination)))))
        val asr = noon + (hourAngle(asrAltitude) ?: toHorizon)

        // Far north the twilight never gets dark enough in summer; then split the night instead.
        val night = 1440.0 - (sunset - sunrise)
        val portion = night * (if (abs(lat) >= 48.0) 1.0 / 7.0 else 1.0 / 2.0)
        val fajr = hourAngle(-FAJR_ANGLE)?.let { maxOf(noon - it, sunrise - portion) } ?: (sunrise - portion)
        val isha = hourAngle(-ISHA_ANGLE)?.let { minOf(noon + it, sunset + portion) } ?: (sunset + portion)

        val minutes = doubleArrayOf(fajr, sunrise, noon, asr, sunset, isha)
        val times = LongArray(Vakit.entries.size) { i ->
            val rounded = floor(minutes[i] + TEMKIN[i] + 0.5).toLong()
            midnightUt + (rounded + (adjustMinutes[Vakit.entries[i]] ?: 0)) * 60_000L
        }
        return DayTimes(date, times)
    }

    private class Sun(val declination: Double, val equationOfTime: Double)

    /** Solar declination (radians) and equation of time (minutes), after Meeus / NOAA. */
    private fun sunAt(julianDay: Double): Sun {
        val t = (julianDay - 2451545.0) / 36525.0
        val l0 = (280.46646 + t * (36000.76983 + t * 0.0003032)) % 360.0
        val m = rad(357.52911 + t * (35999.05029 - 0.0001537 * t))
        val e = 0.016708634 - t * (0.000042037 + 0.0000001267 * t)
        val centre = sin(m) * (1.914602 - t * (0.004817 + 0.000014 * t)) +
            sin(2 * m) * (0.019993 - 0.000101 * t) + sin(3 * m) * 0.000289
        val omega = rad(125.04 - 1934.136 * t)
        val longitude = rad(l0 + centre - 0.00569 - 0.00478 * sin(omega))
        val meanObliquity = 23.0 + (26.0 + (21.448 - t * (46.815 + t * (0.00059 - t * 0.001813))) / 60.0) / 60.0
        val obliquity = rad(meanObliquity + 0.00256 * cos(omega))
        val declination = asin(sin(obliquity) * sin(longitude))
        val y = tan(obliquity / 2).let { it * it }
        val l = rad(l0)
        val eot = 4.0 * deg(
            y * sin(2 * l) - 2 * e * sin(m) + 4 * e * y * sin(m) * cos(2 * l) -
                0.5 * y * y * sin(4 * l) - 1.25 * e * e * sin(2 * m),
        )
        return Sun(declination, eot)
    }

    private fun rad(d: Double) = d * PI / 180.0
    private fun deg(r: Double) = r * 180.0 / PI
}
