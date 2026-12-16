package com.namazim.app

import com.namazim.app.core.Hijri
import com.namazim.app.core.Namaz
import com.namazim.app.data.PrayerStatus
import com.namazim.app.data.TextSize
import com.namazim.app.data.Tracker
import com.namazim.app.share.Greetings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class GardenTest {
    @Test
    fun theTreeGrowsOnlyByPrayersPrayed() {
        assertEquals(0, Tracker.grown(null))
        val day = mapOf(
            Namaz.SABAH to PrayerStatus.DONE,
            Namaz.OGLE to PrayerStatus.LATE,
            Namaz.IKINDI to PrayerStatus.MISSED,
        )
        assertEquals(2, Tracker.grown(day))
        assertEquals(5, Tracker.grown(Namaz.entries.associateWith { PrayerStatus.DONE }))
    }

    @Test
    fun largerTextNeverShrinksWhatThePhoneAsksFor() {
        assertEquals(1f, TextSize.NORMAL.fontScale(1f), 0.001f)
        assertEquals(1.3f, TextSize.LARGEST.fontScale(1f), 0.001f)
        // The app stops enlarging at 1.6, but a phone set higher keeps its size.
        assertEquals(1.6f, TextSize.LARGEST.fontScale(1.5f), 0.001f)
        assertEquals(2f, TextSize.LARGE.fontScale(2f), 0.001f)
        assertEquals(0.85f, TextSize.NORMAL.fontScale(0.85f), 0.001f)
    }

    @Test
    fun theHolyNightComesFirstWhenTwoDaysShareADate() {
        // 10 December 2026: the start of the three months, and the night of Regaib.
        val days = Hijri.greetingDays(LocalDate.of(2026, 12, 9), 1)
        assertEquals(listOf("Regaib Kandili", "Üç Ayların Başlangıcı"), days.map { it.name })
        assertTrue(Hijri.greetingDays(LocalDate.of(2026, 12, 16), 1).isEmpty())
    }

    @Test
    fun everyReligiousDayHasAGreetingInProperTurkish() {
        val names = Hijri.religiousDays(1448).map { it.name }
        val greetings = names.map(Greetings::forDay)
        assertTrue(greetings.all { it.endsWith("mübarek olsun") || it.startsWith("Hayırlı") })
        // No greeting falls through to the bare name.
        assertFalse(names.zip(greetings).any { (name, greeting) -> greeting == "$name mübarek olsun" })
        assertEquals("Miraç Kandiliniz mübarek olsun", Greetings.forDay("Miraç Kandili"))
        assertEquals("Ramazan Bayramınız mübarek olsun", Greetings.forDay("Ramazan Bayramı 2. Gün"))
        assertEquals("Hayırlı Arefeler", Greetings.forDay("Kurban Bayramı Arefesi"))
    }
}
