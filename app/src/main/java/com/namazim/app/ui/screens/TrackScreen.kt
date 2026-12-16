package com.namazim.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.namazim.app.app
import com.namazim.app.core.Hijri
import com.namazim.app.core.Namaz
import com.namazim.app.data.KazaType
import com.namazim.app.data.PrayerStatus
import com.namazim.app.data.Tracker
import com.namazim.app.ui.Format
import com.namazim.app.ui.Page
import com.namazim.app.ui.StatusDialog
import com.namazim.app.ui.Tree
import com.namazim.app.ui.rememberNow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun TrackScreen() {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Page("Namazlarım") { padding ->
        Column(Modifier.padding(padding)) {
            SecondaryTabRow(selectedTabIndex = tab) {
                Tab(tab == 0, onClick = { tab = 0 }, text = { Text("Ağacım") })
                Tab(tab == 1, onClick = { tab = 1 }, text = { Text("Kaza Namazı") })
            }
            if (tab == 0) Trees() else Kaza()
        }
    }
}

/** What the day's tree has to say for itself. */
private fun treeMessage(grown: Int, today: Boolean): String = when (grown) {
    0 -> if (today) "Tohum toprakta. İlk namazla filizlenecek." else "Bu günde işaretlenmiş namaz yok."
    1 -> "Tohum filiz verdi."
    2 -> "Filiz fidan oldu."
    3 -> "Fidan genç bir ağaç oldu."
    4 -> "Ağaç gürleşti. Meyveye bir vakit kaldı."
    else -> "Maşallah! Ağaç meyve verdi."
}

/** The day's tree, its five prayers, and the garden of days before. */
@Composable
private fun Trees() {
    val app = LocalContext.current.app
    val settings by app.settings.flow.collectAsStateWithLifecycle()
    val version by app.tracker.version.collectAsStateWithLifecycle()
    val now = rememberNow(30_000)
    val timeline = app.timeline(settings)
    val today = timeline.at(now).prayerDay

    // The day looked at; -1 follows today past midnight.
    var picked by rememberSaveable { mutableLongStateOf(-1L) }
    val date = if (picked < 0) today else minOf(LocalDate.ofEpochDay(picked), today)
    fun pick(day: LocalDate) {
        picked = if (day >= today) -1L else day.toEpochDay()
    }

    var monthBack by rememberSaveable { mutableIntStateOf(0) }
    val month = YearMonth.from(today).minusMonths(monthBack.toLong())

    val day = remember(version, date) { app.tracker.day(date) }
    val garden = remember(version, month) { app.tracker.range(month.atDay(1), month.atEndOfMonth()) }
    val streak = remember(version, today) { app.tracker.streak(today) }
    var editing by remember { mutableStateOf<Namaz?>(null) }

    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()

    LazyColumn(
        Modifier.fillMaxSize(),
        state = list,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { DayTree(date, today, Tracker.grown(day), ::pick) }

        items(Namaz.entries, key = { it.name }) { namaz ->
            val start = timeline.window(date, namaz).start
            PrayerCard(
                namaz = namaz,
                time = Format.clock(start, timeline.zone),
                status = day[namaz],
                started = start <= now,
                onDone = { app.tracker.set(date, namaz, PrayerStatus.DONE) },
                onChange = { editing = namaz },
            )
        }
        item {
            Text(
                "Kazasını kıldıysanız ya da kılmadıysanız, namazın üstüne dokunup seçin.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

        item {
            Garden(
                month = month,
                today = today,
                selected = date,
                grown = { Tracker.grown(garden[it]) },
                onMonth = { monthBack = (monthBack - it).coerceIn(0, 60) },
                canGoForward = monthBack > 0,
                streak = streak,
                onDay = {
                    pick(it)
                    scope.launch { list.animateScrollToItem(0) }
                },
            )
        }
    }

    editing?.let { namaz ->
        StatusDialog(
            title = "${namaz.title} · ${Format.dayMonth(date)}",
            current = day[namaz],
            onPick = { app.tracker.set(date, namaz, it) },
            onDismiss = { editing = null },
        )
    }
}

@Composable
private fun DayTree(date: LocalDate, today: LocalDate, grown: Int, pick: (LocalDate) -> Unit) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { pick(date.minusDays(1)) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Önceki gün", Modifier.size(32.dp))
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                val title = when (date) {
                    today -> "Bugün"
                    today.minusDays(1) -> "Dün"
                    else -> Format.weekday(date)
                }
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "${Format.dayMonth(date)} · ${Hijri.of(date)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            IconButton(onClick = { pick(date.plusDays(1)) }, enabled = date < today) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Sonraki gün", Modifier.size(32.dp))
            }
        }
        // A new day starts at its own size instead of growing out of the last one looked at.
        key(date) {
            Tree(
                grown,
                "Günün ağacı: 5 namazın $grown tanesi kılındı",
                Modifier.fillMaxWidth().aspectRatio(1.7f),
                sky = true,
                animate = true,
            )
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(treeMessage(grown, date == today), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                repeat(Namaz.entries.size) { i ->
                    Box(
                        Modifier.size(14.dp).clip(CircleShape).background(
                            if (i < grown) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        ),
                    )
                }
                Text(
                    "$grown / 5 namaz",
                    Modifier.padding(start = 4.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** One prayer of the day: a big button to say it was prayed; the rest of the card for other answers. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PrayerCard(
    namaz: Namaz,
    time: String,
    status: PrayerStatus?,
    started: Boolean,
    onDone: () -> Unit,
    onChange: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Card(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(enabled = started, onClick = onChange),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (status?.prayed == true) colors.primaryContainer else colors.surfaceContainerLow,
        ),
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 76.dp).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            val (badge, mark, icon) = when (status) {
                PrayerStatus.DONE -> Triple(colors.primary, colors.onPrimary, Icons.Filled.Check)
                PrayerStatus.LATE -> Triple(colors.secondary, colors.onSecondary, Icons.Filled.History)
                PrayerStatus.MISSED -> Triple(colors.surfaceVariant, colors.onSurfaceVariant, Icons.Filled.Close)
                null -> Triple(colors.surfaceVariant, colors.onSurfaceVariant, null)
            }
            Box(Modifier.size(44.dp).clip(CircleShape).background(badge), contentAlignment = Alignment.Center) {
                if (icon != null) Icon(icon, null, tint = mark, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.width(14.dp))
            // The name and the answer move onto two lines when large text leaves no room.
            FlowRow(
                Modifier.weight(1f),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Column(Modifier.align(Alignment.CenterVertically)) {
                    Text(namaz.title, style = MaterialTheme.typography.titleLarge)
                    Text(time, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
                val answer = Modifier.align(Alignment.CenterVertically)
                when {
                    status == PrayerStatus.DONE -> Text("Kılındı", answer, style = MaterialTheme.typography.titleMedium)
                    status == PrayerStatus.LATE -> Text("Kazası kılındı", answer, style = MaterialTheme.typography.titleMedium)
                    status == PrayerStatus.MISSED -> Text("Kaza borcunda", answer, color = colors.onSurfaceVariant)
                    started -> Button(onClick = onDone, modifier = answer.heightIn(min = 52.dp)) {
                        Text("Kıldım", style = MaterialTheme.typography.titleMedium)
                    }
                    else -> Text("Vakti girmedi", answer, color = colors.onSurfaceVariant)
                }
            }
        }
    }
}

private val WEEKDAYS = listOf("Pt", "Sa", "Ça", "Pe", "Cu", "Ct", "Pz")

/** A tree for every day of the month. */
@Composable
private fun Garden(
    month: YearMonth,
    today: LocalDate,
    selected: LocalDate,
    grown: (LocalDate) -> Int,
    onMonth: (Int) -> Unit,
    canGoForward: Boolean,
    streak: Int,
    onDay: (LocalDate) -> Unit,
) {
    val days = (1..month.lengthOfMonth()).map(month::atDay)
    // Empty cells before the first, so that the columns are weekdays.
    val cells: List<LocalDate?> = List(month.atDay(1).dayOfWeek.value - 1) { null } + days
    val past = days.filter { it <= today }
    Card(
        Modifier.padding(top = 12.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(horizontal = 6.dp, vertical = 10.dp)) {
            Text("Bahçem", Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onMonth(-1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Önceki ay", Modifier.size(32.dp)) }
                Text(
                    Format.monthYear(month),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                )
                IconButton(onClick = { onMonth(1) }, enabled = canGoForward) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Sonraki ay", Modifier.size(32.dp))
                }
            }
            Row(Modifier.fillMaxWidth()) {
                WEEKDAYS.forEach {
                    Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            cells.chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth()) {
                    week.forEach { day ->
                        Box(Modifier.weight(1f)) { if (day != null) DayCell(day, today, day == selected, grown(day), onDay) }
                    }
                    repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Spacer(Modifier.height(8.dp))
            val prayed = past.sumOf(grown)
            val full = past.count { grown(it) == Namaz.entries.size }
            Text(
                "Bu ayda $prayed namaz · $full meyveli ağaç",
                Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
            )
            if (streak > 0) {
                Text("$streak gündür beş vakit tamam", Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            }
            Text(
                "Bir güne dokunun: ağacını görün, namazlarını işaretleyin.",
                Modifier.fillMaxWidth().padding(top = 6.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun DayCell(day: LocalDate, today: LocalDate, selected: Boolean, grown: Int, onDay: (LocalDate) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val future = day > today
    Column(
        Modifier
            .fillMaxWidth()
            .padding(1.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) colors.primaryContainer else Color.Transparent)
            .clickable(enabled = !future) { onDay(day) }
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (future) {
            Spacer(Modifier.fillMaxWidth().aspectRatio(1f))
        } else {
            Tree(grown, "${Format.dayMonth(day)}: $grown namaz", Modifier.fillMaxWidth().aspectRatio(1f))
        }
        Text(
            "${day.dayOfMonth}",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (day == today) FontWeight.Bold else FontWeight.Normal,
            color = if (future) colors.outline else colors.onSurface,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Kaza() {
    val app = LocalContext.current.app
    val version by app.tracker.version.collectAsStateWithLifecycle()
    val owed = remember(version) { app.tracker.owed() }
    val made = remember(version) { app.tracker.madeUp() }
    var editing by remember { mutableStateOf<KazaType?>(null) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            ) {
                Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Kalan kaza namazı", style = MaterialTheme.typography.titleMedium)
                    Text("${owed.values.sum()}", style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
                    Text("Şimdiye kadar kılınan kaza: ${made.values.sum()}")
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Geçmişten kalan borcunuzu “Düzelt” ile girin. Bir kaza kıldığınızda “Kıldım”a basın.",
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        items(KazaType.entries) { type ->
            val count = owed[type] ?: 0
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(type.title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        Text("Borç: $count", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { app.tracker.makeUp(type) }, enabled = count > 0) { Text("Kıldım") }
                        FilledTonalButton(onClick = { app.tracker.addOwed(type, 1) }) { Text("Borç +1") }
                        OutlinedButton(onClick = { editing = type }) { Text("Düzelt") }
                    }
                }
            }
        }
    }

    editing?.let { type ->
        var text by remember(type) { mutableStateOf((owed[type] ?: 0).toString()) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("${type.title} kaza borcu") },
            text = {
                Column {
                    Text("Kaç vakit borcunuz var?")
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = text,
                        onValueChange = { value -> text = value.filter(Char::isDigit).take(6) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    app.tracker.setOwed(type, text.toIntOrNull() ?: 0)
                    editing = null
                }) { Text("Kaydet") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Vazgeç") } },
        )
    }
}
