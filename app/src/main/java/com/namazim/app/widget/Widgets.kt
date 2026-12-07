package com.namazim.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import com.namazim.app.R
import com.namazim.app.app
import com.namazim.app.core.Hijri
import com.namazim.app.core.Moment
import com.namazim.app.core.Vakit
import com.namazim.app.data.Content
import com.namazim.app.data.Occasion
import com.namazim.app.data.PrayerStatus
import com.namazim.app.data.WidgetStyle
import com.namazim.app.notify.ActionReceiver
import com.namazim.app.notify.RefreshWorker
import com.namazim.app.notify.Scheduler
import com.namazim.app.ui.Format
import com.namazim.app.ui.MainActivity
import com.namazim.app.weather.WeatherCodes
import com.namazim.app.weather.WeatherGlyphs
import java.time.DayOfWeek

/** The text a widget or the home screen shows: an ayet or a hadis. */
data class Reading(val kind: String, val text: String, val ref: String, val page: String)

/** Short enough to be read on a widget. */
private const val WIDGET_LIMIT = 230

/** What the time of day or week calls for, if anything. */
fun occasionAt(vakit: Vakit, day: DayOfWeek): Occasion? = when (vakit) {
    Vakit.IMSAK, Vakit.GUNES -> Occasion.MORNING
    Vakit.OGLE, Vakit.IKINDI -> if (day == DayOfWeek.FRIDAY) Occasion.FRIDAY else null
    Vakit.AKSAM, Vakit.YATSI -> Occasion.NIGHT
}

/**
 * Picks the reading of the moment: ayet and hadis take turns from one vakit to the next.
 * Its page opens the full list at that item.
 */
fun readingFor(context: Context, moment: Moment, offset: Int = 0): Reading {
    val day = moment.prayerDay.toEpochDay()
    val vakit = moment.current.vakit
    val occasion = occasionAt(vakit, moment.prayerDay.dayOfWeek)
    return if (Math.floorMod(vakit.ordinal + offset, 2) == 0) {
        val all = Content.ayets(context)
        val ayet = Content.pick(all.filter { it.text.length <= WIDGET_LIMIT }, { it.occasion }, day, occasion, offset)
        Reading("AYET", ayet.text, ayet.ref, "ayet:${all.indexOf(ayet)}")
    } else {
        val all = Content.hadis(context)
        val hadis = Content.pick(all.filter { it.short.length <= WIDGET_LIMIT }, { it.occasion }, day, occasion, offset)
        Reading("HADİS", hadis.short, hadis.fullRef, "hadis:${all.indexOf(hadis)}")
    }
}

object Widgets {
    private const val PREFS = "widgets"
    private const val OFFSET = "textOffset"
    private const val OFFSET_AT = "textOffsetAt"

    private val CELLS = intArrayOf(R.id.cell0, R.id.cell1, R.id.cell2, R.id.cell3, R.id.cell4, R.id.cell5)
    private val NAMES = intArrayOf(R.id.name0, R.id.name1, R.id.name2, R.id.name3, R.id.name4, R.id.name5)
    private val TIMES = intArrayOf(R.id.time0, R.id.time1, R.id.time2, R.id.time3, R.id.time4, R.id.time5)
    private val TICKS = intArrayOf(R.id.tick0, R.id.tick1, R.id.tick2, R.id.tick3, R.id.tick4, R.id.tick5)
    private val WEATHER_ICONS = intArrayOf(R.id.wicon0, R.id.wicon1, R.id.wicon2, R.id.wicon3, R.id.wicon4, R.id.wicon5)
    private val WEATHER_TEMPS = intArrayOf(R.id.wtemp0, R.id.wtemp1, R.id.wtemp2, R.id.wtemp3, R.id.wtemp4, R.id.wtemp5)

    /** Pictures are drawn at this size and scaled by the view: sharp on every screen, small to send. */
    private const val ICON_PX = 72

    /** What "İkindi 15:28" with its weather needs, padding included, at the normal font size. */
    private const val NEXT_FULL_WIDTH_DP = 150

    /** The drawn icon and the temperature, or nothing while there is no forecast. */
    private fun weather(views: RemoteViews, iconId: Int, tempId: Int, code: Int?, isDay: Boolean, temperature: Double?) {
        if (code == null || temperature == null) {
            views.setViewVisibility(iconId, View.INVISIBLE)
            views.setTextViewText(tempId, "")
            return
        }
        views.setViewVisibility(iconId, View.VISIBLE)
        views.setImageViewBitmap(iconId, WeatherGlyphs.bitmap(WeatherGlyphs.of(code, isDay), ICON_PX))
        views.setContentDescription(iconId, WeatherCodes.title(code))
        views.setTextViewText(tempId, Format.degrees(temperature))
    }

    private val PROVIDERS = listOf(NextVakitWidget::class.java, TimesWidget::class.java, TextWidget::class.java)

    fun updateAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        PROVIDERS.forEach { provider ->
            manager.getAppWidgetIds(ComponentName(context, provider)).forEach { update(context, manager, provider, it) }
        }
    }

    fun update(context: Context, manager: AppWidgetManager, provider: Class<*>, id: Int) {
        val views = when (provider) {
            NextVakitWidget::class.java -> next(context, manager.getAppWidgetOptions(id))
            TimesWidget::class.java -> times(context, manager.getAppWidgetOptions(id))
            else -> text(context)
        }
        manager.updateAppWidget(id, views)
    }

    /** The ↻ button on the text widget. */
    fun nextText(context: Context) {
        val moment = context.app.timeline().at(System.currentTimeMillis())
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt(OFFSET, offset(context, moment) + 1)
            .putString(OFFSET_AT, slotKey(moment))
            .apply()
        updateAll(context)
    }

    private fun slotKey(moment: Moment) = "${moment.prayerDay}:${moment.current.vakit.name}"

    /** How often ↻ was pressed in this vakit; a new vakit starts from its own reading again. */
    private fun offset(context: Context, moment: Moment): Int {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return if (prefs.getString(OFFSET_AT, null) == slotKey(moment)) prefs.getInt(OFFSET, 0) else 0
    }

    private fun background(context: Context, views: RemoteViews) {
        val drawable = when (context.app.settings.value.widgetStyle) {
            WidgetStyle.DARK -> R.drawable.widget_bg_dark
            WidgetStyle.GLASS -> R.drawable.widget_bg_glass
            WidgetStyle.CLEAR -> R.drawable.widget_bg_clear
        }
        views.setInt(R.id.root, "setBackgroundResource", drawable)
    }

    /** [key] tells pending intents apart; one whose page keeps changing needs a fixed key. */
    private fun open(context: Context, page: String, key: String = page): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_PAGE, page)
            .setData(Uri.parse("namazim://widget/$key"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun countdown(views: RemoteViews, target: Long) {
        val base = SystemClock.elapsedRealtime() + (target - System.currentTimeMillis())
        views.setChronometerCountDown(R.id.countdown, true)
        views.setChronometer(R.id.countdown, base, null, true)
    }

    internal fun next(context: Context, options: Bundle): RemoteViews {
        val app = context.app
        val timeline = app.timeline()
        val moment = timeline.at(System.currentTimeMillis())
        val next = moment.next
        // The width in the upright position; 0 while the launcher has not said yet.
        val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        // Too narrow for name, time and weather side by side: the line above already names the vakit.
        val narrow = width > 0 && width < NEXT_FULL_WIDTH_DP * context.resources.configuration.fontScale
        return RemoteViews(context.packageName, R.layout.widget_next).apply {
            background(context, this)
            setTextViewText(R.id.next_label, "${Format.toward(next)} kalan")
            val clock = Format.clock(next.at, timeline.zone)
            setTextViewText(R.id.next_time, if (narrow) clock else "${next.vakit.title} $clock")
            setTextViewText(R.id.place, app.settings.value.place.name)
            val now = System.currentTimeMillis()
            val forecast = app.weather.cached(app.settings.value.place)
            weather(this, R.id.weather_icon, R.id.weather, forecast?.codeAt(now), forecast?.isDayAt(now) ?: true, forecast?.temperatureAt(now))
            val atNext = forecast?.hourAt(next.at)
            weather(this, R.id.next_icon, R.id.next_temp, atNext?.code, atNext?.isDay ?: true, atNext?.temperature)
            // Without a forecast the time stays centred.
            if (atNext == null) setViewVisibility(R.id.next_icon, View.GONE)
            countdown(this, next.at)
            setOnClickPendingIntent(R.id.root, open(context, "vakitler"))
        }
    }

    internal fun times(context: Context, options: Bundle): RemoteViews {
        val app = context.app
        val settings = app.settings.value
        val timeline = app.timeline(settings)
        val now = System.currentTimeMillis()
        val moment = timeline.at(now)
        val recorded = app.tracker.day(moment.prayerDay)
        // The height in the upright position; 0 while the launcher has not said yet.
        val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)

        return RemoteViews(context.packageName, R.layout.widget_times).apply {
            background(context, this)
            setTextViewText(R.id.place, settings.place.name)
            val forecast = app.weather.cached(settings.place)
            weather(this, R.id.weather_icon, R.id.weather, forecast?.codeAt(now), forecast?.isDayAt(now) ?: true, forecast?.temperatureAt(now))
            setTextViewText(R.id.hijri, "${Hijri.of(moment.prayerDay)} · ${Format.dayMonth(moment.prayerDay)}")
            setViewVisibility(R.id.hijri, if (height in 1..150) View.GONE else View.VISIBLE)
            setTextViewText(R.id.next_label, "${Format.toward(moment.next)} kalan")
            countdown(this, moment.next.at)

            Vakit.entries.forEachIndexed { i, vakit ->
                setTextViewText(NAMES[i], vakit.title)
                setTextViewText(TIMES[i], Format.clock(moment.day[vakit], timeline.zone))
                val active = moment.current.vakit == vakit
                setInt(CELLS[i], "setBackgroundResource", if (active) R.drawable.widget_cell_active else 0)
                // The weather expected at that vakit.
                val hour = forecast?.hourAt(timeline.weatherTime(moment, vakit))
                weather(this, WEATHER_ICONS[i], WEATHER_TEMPS[i], hour?.code, hour?.isDay ?: true, hour?.temperature)

                val namaz = vakit.namaz
                val started = moment.day[vakit] <= now
                val mark = when {
                    namaz == null -> ""
                    recorded[namaz] == PrayerStatus.MISSED -> "✗"
                    recorded[namaz] != null -> "✅"
                    started -> "○"
                    else -> "·"
                }
                setTextViewText(TICKS[i], mark)
                if (namaz != null && started) {
                    setOnClickPendingIntent(TICKS[i], ActionReceiver.toggle(context, moment.prayerDay, namaz))
                } else {
                    setOnClickPendingIntent(TICKS[i], open(context, "vakitler"))
                }
            }

            if (height >= 220) {
                val reading = readingFor(context, moment)
                setTextViewText(R.id.ayet, "“${reading.text}” — ${reading.ref}")
                setViewVisibility(R.id.ayet, View.VISIBLE)
                setOnClickPendingIntent(R.id.ayet, open(context, reading.page, "times-reading"))
            } else {
                setViewVisibility(R.id.ayet, View.GONE)
            }
            setOnClickPendingIntent(R.id.root, open(context, "vakitler"))
        }
    }

    private fun text(context: Context): RemoteViews {
        val moment = context.app.timeline().at(System.currentTimeMillis())
        val reading = readingFor(context, moment, offset(context, moment))
        return RemoteViews(context.packageName, R.layout.widget_text).apply {
            background(context, this)
            setTextViewText(R.id.kind, reading.kind)
            setTextViewText(R.id.text, reading.text)
            setTextViewText(R.id.ref, reading.ref)
            setOnClickPendingIntent(R.id.next, ActionReceiver.nextText(context))
            setOnClickPendingIntent(R.id.root, open(context, reading.page, "text-reading"))
        }
    }

    /** Asks the launcher to place a widget; false if it can't. */
    fun pin(context: Context, provider: Class<out AppWidgetProvider>): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        if (!manager.isRequestPinAppWidgetSupported) return false
        return manager.requestPinAppWidget(ComponentName(context, provider), null, null)
    }
}

abstract class BaseWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { Widgets.update(context, manager, javaClass, it) }
        // Make sure the alarms that keep widgets current exist.
        Scheduler.schedule(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        Widgets.update(context, manager, javaClass, id)
    }

    override fun onEnabled(context: Context) {
        RefreshWorker.runNow(context)
    }
}

class NextVakitWidget : BaseWidget()
class TimesWidget : BaseWidget()
class TextWidget : BaseWidget()
