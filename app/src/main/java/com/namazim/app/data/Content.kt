package com.namazim.app.data

import android.content.Context
import com.namazim.app.wallpaper.Backdrop
import org.json.JSONArray
import org.json.JSONObject

data class Ayet(val ref: String, val text: String, val arabic: String)

data class Hadis(val number: Int, val text: String, val short: String, val source: String, val ref: String) {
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
        Ayet(it.getString("ref"), it.getString("tr"), it.getString("ar"))
    }

    fun hadis(context: Context): List<Hadis> = load(context, "hadis.json") {
        Hadis(it.getInt("no"), it.getString("text"), it.getString("short"), it.getString("source"), it.getString("ref"))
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

    fun provinces(context: Context): List<Province> = load(context, "iller.json") {
        Province(it.getString("name"), it.getDouble("lat"), it.getDouble("lon"))
    }

    /**
     * Which item of a list to show: moves on with every vakit and, by hand, with [offset].
     * The step of 7 keeps neighbouring days from showing neighbouring items.
     */
    fun rotation(epochDay: Long, slot: Int, offset: Int, size: Int): Int =
        Math.floorMod(epochDay * 7 + slot + offset, size.toLong()).toInt()
}
