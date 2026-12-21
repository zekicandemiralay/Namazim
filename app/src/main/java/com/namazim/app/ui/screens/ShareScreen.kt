package com.namazim.app.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.namazim.app.app
import com.namazim.app.core.Hijri
import com.namazim.app.data.Content
import com.namazim.app.data.Occasion
import com.namazim.app.share.CardPainter
import com.namazim.app.share.CardText
import com.namazim.app.share.Greetings
import com.namazim.app.share.Share
import com.namazim.app.ui.Page
import com.namazim.app.ui.SwitchLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate

/** Longer texts make a card too small to read in a chat; they are offered only when asked for. */
private const val AYET_LIMIT = 350
private const val HADIS_LIMIT = 400

private const val PLAIN = "Sade"

/**
 * Makes a greeting card to send. [start] says what to begin with: "cuma", "gun" (the religious day
 * at hand), "ayet:12", "hadis:34" or nothing.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ShareScreen(start: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.app
    val ayets = remember { Content.ayets(context) }
    val hadiths = remember { Content.hadis(context) }
    val backdrops = remember { Content.backdrops(context) }
    val today = remember { LocalDate.now(app.timeline().zone) }
    // As on the home screen, a holy night lasts until imsak: the day is the prayer day.
    val holy = remember { Hijri.greetingDays(app.timeline().at(System.currentTimeMillis()).prayerDay, 2) }

    // The greetings on offer, each with the short wishes that go under it: the day's own first.
    val wishesOf = buildMap<String, List<String>> {
        holy.forEach { putIfAbsent(Greetings.forDay(it.name), Greetings.wishesForDay(it.name)) }
        putAll(Greetings.EVERYDAY)
        put(PLAIN, Greetings.GENERAL)
    }
    val greetings = wishesOf.keys.toList()

    val asked = start.substringBefore(':')
    val askedItem = start.substringAfter(':', "").toIntOrNull()
    var greeting by rememberSaveable {
        mutableStateOf(
            when {
                asked == "cuma" -> Greetings.FRIDAY
                (asked == "gun" || asked.isEmpty()) && holy.isNotEmpty() -> greetings.first()
                asked.isEmpty() && today.dayOfWeek == DayOfWeek.FRIDAY -> Greetings.FRIDAY
                else -> PLAIN
            },
        )
    }
    // 0: a verse, 1: a hadith, 2: a short wish with neither.
    var kind by rememberSaveable { mutableIntStateOf(if (asked == "hadis") 1 else 0) }
    var wish by rememberSaveable(greeting) { mutableIntStateOf(0) }
    val wishes = wishesOf[greeting].orEmpty()

    // The day's choice from each list; a Friday card starts from the Friday texts.
    val occasion = if (greeting == Greetings.FRIDAY) Occasion.FRIDAY else null
    var ayet by rememberSaveable {
        mutableIntStateOf(
            askedItem?.takeIf { asked == "ayet" && it in ayets.indices }
                ?: ayets.indexOf(Content.pick(ayets.filter { it.text.length <= AYET_LIMIT }, { it.occasion }, today.toEpochDay(), occasion)),
        )
    }
    var hadis by rememberSaveable {
        mutableIntStateOf(
            askedItem?.takeIf { asked == "hadis" && it in hadiths.indices }
                ?: hadiths.indexOf(Content.pick(hadiths.filter { it.text.length <= HADIS_LIMIT }, { it.occasion }, today.toEpochDay(), occasion)),
        )
    }
    // Starts with the picture the app shows today.
    var picture by rememberSaveable { mutableStateOf(Content.backdropOn(context, app.settings.value, today).id) }
    var arabic by rememberSaveable { mutableStateOf(true) }

    fun another() {
        fun next(from: Int, size: Int, fits: (Int) -> Boolean): Int {
            val step = Content.stride(size)
            var i = from
            repeat(size) {
                i = (i + step) % size
                if (fits(i)) return i
            }
            return from
        }
        if (kind == 0) ayet = next(ayet, ayets.size) { ayets[it].text.length <= AYET_LIMIT }
        else if (kind == 1) hadis = next(hadis, hadiths.size) { hadiths[it].text.length <= HADIS_LIMIT }
    }

    val heading = if (greeting == PLAIN) listOf("Bir Ayet", "Bir Hadis", "")[kind] else greeting
    val card = when (kind) {
        0 -> {
            val item = ayets[ayet]
            CardText(heading, item.arabic.takeIf { arabic }, item.text, item.ref)
        }
        1 -> {
            val item = hadiths[hadis]
            // A very long hadith goes as the excerpt the widgets show, which is its own words.
            CardText(heading, null, if (item.text.length <= HADIS_LIMIT) item.text else item.short, item.fullRef)
        }
        else -> CardText(heading, null, wishes[wish.coerceIn(wishes.indices)], "", large = true)
    }
    val backdrop = Content.backdrop(context, picture)

    // Painted off the main thread; [wanted] tells whether the picture on screen is the latest choice.
    val wanted = card to picture
    val painted by produceState<Pair<Pair<CardText, String>, Bitmap>?>(null, wanted) {
        value = withContext(Dispatchers.Default) { wanted to CardPainter.paint(context, backdrop, card) }
    }
    val scope = rememberCoroutineScope()

    Page("Tebrik Kartı", onBack) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val shown = painted?.second
            Box(Modifier.fillMaxWidth(0.82f), contentAlignment = Alignment.Center) {
                if (shown == null) {
                    Box(Modifier.fillMaxWidth().aspectRatio(0.8f), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                } else {
                    Image(
                        remember(shown) { shown.asImageBitmap() },
                        "Gönderilecek kart: ${card.heading}. ${card.text}",
                        Modifier.fillMaxWidth().aspectRatio(shown.width.toFloat() / shown.height).clip(RoundedCornerShape(16.dp)),
                    )
                }
            }
            Button(
                onClick = {
                    val ready = painted?.takeIf { it.first == wanted }?.second ?: return@Button
                    scope.launch {
                        val sent = withContext(Dispatchers.IO) { Share.picture(context, ready) }
                        if (!sent) Toast.makeText(context, "Kart gönderilemedi.", Toast.LENGTH_SHORT).show()
                    }
                },
                enabled = painted?.first == wanted,
                modifier = Modifier.fillMaxWidth().height(60.dp),
                shape = RoundedCornerShape(18.dp),
            ) {
                Icon(Icons.Filled.Share, null)
                Spacer(Modifier.width(10.dp))
                Text("Gönder", style = MaterialTheme.typography.titleMedium)
            }

            Heading("Başlık")
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                greetings.forEach { option ->
                    FilterChip(selected = option == greeting, onClick = { greeting = option }, label = { Text(option) })
                }
            }

            Heading("Yazı")
            val kinds = listOf("Ayet", "Hadis", "Kısa mesaj")
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                kinds.forEachIndexed { i, title ->
                    SegmentedButton(selected = kind == i, onClick = { kind = i }, shape = SegmentedButtonDefaults.itemShape(i, kinds.size)) { Text(title) }
                }
            }
            if (kind == 2) {
                // Only a wish: no verse, no hadith, no source line.
                wishes.forEachIndexed { i, text ->
                    val chosen = i == wish.coerceIn(wishes.indices)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(selected = chosen, role = Role.RadioButton) { wish = i }
                            .heightIn(min = 56.dp)
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = chosen, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Text(text, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            } else {
                if (kind == 0) SwitchLine("Arapça metni de ekle", arabic) { arabic = it }
                OutlinedButton(onClick = ::another) {
                    Icon(Icons.Filled.Autorenew, null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (kind == 0) "Başka bir ayet" else "Başka bir hadis")
                }
            }

            Heading("Resim")
            // Opens with the chosen picture in view.
            val pictures = rememberScrollState()
            val density = LocalDensity.current
            LaunchedEffect(Unit) {
                val at = backdrops.indexOfFirst { it.id == picture }.coerceAtLeast(0)
                pictures.scrollTo(with(density) { (at * 94 - 24).coerceAtLeast(0).dp.roundToPx() })
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(pictures), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                backdrops.forEach { option ->
                    val thumb = remember(option.id) {
                        val small = BitmapFactory.Options().apply { inSampleSize = 12 }
                        context.assets.open(option.photoPath).use { BitmapFactory.decodeStream(it, null, small) }!!.asImageBitmap()
                    }
                    val chosen = option.id == picture
                    Image(
                        thumb,
                        option.title,
                        Modifier
                            .width(84.dp)
                            .aspectRatio(0.75f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(
                                if (chosen) 4.dp else 0.dp,
                                if (chosen) MaterialTheme.colorScheme.primary else Color.Transparent,
                                RoundedCornerShape(12.dp),
                            )
                            .clickable { picture = option.id },
                        contentScale = ContentScale.Crop,
                    )
                }
            }
            Text(backdrop.title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            // For those who would rather not send a picture.
            TextButton(onClick = {
                val words = listOfNotNull(
                    card.heading.takeIf { it.isNotBlank() }, card.arabic, card.text, card.ref.takeIf { it.isNotBlank() }?.let { "($it)" },
                )
                Share.text(context, words.joinToString("\n\n"))
            }) {
                Text("Yalnızca yazı olarak gönder")
            }
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
}
