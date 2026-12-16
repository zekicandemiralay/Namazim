package com.namazim.app.notify

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationManagerCompat
import com.namazim.app.app
import com.namazim.app.core.Namaz
import com.namazim.app.core.Vakit
import com.namazim.app.data.PrayerStatus
import com.namazim.app.data.enumOrNull
import com.namazim.app.widget.Widgets
import java.time.LocalDate
import java.util.concurrent.Executors

private val worker = Executors.newSingleThreadExecutor()

/** Runs [block] off the main thread while keeping the process alive. */
private fun BroadcastReceiver.inBackground(block: () -> Unit) {
    val pending = goAsync()
    worker.execute {
        try {
            block()
        } finally {
            pending.finish()
        }
    }
}

/** An alarm from [Scheduler] went off. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val alarm = Scheduler.parse(intent) ?: return
        val app = context.applicationContext
        inBackground {
            // Alarms delivered long after their time (phone was off) say nothing.
            val late = System.currentTimeMillis() - alarm.at
            when (alarm.type) {
                AlarmType.VAKIT -> {
                    val vakit = enumOrNull<Vakit>(alarm.name)
                    if (vakit != null) {
                        // The window before this vakit is over: its reminder has no use any more.
                        Namaz.entries.filter { it.end == vakit }.forEach { Notifier.cancelFor(app, it) }
                        if (late < 20 * 60_000L) Notifier.vakit(app, alarm.date, vakit)
                    }
                }
                AlarmType.REMIND -> enumOrNull<Namaz>(alarm.name)?.let { Notifier.reminder(app, alarm.date, it) }
                AlarmType.EVENING -> if (late < 2 * 3_600_000L) Notifier.evening(app, alarm.date)
                AlarmType.HOLY -> if (late < 12 * 3_600_000L) Notifier.holy(app, alarm.name, alarm.date)
                // Says nothing once imsak has passed.
                AlarmType.SAHUR -> Notifier.sahur(app, alarm.date)
                AlarmType.TICK -> Unit
            }
            Scheduler.schedule(app)
            Widgets.updateAll(app)
            RefreshWorker.runNow(app)
        }
    }
}

/** Buttons in notifications and widgets. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        when (intent.action) {
            ACTION_DONE, ACTION_TOGGLE -> {
                val date = intent.getStringExtra(EXTRA_DATE)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return
                val namaz = enumOrNull<Namaz>(intent.getStringExtra(EXTRA_NAMAZ)) ?: return
                val notification = intent.getIntExtra(EXTRA_NOTIFICATION, -1)
                inBackground {
                    val tracker = app.app.tracker
                    val toggleOff = intent.action == ACTION_TOGGLE && tracker.status(date, namaz)?.prayed == true
                    tracker.set(date, namaz, if (toggleOff) null else PrayerStatus.DONE)
                    if (notification >= 0) NotificationManagerCompat.from(app).cancel(notification)
                    if (!toggleOff) Notifier.cancelFor(app, namaz)
                    Scheduler.schedule(app)
                    Widgets.updateAll(app)
                }
            }
            ACTION_NEXT_TEXT -> inBackground {
                Widgets.nextText(app)
            }
        }
    }

    companion object {
        const val ACTION_DONE = "com.namazim.app.DONE"
        const val ACTION_TOGGLE = "com.namazim.app.TOGGLE"
        const val ACTION_NEXT_TEXT = "com.namazim.app.NEXT_TEXT"
        private const val EXTRA_DATE = "date"
        private const val EXTRA_NAMAZ = "namaz"
        private const val EXTRA_NOTIFICATION = "notification"

        private fun prayer(context: Context, action: String, date: LocalDate, namaz: Namaz, notification: Int): PendingIntent {
            val intent = Intent(context, ActionReceiver::class.java)
                .setAction(action)
                .setData(Uri.parse("namazim://prayer/$date/${namaz.name}/$notification"))
                .putExtra(EXTRA_DATE, date.toString())
                .putExtra(EXTRA_NAMAZ, namaz.name)
                .putExtra(EXTRA_NOTIFICATION, notification)
            return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        fun markDone(context: Context, date: LocalDate, namaz: Namaz, notification: Int) =
            prayer(context, ACTION_DONE, date, namaz, notification)

        fun toggle(context: Context, date: LocalDate, namaz: Namaz) = prayer(context, ACTION_TOGGLE, date, namaz, -1)

        fun nextText(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context, 0,
            Intent(context, ActionReceiver::class.java).setAction(ACTION_NEXT_TEXT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

/** The phone restarted, the app was updated, or the clock changed: all alarms must be set again. */
class SystemReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        inBackground {
            RefreshWorker.ensurePeriodic(app)
            Scheduler.schedule(app)
            Widgets.updateAll(app)
            RefreshWorker.runNow(app)
        }
    }
}
