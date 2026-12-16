package com.namazim.app.ui

import com.namazim.app.core.Ramazan
import com.namazim.app.core.Vakit
import com.namazim.app.core.VakitEvent
import com.namazim.app.data.Locations.TURKISH
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Turkish formatting of times, dates and durations, shared by screens, widgets and notifications. */
object Format {
    private val clockFormat = DateTimeFormatter.ofPattern("HH:mm", TURKISH)
    private val longDate = DateTimeFormatter.ofPattern("d MMMM yyyy, EEEE", TURKISH)
    private val mediumDate = DateTimeFormatter.ofPattern("d MMMM yyyy", TURKISH)
    private val shortDate = DateTimeFormatter.ofPattern("d MMM EEE", TURKISH)
    private val dayMonth = DateTimeFormatter.ofPattern("d MMMM", TURKISH)
    private val weekday = DateTimeFormatter.ofPattern("EEEE", TURKISH)
    private val monthYear = DateTimeFormatter.ofPattern("LLLL yyyy", TURKISH)

    fun clock(millis: Long, zone: ZoneId): String = clockFormat.format(Instant.ofEpochMilli(millis).atZone(zone))

    fun longDate(date: LocalDate): String = longDate.format(date)
    fun date(date: LocalDate): String = mediumDate.format(date)
    fun shortDate(date: LocalDate): String = shortDate.format(date)
    fun dayMonth(date: LocalDate): String = dayMonth.format(date)
    fun weekday(date: LocalDate): String = weekday.format(date)
    fun monthYear(month: YearMonth): String = monthYear.format(month)

    /** 01:23:45 */
    fun countdown(millis: Long): String {
        val s = (millis.coerceAtLeast(0) + 999) / 1000
        return String.format(java.util.Locale.ROOT, "%02d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
    }

    /** "2 sa 5 dk" */
    fun span(millis: Long): String {
        val minutes = (millis.coerceAtLeast(0) + 59_999) / 60_000
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h == 0L -> "$m dk"
            m == 0L -> "$h sa"
            else -> "$h sa $m dk"
        }
    }

    /** "İkindi'ye", "Akşam'a": the dative of a vakit name. */
    fun toward(name: String): String = when (name) {
        "İmsak" -> "İmsak'a"
        "Güneş" -> "Güneş'e"
        "Öğle" -> "Öğle'ye"
        "İkindi" -> "İkindi'ye"
        "Akşam" -> "Akşam'a"
        "Yatsı" -> "Yatsı'ya"
        else -> name
    }

    /** What a countdown to [event] runs toward: in Ramazan, Akşam is the iftar. */
    fun toward(event: VakitEvent): String =
        if (event.vakit == Vakit.AKSAM && Ramazan.isIn(event.date)) "İftara" else toward(event.vakit.title)

    fun degrees(value: Double): String = "${Math.round(value)}°"
}
