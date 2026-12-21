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

    @Test
    fun everyGreetingHasShortWishesToChooseFrom() {
        val lists = Hijri.religiousDays(1448).associate { it.name to Greetings.wishesForDay(it.name) } +
            Greetings.EVERYDAY + ("(none)" to Greetings.GENERAL)
        for ((name, wishes) in lists) {
            assertTrue(name, wishes.size >= 3)
            assertEquals(name, wishes.size, wishes.toSet().size)
            for (wish in wishes) {
                // A card must stay readable in a chat, and a wish is a sentence, not a quotation.
                assertTrue(wish, wish.length in 12..95)
                assertTrue(wish, wish.last() == '.')
                assertFalse(wish, wish.any { it in '\u0600'..'\u06FF' })
                assertFalse(wish, wish.contains("Peygamber", ignoreCase = true) || wish.contains("buyur", ignoreCase = true))
            }
        }
        // The day's own name is in its wishes, and the wishes fit the day.
        assertTrue(Greetings.wishesForDay("Regaib Kandili").first().startsWith("Regaib Kandiliniz mübarek olsun"))
        assertTrue(Greetings.wishesForDay("Kurban Bayramı 1. Gün").any { it.contains("kurban") })
        assertTrue(Greetings.wishesForDay("Ramazan Bayramı 1. Gün").none { it.contains("kurban") })
        assertTrue(Greetings.EVERYDAY.keys.containsAll(listOf(Greetings.FRIDAY, Greetings.MORNING, Greetings.EVENING)))
        // The greeting names must be told apart, as the card screen keeps its choice by name.
        assertEquals(Greetings.EVERYDAY.size, Greetings.EVERYDAY.keys.toSet().size)
    }
}
