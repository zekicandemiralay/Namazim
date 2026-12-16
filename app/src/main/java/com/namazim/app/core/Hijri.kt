package com.namazim.app.core

import java.time.LocalDate
import java.time.chrono.HijrahChronology
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.time.DayOfWeek

data class HijriDate(val year: Int, val month: Int, val day: Int) {
    val monthName: String get() = Hijri.MONTHS[month - 1]
    override fun toString() = "$day $monthName $year"
}

data class ReligiousDay(val date: LocalDate, val name: String, val night: Boolean, val approximate: Boolean)

/**
 * The Hijri calendar as Diyanet reckons it. Month starts are listed from Diyanet's published
 * calendar (2026) and religious-days list (2027); a few 2027 months that list doesn't name, and
 * every date outside the table, come from Java's Umm al-Qura calendar, which can differ by a day.
 */
object Hijri {
    val MONTHS = listOf(
        "Muharrem", "Safer", "Rebiülevvel", "Rebiülahir", "Cemaziyelevvel", "Cemaziyelahir",
        "Recep", "Şaban", "Ramazan", "Şevval", "Zilkade", "Zilhicce",
    )

    private data class Start(val year: Int, val month: Int, val date: LocalDate)

    private fun s(y: Int, m: Int, d: String) = Start(y, m, LocalDate.parse(d))

    private val STARTS = listOf(
        s(1447, 8, "2026-01-20"), s(1447, 9, "2026-02-19"), s(1447, 10, "2026-03-20"),
        s(1447, 11, "2026-04-18"), s(1447, 12, "2026-05-18"), s(1448, 1, "2026-06-16"),
        s(1448, 2, "2026-07-15"), s(1448, 3, "2026-08-14"), s(1448, 4, "2026-09-12"),
        s(1448, 5, "2026-10-12"), s(1448, 6, "2026-11-10"), s(1448, 7, "2026-12-10"),
        s(1448, 8, "2027-01-09"), s(1448, 9, "2027-02-08"), s(1448, 10, "2027-03-09"),
        s(1448, 11, "2027-04-08"), s(1448, 12, "2027-05-07"), s(1449, 1, "2027-06-06"),
        s(1449, 2, "2027-07-05"), s(1449, 3, "2027-08-03"), s(1449, 4, "2027-09-02"),
        s(1449, 5, "2027-10-01"), s(1449, 6, "2027-10-31"), s(1449, 7, "2027-11-29"),
        s(1449, 8, "2027-12-29"),
    )

    /** Inside this span the dates follow Diyanet's published calendar. */
    private val TABLE_FROM = STARTS.first().date
    private val TABLE_TO = STARTS.last().date.plusDays(28)

    fun isExact(date: LocalDate) = !date.isBefore(TABLE_FROM) && !date.isAfter(TABLE_TO)

    fun of(date: LocalDate): HijriDate {
        if (isExact(date)) {
            val start = STARTS.last { !it.date.isAfter(date) }
            return HijriDate(start.year, start.month, ChronoUnit.DAYS.between(start.date, date).toInt() + 1)
        }
        val h = HijrahDate.from(date)
        return HijriDate(
            h.get(ChronoField.YEAR_OF_ERA),
            h.get(ChronoField.MONTH_OF_YEAR),
            h.get(ChronoField.DAY_OF_MONTH),
        )
    }

    /** The Gregorian date of the first day of a Hijri month. */
    fun monthStart(year: Int, month: Int): LocalDate =
        STARTS.firstOrNull { it.year == year && it.month == month }?.date
            ?: LocalDate.from(HijrahChronology.INSTANCE.date(year, month, 1))

    private fun dayOf(year: Int, month: Int, day: Int): LocalDate =
        monthStart(year, month).plusDays(day - 1L)

    /** The religious days of one Hijri year. "Night" days are marked on the evening they begin. */
    fun religiousDays(year: Int): List<ReligiousDay> {
        fun item(date: LocalDate, name: String, night: Boolean = false) =
            ReligiousDay(date, name, night, !isExact(date))

        val shawwal = dayOf(year, 10, 1)
        val recep = dayOf(year, 7, 1)
        // Regaib: the night before the first Friday of Recep.
        val regaib = recep.with(TemporalAdjusters.nextOrSame(DayOfWeek.FRIDAY)).minusDays(1)
        return listOf(
            item(dayOf(year, 1, 1), "Hicri Yılbaşı"),
            item(dayOf(year, 1, 10), "Aşure Günü"),
            item(dayOf(year, 3, 11), "Mevlid Kandili", night = true),
            item(recep, "Üç Ayların Başlangıcı"),
            item(regaib, "Regaib Kandili", night = true),
            item(dayOf(year, 7, 26), "Miraç Kandili", night = true),
            item(dayOf(year, 8, 14), "Berat Kandili", night = true),
            item(dayOf(year, 9, 1), "Ramazan Başlangıcı"),
            item(dayOf(year, 9, 26), "Kadir Gecesi", night = true),
            item(shawwal.minusDays(1), "Ramazan Bayramı Arefesi"),
            item(shawwal, "Ramazan Bayramı 1. Gün"),
            item(shawwal.plusDays(1), "Ramazan Bayramı 2. Gün"),
            item(shawwal.plusDays(2), "Ramazan Bayramı 3. Gün"),
            item(dayOf(year, 12, 9), "Kurban Bayramı Arefesi"),
            item(dayOf(year, 12, 10), "Kurban Bayramı 1. Gün"),
            item(dayOf(year, 12, 11), "Kurban Bayramı 2. Gün"),
            item(dayOf(year, 12, 12), "Kurban Bayramı 3. Gün"),
            item(dayOf(year, 12, 13), "Kurban Bayramı 4. Gün"),
        ).sortedBy { it.date }
    }

    /** Religious days from [from] on, soonest first. */
    fun upcoming(from: LocalDate, count: Int = 12): List<ReligiousDay> {
        val year = of(from).year
        return (year..year + 2)
            .flatMap { religiousDays(it) }
            .filter { !it.date.isBefore(from) }
            .sortedBy { it.date }
            .take(count)
    }

    /**
     * The religious days worth greeting around [day] (that day or up to [ahead] days later): those of
     * the nearest such date, a holy night before anything else that falls on it.
     */
    fun greetingDays(day: LocalDate, ahead: Long): List<ReligiousDay> {
        val coming = upcoming(day, 4).filter { it.date <= day.plusDays(ahead) }
        val nearest = coming.firstOrNull()?.date ?: return emptyList()
        return coming.filter { it.date == nearest }.sortedByDescending { it.night }
    }

    fun religiousDaysOn(date: LocalDate): List<ReligiousDay> =
        religiousDays(of(date).year).filter { it.date == date }

    /** The first day of the Ramazan that is running now, or of the next one. */
    fun nextRamazan(from: LocalDate): LocalDate {
        val year = of(from).year
        val end = dayOf(year, 10, 1)
        return if (from.isBefore(end)) dayOf(year, 9, 1) else dayOf(year + 1, 9, 1)
    }

    /** Number of fasting days of the Ramazan starting on [start]. */
    fun ramazanLength(start: LocalDate): Int {
        val year = of(start.plusDays(1)).year
        return ChronoUnit.DAYS.between(start, dayOf(year, 10, 1)).toInt()
    }
}
