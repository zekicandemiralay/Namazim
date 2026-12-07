package com.namazim.app.data

import com.namazim.app.core.Qibla
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.onTimeout
import kotlinx.coroutines.selects.select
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
 * Asks [sources] without sitting out a slow one: the next is asked as soon as one fails, or alongside it after
 * [patienceMs]. The first answer wins and the rest are left to finish unheard. Throws the last failure when
 * none answers.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal suspend fun <S> firstAnswer(
    sources: List<S>,
    patienceMs: Long,
    scope: CoroutineScope,
    ask: (S) -> String,
): Pair<S, String> {
    val answers = Channel<Pair<S, Result<String>>>(sources.size)
    var asked = 0
    var waiting = 0
    var failure: Throwable? = null
    fun askNext() {
        val source = sources[asked++]
        waiting++
        scope.launch { answers.send(source to runCatching { ask(source) }) }
    }
    askNext()
    while (waiting > 0) {
        val answer = select<Pair<S, Result<String>>?> {
            answers.onReceive { it }
            if (asked < sources.size) onTimeout(patienceMs) { null }
        }
        if (answer == null) {
            askNext()
            continue
        }
        waiting--
        val (source, result) = answer
        result.onSuccess { return source to it }
        failure = result.exceptionOrNull()
        if (asked < sources.size) askNext()
    }
    throw failure ?: IllegalStateException("Nobody to ask")
}

/**
 * Mosques around a position from OpenStreetMap's Overpass service (© OpenStreetMap contributors, ODbL).
 * The exact position is sent, so the distances and the nearest mosque are exact.
 */
object Mosques {
    /**
     * Public Overpass servers. Any of them may be slow, busy (502/504) or have a broken database while still
     * answering 200 with an HTML error page, so another one is asked as well.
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
    private val RINGS_M = listOf(1_000, 3_000, 10_000)
    /** How many mosques are listed; a ring holding this many is wide enough. */
    private const val SHOW_LIMIT = 5
    private const val FETCH_LIMIT = 200
    private const val CACHE_MS = 10 * 60_000L
    private const val CACHE_SIZE = 20
    private const val TIMEOUT_MS = 20_000
    /** How long one server has before the next is asked too. */
    private const val PATIENCE_MS = 3_000L

    private class Cached(val at: Long, val json: String)

    private val cache = LinkedHashMap<String, Cached>()

    /** Requests outlive a search: a server that lost the race may still be sending. */
    private val requests = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** The server that answered last: asked first next time. */
    @Volatile
    private var preferred = ENDPOINTS.first()

    /** The mosques nearest to [latitude], [longitude], closest first. Throws when no server can be reached. */
    suspend fun near(latitude: Double, longitude: Double): List<Mosque> =
        withContext(Dispatchers.IO) { widen(latitude, longitude) { fetch(latitude, longitude, it) } }

    /** Asks for wider and wider rings until there are enough; [ask] returns the server's answer for a radius. */
    internal suspend fun widen(latitude: Double, longitude: Double, ask: suspend (Int) -> String): List<Mosque> {
        var found: List<Mosque> = emptyList()
        for (radius in RINGS_M) {
            val body = try {
                ask(radius)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The servers limit how often they are asked. What a narrower ring found is still the nearest
                // there is: show that rather than nothing.
                if (found.isEmpty()) throw e
                break
            }
            val count = JSONObject(body).optJSONArray("elements")?.length() ?: 0
            found = parse(body, latitude, longitude)
            // Cut short: a dense area, so this is the closest set Overpass gave; a wider ring would be cut too.
            if (count >= FETCH_LIMIT || found.size >= SHOW_LIMIT) break
        }
        return found
    }

    private suspend fun fetch(latitude: Double, longitude: Double, radiusM: Int): String {
        // Cache by about 100 m, so standing or walking a little does not ask the server again.
        val key = String.format(Locale.ROOT, "%.3f,%.3f,%d", latitude, longitude, radiusM)
        val now = System.currentTimeMillis()
        synchronized(cache) { cache[key]?.takeIf { now - it.at < CACHE_MS }?.let { return it.json } }
        val query = query(latitude, longitude, radiusM)
        val order = ENDPOINTS.sortedByDescending { it == preferred }
        val (endpoint, body) = firstAnswer(order, PATIENCE_MS, requests) { endpoint ->
            Http.get(endpoint, listOf("data" to query), timeoutMs = TIMEOUT_MS).also {
                check(!JSONObject(it).has("remark")) { "Overpass remark" }
            }
        }
        preferred = endpoint
        synchronized(cache) {
            cache[key] = Cached(now, body)
            while (cache.size > CACHE_SIZE) cache.remove(cache.keys.first())
        }
        return body
    }

    internal fun query(latitude: Double, longitude: Double, radiusM: Int): String {
        val around = String.format(Locale.ROOT, "around:%d,%.5f,%.5f", radiusM, latitude, longitude)
        return """
            [out:json][timeout:15];
            (
              nwr($around)["amenity"="place_of_worship"]["religion"="muslim"];
              nwr($around)["building"="mosque"];
            );
            out center $FETCH_LIMIT;
        """.trimIndent()
    }

    /** Turns Overpass's JSON into the nearest mosques to ([fromLatitude], [fromLongitude]), closest first. */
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
