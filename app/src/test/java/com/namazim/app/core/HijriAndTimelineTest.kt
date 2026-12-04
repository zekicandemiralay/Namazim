package com.namazim.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class HijriAndTimelineTest {
    private fun d(s: String) = LocalDate.parse(s)

    /** Rows taken from Diyanet's 2026 table (Hijri column). */
    @Test
    fun hijriDatesMatchDiyanet() {
        assertEquals(HijriDate(1448, 6, 25), Hijri.of(d("2026-12-04")))
        assertEquals(HijriDate(1448, 7, 1), Hijri.of(d("2026-12-10")))
        assertEquals(HijriDate(1447, 9, 1), Hijri.of(d("2026-02-19")))
        assertEquals(HijriDate(1448, 6, 1), Hijri.of(d("2026-11-10")))
        assertEquals(HijriDate(1448, 7, 22), Hijri.of(d("2026-12-31")))
        assertEquals("25 Cemaziyelahir 1448", Hijri.of(d("2026-12-04")).toString())
    }

    /** Diyanet's 2027 religious days, as listed by two independent calendar sites. */
    @Test
    fun religiousDays2027() {
        val expected = listOf(
            "2027-01-04" to "Miraç Kandili",
            "2027-01-22" to "Berat Kandili",
            "2027-02-08" to "Ramazan Başlangıcı",
            "2027-03-05" to "Kadir Gecesi",
            "2027-03-08" to "Ramazan Bayramı Arefesi",
            "2027-03-09" to "Ramazan Bayramı 1. Gün",
            "2027-03-10" to "Ramazan Bayramı 2. Gün",
            "2027-03-11" to "Ramazan Bayramı 3. Gün",
            "2027-05-15" to "Kurban Bayramı Arefesi",
            "2027-05-16" to "Kurban Bayramı 1. Gün",
            "2027-05-17" to "Kurban Bayramı 2. Gün",
            "2027-05-18" to "Kurban Bayramı 3. Gün",
            "2027-05-19" to "Kurban Bayramı 4. Gün",
            "2027-06-06" to "Hicri Yılbaşı",
            "2027-06-15" to "Aşure Günü",
            "2027-08-13" to "Mevlid Kandili",
            "2027-11-29" to "Üç Ayların Başlangıcı",
            "2027-12-02" to "Regaib Kandili",
            "2027-12-24" to "Miraç Kandili",
        )
        val actual = Hijri.upcoming(d("2027-01-01"), 40)
            .filter { it.date.year == 2027 }
            .map { it.date.toString() to it.name }
        assertEquals(expected, actual)
    }

    @Test
    fun regaibAndRamazanNearToday() {
        val next = Hijri.upcoming(d("2026-12-04"), 3)
        assertEquals(setOf("Üç Ayların Başlangıcı", "Regaib Kandili"), next.take(2).map { it.name }.toSet())
        assertEquals(d("2026-12-10"), next[0].date)
        assertEquals(d("2027-02-08"), Hijri.nextRamazan(d("2026-12-04")))
        assertEquals(29, Hijri.ramazanLength(d("2027-02-08")))
        // During Ramazan the running one is returned, not next year's.
        assertEquals(d("2027-02-08"), Hijri.nextRamazan(d("2027-02-20")))
    }

    private val zone = ZoneId.of("Europe/Istanbul")
    private val timeline = Timeline({ PrayerCalc.compute(it, 41.0082, 28.9784) }, zone)
    private fun at(s: String) = LocalDateTime.parse(s).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun afterMidnightIsStillYesterdaysYatsi() {
        val m = timeline.at(at("2026-12-05T01:00"))
        assertEquals(d("2026-12-04"), m.prayerDay)
        assertEquals(Vakit.YATSI, m.current.vakit)
        assertEquals(Vakit.IMSAK, m.next.vakit)
        assertEquals(d("2026-12-05"), m.next.date)
        assertEquals(Namaz.YATSI, m.window!!.namaz)
        assertEquals(m.next.at, m.window!!.end)
    }

    @Test
    fun betweenSunriseAndNoonNoPrayerIsRunning() {
        val m = timeline.at(at("2026-12-04T10:00"))
        assertEquals(Vakit.GUNES, m.current.vakit)
        assertEquals(Vakit.OGLE, m.next.vakit)
        assertNull(m.window)
    }

    @Test
    fun sabahEndsAtSunriseAndIkindiAtAksam() {
        val sabah = timeline.window(d("2026-12-04"), Namaz.SABAH)
        assertEquals(timeline.day(d("2026-12-04"))[Vakit.GUNES], sabah.end)
        val ikindi = timeline.window(d("2026-12-04"), Namaz.IKINDI)
        assertEquals(timeline.day(d("2026-12-04"))[Vakit.AKSAM], ikindi.end)
    }

    @Test
    fun yatsiReminderEndsAtReligiousMidnight() {
        val yatsi = timeline.window(d("2026-12-04"), Namaz.YATSI)
        val mid = timeline.reminderEnd(yatsi, YatsiEnd.MIDNIGHT)
        val local = java.time.Instant.ofEpochMilli(mid).atZone(zone).toLocalTime()
        assert(local.hour == 0 || local.hour == 23) { "midnight was $local" }
        assertEquals(yatsi.end, timeline.reminderEnd(yatsi, YatsiEnd.IMSAK))
    }

    @Test
    fun qiblaFromIstanbulPointsSouthEast() {
        val b = Qibla.bearing(41.0082, 28.9784)
        assert(b in 150.0..153.0) { "bearing $b" }
        assert(Qibla.distanceKm(41.0082, 28.9784) in 2350.0..2450.0)
    }
}
