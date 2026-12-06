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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.namazim.app.app
import com.namazim.app.data.Locations
import com.namazim.app.data.Mosque
import com.namazim.app.data.Mosques
import com.namazim.app.data.Place
import com.namazim.app.ui.Line
import com.namazim.app.ui.Page
import kotlinx.coroutines.CancellationException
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

    fun search(from: Place, isExact: Boolean = false) {
        origin = from
        exact = isExact
        status = Status.Looking
        scope.launch {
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
            // A fresh fix, not a saved one: distances must start from where the phone is now.
            val here = Locations.current(context.applicationContext, fresh = true)
            locating = false
            if (here != null) {
                search(here, isExact = true)
            } else {
                say(context, "Anlık konum alınamadı; kayıtlı yer kullanılıyor.")
                search(app.settings.value.place)
            }
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) locate() else say(context, "Konum izni verilmedi. Seçili yer için arama yapılıyor.")
    }

    // Opening the list uses the exact position whenever the phone can give it; the saved place is only a fallback.
    LaunchedEffect(Unit) {
        if (Locations.hasPermission(context) && Locations.isEnabled(context)) locate()
        else search(app.settings.value.place)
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
                    Button(
                        onClick = {
                            if (Locations.hasPermission(context)) locate()
                            else permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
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
