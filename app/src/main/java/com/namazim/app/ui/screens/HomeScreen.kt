package com.namazim.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.namazim.app.app
import com.namazim.app.data.Mosque
import com.namazim.app.data.Mosques
import com.namazim.app.data.Place
import com.namazim.app.core.Fast
import com.namazim.app.core.Hijri
import com.namazim.app.core.Moment
import com.namazim.app.core.Namaz
import com.namazim.app.core.Ramazan
import com.namazim.app.core.Timeline
import com.namazim.app.core.Vakit
import com.namazim.app.data.Content
import com.namazim.app.data.Locations
import com.namazim.app.data.NotifyMode
import com.namazim.app.data.PrayerStatus
import com.namazim.app.data.Tracker
import com.namazim.app.ui.Format
import com.namazim.app.ui.Gold
import com.namazim.app.ui.LightStatusIcons
import com.namazim.app.ui.SceneView
import com.namazim.app.ui.StatusCircle
import com.namazim.app.ui.StatusDialog
import com.namazim.app.ui.Tree
import com.namazim.app.ui.WeatherIcon
import com.namazim.app.ui.rememberNow
import com.namazim.app.wallpaper.Scene
import com.namazim.app.widget.readingFor
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun HomeScreen(open: (String) -> Unit) {
    val context = LocalContext.current
    val app = context.app
    val settings by app.settings.flow.collectAsStateWithLifecycle()
    val tracked by app.tracker.version.collectAsStateWithLifecycle()
    val now = rememberNow()
    val timeline = app.timeline(settings)
    val moment = timeline.at(now)
    val latest by app.weather.flow.collectAsStateWithLifecycle()
    val forecast = latest?.let { app.weather.cached(settings.place) }

    var offset by rememberSaveable { mutableIntStateOf(0) }
    val date = moment.prayerDay.plusDays(offset.toLong())
    val recorded = remember(date, tracked) { app.tracker.day(date) }
    var editing by remember { mutableStateOf<Namaz?>(null) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Hero(now, timeline, moment, open) }

        val fast = Ramazan.fastAt(timeline, now)
        if (fast != null) {
            // The picture above already counts down when the next vakit is the one the fast is waiting for.
            val countdown = fast.target != moment.next.at
            item { RamazanCard(fast, now, timeline.zone, settings.sahurMinutes, countdown, open) }
        }

        val holy = Hijri.greetingDays(moment.prayerDay, 1).firstOrNull()
        if (holy != null) {
            item {
                val whenText = if (holy.date == moment.prayerDay) (if (holy.night) "Bu gece" else "Bugün") else (if (holy.night) "Yarın gece" else "Yarın")
                GreetingCard("$whenText ${holy.name}", onClick = { open("takvim") }, onSend = { open("kart:gun") })
            }
        } else if (LocalDate.now(timeline.zone).dayOfWeek == DayOfWeek.FRIDAY) {
            item { GreetingCard("Hayırlı Cumalar", onClick = { open("kart:cuma") }, onSend = { open("kart:cuma") }) }
        }

        item {
            Card(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { offset-- }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Önceki gün") }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (offset == 0) "Bugün" else Format.shortDate(date), fontWeight = FontWeight.SemiBold)
                        Text(
                            "${Hijri.of(date)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { offset++ }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Sonraki gün") }
                }
                if (offset != 0) {
                    TextButton(onClick = { offset = 0 }, Modifier.align(Alignment.CenterHorizontally)) { Text("Bugüne dön") }
                }

                val times = timeline.day(date)
                Vakit.entries.forEach { vakit ->
                    val active = offset == 0 && moment.current.vakit == vakit && moment.current.date == date
                    val mode = settings.notifyMode(vakit)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                vakit.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            )
                            // The weather expected at that vakit; today's list agrees with the widgets.
                            val hour = forecast?.hourAt(if (offset == 0) timeline.weatherTime(moment, vakit) else times[vakit])
                            if (hour != null) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    WeatherIcon(hour.code, hour.isDay, 20.dp, onLight = true)
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        Format.degrees(hour.temperature),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        Text(
                            Format.clock(times[vakit], timeline.zone),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        )
                        IconButton(onClick = {
                            val next = NotifyMode.entries[(mode.ordinal + 1) % NotifyMode.entries.size]
                            app.settings.update { it.copy(notify = it.notify + (vakit to next)) }
                            Toast.makeText(context, "${vakit.title} bildirimi: ${next.title}", Toast.LENGTH_SHORT).show()
                        }) {
                            val icon = when (mode) {
                                NotifyMode.OFF -> Icons.Filled.NotificationsOff
                                NotifyMode.SILENT -> Icons.Filled.NotificationsNone
                                NotifyMode.SOUND -> Icons.Filled.NotificationsActive
                            }
                            Icon(
                                icon,
                                "${vakit.title} bildirimi: ${mode.title}",
                                tint = if (mode == NotifyMode.OFF) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary,
                            )
                        }
                        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            val namaz = vakit.namaz
                            if (namaz != null) {
                                val status = recorded[namaz]
                                StatusCircle(
                                    status = status,
                                    enabled = times[vakit] <= now,
                                    description = "${namaz.title} namazı",
                                    size = 40.dp,
                                    onClick = {
                                        if (status == null) app.tracker.set(date, namaz, PrayerStatus.DONE) else editing = namaz
                                    },
                                )
                            }
                        }
                    }
                }
                // A day that has not come has no tree yet.
                if (offset <= 0) TreeLine(Tracker.grown(recorded), offset == 0) { open("takip") }
                Spacer(Modifier.height(8.dp))
            }
        }

        item { NearestMosqueCard(settings.place) { open("camiler") } }

        item {
            val reading = remember(moment.current) { readingFor(context, moment) }
            Card(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).clickable { open(reading.page) },
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Column(Modifier.padding(18.dp)) {
                    Text(reading.kind, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                    Spacer(Modifier.height(8.dp))
                    Text(reading.text, style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            reading.ref,
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                            fontStyle = FontStyle.Italic,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FilledTonalButton(onClick = { open("kart:${reading.page}") }) {
                            Icon(Icons.Filled.Share, null, Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Gönder")
                        }
                    }
                }
            }
        }
    }

    editing?.let { namaz ->
        StatusDialog(
            title = "${namaz.title} · ${Format.dayMonth(date)}",
            current = recorded[namaz],
            onPick = { app.tracker.set(date, namaz, it) },
            onDismiss = { editing = null },
        )
    }
}

/** A religious day, or Friday, with the way to send one's greetings. */
@Composable
private fun GreetingCard(title: String, onClick: () -> Unit, onSend: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Spacer(Modifier.height(10.dp))
            Button(onClick = onSend) {
                Icon(Icons.Filled.Share, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Tebrik kartı gönder")
            }
        }
    }
}

/** The day's tree in small, leading to the record. */
@Composable
private fun TreeLine(grown: Int, today: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tree(grown, "Günün ağacı", Modifier.size(64.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(if (today) "Bugünün ağacı" else "O günün ağacı", style = MaterialTheme.typography.titleMedium)
            Text(
                if (grown == Namaz.entries.size) "Maşallah, meyve verdi" else "$grown / 5 namaz",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Namazlarım")
    }
}

/** The fast of the day: its two times and, with [countdown], how long until iftar or until sahur has to end. */
@Composable
private fun RamazanCard(
    fast: Fast,
    now: Long,
    zone: ZoneId,
    sahurMinutes: Int,
    countdown: Boolean,
    open: (String) -> Unit,
) {
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).clickable { open("takvim") },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Ramazan'ın ${fast.day}. günü", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(8.dp))
            if (countdown) {
                Text(if (fast.fasting) "İftara kalan süre" else "Sahurun bitmesine kalan süre")
                Text(Format.countdown(fast.target - now), style = MaterialTheme.typography.displaySmall)
            }
            Text(
                "İmsak ${Format.clock(fast.imsak, zone)} · İftar ${Format.clock(fast.iftar, zone)}",
                fontWeight = FontWeight.SemiBold,
            )
            TextButton(onClick = { open("ayarlar") }) {
                Text(if (sahurMinutes == 0) "Sahur hatırlatması kur" else "Sahur hatırlatması: imsaktan $sahurMinutes dk önce")
            }
        }
    }
}

/** A shortcut to the mosque list that names the nearest mosque once it is found. */
@Composable
private fun NearestMosqueCard(place: Place, onClick: () -> Unit) {
    val context = LocalContext.current
    val nearest by produceState<Mosque?>(null, place) {
        // The phone's position when it can give one (a reading under two minutes old is reused, so coming back to
        // the home screen does not start the GPS again); the saved place otherwise.
        val fix = if (Locations.hasPermission(context) && Locations.isEnabled(context)) {
            Locations.fix(context.applicationContext, maxAgeMs = 120_000, goodEnoughM = 100f)
        } else {
            null
        }
        val latitude = fix?.latitude ?: place.latitude
        val longitude = fix?.longitude ?: place.longitude
        value = runCatching { Mosques.near(latitude, longitude).firstOrNull() }.getOrNull()
    }
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Place, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Yakındaki camiler", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                Spacer(Modifier.height(4.dp))
                val mosque = nearest
                if (mosque == null) {
                    Text("Listeyi görmek için dokunun", style = MaterialTheme.typography.bodyLarge)
                } else {
                    Text(
                        "${mosque.name} · ${distanceText(mosque.distanceKm)}",
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private val HERO = 390.dp

/** The picture on top with the countdown to the next vakit. */
@Composable
private fun Hero(now: Long, timeline: Timeline, moment: Moment, open: (String) -> Unit) {
    val context = LocalContext.current
    val app = context.app
    val settings by app.settings.flow.collectAsStateWithLifecycle()
    val forecast by app.weather.flow.collectAsStateWithLifecycle()
    val weather = forecast?.let { app.weather.cached(settings.place) }
    val code = weather?.codeAt(now)

    // The same picture, hour and weather as the wallpaper.
    val scene = Scene.of(Scene.slotAt(now, timeline), weather, now)
    val today = Instant.ofEpochMilli(now).atZone(timeline.zone).toLocalDate()
    val backdrop = remember(settings.backdrop, settings.backdropMode, today) { Content.backdropOn(context, settings, today) }
    val outline = TextStyle(shadow = Shadow(Color(0x99000000), blurRadius = 12f))
    LightStatusIcons()

    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = HERO)
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            .background(Color(0xFF0F5C46)),
    ) {
        SceneView(backdrop, scene, Modifier.matchParentSize(), effects = settings.wallpaperEffects, focus = true, readable = false)
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(
                    0f to Color(0x80000000),
                    0.4f to Color(0x59000000),
                    1f to Color(0xB3000000),
                ),
            ),
        )
        // Three groups spread over the height: where and how warm, the countdown, and now with Kıble.
        Column(
            Modifier.fillMaxWidth().heightIn(min = HERO).statusBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.clip(RoundedCornerShape(50)).clickable { open("konum") }.padding(vertical = 6.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.LocationOn, "Konum", tint = Gold, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(settings.place.name, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                }
                Spacer(Modifier.weight(1f))
                val temperature = weather?.temperatureAt(now)
                if (code != null && temperature != null) {
                    Row(
                        Modifier.clip(RoundedCornerShape(50)).clickable { open("hava") }.padding(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        WeatherIcon(code, weather.isDayAt(now) ?: true, 28.dp)
                        Spacer(Modifier.width(6.dp))
                        Text(Format.degrees(temperature), color = Color.White, fontSize = 17.sp)
                    }
                }
            }

            Column(Modifier.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${Format.toward(moment.next)} kalan süre", color = Gold, fontSize = 18.sp, style = outline)
            Text(
                Format.countdown(moment.next.at - now),
                color = Color.White,
                fontSize = 60.sp,
                fontWeight = FontWeight.Light,
                letterSpacing = 1.sp,
                style = outline,
            )
            Text(
                "${moment.next.vakit.title} ${Format.clock(moment.next.at, timeline.zone)}",
                color = Color.White,
                fontSize = 20.sp,
                style = outline,
            )
            // Güneş has no ezan: show the countdown to the next call too.
            if (moment.next.vakit == Vakit.GUNES) {
                val ogle = timeline.day(moment.next.date)[Vakit.OGLE]
                Text(
                    "Sonraki ezan: Öğle ${Format.clock(ogle, timeline.zone)} · ${Format.span(ogle - now)} sonra",
                    color = Color(0xCCFFFFFF),
                    fontSize = 15.sp,
                )
            }
            }

            val current = when {
                moment.window != null -> "Şimdi ${moment.window.namaz.title} vakti"
                else -> "Güneş doğdu, Öğle bekleniyor"
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(current, color = Color.White, fontWeight = FontWeight.Medium)
                Text(
                    Format.longDate(LocalDate.now(timeline.zone)),
                    color = Color(0xCCFFFFFF),
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color(0x80000000))
                        .border(2.dp, Gold, RoundedCornerShape(50))
                        .clickable { open("kible") }
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Explore, null, tint = Gold, modifier = Modifier.size(26.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Kıble", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
