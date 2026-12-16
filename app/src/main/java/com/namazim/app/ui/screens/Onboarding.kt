package com.namazim.app.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.namazim.app.app
import com.namazim.app.data.Content
import com.namazim.app.ui.Gold
import com.namazim.app.ui.LightStatusIcons
import com.namazim.app.ui.SceneView
import com.namazim.app.wallpaper.Scene
import com.namazim.app.wallpaper.TimeSlot

/** First start: welcome, where are you, may we notify you. */
@Composable
fun Onboarding() {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val context = LocalContext.current

    fun finish() = context.app.settings.update { it.copy(onboarded = true) }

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
            val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { finish() }
            Welcome(
                title = "Bildirimler",
                text = "Vakit girdiğinde ve vakit çıkmadan önce haber verelim. Sabah vaktinde günün duasını da gönderelim.",
            ) {
                Primary("Bildirimlere izin ver") {
                    if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS) else finish()
                }
                TextButton(onClick = { finish() }) { Text("Şimdilik geç", color = Color.White) }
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

@Composable
private fun Primary(text: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(52.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color(0xFF2B2000)),
    ) { Text(text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun Welcome(title: String, text: String, actions: @Composable () -> Unit) {
    val context = LocalContext.current
    val backdrop = remember { Content.backdrops(context).first() }
    val scene = remember { Scene.of(TimeSlot.AKSAM, 1) }
    LightStatusIcons()
    Box(Modifier.fillMaxSize().background(Color(0xFF0F5C46))) {
        SceneView(backdrop, scene, Modifier.fillMaxSize(), readable = false)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color(0xF2000000))))
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(28.dp),
            verticalArrangement = Arrangement.Bottom,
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
