package com.namazim.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.namazim.app.app
import com.namazim.app.core.Namaz
import com.namazim.app.data.KazaType
import com.namazim.app.ui.Format
import com.namazim.app.ui.Page
import com.namazim.app.ui.StatusCircle
import com.namazim.app.ui.StatusDialog
import com.namazim.app.ui.rememberNow
import java.time.LocalDate

@Composable
fun TrackScreen() {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Page("Namaz Takibi") { padding ->
        Column(Modifier.padding(padding)) {
            SecondaryTabRow(selectedTabIndex = tab) {
                Tab(tab == 0, onClick = { tab = 0 }, text = { Text("Namazlarım") })
                Tab(tab == 1, onClick = { tab = 1 }, text = { Text("Kaza Namazı") })
            }
            if (tab == 0) Record() else Kaza()
        }
    }
}

private const val SHOWN_DAYS = 60

@Composable
private fun Record() {
    val app = LocalContext.current.app
    val settings by app.settings.flow.collectAsStateWithLifecycle()
    val version by app.tracker.version.collectAsStateWithLifecycle()
    val now = rememberNow(30_000)
    val timeline = app.timeline(settings)
    val today = timeline.at(now).prayerDay
    var editing by remember { mutableStateOf<Pair<LocalDate, Namaz>?>(null) }

    val records = remember(version, today) { app.tracker.range(today.minusDays(SHOWN_DAYS - 1L), today) }
    val week = remember(version, today) { app.tracker.stats(today.minusDays(6), today) }
    val month = remember(version, today) { app.tracker.stats(today.minusDays(29), today) }
    val streak = remember(version, today) { app.tracker.streak(today) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Stat("Seri", "$streak gün", Modifier.weight(1f))
                Stat("Son 7 gün", "${week.prayed}/35", Modifier.weight(1f))
                Stat("Son 30 gün", "${month.prayed}/150", Modifier.weight(1f))
            }
        }
        item {
            Text(
                "Daireye dokunarak o namazı işaretleyin. “Kılmadım” işaretlenen namaz kaza borcuna eklenir.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 4.dp),
            )
        }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                Spacer(Modifier.width(88.dp))
                Namaz.entries.forEach {
                    Text(it.title, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        items((0 until SHOWN_DAYS).toList(), key = { it }) { back ->
            val date = today.minusDays(back.toLong())
            val day = records[date].orEmpty()
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (back == 0) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            ) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (back == 0) "Bugün" else Format.shortDate(date),
                        Modifier.width(88.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (back == 0) FontWeight.Bold else FontWeight.Normal,
                    )
                    Namaz.entries.forEach { namaz ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            StatusCircle(
                                status = day[namaz],
                                enabled = timeline.window(date, namaz).start <= now,
                                description = "${Format.dayMonth(date)} ${namaz.title}",
                                size = 30.dp,
                                onClick = { editing = date to namaz },
                            )
                        }
                    }
                }
            }
        }
    }

    editing?.let { (date, namaz) ->
        StatusDialog(
            title = "${namaz.title} · ${Format.dayMonth(date)}",
            current = records[date]?.get(namaz),
            onPick = { app.tracker.set(date, namaz, it) },
            onDismiss = { editing = null },
        )
    }
}

@Composable
private fun Stat(title: String, value: String, modifier: Modifier) {
    Card(
        modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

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
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Stat("Kalan kaza", "${owed.values.sum()}", Modifier.weight(1f))
                Stat("Kılınan kaza", "${made.values.sum()}", Modifier.weight(1f))
            }
        }
        item {
            Text(
                "Geçmişten kalan borcunuzu ✎ ile girin. Kaza kıldıkça “Kıldım” düğmesine basın.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items(KazaType.entries) { type ->
            val count = owed[type] ?: 0
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(type.title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Borç: $count · Kılınan: ${made[type] ?: 0}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FilledTonalButton(onClick = { app.tracker.makeUp(type) }, enabled = count > 0) { Text("Kıldım") }
                    IconButton(onClick = { app.tracker.addOwed(type, 1) }) { Icon(Icons.Filled.Add, "${type.title} borcuna bir ekle") }
                    IconButton(onClick = { editing = type }) { Icon(Icons.Filled.Edit, "${type.title} borcunu düzenle") }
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
