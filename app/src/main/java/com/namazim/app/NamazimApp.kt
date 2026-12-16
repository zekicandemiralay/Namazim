package com.namazim.app

import android.app.Application
import android.content.Context
import com.namazim.app.core.PrayerCalc
import com.namazim.app.core.Timeline
import com.namazim.app.data.Settings
import com.namazim.app.data.SettingsStore
import com.namazim.app.data.Tracker
import com.namazim.app.notify.Notifier
import com.namazim.app.notify.RefreshWorker
import com.namazim.app.quran.QuranPrefs
import com.namazim.app.weather.WeatherRepository

class NamazimApp : Application() {
    val settings by lazy { SettingsStore(this) }
    val tracker by lazy { Tracker(this) }
    val weather by lazy { WeatherRepository(this) }
    val quran by lazy { QuranPrefs(this) }

    private var timelineKey: Any? = null
    private var timelineValue: Timeline? = null

    /** The prayer times for the chosen place; rebuilt only when the place or the corrections change. */
    @Synchronized
    fun timeline(s: Settings = settings.value): Timeline {
        val place = s.place
        val zone = place.zoneId
        val key = listOf(place.latitude, place.longitude, s.adjust, zone)
        timelineValue?.takeIf { key == timelineKey }?.let { return it }
        val adjust = s.adjust
        val timeline = Timeline({ date -> PrayerCalc.compute(date, place.latitude, place.longitude, adjust) }, zone)
        timelineKey = key
        timelineValue = timeline
        return timeline
    }

    override fun onCreate() {
        super.onCreate()
        Notifier.createChannels(this)
        RefreshWorker.ensurePeriodic(this)
    }
}

val Context.app: NamazimApp get() = applicationContext as NamazimApp
