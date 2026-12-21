package com.namazim.app.ui.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.namazim.app.app
import com.namazim.app.ui.Line
import com.namazim.app.ui.ScrollPage
import com.namazim.app.ui.Section

@Composable
private fun Entry(icon: ImageVector, title: String, detail: String, onClick: () -> Unit) {
    Line(
        title = title,
        detail = detail,
        onClick = onClick,
        leading = { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) },
    )
}

@Composable
fun MenuScreen(open: (String) -> Unit) {
    val settings by LocalContext.current.app.settings.flow.collectAsStateWithLifecycle()
    ScrollPage("Menü") {
        Section {
            Entry(Icons.Filled.Explore, "Kıble Pusulası", "Kâbe yönünü bulun") { open("kible") }
            Entry(Icons.Filled.Place, "Yakındaki Camiler", "En yakın camiler, adresleri ve yol tarifi") { open("camiler") }
            Entry(Icons.Filled.WbSunny, "Hava Durumu", "Saatlik ve günlük tahmin") { open("hava") }
            Entry(Icons.Filled.CalendarMonth, "Takvim", "Hicri tarih, kandiller, imsakiye") { open("takvim") }
        }
        Section {
            Entry(Icons.Filled.Share, "Tebrik Kartı", "Cuma, kandil ve bayram mesajı; ayet, hadis ya da kısa dilek") { open("kart") }
            Entry(Icons.Filled.Wallpaper, "Arka Plan", "Her gün başka bir cami; hava ve saate göre değişen manzara") { open("arkaplan") }
        }
        Section {
            Entry(Icons.Filled.AutoStories, "Dualar", "Sabah duaları ve Kur'an'dan dualar") { open("dua") }
            Entry(Icons.AutoMirrored.Filled.MenuBook, "Ayetler", "Meal ve Arapça metin") { open("ayet") }
            Entry(Icons.Filled.FormatQuote, "Hadisler", "Buhârî, Tirmizî ve diğer kaynaklardan") { open("hadis") }
        }
        Section {
            Entry(Icons.Filled.LocationOn, "Konum", settings.place.name) { open("konum") }
            Entry(Icons.Filled.Settings, "Ayarlar", "Bildirimler, vakit düzeltme, widget") { open("ayarlar") }
            Entry(Icons.Filled.Info, "Hakkında", "Kaynaklar, fotoğraflar, gizlilik") { open("hakkinda") }
        }
    }
}
