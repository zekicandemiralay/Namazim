package com.namazim.app

import com.namazim.app.data.Mosques
import com.namazim.app.data.firstAnswer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections

class MosquesTest {
    private val json = """
        {
          "version": 0.6,
          "elements": [
            {"type": "node", "id": 1, "lat": 39.9210, "lon": 32.8540,
             "tags": {"amenity": "place_of_worship", "religion": "muslim", "name": "Kocatepe Camii",
                      "addr:street": "Kocatepe Cd.", "addr:housenumber": "2", "addr:suburb": "Kocatepe Mah.",
                      "addr:district": "Çankaya", "phone": "+90 312 000 00 00;+90 312 000 00 01"}},
            {"type": "way", "id": 2, "center": {"lat": 39.9300, "lon": 32.8600},
             "tags": {"building": "mosque", "name:tr": "Hacı Bayram Camii"}},
            {"type": "node", "id": 3, "lat": 39.9000, "lon": 32.8000,
             "tags": {"building": "mosque"}},
            {"type": "relation", "id": 4,
             "tags": {"building": "mosque", "name": "Relation without center"}}
          ]
        }
    """.trimIndent()

    @Test
    fun parsesNodesAndWaysWithCentersSortedByDistance() {
        val found = Mosques.parse(json, 39.9200, 32.8530)
        // The relation has no coordinates at all and is skipped.
        assertEquals(3, found.size)
        assertEquals("Kocatepe Camii", found[0].name)
        assertTrue(found[0].distanceKm < found[1].distanceKm)
        assertTrue(found[1].distanceKm < found[2].distanceKm)
    }

    @Test
    fun namesFallBackAndNamelessGetAPlaceholder() {
        val found = Mosques.parse(json, 39.9200, 32.8530)
        assertEquals("Hacı Bayram Camii", found[1].name)
        assertEquals("İsimsiz cami", found[2].name)
    }

    @Test
    fun addressAndFirstPhoneNumberAreKept() {
        val kocatepe = Mosques.parse(json, 39.9200, 32.8530).first()
        assertEquals("Kocatepe Cd. 2, Kocatepe Mah., Çankaya", kocatepe.address)
        assertEquals("+90 312 000 00 00;+90 312 000 00 01", kocatepe.phone)
        assertTrue(Mosques.parse(json, 39.9200, 32.8530)[1].phone.isEmpty())
    }

    @Test
    fun overpassRemarkIsReportedAsAFailure() {
        val busy = """{"remark": "runtime error: Query timed out", "elements": []}"""
        val failed = runCatching { Mosques.parse(busy, 39.9, 32.8) }.isFailure
        assertTrue(failed)
    }

    @Test
    fun onlyTheFiveNearestAreListed() {
        // Twelve mosques going north from the point, given farthest first.
        val many = (12 downTo 1).joinToString(",") {
            """{"type":"node","lat":${39.9 + it * 0.001},"lon":32.8,"tags":{"name":"Cami $it"}}"""
        }
        val found = Mosques.parse("""{"elements":[$many]}""", 39.9, 32.8)
        assertEquals(listOf("Cami 1", "Cami 2", "Cami 3", "Cami 4", "Cami 5"), found.map { it.name })
    }

    private fun race(patienceMs: Long, vararg sources: String, ask: (String) -> String): Pair<String, String> {
        val scope = CoroutineScope(Dispatchers.IO)
        return runBlocking { firstAnswer(sources.toList(), patienceMs, scope, ask) }
    }

    @Test
    fun aSlowServerDoesNotHoldUpTheAnswer() {
        val started = System.nanoTime()
        val answer = race(100, "slow", "quick") {
            if (it == "slow") Thread.sleep(3_000)
            "$it answer"
        }
        assertEquals("quick" to "quick answer", answer)
        assertTrue((System.nanoTime() - started) / 1_000_000 < 2_000)
    }

    @Test
    fun aFailureAsksTheNextServerAtOnce() {
        val started = System.nanoTime()
        val answer = race(60_000, "broken", "good") {
            check(it == "good") { "HTTP 502" }
            "ok"
        }
        assertEquals("good" to "ok", answer)
        assertTrue((System.nanoTime() - started) / 1_000_000 < 2_000)
    }

    @Test
    fun theFirstServerIsEnoughWhenItIsQuick() {
        val asked = Collections.synchronizedList(mutableListOf<String>())
        race(5_000, "first", "second") {
            asked += it
            "ok"
        }
        assertEquals(listOf("first"), asked)
    }

    @Test
    fun whenNoServerAnswersTheSearchFails() {
        val failed = runCatching { race(100, "a", "b", "c") { error("down") } }
        assertEquals("down", failed.exceptionOrNull()?.message)
    }

    /** An answer holding [count] mosques. */
    private fun answer(count: Int): String {
        val nodes = (1..count).joinToString(",") {
            """{"type":"node","lat":${39.9 + it * 0.001},"lon":32.8,"tags":{"name":"Cami $it"}}"""
        }
        return """{"elements":[$nodes]}"""
    }

    /** Runs a search whose rings are answered from [counts]; a null is a refusal. Returns found and rings asked. */
    private fun search(vararg counts: Int?): Pair<Int, List<Int>> {
        val rings = mutableListOf<Int>()
        val found = runBlocking {
            Mosques.widen(39.9, 32.8) { radius ->
                rings += radius
                answer(checkNotNull(counts[rings.size - 1]) { "HTTP 429" })
            }
        }
        return found.size to rings
    }

    @Test
    fun theSearchStopsAsSoonAsThereAreFive() {
        assertEquals(5 to listOf(1_000), search(8))
        assertEquals(5 to listOf(1_000, 3_000), search(2, 6))
        assertEquals(3 to listOf(1_000, 3_000, 10_000), search(0, 1, 3))
    }

    @Test
    fun aRefusedWiderRingKeepsWhatWasAlreadyFound() {
        assertEquals(2 to listOf(1_000, 3_000), search(2, null))
        assertTrue(runCatching { search(null) }.isFailure)
        assertTrue(runCatching { search(0, null) }.isFailure)
    }

    @Test
    fun emptyAnswerGivesNoMosques() {
        assertTrue(Mosques.parse("""{"elements": []}""", 39.9, 32.8).isEmpty())
    }

    @Test
    fun queryAsksForBothTaggingStylesAroundTheExactPoint() {
        val q = Mosques.query(39.92104, 32.85401, 3000)
        assertTrue(q.contains("nwr(around:3000,39.92104,32.85401)[\"amenity\"=\"place_of_worship\"][\"religion\"=\"muslim\"]"))
        assertTrue(q.contains("nwr(around:3000,39.92104,32.85401)[\"building\"=\"mosque\"]"))
        assertTrue(q.contains("out center 200;"))
    }
}
