package com.namazim.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** A place in the Qur'an. */
data class VerseRef(val sura: Int, val verse: Int)

data class SuraInfo(val number: Int, val name: String, val verses: Int, val meccan: Boolean)

/** The list of surahs, where each juz begins and which verses call for a prostration. */
class QuranIndex(val suras: List<SuraInfo>, val juz: List<VerseRef>, val sajda: Set<VerseRef>) {
    /** `before[i]`: how many verses precede surah `i + 1`. */
    private val before = suras.runningFold(0) { sum, sura -> sum + sura.verses }

    fun sura(number: Int): SuraInfo = suras[number - 1]

    /** 1..6236: the number the audio files are named by. */
    fun number(ref: VerseRef): Int = before[ref.sura - 1] + ref.verse

    fun juzOf(ref: VerseRef): Int =
        juz.indexOfLast { it.sura < ref.sura || (it.sura == ref.sura && it.verse <= ref.verse) } + 1

    /** The surahs matching what was typed: a number or a part of the name, with or without its accents. */
    fun search(query: String): List<SuraInfo> {
        val wanted = simplify(query)
        if (wanted.isEmpty()) return suras
        wanted.toIntOrNull()?.let { number -> return suras.filter { it.number == number } }
        return suras.filter { wanted in simplify(it.name) }
    }

    /** "2:255", "2 255" or "bakara 255" as a place; null when it is not one. */
    fun place(query: String): VerseRef? {
        val match = Regex("""^\s*(.+?)\s*(?:[:.]|\s)\s*(\d{1,3})\s*$""").find(query) ?: return null
        val (first, verse) = match.destructured
        val sura = first.trim().toIntOrNull()?.takeIf { it in 1..suras.size }
            ?: suras.singleOrNull { simplify(it.name) == simplify(first) }?.number
            ?: return null
        return VerseRef(sura, verse.toInt()).takeIf { it.verse in 1..sura(sura).verses }
    }

    companion object {
        private val TURKISH = Locale("tr", "TR")

        /** "Âl-i İmrân" and "ali imran" are the same thing to someone typing on a phone. */
        fun simplify(text: String): String = text.lowercase(TURKISH)
            .replace('â', 'a').replace('î', 'i').replace('û', 'u').replace('ı', 'i')
            .filter { it.isLetterOrDigit() }

        fun parse(json: String): QuranIndex {
            val o = JSONObject(json)
            fun refs(key: String) = o.getJSONArray(key).let { a ->
                (0 until a.length()).map { i -> a.getJSONArray(i).let { VerseRef(it.getInt(0), it.getInt(1)) } }
            }
            val suras = o.getJSONArray("suras").let { a ->
                (0 until a.length()).map { i ->
                    a.getJSONObject(i).let { SuraInfo(i + 1, it.getString("name"), it.getInt("verses"), it.getBoolean("meccan")) }
                }
            }
            return QuranIndex(suras, refs("juz"), refs("sajda").toSet())
        }
    }
}

/** One surah, verse by verse: the Arabic and the meaning (Diyanet Vakfı, the one the Turkish recording reads). */
class SuraText(val arabic: List<String>, val meaning: List<String>) {
    /** The meaning renders a few verses together and repeats it under each; true for the repeats. */
    fun continues(verse: Int): Boolean = verse > 1 && meaning[verse - 1] == meaning[verse - 2]

    companion object {
        fun parse(json: String): SuraText {
            val o = JSONObject(json)
            fun strings(a: JSONArray) = (0 until a.length()).map { a.getString(it) }
            return SuraText(strings(o.getJSONArray("ar")), strings(o.getJSONArray("tr")))
        }
    }
}

/** The whole Qur'an as it ships with the app (built by tools/content.py). */
object Quran {
    private var index: QuranIndex? = null

    /** The last few surahs read, so turning back and forth costs nothing. */
    private val texts = object : LinkedHashMap<Int, SuraText>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, SuraText>) = size > 6
    }

    private fun read(context: Context, name: String) =
        context.assets.open("quran/$name").bufferedReader().use { it.readText() }

    @Synchronized
    fun index(context: Context): QuranIndex =
        index ?: QuranIndex.parse(read(context, "index.json")).also { index = it }

    @Synchronized
    fun sura(context: Context, number: Int): SuraText =
        texts.getOrPut(number) { SuraText.parse(read(context, String.format(Locale.ROOT, "%03d.json", number))) }
}
