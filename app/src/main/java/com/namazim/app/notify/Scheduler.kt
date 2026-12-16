package com.namazim.app.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.namazim.app.app
import com.namazim.app.core.Namaz
import java.time.LocalDate

/** Hands the planned alarms to Android. Safe to call as often as needed. */
object Scheduler {
    const val ACTION_ALARM = "com.namazim.app.ALARM"
    const val EXTRA_TYPE = "type"
    const val EXTRA_AT = "at"
    const val EXTRA_DATE = "date"
    const val EXTRA_NAME = "name"

    private const val PREFS = "alarms"
    private const val KEYS = "keys"

    fun canBeExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    @Synchronized
    fun schedule(context: Context) {
        val app = context.app
        val settings = app.settings.value
        val manager = context.getSystemService(AlarmManager::class.java)
        val alarms = Planner.plan(System.currentTimeMillis(), app.timeline(settings), settings) { date, namaz ->
            app.tracker.status(date, namaz) != null
        }

        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val before = prefs.getStringSet(KEYS, emptySet()).orEmpty()
        val now = alarms.map { it.key }.toSet()
        (before - now).forEach { key -> manager.cancel(pending(context, key, null)) }

        val exact = canBeExact(context)
        for (alarm in alarms) {
            val intent = pending(context, alarm.key, alarm)
            val type = if (alarm.wakes) AlarmManager.RTC_WAKEUP else AlarmManager.RTC
            try {
                when {
                    exact && alarm.wakes -> manager.setExactAndAllowWhileIdle(type, alarm.at, intent)
                    exact -> manager.setExact(type, alarm.at, intent)
                    else -> manager.setAndAllowWhileIdle(type, alarm.at, intent)
                }
            } catch (_: SecurityException) {
                // The permission was taken away between the check and the call.
                manager.setAndAllowWhileIdle(type, alarm.at, intent)
            }
        }
        prefs.edit().putStringSet(KEYS, now).apply()

        val today = app.timeline(settings).at(System.currentTimeMillis()).prayerDay
        if (app.tracker.day(today).size == Namaz.entries.size) Notifier.clearEvening(context)
    }

    /** The same key gives the same PendingIntent, so a later call replaces or cancels it. */
    private fun pending(context: Context, key: String, alarm: Alarm?): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java)
            .setAction(ACTION_ALARM)
            .setData(Uri.parse("namazim://alarm/${Uri.encode(key)}"))
        if (alarm != null) {
            intent.putExtra(EXTRA_TYPE, alarm.type.name)
                .putExtra(EXTRA_AT, alarm.at)
                .putExtra(EXTRA_DATE, alarm.date.toString())
                .putExtra(EXTRA_NAME, alarm.name)
        }
        return PendingIntent.getBroadcast(
            context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun parse(intent: Intent): Alarm? {
        val type = AlarmType.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_TYPE) } ?: return null
        val date = intent.getStringExtra(EXTRA_DATE)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
        val name = intent.getStringExtra(EXTRA_NAME) ?: return null
        return Alarm(type, intent.getLongExtra(EXTRA_AT, 0), date, name, wakes = false)
    }
}
