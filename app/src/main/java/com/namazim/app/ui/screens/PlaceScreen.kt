package com.namazim.app.ui.screens

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.namazim.app.app
import com.namazim.app.data.Content
import com.namazim.app.data.Locations
import com.namazim.app.data.Place
import com.namazim.app.ui.Line
import com.namazim.app.ui.Page
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** "Use my location", province list and search by name. [onPicked] runs after the place is saved. */
@Composable
fun PlacePicker(modifier: Modifier = Modifier, onPicked: () -> Unit) {
    val context = LocalContext.current
    val app = context.app
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var locating by remember { mutableStateOf(false) }
    val provinces = remember { Content.provinces(context) }

    fun pick(place: Place) {
        app.settings.update { it.copy(place = place) }
        onPicked()
    }

    fun locate() {
        if (!Locations.isEnabled(context)) {
            Toast.makeText(context, "Telefonun konum servisi kapalı. Açıp tekrar deneyin ya da ilinizi seçin.", Toast.LENGTH_LONG).show()
            return
        }
        scope.launch {
            locating = true
            val place = Locations.current(context.applicationContext)
            locating = false
            if (place != null) pick(place)
            else Toast.makeText(context, "Konum bulunamadı. İlinizi listeden seçebilirsiniz.", Toast.LENGTH_LONG).show()
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) locate()
        else Toast.makeText(context, "Konum izni verilmedi. İlinizi listeden seçebilirsiniz.", Toast.LENGTH_LONG).show()
    }

    LaunchedEffect(query) {
        failed = false
        results = emptyList()
        if (query.trim().length >= 2) {
            delay(500)
            searching = true
            runCatching { Locations.search(query) }
                .onSuccess { results = it }
                .onFailure { if (it !is kotlinx.coroutines.CancellationException) failed = true }
            searching = false
        }
    }

    val wanted = query.trim().lowercase(Locations.TURKISH)
    val matching = provinces.filter { it.name.lowercase(Locations.TURKISH).startsWith(wanted) }

    Column(modifier) {
        Button(
            onClick = {
                if (Locations.hasPermission(context)) locate()
                else permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            },
            enabled = !locating,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            if (locating) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            else Icon(Icons.Filled.MyLocation, null, Modifier.size(18.dp))
            Text(if (locating) "  Konum aranıyor…" else "  Konumumu kullan")
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            label = { Text("İl ya da şehir ara") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        )
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 16.dp)) {
            items(matching, key = { "il-${it.name}" }) { province ->
                Line(province.name, onClick = {
                    pick(Place(province.name, "Türkiye", province.latitude, province.longitude, fromDevice = false, zone = "Europe/Istanbul"))
                })
            }
            if (wanted.length >= 2) {
                item {
                    Text(
                        when {
                            searching -> "Aranıyor…"
                            failed -> "Arama yapılamadı; internet bağlantınızı kontrol edin."
                            results.isEmpty() -> "Dünyada başka sonuç yok."
                            else -> "Tüm sonuçlar"
                        },
                        Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                items(results) { place -> Line(place.name, place.detail, onClick = { pick(place) }) }
            }
        }
    }
}

@Composable
fun PlaceScreen(onBack: () -> Unit) {
    Page("Konum", onBack) { padding ->
        PlacePicker(Modifier.padding(padding).fillMaxSize(), onPicked = onBack)
    }
}
