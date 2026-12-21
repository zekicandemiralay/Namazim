package com.namazim.app.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings as SystemSettings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.widthIn
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.namazim.app.app
import com.namazim.app.core.Namaz
import com.namazim.app.core.Vakit
import com.namazim.app.core.YatsiEnd
import com.namazim.app.data.NotifyMode
import com.namazim.app.data.TextSize
import com.namazim.app.data.WidgetStyle
import com.namazim.app.notify.Notifier
import com.namazim.app.notify.ezanVoiceOf
import com.namazim.app.notify.Scheduler
import com.namazim.app.ui.ChoiceDialog
import com.namazim.app.ui.EzanDialog
import com.namazim.app.ui.Format
import com.namazim.app.ui.Line
import com.namazim.app.ui.ScrollPage
import com.namazim.app.ui.Section
import com.namazim.app.ui.SwitchLine
import com.namazim.app.widget.NextVakitWidget
import com.namazim.app.widget.TextWidget
import com.namazim.app.widget.TimesWidget
import com.namazim.app.widget.Widgets
import java.time.LocalDate

private fun start(context: Context, intent: Intent) {
    runCatching { context.startActivity(intent) }
        .onFailure { Toast.makeText(context, "Bu ayar ekranı açılamadı.", Toast.LENGTH_SHORT).show() }
}

private fun appNotificationSettings(context: Context) =
    start(context, Intent(SystemSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(SystemSettings.EXTRA_APP_PACKAGE, context.packageName))

private fun reminderTitle(minutes: Int) = if (minutes == 0) "Kapalı" else "$minutes dakika önce"

private fun sahurTitle(minutes: Int) = if (minutes == 0) "Kapalı" else "$minutes dk önce"

private fun yatsiTitle(end: YatsiEnd) = if (end == YatsiEnd.MIDNIGHT) "Gece yarısından önce" else "İmsaktan önce"

@SuppressLint("BatteryLife")
@Composable
fun SettingsScreen(onBack: () -> Unit, open: (String) -> Unit) {
    val context = LocalContext.current
    val app = context.app
    val settings by app.settings.flow.collectAsStateWithLifecycle()
    var modeFor by remember { mutableStateOf<Vakit?>(null) }
    var choosingReminder by remember { mutableStateOf(false) }
    var choosingYatsi by remember { mutableStateOf(false) }
    var choosingSahur by remember { mutableStateOf(false) }
    var choosingStyle by remember { mutableStateOf(false) }
    var choosingSize by remember { mutableStateOf(false) }
    var choosingEzan by remember { mutableStateOf(false) }

    // The system screens change these behind our back: look again on return.
    var resumed by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        resumed++
        onPauseOrDispose { }
    }
    val notificationsAllowed = remember(resumed) { Notifier.allowed(context) }
    val exact = remember(resumed) { Scheduler.canBeExact(context) }
    val unrestricted = remember(resumed) {
        context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
    }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        resumed++
        if (!granted) appNotificationSettings(context)
    }

    ScrollPage("Ayarlar", onBack) {
        Section("Görünüm") {
            Line("Yazı boyutu", value = settings.textSize.title, onClick = { choosingSize = true })
        }

        Section("Konum") {
            Line("Konum", settings.place.detail.ifBlank { null }, settings.place.name, onClick = { open("konum") })
        }

        Section("Bildirimler") {
            if (!notificationsAllowed) {
                Line("Bildirim izni kapalı", "Açmak için dokunun.", onClick = {
                    if (Build.VERSION.SDK_INT >= 33) askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else appNotificationSettings(context)
                })
            }
            if (!exact && Build.VERSION.SDK_INT >= 31) {
                Line("Tam zamanlı alarm izni kapalı", "Bildirimler gecikebilir. Açmak için dokunun.", onClick = {
                    start(context, Intent(SystemSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
                })
            }
            if (!unrestricted) {
                Line(
                    "Pil kısıtlaması",
                    "Bazı telefonlar bildirimleri geciktirir. Namazım'ı “Kısıtlanmamış” yapmak için dokunun.",
                    onClick = {
                        start(context, Intent(SystemSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
                    },
                )
            }
            Vakit.entries.forEach { vakit ->
                Line(vakit.title, value = settings.notifyMode(vakit).title, onClick = { modeFor = vakit })
            }
            Line(
                "Ezan sesi",
                "“Sesli” seçtiğiniz vakitlerde çalar. Dinleyip seçin.",
                ezanVoiceOf(settings.ezanVoice)?.name ?: "Telefonun sesi",
                onClick = { choosingEzan = true },
            )
            SwitchLine("Akşam hatırlatması", settings.eveningReminder, "İşaretlenmemiş namaz kaldıysa, yatsıdan sonra sessiz bir bildirim") { on ->
                app.settings.update { it.copy(eveningReminder = on) }
            }
            SwitchLine("Sabah duası", settings.morningDua, "İmsak bildirimiyle birlikte günün duası") { on ->
                app.settings.update { it.copy(morningDua = on) }
            }
            SwitchLine("Kandil ve bayram bildirimi", settings.holyDays, "O gün saat 10:00'da") { on ->
                app.settings.update { it.copy(holyDays = on) }
            }
            Line(
                "Sahur hatırlatması",
                "Ramazan'da imsaktan önce bildirim gönderir; çalar saat yerine geçmez.",
                sahurTitle(settings.sahurMinutes),
                onClick = { choosingSahur = true },
            )
            Line("Ses ve titreşim", "Telefonun bildirim ayarlarında", onClick = { appNotificationSettings(context) })
            Line("Deneme bildirimi gönder", onClick = { Notifier.test(context) })
        }

        Section("Vakit çıkmadan hatırlatma") {
            Line(
                "Hatırlatma zamanı",
                "Namazı işaretlemediyseniz vakit çıkmadan haber verir.",
                reminderTitle(settings.remindMinutes),
                onClick = { choosingReminder = true },
            )
            if (settings.remindMinutes > 0) {
                Namaz.entries.forEach { namaz ->
                    SwitchLine(namaz.title, namaz !in settings.remindOff) { on ->
                        app.settings.update { it.copy(remindOff = if (on) it.remindOff - namaz else it.remindOff + namaz) }
                    }
                }
                Line("Yatsı hatırlatması", value = yatsiTitle(settings.yatsiEnd), onClick = { choosingYatsi = true })
            }
        }

        Section("Vakit düzeltme (dakika)") {
            val timeline = app.timeline(settings)
            val times = timeline.day(LocalDate.now(timeline.zone))
            Vakit.entries.forEach { vakit ->
                val value = settings.adjust[vakit] ?: 0
                fun change(by: Int) = app.settings.update {
                    val next = ((it.adjust[vakit] ?: 0) + by).coerceIn(-30, 30)
                    it.copy(adjust = if (next == 0) it.adjust - vakit else it.adjust + (vakit to next))
                }
                Line(
                    vakit.title,
                    detail = "Bugün ${Format.clock(times[vakit], timeline.zone)}",
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { change(-1) }) { Icon(Icons.Filled.Remove, "${vakit.title} bir dakika geri") }
                            Text(
                                if (value > 0) "+$value" else "$value",
                                Modifier.widthIn(min = 32.dp),
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            IconButton(onClick = { change(1) }) { Icon(Icons.Filled.Add, "${vakit.title} bir dakika ileri") }
                        }
                    },
                )
            }
        }

        Section("Ana ekran widget'ları") {
            Line("Widget görünümü", value = settings.widgetStyle.title, onClick = { choosingStyle = true })
            listOf(
                "Sıradaki vakit ekle" to NextVakitWidget::class.java,
                "Namaz vakitleri ekle" to TimesWidget::class.java,
                "Ayet ve hadis ekle" to TextWidget::class.java,
            ).forEach { (title, provider) ->
                Line(title, onClick = {
                    if (!Widgets.pin(context, provider)) {
                        Toast.makeText(context, "Ana ekrana uzun basıp “Widget'lar”dan ekleyin.", Toast.LENGTH_LONG).show()
                    }
                })
            }
        }
    }

    if (choosingEzan) {
        EzanDialog(
            selected = settings.ezanVoice,
            onPick = { id ->
                app.settings.update { it.copy(ezanVoice = id) }
                Notifier.updateEzanChannels(context)
            },
            onDismiss = { choosingEzan = false },
        )
    }
    if (choosingSize) {
        ChoiceDialog(
            "Yazı boyutu",
            TextSize.entries,
            settings.textSize,
            { it.title },
            { size -> app.settings.update { it.copy(textSize = size) } },
        ) { choosingSize = false }
    }
    modeFor?.let { vakit ->
        ChoiceDialog(
            "${vakit.title} bildirimi",
            NotifyMode.entries,
            settings.notifyMode(vakit),
            { it.title },
            { mode -> app.settings.update { it.copy(notify = it.notify + (vakit to mode)) } },
        ) { modeFor = null }
    }
    if (choosingReminder) {
        ChoiceDialog(
            "Vakit çıkmadan",
            listOf(0, 15, 30, 45, 60),
            settings.remindMinutes,
            ::reminderTitle,
            { minutes -> app.settings.update { it.copy(remindMinutes = minutes) } },
        ) { choosingReminder = false }
    }
    if (choosingSahur) {
        ChoiceDialog(
            "İmsaktan ne kadar önce?",
            listOf(0, 30, 45, 60, 90),
            settings.sahurMinutes,
            ::sahurTitle,
            { minutes -> app.settings.update { it.copy(sahurMinutes = minutes) } },
        ) { choosingSahur = false }
    }
    if (choosingYatsi) {
        ChoiceDialog(
            "Yatsı hatırlatması",
            YatsiEnd.entries,
            settings.yatsiEnd,
            ::yatsiTitle,
            { end -> app.settings.update { it.copy(yatsiEnd = end) } },
        ) { choosingYatsi = false }
    }
    if (choosingStyle) {
        ChoiceDialog(
            "Widget görünümü",
            WidgetStyle.entries,
            settings.widgetStyle,
            { it.title },
            { style -> app.settings.update { it.copy(widgetStyle = style) } },
        ) { choosingStyle = false }
    }
}
