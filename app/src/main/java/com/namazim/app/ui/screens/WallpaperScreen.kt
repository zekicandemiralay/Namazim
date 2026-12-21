package com.namazim.app.ui.screens

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.namazim.app.app
import com.namazim.app.data.BackdropMode
import com.namazim.app.data.Content
import com.namazim.app.data.WallpaperMode
import com.namazim.app.data.WallpaperTarget
import com.namazim.app.ui.ScrollPage
import com.namazim.app.ui.SceneView
import com.namazim.app.ui.Section
import com.namazim.app.ui.SwitchLine
import com.namazim.app.ui.rememberNow
import com.namazim.app.wallpaper.Backdrop
import com.namazim.app.wallpaper.NamazimWallpaperService
import com.namazim.app.wallpaper.OverlayPosition
import com.namazim.app.wallpaper.Scene
import com.namazim.app.wallpaper.TimeSlot
import com.namazim.app.wallpaper.Wallpapers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun isLive(context: Context): Boolean =
    WallpaperManager.getInstance(context).wallpaperInfo?.component ==
        ComponentName(context, NamazimWallpaperService::class.java)

internal fun openLivePicker(context: Context) {
    val direct = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
        .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(context, NamazimWallpaperService::class.java))
    runCatching { context.startActivity(direct) }
        .recoverCatching { context.startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)) }
        .onFailure { Toast.makeText(context, "Bu telefon canlı duvar kağıdını desteklemiyor.", Toast.LENGTH_LONG).show() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WallpaperScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.app
    val settings by app.settings.flow.collectAsStateWithLifecycle()
    val forecast by app.weather.flow.collectAsStateWithLifecycle()
    val now = rememberNow(5_000)
    val scope = rememberCoroutineScope()
    val backdrops = remember { Content.backdrops(context) }

    // What the wallpaper shows now, and what the person is trying out instead.
    val current = remember(settings, forecast, now / 60_000) { Wallpapers.current(context, settings) }
    var trySlot by rememberSaveable { mutableStateOf<TimeSlot?>(null) }
    var tryWeather by rememberSaveable { mutableStateOf<Int?>(null) }
    val trying = trySlot != null || tryWeather != null
    val slot = trySlot ?: current.scene.slot
    val scene = tryWeather?.let { Scene.of(slot, Scene.SAMPLES[it]) } ?: current.scene.at(slot)

    val live = remember(now) { isLive(context) }
    val stopped = remember(settings.wallpaperMode, now) { Wallpapers.stoppedByUser(context) }

    fun applyNow(message: String) {
        scope.launch {
            val ok = withContext(Dispatchers.IO) { Wallpapers.update(context, force = true) }
            Toast.makeText(context, if (ok) message else "Duvar kağıdı ayarlanamadı.", Toast.LENGTH_SHORT).show()
        }
    }

    /** The app stops painting still pictures: none of ours may stay on the lock screen with old times on it. */
    fun letGo(then: () -> Unit = {}) {
        scope.launch {
            withContext(Dispatchers.IO) {
                Wallpapers.releaseLockScreen(context)
                Wallpapers.reset(context)
            }
            then()
        }
    }

    ScrollPage("Arka Plan", onBack) {
        SceneView(
            current.backdrop,
            scene,
            Modifier
                .width(230.dp)
                .aspectRatio(9f / 19.5f)
                .align(Alignment.CenterHorizontally)
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xFF0F5C46)),
            effects = settings.wallpaperEffects,
            overlay = current.overlay,
            overlayPosition = settings.overlayPosition,
        )
        Text(
            "${current.backdrop.title}\n${scene.title}${if (trying) " (deneme)" else " (şu an)"}" +
                if (current.overlay != null) "\nKilit ekranı görünümü" else "",
            Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
        )

        Text("Resim", style = MaterialTheme.typography.titleMedium)
        Text(
            "Bir gün boyunca resim aynı kalır; saate ve havaya göre yalnızca gökyüzü, ışık ve yağış değişir.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        fun repaint() {
            if (settings.wallpaperMode == WallpaperMode.STILL) applyNow("Duvar kağıdı güncellendi.")
        }
        ModeLine(
            "Her gün başka bir resim",
            "Her gün sıradaki resim gelir; hepsi sırayla görünür. Bugün: ${current.backdrop.title}",
            settings.backdropMode == BackdropMode.AUTO,
        ) {
            app.settings.update { it.copy(backdropMode = BackdropMode.AUTO) }
            repaint()
        }
        ModeLine(
            "Hep aynı resim",
            "Aşağıdan seçtiğiniz resim hep kalır.",
            settings.backdropMode == BackdropMode.FIXED,
        ) {
            // Starts with what is on screen, so that nothing jumps.
            app.settings.update { it.copy(backdropMode = BackdropMode.FIXED, backdrop = current.backdrop.id) }
            repaint()
        }
        if (settings.backdropMode == BackdropMode.FIXED) {
            backdrops.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { item ->
                        Thumbnail(item, scene, settings.wallpaperEffects, item.id == current.backdrop.id, Modifier.weight(1f)) {
                            app.settings.update { it.copy(backdrop = item.id) }
                            repaint()
                        }
                    }
                    // A last, shorter row keeps the same width of picture.
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }

        Text("Deneyin: günün saati ve hava", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TimeSlot.entries.forEach { slot ->
                FilterChip(trySlot == slot, { trySlot = if (trySlot == slot) null else slot }, { Text(slot.title) })
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Scene.SAMPLES.forEachIndexed { i, sample ->
                FilterChip(tryWeather == i, { tryWeather = if (tryWeather == i) null else i }, { Text(sample.label) })
            }
        }

        if (stopped && settings.wallpaperMode == WallpaperMode.NONE) {
            Text(
                "Başka bir duvar kağıdı seçtiğiniz için otomatik değiştirme durduruldu.",
                color = MaterialTheme.colorScheme.secondary,
            )
        }

        Section("Telefonun duvar kağıdı") {
            ModeLine("Kapalı", "Uygulama duvar kağıdınıza dokunmaz.", settings.wallpaperMode == WallpaperMode.NONE) {
                app.settings.update { it.copy(wallpaperMode = WallpaperMode.NONE) }
                letGo()
            }
            ModeLine(
                "Duvar kağıdı",
                "Saat ve hava değiştikçe aynı resim yeniden boyanır. Pil tüketmez.",
                settings.wallpaperMode == WallpaperMode.STILL,
            ) {
                app.settings.update { it.copy(wallpaperMode = WallpaperMode.STILL) }
                applyNow("Duvar kağıdı ayarlandı.")
            }
            ModeLine(
                "Canlı duvar kağıdı",
                "Bulutlar kayar, yağmur yağar, kar düşer. " + if (live) "Şu anda etkin." else "Açılan ekranda onaylayın.",
                settings.wallpaperMode == WallpaperMode.LIVE,
            ) {
                app.settings.update { it.copy(wallpaperMode = WallpaperMode.LIVE) }
                letGo { openLivePicker(context) }
            }
        }

        if (settings.wallpaperMode == WallpaperMode.LIVE && !live) {
            Button(onClick = { openLivePicker(context) }, Modifier.fillMaxWidth()) { Text("Canlı duvar kağıdını ayarla") }
        }

        if (settings.wallpaperMode == WallpaperMode.STILL) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WallpaperTarget.entries.forEach { target ->
                    FilterChip(settings.wallpaperTarget == target, {
                        app.settings.update { it.copy(wallpaperTarget = target) }
                        applyNow("${target.title} güncellendi.")
                    }, { Text(target.title) })
                }
            }
            OutlinedButton(onClick = { applyNow("Duvar kağıdı yenilendi.") }, Modifier.fillMaxWidth()) { Text("Şimdi yenile") }
        }

        Section {
            SwitchLine(
                "Vakit bilgisi",
                settings.wallpaperOverlay,
                "Sıradaki ezan, hava durumu ve günün vakitleri yalnızca kilit ekranında görünür",
            ) { on ->
                app.settings.update { it.copy(wallpaperOverlay = on) }
                if (settings.wallpaperMode == WallpaperMode.STILL) applyNow("Duvar kağıdı güncellendi.")
            }
        }
        if (settings.wallpaperOverlay) {
            Text("Bilginin yeri", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OverlayPosition.entries.forEach { position ->
                    FilterChip(settings.overlayPosition == position, {
                        app.settings.update { it.copy(overlayPosition = position) }
                        if (settings.wallpaperMode == WallpaperMode.STILL) applyNow("Duvar kağıdı güncellendi.")
                    }, { Text(position.title) })
                }
            }
            val homeOnly = settings.wallpaperMode == WallpaperMode.STILL && settings.wallpaperTarget == WallpaperTarget.HOME
            Text(
                when {
                    homeOnly -> "Yalnızca ana ekranı seçtiğiniz için bilgi görünmez. Yukarıdan “Kilit ekranı” ya da “İkisi de” seçin."
                    settings.wallpaperMode == WallpaperMode.LIVE ->
                        "Canlı duvar kağıdını ayarlarken ana ekran ile kilit ekranını birlikte seçin; yoksa bilgi görünmez. " +
                            "Kilit ekranının saatiyle çakışırsa başka bir yer seçin."
                    else -> "Kilit ekranının saatiyle ya da bildirimlerle çakışırsa başka bir yer seçin."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Section {
            SwitchLine(
                "Hava efektleri",
                settings.wallpaperEffects,
                "Yağmur, kar, dolu, rüzgâr, yıldız parıltısı ve hareket",
            ) { on ->
                app.settings.update { it.copy(wallpaperEffects = on) }
                if (settings.wallpaperMode == WallpaperMode.STILL) applyNow("Duvar kağıdı güncellendi.")
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun ModeLine(title: String, detail: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected, onClick = null)
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Thumbnail(
    backdrop: Backdrop,
    scene: Scene,
    effects: Boolean,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier
            .aspectRatio(0.62f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.secondary, shape) else Modifier)
            .selectable(selected, role = Role.RadioButton, onClick = onClick),
    ) {
        SceneView(backdrop, scene, Modifier.fillMaxSize(), effects = effects, animate = false, focus = true, readable = false)
        Text(
            backdrop.title,
            Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Color(0x99000000)).padding(4.dp),
            color = Color.White,
            fontSize = 11.sp,
            lineHeight = 13.sp,
            minLines = 2,
            maxLines = 2,
        )
    }
}
