package com.namazim.app.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.namazim.app.app
import com.namazim.app.data.Content
import com.namazim.app.data.WallpaperMode
import com.namazim.app.data.WallpaperTarget
import com.namazim.app.notify.Notifier
import com.namazim.app.notify.ezanVoiceOf
import com.namazim.app.ui.EzanDialog
import com.namazim.app.ui.Gold
import com.namazim.app.ui.LightStatusIcons
import com.namazim.app.ui.SceneView
import com.namazim.app.wallpaper.Scene
import com.namazim.app.wallpaper.TimeSlot

/** How the phone's wallpaper is looked after, as asked on the last page. */
private enum class Look { LIVE, STILL, NONE }

/**
 * First start: welcome, where are you, may we notify you, what should sound at the vakit (the phone's own
 * sound unless chosen otherwise), and the wallpaper (a live one for home and lock screen unless declined).
 */
@Composable
fun Onboarding() {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val context = LocalContext.current
    var ezan by rememberSaveable { mutableStateOf("") }
    var look by rememberSaveable { mutableStateOf(Look.LIVE) }
    var choosingEzan by remember { mutableStateOf(false) }

    BackHandler(enabled = step > 0) { step-- }

    when (step) {
        1 -> Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Text(
                "Neredesiniz?",
                Modifier.padding(start = 16.dp, top = 24.dp),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                "Vakitler telefonunuzda hesaplanır. Konum; hava durumu (Open-Meteo), yakındaki camiler (OpenStreetMap) " +
                    "ve yer adı (telefonun adres servisi) için gönderilir. Kur'an sesleri, dinlerken internetten indirilir.",
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            PlacePicker(Modifier.weight(1f)) { step = 2 }
        }
        2 -> {
            val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { step = 3 }
            Welcome(
                title = "Bildirimler",
                text = "Vakit girdiğinde ve vakit çıkmadan önce haber verelim. Sabah vaktinde günün duasını da gönderelim.",
            ) {
                Primary("Bildirimlere izin ver") {
                    if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS) else step = 3
                }
                TextButton(onClick = { step = 3 }) { Text("Şimdilik geç", color = Color.White) }
            }
        }
        3 -> {
            if (choosingEzan) EzanDialog(ezan, onPick = { ezan = it }, onDismiss = { choosingEzan = false })
            Welcome(
                title = "Ezan sesi",
                text = "Vakit girdiğinde ne çalsın? Sesli bildirimi seçtiğiniz vakitlerde duyulur. " +
                    "Sonra Ayarlar'dan değiştirebilirsiniz.",
                tall = true,
            ) {
                Option("Telefonun bildirim sesi", "Önerilen · kısa, her telefondaki gibi", ezan.isEmpty()) { ezan = "" }
                Option(
                    "Ezan okunsun",
                    ezanVoiceOf(ezan)?.let { "Seçilen: ${it.name} · değiştirmek için dokunun" } ?: "Dinleyip bir ezan seçin",
                    ezan.isNotEmpty(),
                ) { choosingEzan = true }
                Spacer(Modifier.height(8.dp))
                Primary("Devam") {
                    context.app.settings.update { it.copy(ezanVoice = ezan) }
                    Notifier.updateEzanChannels(context)
                    step = 4
                }
            }
        }
        4 -> Welcome(
            title = "Arka plan",
            text = "Ana ekranınıza ve kilit ekranınıza her gün başka bir cami; saate ve havaya göre değişen bir manzara. " +
                "Sonra Menü'deki Arka Plan sayfasından değiştirebilirsiniz.",
            tall = true,
        ) {
            Option(
                "Canlı duvar kağıdı",
                "Önerilen · bulutlar kayar, yağmur yağar. Açılan ekranda ana ekranı ve kilit ekranını birlikte seçin.",
                look == Look.LIVE,
            ) { look = Look.LIVE }
            Option(
                "Duvar kağıdı",
                "Ana ekran ve kilit ekranı; saat ve hava değiştikçe resim yenilenir. Pil tüketmez.",
                look == Look.STILL,
            ) { look = Look.STILL }
            Option("Şimdilik değiştirme", "Telefonunuzun duvar kağıdına dokunulmaz.", look == Look.NONE) { look = Look.NONE }
            Spacer(Modifier.height(8.dp))
            Primary("Bitir") {
                context.app.settings.update {
                    when (look) {
                        Look.LIVE -> it.copy(wallpaperMode = WallpaperMode.LIVE, wallpaperTarget = WallpaperTarget.BOTH, onboarded = true)
                        Look.STILL -> it.copy(wallpaperMode = WallpaperMode.STILL, wallpaperTarget = WallpaperTarget.BOTH, onboarded = true)
                        Look.NONE -> it.copy(onboarded = true)
                    }
                }
                // The system asks for the last word on a live wallpaper; the still one is painted by the refresh
                // that every change of the settings starts.
                if (look == Look.LIVE) openLivePicker(context)
            }
        }
        else -> Welcome(
            title = "Namazım",
            text = "Namaz vakitleri, namaz takibi, zikirmatik, hava durumu, ayet ve hadisler ile saate ve havaya göre değişen bir manzara.",
        ) {
            Primary("Başla") { step = 1 }
        }
    }
}

/** One answer to a question, the chosen one lit. */
@Composable
private fun Option(title: String, detail: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .clip(shape)
            .background(if (selected) Color(0xA6000000) else Color(0x73000000))
            .border(if (selected) 2.dp else 1.dp, if (selected) Gold else Color(0x55FFFFFF), shape)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = Gold, unselectedColor = Color.White))
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text(detail, color = Color(0xE6FFFFFF), fontSize = 14.sp)
        }
    }
}

@Composable
private fun Primary(text: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(52.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color(0xFF2B2000)),
    ) { Text(text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun Welcome(title: String, text: String, tall: Boolean = false, actions: @Composable () -> Unit) {
    val context = LocalContext.current
    val backdrop = remember { Content.backdrops(context).first() }
    val scene = remember { Scene.of(TimeSlot.AKSAM, 1) }
    LightStatusIcons()
    Box(Modifier.fillMaxSize().background(Color(0xFF0F5C46))) {
        SceneView(backdrop, scene, Modifier.fillMaxSize(), readable = false)
        // A page with answers is taller, so its shade starts higher up to keep the words readable.
        val shade = if (tall) Brush.verticalGradient(0.15f to Color(0x33000000), 0.5f to Color(0xB3000000), 1f to Color(0xF2000000))
        else Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color(0xF2000000))
        Box(Modifier.fillMaxSize().background(shade))
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(28.dp),
            verticalArrangement = Arrangement.Bottom,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Sits at the bottom, and scrolls when the page is taller than a small phone's screen.
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(title, color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Text(text, color = Color(0xE6FFFFFF), fontSize = 16.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(28.dp))
                actions()
            }
        }
    }
}
