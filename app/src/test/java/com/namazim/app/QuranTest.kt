package com.namazim.app

import com.namazim.app.data.QuranIndex
import com.namazim.app.data.SuraText
import com.namazim.app.data.VerseRef
import com.namazim.app.quran.QuranChoices
import com.namazim.app.quran.SPEEDS
import com.namazim.app.quran.Voice
import com.namazim.app.quran.speedTitle
import com.namazim.app.quran.RECITERS
import com.namazim.app.quran.Recitation
import com.namazim.app.quran.TURKISH_READING
import com.namazim.app.quran.Track
import com.namazim.app.quran.listLabel
import com.namazim.app.quran.reciterOf
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

class QuranTest {
    private fun asset(name: String) = File("src/main/assets", name).readText()

    private val index = QuranIndex.parse(asset("quran/index.json"))
    private val texts = (1..114).map { SuraText.parse(asset(String.format(Locale.ROOT, "quran/%03d.json", it))) }
    private fun text(sura: Int) = texts[sura - 1]
    private val arabic = RECITERS.first()

    @Test
    fun theWholeQuranIsThere() {
        assertEquals(114, index.suras.size)
        assertEquals(6236, index.suras.sumOf { it.verses })
        index.suras.forEach { sura ->
            assertEquals(sura.name, sura.verses, text(sura.number).arabic.size)
            assertEquals(sura.name, sura.verses, text(sura.number).meaning.size)
            assertTrue(sura.name, (text(sura.number).arabic + text(sura.number).meaning).none { it.isBlank() })
        }
        assertEquals(30, index.juz.size)
        assertEquals(VerseRef(1, 1), index.juz.first())
        assertEquals(index.juz.map { index.number(it) }.sorted(), index.juz.map { index.number(it) })
        assertEquals(14, index.sajda.size)
    }

    @Test
    fun thePassagesShownElsewhereAreTheSameArabic() {
        val ayets = JSONArray(asset("ayet.json"))
        val ref = Regex("""(.+) Sûresi, (\d+):(\d+)(?:-(\d+))?""")
        for (i in 0 until ayets.length()) {
            val ayet = ayets.getJSONObject(i)
            val (name, sura, first, last) = ref.matchEntire(ayet.getString("ref"))!!.destructured
            val verses = first.toInt()..(last.ifEmpty { first }).toInt()
            assertEquals(index.sura(sura.toInt()).name, name)
            assertEquals(ayet.getString("ref"), verses.joinToString(" ") { text(sura.toInt()).arabic[it - 1] }, ayet.getString("ar"))
        }
    }

    @Test
    fun onlyTheMergedMeaningsRepeat() {
        // Where the meal renders two verses as one. Anything else would be hidden from the reader by mistake.
        val merged = index.suras.flatMap { sura ->
            (1..sura.verses).filter { text(sura.number).continues(it) }.map { "${sura.number}:$it" }
        }
        assertEquals("3:167 18:101 20:3 23:67 25:49 26:11 26:166 30:18 38:33 50:11".split(" "), merged)
    }

    @Test
    fun aSurahOpensWithTheBasmalaExceptTwo() {
        assertEquals(7, Recitation.tracks(arabic, text(1), 1).size)
        assertEquals(129, Recitation.tracks(arabic, text(9), 9).size)
        val bakara = Recitation.tracks(arabic, text(2), 2)
        assertEquals(287, bakara.size)
        assertTrue(bakara.first().basmala)
        assertFalse(bakara.drop(1).any { it.basmala })
    }

    @Test
    fun theTurkishReadingSaysAMergedMeaningOnce() {
        val all = (1..114).sumOf { sura -> Recitation.tracks(TURKISH_READING, text(sura), sura).count { !it.basmala } }
        assertEquals(6236 - 10, all)
        val tracks = Recitation.tracks(TURKISH_READING, text(3), 3)
        // Asking for the second verse of a pair starts with the first, which reads both.
        assertEquals(166, tracks[Recitation.startIndex(tracks, 167)].verse)
        assertEquals(168, tracks[Recitation.startIndex(tracks, 168)].verse)
    }

    @Test
    fun startingAtTheTopHearsTheOpening() {
        val bakara = Recitation.tracks(arabic, text(2), 2)
        assertEquals(0, Recitation.startIndex(bakara, 1))
        assertEquals(5, bakara[Recitation.startIndex(bakara, 5)].verse)
        assertFalse(bakara[Recitation.startIndex(bakara, 5)].basmala)
        assertEquals(286, bakara[Recitation.startIndex(bakara, 286)].verse)
    }

    @Test
    fun audioFilesAreNamedByTheNumberOfTheVerse() {
        assertEquals(1, index.number(VerseRef(1, 1)))
        assertEquals(8, index.number(VerseRef(2, 1)))
        assertEquals(6236, index.number(VerseRef(114, 6)))
        assertEquals(
            "https://cdn.islamic.network/quran/audio/64/ar.alafasy/1.mp3",
            Recitation.url(index, Track(arabic, 2, 1, basmala = true)),
        )
        assertEquals(
            "https://cdn.islamic.network/quran/audio/128/tr.vakfi-audio/262.mp3",
            Recitation.url(index, Track(TURKISH_READING, 2, 255)),
        )
    }

    @Test
    fun aTrackSurvivesItsName() {
        val tracks = listOf(Track(TURKISH_READING, 2, 255), Track(RECITERS[2], 114, 1, basmala = true))
        assertEquals(tracks, tracks.map { Track.parse(it.id) })
        assertNull(Track.parse(""))
        assertNull(Track.parse("ar.alafasy/115/1/v"))
    }

    @Test
    fun everyReciterCanBeToldApartAndFoundAgain() {
        assertEquals(RECITERS.size, RECITERS.map { it.id }.toSet().size)
        // The settings line shows only the name, so two names must never be the same.
        assertEquals(RECITERS.size, RECITERS.map { it.name }.toSet().size)
        assertTrue(RECITERS.size >= 14)
        for (reciter in RECITERS) {
            assertTrue(reciter.id, '/' !in reciter.id)
            assertTrue(reciter.id, reciter.kbps == 64 || reciter.kbps == 128)
            assertEquals(reciter, reciterOf(reciter.id))
            val track = Track(reciter, 2, 1, basmala = true)
            assertEquals(track, Track.parse(track.id))
            assertTrue(Recitation.url(index, track).startsWith("https://cdn.islamic.network/quran/audio/${reciter.kbps}/${reciter.id}/"))
        }
        assertEquals(RECITERS.first(), reciterOf("someone.unknown"))
        assertEquals("Mishary Alafasy\nKuveyt", RECITERS.first().listLabel())
        assertEquals("Türkçe meal", TURKISH_READING.listLabel())
    }

    @Test
    fun theArabicRecitationCanBeSpedUpButTheTurkishReadingCannot() {
        assertEquals(listOf(1f, 1.25f, 1.5f, 2f), SPEEDS)
        assertEquals(listOf("1×", "1,25×", "1,5×", "2×"), SPEEDS.map(::speedTitle))
        val fast = QuranChoices(speed = 1.5f)
        assertEquals(1.5f, fast.playSpeed, 0f)
        assertEquals(1f, fast.copy(voice = Voice.TURKISH).playSpeed, 0f)
        // Coming back to Arabic gives the speed back.
        assertEquals(1.5f, fast.copy(voice = Voice.TURKISH).copy(voice = Voice.ARABIC).playSpeed, 0f)
        assertEquals(1f, QuranChoices().playSpeed, 0f)
    }

    @Test
    fun aPlaceCanBeAskedForInSeveralWays() {
        assertEquals(VerseRef(2, 255), index.place("2:255"))
        assertEquals(VerseRef(2, 255), index.place("2 255"))
        assertEquals(VerseRef(2, 255), index.place("bakara 255"))
        assertEquals(VerseRef(3, 7), index.place("ali imran 7"))
        assertNull(index.place("2:300"))
        assertNull(index.place("115:1"))
        assertNull(index.place("bakara"))
        assertEquals(listOf(36), index.search("yasin").map { it.number })
        assertEquals(listOf(36), index.search("36").map { it.number })
        assertEquals(listOf(3), index.search("Âl-i İmrân").map { it.number })
        assertEquals(114, index.search("  ").size)
    }

    @Test
    fun theJuzOfAVerseIsKnown() {
        assertEquals(1, index.juzOf(VerseRef(2, 141)))
        assertEquals(2, index.juzOf(VerseRef(2, 142)))
        assertEquals(30, index.juzOf(VerseRef(114, 6)))
    }
}
