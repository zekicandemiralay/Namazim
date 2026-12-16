package com.namazim.app.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextDecrease
import androidx.compose.material.icons.filled.TextIncrease
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.namazim.app.data.Content
import com.namazim.app.data.Dua
import com.namazim.app.ui.Page
import java.time.LocalDate

private fun share(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, "Paylaş"))
}

@Composable
private fun TextCard(content: @Composable () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(18.dp)) { content() }
    }
}

@Composable
internal fun Arabic(text: String, scale: Float, color: Color = Color.Unspecified) {
    Text(
        text,
        Modifier.fillMaxWidth(),
        color = color,
        style = TextStyle(textDirection = TextDirection.Rtl),
        textAlign = TextAlign.Start,
        fontSize = (24 * scale).sp,
        lineHeight = (46 * scale).sp,
    )
}

@Composable
private fun Footer(ref: String, onShare: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            ref,
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            fontStyle = FontStyle.Italic,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        IconButton(onClick = onShare) { Icon(Icons.Filled.Share, "Paylaş") }
    }
}

@Composable
fun DuaScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val duas = remember { Content.duas(context) }
    var scale by rememberSaveable { mutableFloatStateOf(1f) }
    val today = duas[Content.rotation(LocalDate.now().toEpochDay(), 0, 0, duas.size)]
    // The morning set: the dua of the day first, then what is read every morning.
    val morning = (listOf(today) + duas.take(4)).distinct()

    Page(
        "Dualar",
        onBack,
        actions = {
            IconButton(onClick = { scale = (scale - 0.15f).coerceAtLeast(0.7f) }) { Icon(Icons.Filled.TextDecrease, "Yazıyı küçült") }
            IconButton(onClick = { scale = (scale + 0.15f).coerceAtMost(1.9f) }) { Icon(Icons.Filled.TextIncrease, "Yazıyı büyüt") }
        },
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Heading("Sabah duaları") }
            items(morning) { DuaCard(it, scale) }
            item { Heading("Kur'an'dan dualar") }
            items(duas.filter { it !in morning }) { DuaCard(it, scale) }
            item {
                Text(
                    "Arapça metin: Kral Fehd Mushaf Basım Kompleksi. Meal ve okunuş: Diyanet İşleri meali, tanzil.net. Okunuş, Arapça metnin yerini tutmaz.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun DuaCard(dua: Dua, scale: Float) {
    val context = LocalContext.current
    TextCard {
        Text(
            dua.title + if (dua.repeat > 1) " (${dua.repeat} kez)" else "",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(10.dp))
        SelectionContainer {
            Column {
                Arabic(dua.arabic, scale)
                Spacer(Modifier.height(10.dp))
                Text(dua.reading, fontSize = (15 * scale).sp, fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(8.dp))
                Text(dua.text, fontSize = (16 * scale).sp)
            }
        }
        Footer(dua.ref) { share(context, "${dua.title}\n\n${dua.arabic}\n\n${dua.reading}\n\n${dua.text}\n(${dua.ref})") }
    }
}

/** All the ayets and hadiths the widgets draw from; [focus] is the item of tab [start] to open at. */
@Composable
fun ReadingScreen(start: Int, focus: Int?, onBack: () -> Unit) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(start) }
    val ayets = remember { Content.ayets(context) }
    val hadiths = remember { Content.hadis(context) }
    // Each tab keeps its own place.
    val ayetList = rememberLazyListState(if (start == 0) focus ?: 0 else 0)
    val hadisList = rememberLazyListState(if (start == 1) focus ?: 0 else 0)

    Page("Ayet ve Hadis", onBack) { padding ->
        Column(Modifier.padding(padding)) {
            SecondaryTabRow(selectedTabIndex = tab) {
                Tab(tab == 0, onClick = { tab = 0 }, text = { Text("Ayetler") })
                Tab(tab == 1, onClick = { tab = 1 }, text = { Text("Hadisler") })
            }
            LazyColumn(
                Modifier.fillMaxSize(),
                state = if (tab == 0) ayetList else hadisList,
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (tab == 0) {
                    items(ayets) { ayet ->
                        TextCard {
                            SelectionContainer {
                                Column {
                                    Arabic(ayet.arabic, 0.9f)
                                    Spacer(Modifier.height(10.dp))
                                    Text(ayet.text, style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                            Footer(ayet.ref) { share(context, "${ayet.text}\n(${ayet.ref})") }
                        }
                    }
                    item { Source("Meal: Diyanet İşleri, tanzil.net. Arapça metin: Kral Fehd Mushaf Basım Kompleksi.") }
                } else {
                    items(hadiths) { hadis ->
                        TextCard {
                            SelectionContainer { Text(hadis.text, style = MaterialTheme.typography.bodyLarge) }
                            Footer(hadis.fullRef) { share(context, "${hadis.text}\n(${hadis.fullRef})") }
                        }
                    }
                    item {
                        Source(
                            "Nevevî'nin Kırk Hadis'i ile Buhârî, Tirmizî, Ebû Dâvûd ve İbn Mâce'den seçmeler. " +
                                "Türkçesi: github.com/fawazahmed0/hadith-api; kaynak, çevirmenin adını vermiyor (Kırk Hadis dışında) " +
                                "ve yazım hataları olduğu gibi bırakıldı.",
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Source(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
