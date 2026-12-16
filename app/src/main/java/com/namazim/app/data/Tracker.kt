package com.namazim.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.namazim.app.core.Namaz
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

/** What the person recorded for one prayer. No record means nothing was recorded yet. */
enum class PrayerStatus(val title: String) {
    DONE("Kıldım"),
    /** Prayed after its time. */
    LATE("Kazasını kıldım"),
    MISSED("Kılmadım");

    val prayed: Boolean get() = this != MISSED
}

/** Prayers owed ("kaza"). Vitir is owed along with the five. */
enum class KazaType(val title: String) {
    SABAH("Sabah"), OGLE("Öğle"), IKINDI("İkindi"), AKSAM("Akşam"), YATSI("Yatsı"), VITIR("Vitir");

    companion object {
        fun of(namaz: Namaz) = valueOf(namaz.name)
    }
}

data class PrayerStats(val prayed: Int, val late: Int, val missed: Int)

/**
 * The prayer record, in a small database on the phone.
 * [version] counts changes so screens know when to read again.
 */
class Tracker(context: Context) : SQLiteOpenHelper(context, "takip.db", null, 1) {
    private val changes = MutableStateFlow(0)
    val version: StateFlow<Int> = changes.asStateFlow()

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE prayer(date TEXT NOT NULL, namaz TEXT NOT NULL, status TEXT NOT NULL, PRIMARY KEY(date, namaz))")
        db.execSQL("CREATE TABLE kaza(type TEXT PRIMARY KEY, owed INTEGER NOT NULL DEFAULT 0, made INTEGER NOT NULL DEFAULT 0)")
        KazaType.entries.forEach { db.execSQL("INSERT INTO kaza(type) VALUES('${it.name}')") }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    private fun changed() {
        changes.value += 1
    }

    fun status(date: LocalDate, namaz: Namaz): PrayerStatus? =
        readableDatabase.rawQuery(
            "SELECT status FROM prayer WHERE date = ? AND namaz = ?",
            arrayOf(date.toString(), namaz.name),
        ).use { c -> if (c.moveToFirst()) enumOrNull<PrayerStatus>(c.getString(0)) else null }

    fun day(date: LocalDate): Map<Namaz, PrayerStatus> = range(date, date)[date].orEmpty()

    fun range(from: LocalDate, to: LocalDate): Map<LocalDate, Map<Namaz, PrayerStatus>> {
        val out = HashMap<LocalDate, MutableMap<Namaz, PrayerStatus>>()
        readableDatabase.rawQuery(
            "SELECT date, namaz, status FROM prayer WHERE date BETWEEN ? AND ?",
            arrayOf(from.toString(), to.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                val namaz = enumOrNull<Namaz>(c.getString(1)) ?: continue
                val status = enumOrNull<PrayerStatus>(c.getString(2)) ?: continue
                out.getOrPut(LocalDate.parse(c.getString(0))) { HashMap() }[namaz] = status
            }
        }
        return out
    }

    /**
     * Records (or with null, clears) one prayer. Marking a prayer as missed adds it to the kaza
     * balance, and taking that mark back removes it again.
     */
    @Synchronized
    fun set(date: LocalDate, namaz: Namaz, status: PrayerStatus?) {
        val old = status(date, namaz)
        if (old == status) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            if (status == null) {
                db.delete("prayer", "date = ? AND namaz = ?", arrayOf(date.toString(), namaz.name))
            } else {
                val row = ContentValues().apply {
                    put("date", date.toString())
                    put("namaz", namaz.name)
                    put("status", status.name)
                }
                db.insertWithOnConflict("prayer", null, row, SQLiteDatabase.CONFLICT_REPLACE)
            }
            val delta = kazaDelta(old, status)
            if (delta != 0) addOwed(db, KazaType.of(namaz), delta)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        changed()
    }

    private fun addOwed(db: SQLiteDatabase, type: KazaType, delta: Int) {
        db.execSQL("UPDATE kaza SET owed = MAX(owed + ?, 0) WHERE type = ?", arrayOf<Any>(delta, type.name))
    }

    fun owed(): Map<KazaType, Int> = kazaColumn("owed")

    /** Kaza prayers made up so far. */
    fun madeUp(): Map<KazaType, Int> = kazaColumn("made")

    private fun kazaColumn(column: String): Map<KazaType, Int> {
        val out = KazaType.entries.associateWith { 0 }.toMutableMap()
        readableDatabase.rawQuery("SELECT type, $column FROM kaza", null).use { c ->
            while (c.moveToNext()) enumOrNull<KazaType>(c.getString(0))?.let { out[it] = c.getInt(1) }
        }
        return out
    }

    /**
     * One kaza prayer was prayed: the balance goes down. If a day holds that prayer as missed, the
     * latest such day now shows it as made up, so that day's tree grows.
     */
    @Synchronized
    fun makeUp(type: KazaType) {
        if ((owed()[type] ?: 0) <= 0) return
        val namaz = enumOrNull<Namaz>(type.name)
        val missed = namaz?.let(::latestMissed)
        val db = writableDatabase
        db.beginTransaction()
        try {
            // Marking the day takes the prayer off the balance by itself.
            if (namaz != null && missed != null) set(missed, namaz, PrayerStatus.LATE)
            else addOwed(db, type, -1)
            db.execSQL("UPDATE kaza SET made = made + 1 WHERE type = ?", arrayOf<Any>(type.name))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        changed()
    }

    private fun latestMissed(namaz: Namaz): LocalDate? =
        readableDatabase.rawQuery(
            "SELECT date FROM prayer WHERE namaz = ? AND status = ? ORDER BY date DESC LIMIT 1",
            arrayOf(namaz.name, PrayerStatus.MISSED.name),
        ).use { c -> if (c.moveToFirst()) LocalDate.parse(c.getString(0)) else null }

    /** Manual correction of what is owed. */
    @Synchronized
    fun setOwed(type: KazaType, count: Int) {
        writableDatabase.execSQL("UPDATE kaza SET owed = ? WHERE type = ?", arrayOf<Any>(count.coerceIn(0, 100_000), type.name))
        changed()
    }

    @Synchronized
    fun addOwed(type: KazaType, delta: Int) {
        addOwed(writableDatabase, type, delta)
        changed()
    }

    fun stats(from: LocalDate, to: LocalDate): PrayerStats {
        val all = range(from, to).values.flatMap { it.values }
        return PrayerStats(
            prayed = all.count { it == PrayerStatus.DONE },
            late = all.count { it == PrayerStatus.LATE },
            missed = all.count { it == PrayerStatus.MISSED },
        )
    }

    /** Days in a row, up to [today], with all five prayed. Today counts only once it is complete. */
    fun streak(today: LocalDate): Int {
        val days = range(today.minusDays(1000), today)
        return streakOf(today) { date -> grown(days[date]) }
    }

    companion object {
        /** How far a day's tree has grown: one step for each prayer prayed, in time or made up. */
        fun grown(day: Map<Namaz, PrayerStatus>?): Int = day?.values?.count { it.prayed } ?: 0

        fun kazaDelta(old: PrayerStatus?, new: PrayerStatus?): Int =
            (if (new == PrayerStatus.MISSED) 1 else 0) - (if (old == PrayerStatus.MISSED) 1 else 0)

        fun streakOf(today: LocalDate, prayed: (LocalDate) -> Int): Int {
            var date = if (prayed(today) == Namaz.entries.size) today else today.minusDays(1)
            var count = 0
            while (prayed(date) == Namaz.entries.size) {
                count++
                date = date.minusDays(1)
            }
            return count
        }
    }
}
