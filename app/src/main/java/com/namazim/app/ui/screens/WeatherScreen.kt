package com.namazim.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.namazim.app.app
import com.namazim.app.data.Content
import com.namazim.app.ui.Format
import com.namazim.app.ui.LightStatusIcons
import com.namazim.app.ui.SceneView
import com.namazim.app.ui.WeatherIcon
import com.namazim.app.ui.rememberNow
import com.namazim.app.wallpaper.Scene
import com.namazim.app.weather.Forecast
import com.namazim.app.weather.WeatherCodes
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate

@Composable
fun WeatherScreen(onBack: () -> Unit, open: (String) -> Unit) {
    val app = LocalContext.current.app
    val settings by app.settings.flow.collectAsStateWithLifecycle()
    val latest by app.weather.flow.collectAsStateWithLifecycle()
    val forecast = latest?.let { app.weather.cached(settings.place) }
    val now = rememberNow(60_000)
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }

    fun refresh(force: Boolean) {
        scope.launch {
            loading = true
            failed = !app.weather.refresh(app.settings.value.place, force)
            loading = false
        }
    }
    LaunchedEffect(settings.place) { refresh(false) }

    // The same picture as the wallpaper, under this hour's weather.
    val context = LocalContext.current
    val timeline = app.timeline(settings)
    val scene = Scene.of(Scene.slotAt(now, timeline), forecast, now)
    val today = Instant.ofEpochMilli(now).atZone(timeline.zone).toLocalDate()
    val backdrop = remember(settings.backdrop, settings.backdropMode, today) { Content.backdropOn(context, settings, today) }

    LightStatusIcons()
    Box(Modifier.fillMaxSize().background(Color(0xFF14202E))) {
        SceneView(backdrop, scene, Modifier.fillMaxSize(), effects = settings.wallpaperEffects, readable = false)
        // Dim enough that white figures stay readable over a bright sky.
        Box(Modifier.fillMaxSize().background(Color(0x66000000)))
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri", tint = Color.White) }
                    Row(Modifier.weight(1f).clickable { open("konum") }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.LocationOn, "Konum", tint = Color.White)
                        Spacer(Modifier.width(6.dp))
                        Text(settings.place.name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    }
                    if (loading) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.padding(12.dp).width(22.dp).height(22.dp))
                    } else {
                        IconButton(onClick = { refresh(true) }) { Icon(Icons.Filled.Refresh, "Yenile", tint = Color.White) }
                    }
                }
            }
            if (forecast == null) {
                item {
                    Text(
                        if (loading) "Hava durumu alınıyor…" else "Hava durumu alınamadı. İnternet bağlantınızı kontrol edip yenileyin.",
                        color = Color.White,
                        modifier = Modifier.padding(top = 48.dp).fillMaxWidth(),
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                if (failed) {
                    item { Text("Güncellenemedi; son alınan bilgiler gösteriliyor.", color = Color.White, fontSize = 13.sp) }
                }
                forecastItems(forecast, now, app.timeline(settings).zone)
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.forecastItems(
    forecast: Forecast,
    now: Long,
    zone: java.time.ZoneId,
) {
    val today = forecast.days.firstOrNull { it.date == LocalDate.now(zone) } ?: forecast.days.firstOrNull()
    val code = forecast.codeAt(now) ?: forecast.current.code
    val temperature = forecast.temperatureAt(now) ?: forecast.current.temperature

    item {
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            WeatherIcon(code, forecast.isDayAt(now) ?: true, 72.dp)
            Text(Format.degrees(temperature), color = Color.White, fontSize = 92.sp, fontWeight = FontWeight.Thin)
            Text(WeatherCodes.title(code), color = Color.White, fontSize = 20.sp)
            if (today != null) {
                Text(
                    "En yüksek ${Format.degrees(today.max)} · En düşük ${Format.degrees(today.min)}",
                    color = Color(0xE6FFFFFF),
                )
            }
        }
    }

    val hours = forecast.hours.filter { it.time > now - 3_600_000L }.take(25)
    if (hours.isNotEmpty()) {
        item {
            Panel("Saatlik") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    items(hours) { hour ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(if (hour.time <= now) "Şimdi" else Format.clock(hour.time, zone), color = Color.White, fontSize = 13.sp)
                            WeatherIcon(hour.code, hour.isDay, 30.dp, Modifier.padding(vertical = 4.dp))
                            Text(Format.degrees(hour.temperature), color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text(if (hour.rainChance >= 10) "%${hour.rainChance}" else " ", color = Color(0xFFBFE3FF), fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }

    val days = forecast.days.filter { it.date >= LocalDate.now(zone) }
    if (days.isNotEmpty()) {
        item {
            Panel("${days.size} günlük tahmin") {
                days.forEach { day ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (day.date == LocalDate.now(zone)) "Bugün" else Format.weekday(day.date),
                            Modifier.weight(1f),
                            color = Color.White,
                        )
                        WeatherIcon(day.code, true, 26.dp)
                        Text(
                            if (day.rainChance >= 10) "%${day.rainChance}" else "",
                            Modifier.width(48.dp),
                            color = Color(0xFFBFE3FF),
                            fontSize = 12.sp,
                            textAlign = TextAlign.End,
                        )
                        Text(Format.degrees(day.min), Modifier.width(48.dp), color = Color(0xB3FFFFFF), textAlign = TextAlign.End)
                        Text(Format.degrees(day.max), Modifier.width(48.dp), color = Color.White, textAlign = TextAlign.End, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    val c = forecast.current
    val details = buildList {
        add("Hissedilen" to Format.degrees(c.feelsLike))
        add("Nem" to "%${c.humidity}")
        add("Rüzgâr" to "${Math.round(c.windSpeed)} km/sa ${windFrom(c.windDirection)}")
        add("Hamle" to "${Math.round(c.windGusts)} km/sa")
        add("Basınç" to "${Math.round(c.pressure)} hPa")
        add("Bulutluluk" to "%${c.cloudCover}")
        c.visibility?.let { add("Görüş" to "${Math.round(it / 1000)} km") }
        add("Yağış (şu an)" to "${c.precipitation} mm")
        if (today != null) {
            add("Bugünkü yağış" to "${today.rainSum} mm")
            add("UV (en yüksek)" to "${Math.round(today.uvMax)}")
            add("Gün doğumu" to Format.clock(today.sunrise, zone))
            add("Gün batımı" to Format.clock(today.sunset, zone))
        }
        forecast.air?.let {
            add("Hava kalitesi" to "${it.title} (${it.europeanAqi})")
            add("PM2.5 / PM10" to "${Math.round(it.pm25)} / ${Math.round(it.pm10)} µg/m³")
        }
    }
    items(details.chunked(2)) { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            pair.forEach { (title, value) ->
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(Color(0x66000000)).padding(14.dp),
                ) {
                    Text(title, color = Color(0xB3FFFFFF), fontSize = 12.sp)
                    Text(value, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                }
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
    item {
        Text(
            "Güncellendi ${Format.clock(forecast.fetchedAt, zone)} · Veri: Open-Meteo.com",
            color = Color(0xB3FFFFFF),
            fontSize = 12.sp,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
    }
}

/** The compass point the wind comes from, in Turkish. */
private fun windFrom(degrees: Int): String {
    val names = listOf("K", "KD", "D", "GD", "G", "GB", "B", "KB")
    return names[Math.floorMod((degrees + 22) / 45, 8)]
}

@Composable
private fun Panel(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0x66000000)).padding(16.dp)) {
        Text(title, color = Color(0xB3FFFFFF), fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
        content()
    }
}
