package com.namazim.app.quran

import com.namazim.app.data.QuranIndex
import com.namazim.app.data.SuraText
import com.namazim.app.data.VerseRef

/** What is read aloud; the other language stands on the screen beside it. */
enum class Voice(val title: String) { ARABIC("Arapça"), TURKISH("Türkçe") }

/** A recording of the whole Qur'an, one file a verse, on the Islamic Network's server (alquran.cloud). */
data class Reciter(val id: String, val name: String, val kbps: Int)

/** The Arabic recitations on offer; the first is the default. */
val RECITERS = listOf(
    Reciter("ar.alafasy", "Mishary Alafasy", 64),
    Reciter("ar.husary", "Mahmûd Halîl el-Husarî", 64),
    Reciter("ar.abdulbasitmurattal", "Abdulbâsit Abdussamed", 64),
    Reciter("ar.abdurrahmaansudais", "Abdurrahman es-Sudeys", 64),
    Reciter("ar.minshawi", "Muhammed Sıddîk el-Minşâvî", 128),
)

/** The Turkish reading of the Diyanet Vakfı meal. */
val TURKISH_READING = Reciter("tr.vakfi-audio", "Türkçe meal", 128)

fun reciterOf(id: String): Reciter =
    if (id == TURKISH_READING.id) TURKISH_READING else RECITERS.firstOrNull { it.id == id } ?: RECITERS.first()

/** One file to play. [basmala]: the opening words heard before the first verse of a surah. */
data class Track(val reciter: Reciter, val sura: Int, val verse: Int, val basmala: Boolean = false) {
    /** Names the track across the app and the playback service. */
    val id: String get() = "${reciter.id}/$sura/$verse/${if (basmala) "b" else "v"}"

    companion object {
        fun parse(id: String): Track? {
            val parts = id.split('/')
            if (parts.size != 4) return null
            val sura = parts[1].toIntOrNull()?.takeIf { it in 1..114 } ?: return null
            val verse = parts[2].toIntOrNull()?.takeIf { it >= 1 } ?: return null
            return Track(reciterOf(parts[0]), sura, verse, parts[3] == "b")
        }
    }
}

object Recitation {
    private const val AUDIO = "https://cdn.islamic.network/quran/audio"

    /** Fâtiha has the basmala as its first verse and Tevbe has none; no other recording file carries it. */
    fun hasOpening(sura: Int): Boolean = sura != 1 && sura != 9

    /**
     * The files of one surah in order. The Turkish reading repeats a merged meaning under each of its verses, so
     * only the first of them is played.
     */
    fun tracks(reciter: Reciter, text: SuraText, sura: Int): List<Track> {
        val verses = (1..text.arabic.size)
            .filterNot { reciter == TURKISH_READING && text.continues(it) }
            .map { Track(reciter, sura, it) }
        return if (hasOpening(sura)) listOf(Track(reciter, sura, 1, basmala = true)) + verses else verses
    }

    /** Where to begin in [tracks] to hear from [verse] on: the basmala when starting at the top. */
    fun startIndex(tracks: List<Track>, verse: Int): Int =
        if (verse <= 1) 0 else tracks.indexOfLast { !it.basmala && it.verse <= verse }.coerceAtLeast(0)

    fun url(index: QuranIndex, track: Track): String {
        // The basmala is Fâtiha's first verse, which is file number 1.
        val number = if (track.basmala) 1 else index.number(VerseRef(track.sura, track.verse))
        return "$AUDIO/${track.reciter.kbps}/${track.reciter.id}/$number.mp3"
    }
}
