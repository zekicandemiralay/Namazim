package com.namazim.app.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.namazim.app.core.Qibla
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.util.Locale
import kotlin.coroutines.resume

/** Finding where the phone is, and searching places by name. No Google Play Services needed. */
object Locations {
    val TURKISH: Locale = Locale.forLanguageTag("tr-TR")
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Any location permission: approximate is enough for prayer times. */
    fun hasPermission(context: Context): Boolean =
        granted(context, Manifest.permission.ACCESS_COARSE_LOCATION) || hasPrecise(context)

    /** "Precise" location: needed for GPS and for positions better than a couple of kilometres. */
    fun hasPrecise(context: Context): Boolean = granted(context, Manifest.permission.ACCESS_FINE_LOCATION)

    private fun granted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun isEnabled(context: Context): Boolean =
        LocationManagerCompat.isLocationEnabled(context.getSystemService(LocationManager::class.java))

    /** The device's position with a name for it; null if it can't be found. Any recent fix will do. */
    suspend fun current(context: Context): Place? {
        val fix = fix(context, maxAgeMs = 15 * 60_000L, goodEnoughM = 5_000f) ?: return null
        return name(context, fix.latitude, fix.longitude)
    }

    /**
     * A reading of where the phone is, without a place name (so nothing waits for the address service).
     *
     * A saved reading is used if it is at most [maxAgeMs] old and within [goodEnoughM]. Otherwise every
     * available source is asked at once, and the first reading within [goodEnoughM] wins; if none gets
     * there before [timeoutMs], the most accurate one seen is returned. Null when nothing can be found.
     */
    suspend fun fix(context: Context, maxAgeMs: Long, goodEnoughM: Float, timeoutMs: Long = 12_000): Fix? {
        if (!hasPermission(context)) return null
        val manager = context.getSystemService(LocationManager::class.java)
        val saved = savedFixes(manager)
        val now = SystemClock.elapsedRealtime()
        saved.filter { Fix.reusable(it, now, maxAgeMs, goodEnoughM) }.minByOrNull { it.accuracyM }?.let { return it }

        val enabled = manager.getProviders(true)
        val sources = buildList {
            if (Build.VERSION.SDK_INT >= 31) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.GPS_PROVIDER)
        }.filter { it in enabled }

        var best: Fix? = null
        if (sources.isNotEmpty()) {
            withTimeoutOrNull(timeoutMs) {
                coroutineScope {
                    val readings = Channel<Fix?>(sources.size)
                    val requests = sources.map { source -> launch { readings.send(request(manager, context, source)) } }
                    repeat(sources.size) {
                        val reading = readings.receive()
                        if (reading != null) {
                            val candidate = Fix.better(best, reading)
                            best = candidate
                            if (candidate.accuracyM <= goodEnoughM) {
                                requests.forEach { it.cancel() }
                                return@coroutineScope
                            }
                        }
                    }
                }
            }
        }
        // Nothing new in time: an older saved reading is still better than none.
        return best ?: saved.maxByOrNull { it.takenAtMs }
    }

    @SuppressLint("MissingPermission")
    private fun savedFixes(manager: LocationManager): List<Fix> = manager.allProviders.mapNotNull { provider ->
        runCatching { manager.getLastKnownLocation(provider) }.getOrNull()?.toFix()
    }

    private fun Location.toFix() = Fix(
        latitude = latitude,
        longitude = longitude,
        accuracyM = if (hasAccuracy()) accuracy else Fix.UNKNOWN_ACCURACY_M,
        takenAtMs = elapsedRealtimeNanos / 1_000_000,
    )

    /** One reading from one source; null if that source can't give one. */
    @SuppressLint("MissingPermission")
    private suspend fun request(manager: LocationManager, context: Context, source: String): Fix? =
        suspendCancellableCoroutine { cont ->
            try {
                if (Build.VERSION.SDK_INT >= 30) {
                    val cancel = CancellationSignal()
                    cont.invokeOnCancellation { cancel.cancel() }
                    manager.getCurrentLocation(source, cancel, context.mainExecutor) { location ->
                        if (cont.isActive) cont.resume(location?.toFix())
                    }
                } else {
                    val listener = object : LocationListener {
                        override fun onLocationChanged(location: Location) {
                            if (cont.isActive) cont.resume(location.toFix())
                        }

                        @Deprecated("Needed below Android 10")
                        @Suppress("OVERRIDE_DEPRECATION")
                        override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) = Unit
                        override fun onProviderEnabled(provider: String) = Unit
                        override fun onProviderDisabled(provider: String) = Unit
                    }
                    cont.invokeOnCancellation { manager.removeUpdates(listener) }
                    @Suppress("DEPRECATION")
                    manager.requestSingleUpdate(source, listener, Looper.getMainLooper())
                }
            } catch (_: SecurityException) {
                // Only approximate location is allowed: GPS is not available to the app.
                if (cont.isActive) cont.resume(null)
            } catch (_: IllegalArgumentException) {
                if (cont.isActive) cont.resume(null)
            }
        }

    /** Names a position, giving up on the phone's address service after a while. */
    suspend fun name(context: Context, latitude: Double, longitude: Double): Place {
        // The phone's address service can hang without a connection: give up on the name after a while.
        val named = background.async { describe(context, latitude, longitude) }
        return withTimeoutOrNull(8_000) { named.await() }
            ?: withContext(Dispatchers.IO) { describe(context, latitude, longitude, geocode = false) }
    }

    /** Names a position: the phone's geocoder, else the nearest province centre. */
    fun describe(context: Context, latitude: Double, longitude: Double, geocode: Boolean = true): Place {
        val address = if (!geocode) null else runCatching {
            @Suppress("DEPRECATION")
            Geocoder(context, TURKISH).getFromLocation(latitude, longitude, 1)?.firstOrNull()
        }.getOrNull()
        val district = address?.subAdminArea ?: address?.locality ?: address?.subLocality
        val province = address?.adminArea
        val name: String?
        val detail: String
        if (district != null) {
            name = district
            detail = listOfNotNull(province, address?.countryName).filter { it != district }.joinToString(", ")
        } else {
            name = province
            detail = address?.countryName.orEmpty()
        }
        if (name != null) return Place(name, detail, latitude, longitude, fromDevice = true)

        val nearest = Content.provinces(context)
            .map { it to Qibla.distanceKm(latitude, longitude, it.latitude, it.longitude) }
            .minByOrNull { it.second }
        return if (nearest != null && nearest.second < 150) {
            Place(nearest.first.name, "Türkiye", latitude, longitude, fromDevice = true)
        } else {
            Place("Konumum", "", latitude, longitude, fromDevice = true)
        }
    }

    /** Places in the whole world by name, from Open-Meteo's geocoder. */
    suspend fun search(query: String): List<Place> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.length < 2) return@withContext emptyList()
        val answer = JSONObject(
            Http.get(
                "https://geocoding-api.open-meteo.com/v1/search",
                listOf("name" to q, "count" to "15", "language" to "tr", "format" to "json"),
            ),
        )
        val results = answer.optJSONArray("results") ?: return@withContext emptyList()
        (0 until results.length()).map { i ->
            val r = results.getJSONObject(i)
            val name = r.getString("name")
            Place(
                name = name,
                detail = listOf(r.optString("admin1"), r.optString("country"))
                    .filter { it.isNotBlank() && it != name }.joinToString(", "),
                latitude = r.getDouble("latitude"),
                longitude = r.getDouble("longitude"),
                fromDevice = false,
                zone = r.optString("timezone"),
            )
        }
    }
}
