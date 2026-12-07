package com.namazim.app.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap

/** One prayer of one day: when it may be prayed. */
data class PrayerWindow(val date: LocalDate, val namaz: Namaz, val start: Long, val end: Long)

/** A moment where a new vakit begins. */
data class VakitEvent(val date: LocalDate, val vakit: Vakit, val at: Long)

/** What the screens and widgets show for one instant. */
data class Moment(
    /**
     * The day whose prayers are "today's": it turns over at imsak, not at midnight, so Yatsı
     * prayed at 01:00 still belongs to the evening before.
     */
    val prayerDay: LocalDate,
    val day: DayTimes,
    /** The vakit we are in. */
    val current: VakitEvent,
    /** The next one: what the countdown runs to. */
    val next: VakitEvent,
    /** The prayer that can be prayed now (none between güneş and öğle). */
    val window: PrayerWindow?,
)

/** How the end of Yatsı is taken for reminders. */
enum class YatsiEnd { MIDNIGHT, IMSAK }

class Timeline(private val times: (LocalDate) -> DayTimes, val zone: ZoneId) {
    private val cache = ConcurrentHashMap<LocalDate, DayTimes>()

    fun day(date: LocalDate): DayTimes = cache.getOrPut(date) { times(date) }

    fun events(from: LocalDate, days: Int): List<VakitEvent> =
        (0 until days).flatMap { i ->
            val date = from.plusDays(i.toLong())
            val t = day(date)
            Vakit.entries.map { VakitEvent(date, it, t[it]) }
        }

    /**
     * The time whose weather belongs beside [vakit] in today's list. Once Yatsı is in, the other five are over for
     * the day and what matters is when they come next; that also keeps the list in step with the "next ezan" shown
     * beside it.
     */
    fun weatherTime(moment: Moment, vakit: Vakit): Long =
        if (moment.current.vakit == Vakit.YATSI && vakit != Vakit.YATSI) {
            day(moment.prayerDay.plusDays(1))[vakit]
        } else {
            moment.day[vakit]
        }

    fun window(date: LocalDate, namaz: Namaz): PrayerWindow {
        val t = day(date)
        val end = if (namaz == Namaz.YATSI) day(date.plusDays(1))[Vakit.IMSAK] else t[namaz.end]
        return PrayerWindow(date, namaz, t[namaz.start], end)
    }

    /**
     * The end used by the "vakit is running out" reminder. For Yatsı the default is the religious
     * midnight (half way from sunset to imsak): a reminder before imsak would wake people at night.
     */
    fun reminderEnd(window: PrayerWindow, yatsiEnd: YatsiEnd): Long {
        if (window.namaz != Namaz.YATSI || yatsiEnd == YatsiEnd.IMSAK) return window.end
        val sunset = day(window.date)[Vakit.AKSAM]
        val mid = sunset + (window.end - sunset) / 2
        return if (mid > window.start) mid else window.end
    }

    fun at(now: Long): Moment {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val around = events(today.minusDays(2), 5)
        var index = around.indexOfLast { it.at <= now }
        if (index < 0) index = 0
        val current = around[index]
        val next = around[index + 1]
        val prayerDay = current.date
        val window = current.vakit.namaz?.let { window(current.date, it) }
        return Moment(prayerDay, day(prayerDay), current, next, window)
    }
}
