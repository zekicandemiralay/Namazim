package com.namazim.app.core

import java.time.Instant
import java.time.LocalDate

/** The fast a moment belongs to: today's until iftar, tomorrow's from then on. */
data class Fast(
    /** Day of Ramazan, from 1. */
    val day: Int,
    val imsak: Long,
    val iftar: Long,
    /** Between imsak and iftar. */
    val fasting: Boolean,
) {
    /** What the countdown runs to: iftar while fasting, otherwise the end of sahur. */
    val target: Long get() = if (fasting) iftar else imsak
}

object Ramazan {
    /** Whether [date] is a day of fasting. */
    fun isIn(date: LocalDate): Boolean = Hijri.of(date).month == 9

    /** Null outside Ramazan. It starts the evening before the first day, with the first sahur ahead. */
    fun fastAt(timeline: Timeline, now: Long): Fast? {
        var date = Instant.ofEpochMilli(now).atZone(timeline.zone).toLocalDate()
        if (now >= timeline.day(date)[Vakit.AKSAM]) date = date.plusDays(1)
        if (!isIn(date)) return null
        val times = timeline.day(date)
        return Fast(Hijri.of(date).day, times[Vakit.IMSAK], times[Vakit.AKSAM], fasting = now >= times[Vakit.IMSAK])
    }
}
