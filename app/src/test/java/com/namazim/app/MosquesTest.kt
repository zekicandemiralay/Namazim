package com.namazim.app

import com.namazim.app.data.Mosques
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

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
    fun emptyAnswerGivesNoMosques() {
        assertTrue(Mosques.parse("""{"elements": []}""", 39.9, 32.8).isEmpty())
    }

    @Test
    fun queryAsksForBothTaggingStylesAroundARoundedPoint() {
        val q = Mosques.query(39.92104, 32.85401, 3000)
        assertTrue(q.contains("nwr(around:3000,39.92,32.85)[\"amenity\"=\"place_of_worship\"][\"religion\"=\"muslim\"]"))
        assertTrue(q.contains("nwr(around:3000,39.92,32.85)[\"building\"=\"mosque\"]"))
        assertTrue(q.contains("out center 200;"))
    }

    @Test
    fun coordinatesSentAreRoundedToAboutAKilometre() {
        assertEquals(39.92, Mosques.round(39.9213), 0.0)
        assertEquals(32.85, Mosques.round(32.8454), 0.0)
        assertEquals(32.83, Mosques.round(32.8349), 0.0)
    }
}
