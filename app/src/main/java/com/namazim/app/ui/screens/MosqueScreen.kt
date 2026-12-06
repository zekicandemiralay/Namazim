package com.namazim.app.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.namazim.app.app
import com.namazim.app.data.Locations
import com.namazim.app.data.Mosque
import com.namazim.app.data.Mosques
import com.namazim.app.data.Place
import com.namazim.app.ui.Line
import com.namazim.app.ui.Page
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

private enum class Status { Looking, Ready, Failed }

private fun say(context: Context, message: String) {
    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
}

internal fun distanceText(km: Double): String =
    if (km < 1) "${(km * 1000).roundToInt()} m" else String.format(Locations.TURKISH, "%.1f km", km)

/** Opens Google Maps with the mosque as the destination; the browser is the fallback. */
private fun directions(context: Context, mosque: Mosque) {
    val url = String.format(Locale.ROOT, "https://www.google.com/maps/dir/?api=1&destination=%.6f,%.6f", mosque.latitude, mosque.longitude)
    val uri = Uri.parse(url)
    val inMaps = runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage("com.google.android.apps.maps"))
    }.isSuccess
    if (!inMaps) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
            .onFailure { say(context, "Yol tarifi açılamadı. Google Haritalar yüklü olmayabilir.") }
    }
}

/** Searches Google Maps for mosques around a position, for areas the map data doesn't cover. */
private fun searchInMaps(context: Context, place: Place) {
    val uri = Uri.parse(String.format(Locale.ROOT, "geo:%.6f,%.6f?q=cami", place.latitude, place.longitude))
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
        .onFailure { say(context, "Harita uygulaması açılamadı.") }
}

private fun callMosque(context: Context, phone: String) {
    val number = phone.substringBefore(';').trim()
    runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null))) }
        .onFailure { say(context, "Telefon uygulaması açılamadı.") }
}

private fun openAppSettings(context: Context) {
    val uri = Uri.fromParts("package", context.packageName, null)
    runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri)) }
}

private fun openAttribution(context: Context) {
    val uri = Uri.parse("https://www.openstreetmap.org/copyright")
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
}

@Composable
private fun MosqueRow(mosque: Mosque, nearest: Boolean, onDirections: () -> Unit, onCall: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(mosque.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val detail = listOf(distanceText(mosque.distanceKm), mosque.address).filter { it.isNotBlank() }.joinToString(" · ")
            Text(
                if (nearest) "En yakın · $detail" else detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (onCall != null) {
            IconButton(onClick = onCall) { Icon(Icons.Filled.Phone, "Ara", tint = MaterialTheme.colorScheme.primary) }
        }
        IconButton(onClick = onDirections) {
            Icon(Icons.Filled.Directions, "Yol tarifi", tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
fun MosqueScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.app
    val scope = rememberCoroutineScope()
    var origin by remember { mutableStateOf<Place?>(null) }
    var mosques by remember { mutableStateOf<List<Mosque>>(emptyList()) }
    var status by remember { mutableStateOf(Status.Looking) }
    var locating by remember { mutableStateOf(false) }
    var exact by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf<Job?>(null) }
    // How far off the position may be, in metres; null when the search starts from the saved place.
    var accuracy by remember { mutableStateOf<Float?>(null) }
    var precise by remember { mutableStateOf(Locations.hasPrecise(context)) }
    // The permission is asked for once on opening; after that only the button asks again.
    var asked by rememberSaveable { mutableStateOf(false) }

    fun search(from: Place, isExact: Boolean = false, accuracyM: Float? = null) {
        origin = from
        exact = isExact
        accuracy = accuracyM
        status = Status.Looking
        // Only the newest search may fill the list: a slower older one must not overwrite it.
        searching?.cancel()
        searching = scope.launch {
            runCatching { Mosques.near(from.latitude, from.longitude) }
                .onSuccess {
                    mosques = it
                    status = Status.Ready
                }
                .onFailure {
                    if (it !is CancellationException) {
                        mosques = emptyList()
                        status = Status.Failed
                    }
                }
        }
    }

    fun locate() {
        if (!Locations.isEnabled(context)) {
            say(context, "Telefonun konum servisi kapalı. Açıp tekrar deneyin.")
            return
        }
        scope.launch {
            locating = true
            // A recent accurate reading is reused (walking a minute moves under 100 m); otherwise ask the phone.
            val fix = Locations.fix(context.applicationContext, maxAgeMs = 45_000, goodEnoughM = 50f)
            locating = false
            if (fix == null) {
                say(context, "Anlık konum alınamadı; kayıtlı yer kullanılıyor.")
                search(app.settings.value.place)
                return@launch
            }
            // Search at once; the place name arrives later so the list never waits for the address service.
            val here = Place("Anlık konumunuz", "", fix.latitude, fix.longitude, fromDevice = true)
            search(here, isExact = true, accuracyM = fix.accuracyM)
            scope.launch {
                val named = Locations.name(context.applicationContext, fix.latitude, fix.longitude)
                if (origin?.latitude == here.latitude && origin?.longitude == here.longitude) origin = named
            }
        }
    }

    var upgrading by remember { mutableStateOf(false) }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        precise = Locations.hasPrecise(context)
        if (Locations.hasPermission(context)) {
            locate()
            if (upgrading && !precise) {
                // The system won't ask again: the person can still allow it in the app's settings.
                say(context, "Ayarlar > İzinler > Konum'dan \"Tam konum kullan\"ı açın.")
                openAppSettings(context)
            }
        } else {
            say(context, "Konum izni verilmedi. Kayıtlı yer için arama yapılıyor.")
        }
        upgrading = false
    }

    fun askPermission() {
        permissions.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    // Back from the app's settings with precise location switched on: look up the position again.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && !precise && Locations.hasPrecise(context)) {
                precise = true
                if (Locations.isEnabled(context)) locate()
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    // Opening the list starts from the exact position whenever the phone can give it; the saved place is the fallback.
    LaunchedEffect(Unit) {
        when {
            Locations.hasPermission(context) && Locations.isEnabled(context) -> locate()
            else -> {
                search(app.settings.value.place)
                if (!Locations.hasPermission(context) && !asked) {
                    asked = true
                    askPermission()
                }
            }
        }
    }

    Page("Yakındaki camiler", onBack) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
            item {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(
                        if (exact) "Anlık konumunuz" else "Aranan yer",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        origin?.let { if (it.detail.isBlank()) it.name else "${it.name}, ${it.detail}" } ?: "—",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    accuracy?.let { meters ->
                        Text(
                            "Konum doğruluğu: yaklaşık ${meters.roundToInt()} m",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (Locations.hasPermission(context) && !precise) {
                        // Approximate location is blurred by the system: distances would be off by hundreds of metres.
                        Text(
                            "Yaklaşık konum izni verdiniz; camilerin uzaklığı yüzlerce metre şaşabilir.",
                            Modifier.padding(top = 8.dp),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        OutlinedButton(
                            onClick = {
                                upgrading = true
                                askPermission()
                            },
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        ) { Text("Tam konum izni ver") }
                    } else if (accuracy != null && accuracy!! > 150f) {
                        Text(
                            "Konum doğruluğu düşük. Açık alanda ve GPS açıkken tekrar deneyin.",
                            Modifier.padding(top = 8.dp),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    Button(
                        onClick = {
                            if (Locations.hasPermission(context)) locate() else askPermission()
                        },
                        enabled = !locating,
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    ) {
                        if (locating) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Filled.MyLocation, null, Modifier.size(18.dp))
                        Text(if (locating) "  Konum aranıyor…" else "  Konumumu kullan")
                    }
                    origin?.let { place ->
                        OutlinedButton(
                            onClick = { searchInMaps(context, place) },
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        ) { Text("Google Haritalar'da cami ara") }
                    }
                }
            }

            when (status) {
                Status.Looking -> item {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("  Camiler aranıyor…")
                    }
                }
                Status.Failed -> item {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text(
                "Cami bilgisi sunucuları şu an yanıt vermiyor (çok kullanılıyor olabilir). Bir dakika sonra tekrar deneyin.",
            )
                        OutlinedButton(
                            onClick = { origin?.let { search(it) } },
                            modifier = Modifier.padding(top = 8.dp),
                        ) { Text("Yeniden dene") }
                    }
                }
                Status.Ready -> if (mosques.isEmpty()) {
                    item {
                        Text(
                            "Bu çevrede haritada kayıtlı cami yok. Google Haritalar'da arayabilirsiniz.",
                            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                } else {
                    itemsIndexed(mosques, key = { _, m -> "${m.latitude},${m.longitude},${m.name}" }) { index, mosque ->
                        MosqueRow(
                            mosque = mosque,
                            nearest = index == 0,
                            onDirections = { directions(context, mosque) },
                            onCall = mosque.phone.takeIf { it.isNotBlank() }?.let { phone -> { callMosque(context, phone) } },
                        )
                    }
                }
            }

            item {
                Line(
                    "Kaynak: OpenStreetMap",
                    "Camiler herkesin katkısıyla hazırlanır (© OpenStreetMap katkıda bulunanları). Eksik ya da yanlış bilgi için OpenStreetMap'e ekleyebilirsiniz.",
                    onClick = { openAttribution(context) },
                )
            }
        }
    }
}
