package com.namazim.app.core

import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** Compares our times with Diyanet's published 2026 tables for five cities. */
class PrayerCalcTest {
    private val zone = ZoneId.of("Europe/Istanbul")

    private fun check(city: String) {
        val lines = javaClass.getResourceAsStream("/diyanet/$city.csv")!!.bufferedReader()
            .readLines().filter { it.isNotBlank() && !it.startsWith("#") }
        val (lat, lon) = lines.first().split(",").map { it.toDouble() }
        val worst = IntArray(Vakit.entries.size)
        var total = 0
        var exact = 0
        var within1 = 0
        for (line in lines.drop(1)) {
            val cells = line.split(",")
            val date = LocalDate.parse(cells[0])
            val ours = PrayerCalc.compute(date, lat, lon)
            for (v in Vakit.entries) {
                val published = LocalTime.parse(cells[v.ordinal + 1])
                val mine = Instant.ofEpochMilli(ours[v]).atZone(zone).toLocalTime().truncatedTo(ChronoUnit.MINUTES)
                val diff = abs(ChronoUnit.MINUTES.between(published, mine).toInt())
                worst[v.ordinal] = maxOf(worst[v.ordinal], diff)
                total++
                if (diff == 0) exact++
                if (diff <= 1) within1++
            }
        }
        val report = "$city: $total times, exact ${exact * 100 / total}%, within 1 min ${within1 * 100 / total}%, " +
            "worst per vakit ${Vakit.entries.joinToString { "${it.name}=${worst[it.ordinal]}" }}"
        println(report)
        assertTrue(report, worst.max() <= 1)
        assertTrue(report, within1 == total)
        assertTrue(report, exact * 100 / total >= 80)
    }

    @Test fun istanbul() = check("istanbul")
    @Test fun ankara() = check("ankara")
    @Test fun erzurum() = check("erzurum")
    @Test fun antalya() = check("antalya")
    @Test fun izmir() = check("izmir")
}
