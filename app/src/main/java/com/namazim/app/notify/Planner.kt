package com.namazim.app.notify

import com.namazim.app.core.Hijri
import com.namazim.app.core.Namaz
import com.namazim.app.core.Ramazan
import com.namazim.app.core.Timeline
import com.namazim.app.core.Vakit
import com.namazim.app.data.Settings
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

enum class AlarmType {
    /** A new vakit begins. */
    VAKIT,
    /** The current vakit is running out. */
    REMIND,
    /** A religious day or night. */
    HOLY,
    /** Time to get up for sahur. */
    SAHUR,
    /** Prayers of the day are still unmarked. */
    EVENING,
    /** Nothing to say: only widgets and wallpaper change. */
    TICK,
}

/** [name] is a Vakit, a Namaz or a label, depending on the type. [wakes] alarms may wake the phone. */
data class Alarm(val type: AlarmType, val at: Long, val date: LocalDate, val name: String, val wakes: Boolean) {
    val key: String get() = "${type.name}/$date/$name"
}

/** Decides which alarms the next two days need. Pure, so it can be tested. */
object Planner {
    private const val HORIZON = 48 * 3_600_000L
    private const val MINUTE = 60_000L

    /** How long after yatsı begins the day is looked back on. */
    private const val EVENING_AFTER = 45 * MINUTE

    fun plan(
        now: Long,
        timeline: Timeline,
        settings: Settings,
        recorded: (LocalDate, Namaz) -> Boolean,
    ): List<Alarm> {
        val until = now + HORIZON
        val today = Instant.ofEpochMilli(now).atZone(timeline.zone).toLocalDate()
        val out = ArrayList<Alarm>()
        fun add(alarm: Alarm) {
            if (alarm.at > now && alarm.at <= until) out += alarm
        }

        for (offset in -1L..2L) {
            val date = today.plusDays(offset)
            val day = timeline.day(date)

            for (vakit in Vakit.entries) {
                val speaks = settings.notifyMode(vakit) != com.namazim.app.data.NotifyMode.OFF ||
                    (vakit == Vakit.IMSAK && settings.morningDua)
                add(Alarm(AlarmType.VAKIT, day[vakit], date, vakit.name, wakes = speaks))
            }

            if (settings.remindMinutes > 0) {
                for (namaz in Namaz.entries) {
                    if (namaz in settings.remindOff || recorded(date, namaz)) continue
                    val window = timeline.window(date, namaz)
                    val at = timeline.reminderEnd(window, settings.yatsiEnd) - settings.remindMinutes * MINUTE
                    if (at > window.start) add(Alarm(AlarmType.REMIND, at, date, namaz.name, wakes = true))
                }
            }

            if (settings.eveningReminder && Namaz.entries.any { !recorded(date, it) }) {
                add(Alarm(AlarmType.EVENING, day[Vakit.YATSI] + EVENING_AFTER, date, "GECE", wakes = true))
            }

            if (settings.sahurMinutes > 0 && Ramazan.isIn(date)) {
                val at = day[Vakit.IMSAK] - settings.sahurMinutes * MINUTE
                add(Alarm(AlarmType.SAHUR, at, date, "SAHUR", wakes = true))
            }

            // When the wallpaper moves to the next part of the day, and when the date changes.
            add(Alarm(AlarmType.TICK, day[Vakit.GUNES] + 45 * MINUTE + 1000, date, "GUNDUZ", wakes = false))
            add(Alarm(AlarmType.TICK, day[Vakit.AKSAM] - 75 * MINUTE + 1000, date, "AKSAM", wakes = false))
            val midnight = date.atStartOfDay(timeline.zone).toInstant().toEpochMilli()
            add(Alarm(AlarmType.TICK, midnight + 1000, date, "GUN", wakes = false))

            if (settings.holyDays) {
                for (holy in Hijri.religiousDaysOn(date)) {
                    val at = date.atTime(LocalTime.of(10, 0)).atZone(timeline.zone).toInstant().toEpochMilli()
                    add(Alarm(AlarmType.HOLY, at, date, holy.name, wakes = true))
                }
            }
        }
        return out.sortedBy { it.at }
    }
}
