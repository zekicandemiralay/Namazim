package com.namazim.app

import com.namazim.app.data.Fix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class FixTest {
    private fun fix(accuracy: Float, takenAt: Long = 0) = Fix(41.0, 29.0, accuracy, takenAt)

    @Test
    fun theMoreAccurateReadingWins() {
        val coarse = fix(800f)
        val gps = fix(12f)
        assertSame(gps, Fix.better(coarse, gps))
        assertSame(gps, Fix.better(gps, coarse))
    }

    @Test
    fun anyReadingBeatsNone() {
        val only = fix(3000f)
        assertSame(only, Fix.better(null, only))
    }

    @Test
    fun aTieKeepsTheNewerReading() {
        val older = fix(20f, takenAt = 1_000)
        val newer = fix(20f, takenAt = 5_000)
        assertSame(newer, Fix.better(older, newer))
        assertSame(newer, Fix.better(newer, older))
    }

    @Test
    fun aSavedReadingIsReusedOnlyWhenYoungAndAccurateEnough() {
        val saved = fix(30f, takenAt = 100_000)
        // 20 s old, within 50 m: reuse.
        assertTrue(Fix.reusable(saved, nowMs = 120_000, maxAgeMs = 45_000, goodEnoughM = 50f))
        // 90 s old: too old.
        assertFalse(Fix.reusable(saved, nowMs = 190_000, maxAgeMs = 45_000, goodEnoughM = 50f))
        // Young, but only 30 m accurate when 20 m is wanted.
        assertFalse(Fix.reusable(saved, nowMs = 120_000, maxAgeMs = 45_000, goodEnoughM = 20f))
    }

    @Test
    fun aReadingFromTheFutureIsNotReused() {
        // A clock that went backwards (or a bad timestamp) must not look "fresh".
        assertFalse(Fix.reusable(fix(10f, takenAt = 500_000), nowMs = 100_000, maxAgeMs = 60_000, goodEnoughM = 50f))
    }

    @Test
    fun missingAccuracyCountsAsVeryPoor() {
        assertEquals(10_000f, Fix.UNKNOWN_ACCURACY_M, 0f)
        assertFalse(Fix.reusable(fix(Fix.UNKNOWN_ACCURACY_M, takenAt = 0), nowMs = 1_000, maxAgeMs = 60_000, goodEnoughM = 5_000f))
    }
}
