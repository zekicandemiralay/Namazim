package com.namazim.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.namazim.app.app
import com.namazim.app.data.Quran
import com.namazim.app.data.QuranIndex
import com.namazim.app.data.SuraInfo
import com.namazim.app.data.VerseRef
import com.namazim.app.quran.Playing
import com.namazim.app.quran.RECITERS
import com.namazim.app.quran.TURKISH_READING
import com.namazim.app.quran.Voice
import com.namazim.app.quran.choose
import com.namazim.app.quran.rememberPlayer
import com.namazim.app.quran.toggle
import com.namazim.app.ui.ChoiceDialog
import com.namazim.app.ui.Line
import com.namazim.app.ui.Page
import com.namazim.app.ui.Section
import com.namazim.app.ui.SwitchLine

/** "Bakara Sûresi, 5. ayet". */
internal fun placeName(index: QuranIndex, ref: VerseRef) = "${index.sura(ref.sura).name} Sûresi, ${ref.verse}. ayet"

/** The card on the home screen that leads to the listening section. */
@Composable
fun QuranCard(onClick: () -> Unit) {
    val context = LocalContext.current
    val choices by context.app.quran.flow.collectAsStateWithLifecycle()
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Headphones, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text("Kur'an Dinle", style = MaterialTheme.typography.titleMedium)
                Text(
                    choices.last?.let { "Kaldığınız yer: ${placeName(Quran.index(context), it)}" }
                        ?: "Arapça tilavet veya Türkçe meal",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
        }
    }
}

/** Which language is read aloud. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VoiceSelector(voice: Voice, modifier: Modifier = Modifier, onPick: (Voice) -> Unit) {
    SingleChoiceSegmentedButtonRow(modifier) {
        Voice.entries.forEachIndexed { i, option ->
            SegmentedButton(
                selected = option == voice,
                onClick = { onPick(option) },
                shape = SegmentedButtonDefaults.itemShape(i, Voice.entries.size),
            ) { Text(option.title, maxLines = 1) }
        }
    }
}

@Composable
internal fun PlayButton(state: Playing, modifier: Modifier = Modifier, onClick: () -> Unit) {
    FilledIconButton(onClick = onClick, modifier = modifier) {
        when {
            state.loading -> CircularProgressIndicator(Modifier.size(24.dp), color = LocalContentColor.current, strokeWidth = 2.dp)
            state.active -> Icon(Icons.Filled.Pause, "Duraklat")
            else -> Icon(Icons.Filled.PlayArrow, "Dinle")
        }
    }
}

internal const val NO_AUDIO = "Ses alınamadı. İnternet bağlantınızı kontrol edip tekrar deneyin."

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuranScreen(onBack: () -> Unit, open: (String) -> Unit) {
    val context = LocalContext.current
    val prefs = context.app.quran
    val choices by prefs.flow.collectAsStateWithLifecycle()
    val index = remember { Quran.index(context) }
    val connection = rememberPlayer()
    var query by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var pickingReciter by remember { mutableStateOf(false) }

    if (pickingReciter) {
        ChoiceDialog(
            title = "Okuyan",
            options = RECITERS,
            selected = choices.reciter,
            label = { it.name },
            onPick = { picked -> prefs.choose(context, connection.controller) { it.copy(reciterId = picked.id) } },
            onDismiss = { pickingReciter = false },
        )
    }

    Page("Kur'an Dinle", onBack) { padding ->
        // The keyboard must not lie over the search results.
        Column(Modifier.padding(padding).consumeWindowInsets(padding).imePadding().fillMaxSize()) {
            LazyColumn(
                Modifier.weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                item {
                    Section("Dinleme dili") {
                        VoiceSelector(choices.voice, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) { voice ->
                            prefs.choose(context, connection.controller) { it.copy(voice = voice) }
                        }
                        if (choices.voice == Voice.ARABIC) {
                            Line("Okuyan", detail = choices.reciter.name, onClick = { pickingReciter = true })
                            SwitchLine("Türkçe meali de göster", choices.showMeaning) { on ->
                                prefs.update { it.copy(showMeaning = on) }
                            }
                        } else {
                            Line(TURKISH_READING.name, detail = "Diyanet Vakfı meali sesli okunur")
                            SwitchLine("Arapça metni de göster", choices.showArabic) { on ->
                                prefs.update { it.copy(showArabic = on) }
                            }
                        }
                    }
                }
                choices.last?.let { last ->
                    item {
                        Card(
                            Modifier.fillMaxWidth().padding(top = 8.dp).clickable { open("sure:${last.sura}:${last.verse}") },
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                        ) {
                            Column(Modifier.padding(16.dp)) {
                                Text("Kaldığınız yerden devam edin", fontWeight = FontWeight.SemiBold)
                                Text(placeName(index, last), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                item {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        placeholder = { Text("Sure adı veya 2:255") },
                        leadingIcon = { Icon(Icons.Filled.Search, null) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, "Aramayı temizle") }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                    )
                }
                if (query.isBlank()) {
                    item {
                        SecondaryTabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.background) {
                            listOf("Sureler", "Cüzler").forEachIndexed { i, title ->
                                Tab(selected = tab == i, onClick = { tab = i }, text = { Text(title) })
                            }
                        }
                    }
                    if (tab == 0) {
                        items(index.suras, key = { it.number }) { SuraRow(it) { open("sure:${it.number}") } }
                    } else {
                        items(index.juz.size) { i ->
                            val start = index.juz[i]
                            NumberedRow(i + 1, "${i + 1}. cüz", "Başlangıç: ${placeName(index, start)}") {
                                open("sure:${start.sura}:${start.verse}")
                            }
                        }
                    }
                } else {
                    val place = index.place(query)
                    val found = index.search(query)
                    if (place != null) {
                        item {
                            NumberedRow(place.sura, placeName(index, place), "Bu ayete git") {
                                open("sure:${place.sura}:${place.verse}")
                            }
                        }
                    }
                    items(found, key = { it.number }) { SuraRow(it) { open("sure:${it.number}") } }
                    if (place == null && found.isEmpty()) {
                        item { Text("Bulunamadı.", Modifier.padding(16.dp)) }
                    }
                }
                item {
                    Text(
                        "Arapça metin: Kral Fehd Mushaf Basım Kompleksi. Meal: Diyanet Vakfı meali (tanzil.net). " +
                            "Sesler: Islamic Network (alquran.cloud). Dinlemek için internet gerekir; dinlenen ayetler " +
                            "telefonda saklanır.",
                        Modifier.padding(top = 12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            connection.state.track?.let { track ->
                MiniPlayer(
                    title = placeName(index, VerseRef(track.sura, track.verse)),
                    detail = if (connection.state.failed) NO_AUDIO else track.reciter.name,
                    state = connection.state,
                    onPlay = { connection.controller?.toggle() },
                    onOpen = { open("sure") },
                )
            }
        }
    }
}

/** What is playing, at the foot of the list: tap to see it. */
@Composable
private fun MiniPlayer(title: String, detail: String, state: Playing, onPlay: () -> Unit, onOpen: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                Text(detail, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.width(12.dp))
            PlayButton(state, onClick = onPlay)
        }
    }
}

@Composable
private fun SuraRow(sura: SuraInfo, onClick: () -> Unit) {
    val origin = if (sura.meccan) "Mekkî" else "Medenî"
    NumberedRow(sura.number, "${sura.name} Sûresi", "$origin · ${sura.verses} ayet", onClick)
}

@Composable
private fun NumberedRow(number: Int, title: String, detail: String, onClick: () -> Unit) {
    Line(
        title = title,
        detail = detail,
        onClick = onClick,
        leading = {
            Box(
                Modifier.size(40.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "$number",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        },
    )
}
