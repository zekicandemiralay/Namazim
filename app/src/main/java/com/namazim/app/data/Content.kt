package com.namazim.app.data

import android.content.Context
import com.namazim.app.wallpaper.Backdrop
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** When a reading fits best; most have no particular time. */
enum class Occasion { MORNING, NIGHT, FRIDAY }

private fun occasion(tag: String): Occasion? = when (tag) {
    "sabah" -> Occasion.MORNING
    "gece" -> Occasion.NIGHT
    "cuma" -> Occasion.FRIDAY
    else -> null
}

data class Ayet(val ref: String, val text: String, val arabic: String, val occasion: Occasion? = null)

data class Hadis(
    val number: Int,
    val text: String,
    val short: String,
    val source: String,
    val ref: String,
    val occasion: Occasion? = null,
) {
    /** The reference with the collection it was narrated in, when the book names one. */
    val fullRef: String get() = if (source.isBlank()) ref else "$ref · $source"
}

data class Dua(
    val id: String,
    val title: String,
    val ref: String,
    val repeat: Int,
    val arabic: String,
    val reading: String,
    val text: String,
)

data class Province(val name: String, val latitude: Double, val longitude: Double)

/** The texts, pictures and province list that ship with the app. */
object Content {
    private val cache = HashMap<String, List<Any>>()

    @Suppress("UNCHECKED_CAST")
    @Synchronized
    private fun <T : Any> load(context: Context, name: String, item: (JSONObject) -> T): List<T> =
        cache.getOrPut(name) {
            val array = JSONArray(context.assets.open(name).bufferedReader().use { it.readText() })
            (0 until array.length()).map { item(array.getJSONObject(it)) }
        } as List<T>

    fun ayets(context: Context): List<Ayet> = load(context, "ayet.json") {
        Ayet(it.getString("ref"), it.getString("tr"), it.getString("ar"), occasion(it.optString("when")))
    }

    fun hadis(context: Context): List<Hadis> = load(context, "hadis.json") {
        Hadis(
            it.getInt("no"), it.getString("text"), it.getString("short"), it.getString("source"), it.getString("ref"),
            occasion(it.optString("when")),
        )
    }

    fun duas(context: Context): List<Dua> = load(context, "dua.json") {
        Dua(
            it.getString("id"), it.getString("title"), it.getString("ref"), it.getInt("repeat"),
            it.getString("ar"), it.getString("okunus"), it.getString("tr"),
        )
    }

    /** The pictures the person can choose from; the first is the default. */
    fun backdrops(context: Context): List<Backdrop> = load(context, "scenes.json", Backdrop::parse)

    fun backdrop(context: Context, id: String): Backdrop = backdrops(context).let { all -> all.firstOrNull { it.id == id } ?: all.first() }

    /** The picture to show on [date]: the person's own, or in [BackdropMode.AUTO] the day's. */
    fun backdropOn(context: Context, settings: Settings, date: LocalDate): Backdrop =
        pickBackdrop(backdrops(context), settings.backdrop, settings.backdropMode, date.toEpochDay())

    /** [all] in the order shown; the first is the starting picture. Pure, so that it can be tested. */
    fun pickBackdrop(all: List<Backdrop>, chosen: String, mode: BackdropMode, epochDay: Long): Backdrop =
        if (mode == BackdropMode.AUTO) {
            all[Math.floorMod(epochDay * stride(all.size), all.size.toLong()).toInt()]
        } else {
            all.firstOrNull { it.id == chosen } ?: all.first()
        }

    fun provinces(context: Context): List<Province> = load(context, "iller.json") {
        Province(it.getString("name"), it.getDouble("lat"), it.getDouble("lon"))
    }

    /**
     * The ayet or hadis to show on a day. Items without an occasion take turns, one a day, and all
     * are shown before any comes back. When there is an [occasion], the items made for it take over:
     * every Friday, and every other day for morning and night (there are few of those).
     * [offset] is the "next" button: it walks on through the everyday ones.
     */
    fun <T> pick(items: List<T>, occasionOf: (T) -> Occasion?, epochDay: Long, occasion: Occasion?, offset: Int = 0): T {
        if (offset == 0 && occasion != null) {
            val fitting = items.filter { occasionOf(it) == occasion }
            val turn = when {
                occasion == Occasion.FRIDAY -> Math.floorDiv(epochDay, 7L)
                Math.floorMod(epochDay, 2L) == 0L -> Math.floorDiv(epochDay, 2L)
                else -> null
            }
            if (turn != null && fitting.isNotEmpty()) return fitting[Math.floorMod(turn, fitting.size.toLong()).toInt()]
        }
        val everyday = items.filter { occasionOf(it) == null }
        return everyday[Math.floorMod((epochDay + offset) * stride(everyday.size), everyday.size.toLong()).toInt()]
    }

    /**
     * How far to move through a list each day: a step with no common divisor with the size visits
     * every item once, and one near the golden section keeps neighbouring days far apart.
     */
    fun stride(size: Int): Int {
        tailrec fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)
        var step = (size * 0.618).toInt().coerceAtLeast(1)
        while (gcd(step, size) != 1) step++
        return step
    }

    /**
     * Which item of a short list to show. The step of 7 keeps neighbouring days from showing
     * neighbouring items.
     */
    fun rotation(epochDay: Long, slot: Int, offset: Int, size: Int): Int =
        Math.floorMod(epochDay * 7 + slot + offset, size.toLong()).toInt()
}
