package com.namazim.app.ui.screens

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.namazim.app.ui.Page
import com.namazim.app.ui.VolumeKeys
import java.time.LocalDate

/** One counter. A [steps] sequence moves from phrase to phrase on its own; target 0 counts freely. */
private data class Zikir(val id: String, val title: String, val target: Int, val steps: List<String> = emptyList())

private val ZIKIRS = listOf(
    Zikir("tesbihat", "Namaz Tesbihatı", 99, listOf("Sübhânallah", "Elhamdülillâh", "Allâhu ekber")),
    Zikir("subhanallah", "Sübhânallah", 33),
    Zikir("elhamdulillah", "Elhamdülillâh", 33),
    Zikir("allahuekber", "Allâhu ekber", 33),
    Zikir("tevhid", "Lâ ilâhe illallah", 100),
    Zikir("istigfar", "Estağfirullah", 100),
    Zikir("salavat", "Salavât-ı Şerîfe", 100),
    Zikir("serbest", "Serbest", 0),
)

private class ZikirStore(context: Context) {
    private val prefs = context.getSharedPreferences("zikir", Context.MODE_PRIVATE)

    var selected: String
        get() = prefs.getString("selected", ZIKIRS.first().id)!!
        set(value) = prefs.edit().putString("selected", value).apply()

    var vibrate: Boolean
        get() = prefs.getBoolean("vibrate", true)
        set(value) = prefs.edit().putBoolean("vibrate", value).apply()

    fun count(id: String) = prefs.getInt("count_$id", 0)
    fun setCount(id: String, value: Int) = prefs.edit().putInt("count_$id", value).apply()

    fun today(): Int = if (prefs.getString("day", "") == LocalDate.now().toString()) prefs.getInt("total", 0) else 0

    fun addToday(): Int {
        val total = today() + 1
        prefs.edit().putString("day", LocalDate.now().toString()).putInt("total", total).apply()
        return total
    }
}

private fun vibrator(context: Context): Vibrator =
    if (Build.VERSION.SDK_INT >= 31) {
        context.getSystemService(VibratorManager::class.java).defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }

@Composable
fun ZikirScreen() {
    val context = LocalContext.current
    val view = LocalView.current
    val store = remember { ZikirStore(context) }
    var id by rememberSaveable { mutableStateOf(store.selected) }
    val zikir = ZIKIRS.firstOrNull { it.id == id } ?: ZIKIRS.first()
    var count by remember(id) { mutableIntStateOf(store.count(id)) }
    var today by remember { mutableIntStateOf(store.today()) }
    var vibrate by remember { mutableStateOf(store.vibrate) }
    var confirmReset by remember { mutableStateOf(false) }

    fun buzz(millis: Long) {
        if (vibrate) vibrator(context).vibrate(VibrationEffect.createOneShot(millis, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    fun tap() {
        // A finished sequence starts over; a finished single counter just keeps counting.
        val next = if (zikir.steps.isNotEmpty() && count >= zikir.target) 1 else count + 1
        count = next
        store.setCount(zikir.id, next)
        today = store.addToday()
        val part = if (zikir.steps.isNotEmpty()) zikir.target / zikir.steps.size else zikir.target
        when {
            part > 0 && next % part == 0 -> buzz(350)
            else -> buzz(25)
        }
    }

    // Volume buttons count too, and the screen stays on while counting.
    DisposableEffect(id) {
        VolumeKeys.onPress = { tap() }
        onDispose { VolumeKeys.onPress = null }
    }
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    Page(
        "Zikirmatik",
        actions = {
            IconToggleButton(checked = vibrate, onCheckedChange = {
                vibrate = it
                store.vibrate = it
            }) {
                Icon(
                    Icons.Filled.Vibration,
                    if (vibrate) "Titreşim açık" else "Titreşim kapalı",
                    tint = if (vibrate) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                )
            }
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ZIKIRS.forEach { option ->
                    FilterChip(
                        selected = option.id == id,
                        onClick = {
                            id = option.id
                            store.selected = option.id
                        },
                        label = { Text(option.title) },
                    )
                }
            }
            Spacer(Modifier.height(16.dp))

            val part = if (zikir.steps.isNotEmpty()) zikir.target / zikir.steps.size else zikir.target
            val done = zikir.steps.isNotEmpty() && count >= zikir.target
            val step = if (zikir.steps.isEmpty()) 0 else (count / part).coerceAtMost(zikir.steps.lastIndex)
            Text(
                if (zikir.steps.isEmpty()) zikir.title else if (done) "Tesbihat tamamlandı" else zikir.steps[step],
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            Text(
                when {
                    zikir.steps.isNotEmpty() -> "3 × $part · toplam $count/${zikir.target}"
                    part > 0 -> "Hedef $part · ${count / part} tur"
                    else -> "Hedefsiz"
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))

            // The number runs 1..target within each round.
            val shown = when {
                done -> part
                part > 0 && count > 0 && zikir.steps.isEmpty() -> (count - 1) % part + 1
                part > 0 -> count % part
                else -> count
            }
            val progress = if (part > 0) shown / part.toFloat() else 0f
            val ring = MaterialTheme.colorScheme.primary
            val track = MaterialTheme.colorScheme.surfaceVariant
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 48.dp)
                    .widthIn(max = 320.dp)
                    .aspectRatio(1f)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .clickable { tap() }
                    .semantics { contentDescription = "Saymak için dokunun: $shown" },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 12.dp.toPx()
                    val size = Size(this.size.width - stroke, this.size.height - stroke)
                    val corner = Offset(stroke / 2, stroke / 2)
                    drawArc(track, 0f, 360f, false, corner, size, style = Stroke(stroke))
                    drawArc(ring, -90f, 360f * progress, false, corner, size, style = Stroke(stroke, cap = StrokeCap.Round))
                }
                Text("$shown", fontSize = 84.sp, fontWeight = FontWeight.Light, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }

            Spacer(Modifier.height(20.dp))
            // A word beside the icon: a bare "refresh" arrow in the corner is not understood.
            FilledTonalButton(
                onClick = { confirmReset = true },
                enabled = count > 0,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp).height(60.dp),
                shape = RoundedCornerShape(18.dp),
            ) {
                Icon(Icons.Filled.Refresh, null)
                Spacer(Modifier.width(10.dp))
                Text("Sayacı sıfırla (baştan başla)", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(16.dp))
            Text("Bugün toplam: $today", style = MaterialTheme.typography.bodyLarge)
            Text(
                "Ses tuşlarıyla da sayabilirsiniz.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(8.dp),
            )
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Sayaç sıfırlansın mı?") },
            text = { Text("${zikir.title}: sayaç şu an $count. Sıfırlarsanız tekrar 0'dan başlar.") },
            confirmButton = {
                TextButton(onClick = {
                    count = 0
                    store.setCount(zikir.id, 0)
                    confirmReset = false
                }) { Text("Evet, sıfırla") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Vazgeç") } },
        )
    }
}
