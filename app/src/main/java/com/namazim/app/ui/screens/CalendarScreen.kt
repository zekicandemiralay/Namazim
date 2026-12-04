package com.namazim.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.namazim.app.app
import com.namazim.app.core.Hijri
import com.namazim.app.core.Timeline
import com.namazim.app.core.Vakit
import com.namazim.app.ui.Format
import com.namazim.app.ui.Page
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@Composable
fun CalendarScreen(onBack: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val app = LocalContext.current.app
    val settings by app.settings.flow.collectAsStateWithLifecycle()
    val timeline = app.timeline(settings)
    val today = LocalDate.now(timeline.zone)

    Page("Takvim", onBack) { padding ->
        Column(Modifier.padding(padding)) {
            SecondaryTabRow(selectedTabIndex = tab) {
                Tab(tab == 0, onClick = { tab = 0 }, text = { Text("Dini Günler") })
                Tab(tab == 1, onClick = { tab = 1 }, text = { Text("30 Gün") })
                Tab(tab == 2, onClick = { tab = 2 }, text = { Text("Ramazan") })
            }
            when (tab) {
                0 -> HolyDays(today)
                1 -> TimesTable(timeline, today, 30, "${settings.place.name} · önümüzdeki 30 gün", ramazan = false)
                else -> {
                    val start = Hijri.nextRamazan(today)
                    val length = Hijri.ramazanLength(start)
                    val year = Hijri.of(start.plusDays(1)).year
                    val note = if (Hijri.isExact(start)) "" else " (tahmini)"
                    TimesTable(timeline, start, length, "${settings.place.name} · Ramazan $year imsakiyesi$note", ramazan = true)
                }
            }
        }
    }
}

@Composable
private fun HolyDays(today: LocalDate) {
    val upcoming = remember(today) { Hijri.upcoming(today, 24) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            ) {
                Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${Hijri.of(today)}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(Format.longDate(today))
                }
            }
        }
        items(upcoming) { day ->
            val left = ChronoUnit.DAYS.between(today, day.date)
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(day.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            Format.longDate(day.date) + if (day.approximate) " · tahmini" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text("${Hijri.of(day.date)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                    }
                    Text(
                        when (left) {
                            0L -> "Bugün"
                            1L -> "Yarın"
                            else -> "$left gün"
                        },
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        item {
            Text(
                "Kandil geceleri, yazılan günün akşamı başlar. 2026–2027 tarihleri Diyanet takvimine göredir; " +
                    "“tahmini” olanlar bir gün farklılık gösterebilir.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TimesTable(timeline: Timeline, from: LocalDate, days: Int, title: String, ramazan: Boolean) {
    val today = LocalDate.now(timeline.zone)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp)) {
        item {
            Text(title, Modifier.fillMaxWidth().padding(bottom = 8.dp), textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
        }
        item { TableRow(listOf(if (ramazan) "Gün" else "Tarih") + Vakit.entries.map { it.title }, bold = true, highlight = false) }
        items(days) { i ->
            val date = from.plusDays(i.toLong())
            val times = timeline.day(date)
            val label = if (ramazan) "${i + 1} · ${date.dayOfMonth}.${date.monthValue}" else "${date.dayOfMonth}.${date.monthValue}"
            TableRow(
                listOf(label) + Vakit.entries.map { Format.clock(times[it], timeline.zone) },
                bold = false,
                highlight = date == today,
            )
        }
        item {
            Text(
                "Vakitler Diyanet yöntemiyle telefonunuzda hesaplanır.",
                Modifier.fillMaxWidth().padding(12.dp),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TableRow(cells: List<String>, bold: Boolean, highlight: Boolean) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (highlight) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.background)
            .padding(vertical = 7.dp),
    ) {
        cells.forEach { cell ->
            Text(
                cell,
                Modifier.weight(1f),
                textAlign = TextAlign.Center,
                fontSize = if (bold) 12.sp else 13.sp,
                maxLines = 1,
                fontWeight = if (bold || highlight) FontWeight.Bold else FontWeight.Normal,
            )
        }
    }
}
