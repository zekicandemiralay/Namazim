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
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.namazim.app.core.Qibla
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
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

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    fun isEnabled(context: Context): Boolean =
        LocationManagerCompat.isLocationEnabled(context.getSystemService(LocationManager::class.java))

    /** The device's position with a name for it; null if it can't be found. */
    /** [fresh] skips a recent saved fix and asks the phone for a new one (for distances that must be exact). */
    suspend fun current(context: Context, fresh: Boolean = false): Place? {
        if (!hasPermission(context)) return null
        val location = locate(context, fresh) ?: return null
        // The phone's address service can hang without a connection: give up on the name after a while.
        val named = background.async { describe(context, location.latitude, location.longitude) }
        return withTimeoutOrNull(8_000) { named.await() }
            ?: withContext(Dispatchers.IO) { describe(context, location.latitude, location.longitude, geocode = false) }
    }

    @SuppressLint("MissingPermission")
    private suspend fun locate(context: Context, fresh: Boolean): Location? {
        val manager = context.getSystemService(LocationManager::class.java)
        fun lastKnown(): Location? = manager.allProviders
            .mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
        // A position from the last quarter hour is more than good enough for prayer times.
        if (!fresh) lastKnown()?.takeIf { System.currentTimeMillis() - it.time < 15 * 60_000L }?.let { return it }
        val enabled = manager.getProviders(true)
        val wanted = buildList {
            if (Build.VERSION.SDK_INT >= 31) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.GPS_PROVIDER)
        }.filter { it in enabled }

        for (provider in wanted) {
            val fix = withTimeoutOrNull(12_000) {
                suspendCancellableCoroutine<Location?> { cont ->
                    try {
                        if (Build.VERSION.SDK_INT >= 30) {
                            val cancel = CancellationSignal()
                            cont.invokeOnCancellation { cancel.cancel() }
                            manager.getCurrentLocation(provider, cancel, context.mainExecutor) { cont.resume(it) }
                        } else {
                            val listener = object : LocationListener {
                                override fun onLocationChanged(location: Location) {
                                    if (cont.isActive) cont.resume(location)
                                }

                                @Deprecated("Needed below Android 10")
                                @Suppress("OVERRIDE_DEPRECATION")
                                override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) = Unit
                                override fun onProviderEnabled(provider: String) = Unit
                                override fun onProviderDisabled(provider: String) = Unit
                            }
                            cont.invokeOnCancellation { manager.removeUpdates(listener) }
                            @Suppress("DEPRECATION")
                            manager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
                        }
                    } catch (_: SecurityException) {
                        cont.resume(null)
                    } catch (_: IllegalArgumentException) {
                        cont.resume(null)
                    }
                }
            }
            if (fix != null) return fix
        }
        return lastKnown()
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
