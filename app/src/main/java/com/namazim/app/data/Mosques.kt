package com.namazim.app.data

import com.namazim.app.core.Qibla
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.Locale

/** A mosque from OpenStreetMap, with its distance from where the search started. */
data class Mosque(
    val name: String,
    val address: String,
    val phone: String,
    val latitude: Double,
    val longitude: Double,
    val distanceKm: Double,
)

/**
 * Mosques around a position from OpenStreetMap's Overpass service (© OpenStreetMap contributors, ODbL).
 * The exact position is sent, so the distances and the nearest mosque are exact.
 */
object Mosques {
    /**
     * Public Overpass servers, tried in order. Any of them may be busy (502/504) or have a broken
     * database while still answering 200 with an HTML error page, so the next one is tried.
     */
    private val ENDPOINTS = listOf(
        "https://overpass-api.de/api/interpreter",
        "https://overpass.openstreetmap.fr/api/interpreter",
        "https://overpass.kumi.systems/api/interpreter",
    )
    /**
     * Smallest ring first. Overpass returns an arbitrary [FETCH_LIMIT] matches when there are more, so
     * only a ring that is not cut short gives the exact nearest mosques.
     */
    private val RINGS_M = listOf(500, 1_500, 4_000, 10_000)
    private const val FEW = 10
    private const val FETCH_LIMIT = 200
    private const val SHOW_LIMIT = 60
    private const val CACHE_MS = 10 * 60_000L
    private const val CACHE_SIZE = 20
    private const val TIMEOUT_MS = 40_000

    private class Cached(val at: Long, val json: String)

    private val cache = LinkedHashMap<String, Cached>()

    /** Mosques nearest to [latitude], [longitude], closest first. Throws when the service can't be reached. */
    suspend fun near(latitude: Double, longitude: Double): List<Mosque> = withContext(Dispatchers.IO) {
        var found: List<Mosque> = emptyList()
        for (radius in RINGS_M) {
            val body = fetch(latitude, longitude, radius)
            val count = JSONObject(body).optJSONArray("elements")?.length() ?: 0
            found = parse(body, latitude, longitude)
            // Cut short: a dense area, so this is the closest set Overpass gave; a wider ring would be cut too.
            if (count >= FETCH_LIMIT) return@withContext found
            if (found.size >= FEW) return@withContext found
        }
        found
    }

    private fun fetch(latitude: Double, longitude: Double, radiusM: Int): String {
        // Cache by about 100 m, so standing or walking a little does not ask the server again.
        val key = String.format(Locale.ROOT, "%.3f,%.3f,%d", latitude, longitude, radiusM)
        val now = System.currentTimeMillis()
        synchronized(cache) { cache[key]?.takeIf { now - it.at < CACHE_MS }?.let { return it.json } }
        val query = query(latitude, longitude, radiusM)
        var failure: Exception? = null
        for (endpoint in ENDPOINTS) {
            val body = try {
                Http.get(endpoint, listOf("data" to query), timeoutMs = TIMEOUT_MS).also {
                    check(!JSONObject(it).has("remark")) { "Overpass remark" }
                }
            } catch (e: Exception) {
                failure = e
                continue
            }
            synchronized(cache) {
                cache[key] = Cached(now, body)
                while (cache.size > CACHE_SIZE) cache.remove(cache.keys.first())
            }
            return body
        }
        throw failure ?: IllegalStateException("No Overpass server answered")
    }

    internal fun query(latitude: Double, longitude: Double, radiusM: Int): String {
        val around = String.format(Locale.ROOT, "around:%d,%.5f,%.5f", radiusM, latitude, longitude)
        return """
            [out:json][timeout:30];
            (
              nwr($around)["amenity"="place_of_worship"]["religion"="muslim"];
              nwr($around)["building"="mosque"];
            );
            out center $FETCH_LIMIT;
        """.trimIndent()
    }

    /** Turns Overpass's JSON into mosques sorted by distance from ([fromLatitude], [fromLongitude]). */
    internal fun parse(json: String, fromLatitude: Double, fromLongitude: Double): List<Mosque> {
        val root = JSONObject(json)
        // Overpass reports a busy or timed-out query with a "remark" instead of an error status.
        check(!root.has("remark")) { "Overpass: ${root.optString("remark")}" }
        val elements = root.optJSONArray("elements") ?: return emptyList()
        val found = ArrayList<Mosque>(elements.length())
        for (i in 0 until elements.length()) {
            val element = elements.getJSONObject(i)
            // Nodes carry lat/lon themselves; ways and relations get a "center" from "out center".
            val point = element.optJSONObject("center") ?: element
            val latitude = point.optDouble("lat", Double.NaN)
            val longitude = point.optDouble("lon", Double.NaN)
            if (latitude.isNaN() || longitude.isNaN()) continue
            val tags = element.optJSONObject("tags") ?: JSONObject()
            found += Mosque(
                name = tags.text("name").ifBlank { tags.text("name:tr") }.ifBlank { "İsimsiz cami" },
                address = address(tags),
                phone = tags.text("phone").ifBlank { tags.text("contact:phone") },
                latitude = latitude,
                longitude = longitude,
                distanceKm = Qibla.distanceKm(fromLatitude, fromLongitude, latitude, longitude),
            )
        }
        return found.sortedBy { it.distanceKm }.take(SHOW_LIMIT)
    }

    private fun address(tags: JSONObject): String {
        val street = listOf(tags.text("addr:street"), tags.text("addr:housenumber")).filter { it.isNotBlank() }.joinToString(" ")
        return listOf(
            street,
            tags.text("addr:neighbourhood").ifBlank { tags.text("addr:suburb") },
            tags.text("addr:district").ifBlank { tags.text("addr:city") },
        ).filter { it.isNotBlank() }.joinToString(", ")
    }

    private fun JSONObject.text(key: String): String = optString(key, "").trim()
}
