package com.namazim.app.notify

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.media.AudioAttributes
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.namazim.app.R
import com.namazim.app.app
import com.namazim.app.core.Namaz
import com.namazim.app.core.Ramazan
import com.namazim.app.core.Vakit
import com.namazim.app.core.YatsiEnd
import com.namazim.app.data.Content
import com.namazim.app.data.NotifyMode
import com.namazim.app.ui.Format
import com.namazim.app.ui.MainActivity
import java.time.LocalDate

/** Writes the notifications. */
object Notifier {
    private const val SOUND = "vakit_sesli"
    private const val SILENT = "vakit_sessiz"
    private const val REMIND = "hatirlatma"
    private const val HOLY = "dini_gunler"
    private const val SAHUR = "sahur"
    private const val EVENING = "aksam"
    private const val EZAN_PREFIX = "ezan_"

    private const val VAKIT_ID = 100
    private const val REMIND_ID = 200
    private const val HOLY_ID = 300
    private const val TEST_ID = 400
    private const val SAHUR_ID = 500
    private const val EVENING_ID = 600

    private const val GREEN = 0xFF0F5C46.toInt()

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        fun channel(id: String, name: String, importance: Int, silent: Boolean = false) {
            val channel = NotificationChannel(id, name, importance)
            if (silent) {
                channel.setSound(null, null)
                channel.enableVibration(false)
            }
            manager.createNotificationChannel(channel)
        }
        channel(SOUND, "Vakit bildirimleri (sesli)", NotificationManager.IMPORTANCE_HIGH)
        channel(SILENT, "Vakit bildirimleri (sessiz)", NotificationManager.IMPORTANCE_LOW, silent = true)
        channel(REMIND, "Vakit çıkmadan hatırlatma", NotificationManager.IMPORTANCE_HIGH)
        channel(HOLY, "Dini günler ve kandiller", NotificationManager.IMPORTANCE_DEFAULT)
        channel(SAHUR, "Sahur hatırlatması", NotificationManager.IMPORTANCE_HIGH)
        channel(EVENING, "Akşam hatırlatması (sessiz)", NotificationManager.IMPORTANCE_LOW, silent = true)
        updateEzanChannels(context)
    }

    /**
     * One channel for each recording of the chosen ezan voice (a channel's sound cannot change once made), and
     * none for the voices not chosen, so the phone's notification settings list only what is in use.
     */
    fun updateEzanChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val voice = ezanVoiceOf(context.app.settings.value.ezanVoice)
        val wanted = voice?.recordings.orEmpty()
        manager.notificationChannels
            .filter { it.id.startsWith(EZAN_PREFIX) && wanted.none { r -> r.key == it.id } }
            .forEach { manager.deleteNotificationChannel(it.id) }
        if (voice == null) return
        wanted.forEach { recording ->
            val title = "Ezan: ${voice.name}" + if (recording == voice.sabah) " (sabah)" else ""
            val channel = NotificationChannel(recording.key, title, NotificationManager.IMPORTANCE_HIGH)
            channel.setSound(
                Uri.parse("android.resource://${context.packageName}/${recording.raw}"),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            manager.createNotificationChannel(channel)
        }
    }

    /** The channel a sounding notification for [vakit] goes through: the chosen ezan, or the phone's sound. */
    private fun soundChannel(context: Context, vakit: Vakit?): String {
        // The rising sun is no time of ezan.
        val voice = ezanVoiceOf(context.app.settings.value.ezanVoice)?.takeIf { vakit != Vakit.GUNES }
            ?: return SOUND
        val recording = if (vakit == null) voice.normal else voice.recordingFor(vakit)
        // The settings may have changed since the channels were made.
        updateEzanChannels(context)
        return recording.key
    }

    fun allowed(context: Context): Boolean {
        val granted = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        return granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    @SuppressLint("MissingPermission")
    private fun post(context: Context, id: Int, notification: Notification) {
        if (allowed(context)) NotificationManagerCompat.from(context).notify(id, notification)
    }

    private fun open(context: Context, page: String, request: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_PAGE, page)
            .setData(Uri.parse("namazim://page/$page"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(context, request, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun builder(context: Context, channel: String, title: String, text: String, page: String) =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(GREEN)
            .setContentTitle(title)
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(open(context, page, 0))

    private fun prayedAction(context: Context, date: LocalDate, namaz: Namaz, notificationId: Int) =
        NotificationCompat.Action.Builder(
            0, "Kıldım",
            ActionReceiver.markDone(context, date, namaz, notificationId),
        ).build()

    /** A vakit began. For İmsak it carries the morning dua. */
    fun vakit(context: Context, date: LocalDate, vakit: Vakit) {
        val app = context.app
        val settings = app.settings.value
        var mode = settings.notifyMode(vakit)
        val withDua = vakit == Vakit.IMSAK && settings.morningDua
        if (mode == NotifyMode.OFF) {
            if (!withDua) return
            mode = NotifyMode.SILENT
        }
        val timeline = app.timeline(settings)
        val zone = timeline.zone
        val day = timeline.day(date)
        fun clock(v: Vakit) = Format.clock(day[v], zone)

        val ramazan = Ramazan.isIn(date)
        val title: String
        val text: String
        when (vakit) {
            Vakit.IMSAK -> {
                title = if (ramazan) "Sahur bitti: sabah namazı vakti" else "Sabah namazı vakti"
                text = "İmsak ${clock(Vakit.IMSAK)} · Güneş ${clock(Vakit.GUNES)}"
            }
            Vakit.GUNES -> {
                title = "Güneş doğdu"
                text = "Sabah namazının vakti çıktı (${clock(Vakit.GUNES)})."
            }
            else -> {
                title = if (ramazan && vakit == Vakit.AKSAM) "İftar vakti" else "${vakit.title} vakti girdi"
                val end = Format.clock(timeline.window(date, vakit.namaz!!).end, zone)
                text = "${clock(vakit)} · Vaktin sonu: $end"
            }
        }

        val channel = if (mode == NotifyMode.SOUND) soundChannel(context, vakit) else SILENT
        val builder = builder(context, channel, title, text, if (withDua) "dua" else "vakitler")
            .setWhen(day[vakit])
            .setShowWhen(true)

        if (withDua) {
            val duas = Content.duas(context)
            val dua = duas[Content.rotation(date.toEpochDay(), 0, 0, duas.size)]
            builder.setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("$text\n\n☀ Sabah duası: ${dua.title}\n${dua.text}\n(${dua.ref})")
                    .setBigContentTitle(title),
            )
            builder.addAction(NotificationCompat.Action.Builder(0, "Duayı oku", open(context, "dua", 1)).build())
        }

        val id = VAKIT_ID + vakit.ordinal
        vakit.namaz?.let { builder.addAction(prayedAction(context, date, it, id)) }

        // Only the newest vakit stays in the shade.
        val manager = NotificationManagerCompat.from(context)
        Vakit.entries.filter { it != vakit }.forEach { manager.cancel(VAKIT_ID + it.ordinal) }
        post(context, id, builder.build())
    }

    /** The prayer's time is running out and it isn't marked as prayed. */
    fun reminder(context: Context, date: LocalDate, namaz: Namaz) {
        val app = context.app
        val settings = app.settings.value
        if (app.tracker.status(date, namaz) != null) return
        val timeline = app.timeline(settings)
        val window = timeline.window(date, namaz)
        val end = timeline.reminderEnd(window, settings.yatsiEnd)
        val now = System.currentTimeMillis()
        if (now >= end) return
        val left = Format.span(end - now)
        val clock = Format.clock(end, timeline.zone)
        val midnight = namaz == Namaz.YATSI && settings.yatsiEnd == YatsiEnd.MIDNIGHT
        val title = if (midnight) "Yatsı hatırlatması" else "${namaz.title} vaktinin çıkmasına $left"
        val text = if (midnight) {
            "Namazınızı kıldınız mı? Gece yarısına $left kaldı ($clock)."
        } else {
            "Namazınızı kıldınız mı? Vaktin sonu: $clock."
        }
        val id = REMIND_ID + namaz.ordinal
        val notification = builder(context, REMIND, title, text, "takip")
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .addAction(prayedAction(context, date, namaz, id))
            .setTimeoutAfter(end - now)
            .build()
        post(context, id, notification)
    }

    /**
     * A quiet word at night about the prayers not marked yet. Only for someone who keeps the record:
     * with nothing marked for a week, it stays silent.
     */
    fun evening(context: Context, date: LocalDate) {
        val tracker = context.app.tracker
        val open = Namaz.entries - tracker.day(date).keys
        if (open.isEmpty() || tracker.range(date.minusDays(6), date).isEmpty()) return
        val text = "İşaretlenmemiş: ${open.joinToString(", ") { it.title }}. Dokunup ağacınızı büyütün."
        val notification = builder(context, EVENING, "Bugünün ağacı sizi bekliyor", text, "takip")
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            // Of no use by the next morning.
            .setTimeoutAfter(6 * 3_600_000L)
            .build()
        post(context, EVENING_ID, notification)
    }

    /** Every prayer is marked: the evening's word has nothing left to say. */
    fun clearEvening(context: Context) = NotificationManagerCompat.from(context).cancel(EVENING_ID)

    fun cancelFor(context: Context, namaz: Namaz) {
        val manager = NotificationManagerCompat.from(context)
        manager.cancel(REMIND_ID + namaz.ordinal)
    }

    fun holy(context: Context, name: String, date: LocalDate) {
        val day = com.namazim.app.core.Hijri.religiousDaysOn(date).firstOrNull { it.name == name } ?: return
        val title = if (day.night) "Bu gece $name" else "Bugün $name"
        val text = Format.longDate(date) + if (day.approximate) " (tahmini)" else ""
        post(context, HOLY_ID, builder(context, HOLY, title, text, "takvim").build())
    }

    /** The sahur reminder; it leaves the shade by itself at imsak. */
    fun sahur(context: Context, date: LocalDate) {
        val timeline = context.app.timeline()
        val imsak = timeline.day(date)[Vakit.IMSAK]
        val now = System.currentTimeMillis()
        if (now >= imsak) return
        val text = "İmsak ${Format.clock(imsak, timeline.zone)} · ${Format.span(imsak - now)} kaldı."
        val notification = builder(context, SAHUR, "Sahur vakti", text, "vakitler")
            .setTimeoutAfter(imsak - now)
            .build()
        post(context, SAHUR_ID, notification)
    }

    fun test(context: Context) {
        val notification = builder(
            context, soundChannel(context, null), "Deneme bildirimi",
            "Vakit bildirimleri bu sesle gelecek. Ezan uzun sürer; bildirimi kaydırınca ses durur.", "ayarlar",
        ).build()
        post(context, TEST_ID, notification)
    }
}
