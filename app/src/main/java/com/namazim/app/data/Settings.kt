package com.namazim.app.data

import android.content.Context
import android.content.SharedPreferences
import com.namazim.app.core.Namaz
import com.namazim.app.core.Vakit
import com.namazim.app.core.YatsiEnd
import com.namazim.app.wallpaper.OverlayPosition
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.time.ZoneId

data class Place(
    val name: String,
    val detail: String,
    val latitude: Double,
    val longitude: Double,
    val fromDevice: Boolean,
    /** IANA time zone of a place picked by name; blank means the phone's own. */
    val zone: String = "",
) {
    val zoneId: ZoneId
        get() = if (zone.isBlank()) ZoneId.systemDefault() else runCatching { ZoneId.of(zone) }.getOrDefault(ZoneId.systemDefault())

    companion object {
        val DEFAULT = Place("İstanbul", "Türkiye", 41.0138, 28.9497, fromDevice = false, zone = "Europe/Istanbul")
    }
}

enum class NotifyMode(val title: String) { OFF("Kapalı"), SILENT("Sessiz"), SOUND("Sesli") }

enum class WidgetStyle(val title: String) { DARK("Koyu"), GLASS("Yarı saydam"), CLEAR("Saydam") }

/** NONE: the app leaves the wallpaper alone. STILL: it is repainted when hour or weather change. */
enum class WallpaperMode { NONE, STILL, LIVE }

enum class WallpaperTarget(val title: String) { HOME("Ana ekran"), LOCK("Kilit ekranı"), BOTH("İkisi de") }

/** AUTO: the picture changes every day, all of them in turn. FIXED: always the one the person chose. */
enum class BackdropMode { AUTO, FIXED }

/** How much larger than the phone's own setting the app writes. */
enum class TextSize(val title: String, private val factor: Float) {
    NORMAL("Normal", 1f), LARGE("Büyük", 1.15f), LARGEST("Çok büyük", 1.3f);

    /** The font scale to draw with: the app never pushes past [MAX], nor below what the phone asks for. */
    fun fontScale(system: Float): Float = maxOf(system, minOf(system * factor, MAX))

    private companion object {
        const val MAX = 1.6f
    }
}

data class Settings(
    val onboarded: Boolean = false,
    val place: Place = Place.DEFAULT,
    /** Minutes added to a computed time, to match a local mosque's calendar. */
    val adjust: Map<Vakit, Int> = emptyMap(),
    val notify: Map<Vakit, NotifyMode> = emptyMap(),
    /** Minutes before the end of a vakit; 0 turns the reminder off. */
    val remindMinutes: Int = 30,
    val remindOff: Set<Namaz> = emptySet(),
    val yatsiEnd: YatsiEnd = YatsiEnd.MIDNIGHT,
    val morningDua: Boolean = true,
    val holyDays: Boolean = true,
    /** Minutes before imsak to remind of sahur in Ramazan; 0 turns it off. */
    val sahurMinutes: Int = 0,
    val widgetStyle: WidgetStyle = WidgetStyle.GLASS,
    val wallpaperMode: WallpaperMode = WallpaperMode.NONE,
    val wallpaperTarget: WallpaperTarget = WallpaperTarget.BOTH,
    /** The picture that stays behind everything all day; hour and weather are painted onto it. */
    val backdrop: String = "ortakoy",
    /** Whether [backdrop] is used, or each day brings the next picture. */
    val backdropMode: BackdropMode = BackdropMode.AUTO,
    /** Draw rain, snow, fog and stars over the photo. */
    val wallpaperEffects: Boolean = true,
    /** Show the next ezan, the weather and the day's times on the wallpaper. */
    val wallpaperOverlay: Boolean = true,
    val overlayPosition: OverlayPosition = OverlayPosition.BOTTOM,
    val textSize: TextSize = TextSize.NORMAL,
    /** After yatsı, a quiet word about prayers not yet marked. */
    val eveningReminder: Boolean = true,
    /** Id of the ezan voice heard when a vakit is set to "Sesli"; empty is the phone's notification sound. */
    val ezanVoice: String = "",
) {
    fun notifyMode(v: Vakit): NotifyMode = notify[v] ?: if (v == Vakit.GUNES) NotifyMode.OFF else NotifyMode.SOUND
}

/** Everything the user can set, kept in SharedPreferences and observable. */
class SettingsStore(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    val flow: StateFlow<Settings> = state.asStateFlow()
    val value: Settings get() = state.value

    @Synchronized
    fun update(change: (Settings) -> Settings) {
        val next = change(state.value)
        if (next == state.value) return
        write(next)
        state.value = next
    }

    private fun read(): Settings {
        val d = Settings()
        return Settings(
            onboarded = prefs.getBoolean("onboarded", d.onboarded),
            place = prefs.getString("place", null)?.let(::readPlace) ?: d.place,
            adjust = Vakit.entries.mapNotNull { v ->
                prefs.getInt("adjust_${v.name}", 0).takeIf { it != 0 }?.let { v to it }
            }.toMap(),
            notify = Vakit.entries.mapNotNull { v ->
                enumOrNull<NotifyMode>(prefs.getString("notify_${v.name}", null))?.let { v to it }
            }.toMap(),
            remindMinutes = prefs.getInt("remindMinutes", d.remindMinutes),
            remindOff = Namaz.entries.filter { prefs.getBoolean("remindOff_${it.name}", false) }.toSet(),
            yatsiEnd = enumOrNull<YatsiEnd>(prefs.getString("yatsiEnd", null)) ?: d.yatsiEnd,
            morningDua = prefs.getBoolean("morningDua", d.morningDua),
            holyDays = prefs.getBoolean("holyDays", d.holyDays),
            sahurMinutes = prefs.getInt("sahurMinutes", d.sahurMinutes),
            widgetStyle = enumOrNull<WidgetStyle>(prefs.getString("widgetStyle", null)) ?: d.widgetStyle,
            wallpaperMode = enumOrNull<WallpaperMode>(prefs.getString("wallpaperMode", null)) ?: d.wallpaperMode,
            wallpaperTarget = enumOrNull<WallpaperTarget>(prefs.getString("wallpaperTarget", null))
                ?: d.wallpaperTarget,
            backdrop = prefs.getString("backdrop", null) ?: d.backdrop,
            backdropMode = backdropModeFrom(prefs.getString("backdropMode", null), prefs.getString("backdrop", null)),
            wallpaperEffects = prefs.getBoolean("wallpaperEffects", d.wallpaperEffects),
            wallpaperOverlay = prefs.getBoolean("wallpaperOverlay", d.wallpaperOverlay),
            // Not "overlayPosition": that was chosen while the panel was on the home screen too.
            overlayPosition = enumOrNull<OverlayPosition>(prefs.getString("lockPanelPosition", null)) ?: d.overlayPosition,
            textSize = enumOrNull<TextSize>(prefs.getString("textSize", null)) ?: d.textSize,
            eveningReminder = prefs.getBoolean("eveningReminder", d.eveningReminder),
            ezanVoice = prefs.getString("ezanVoice", null) ?: d.ezanVoice,
        )
    }

    private fun write(s: Settings) {
        val e = prefs.edit()
        e.putBoolean("onboarded", s.onboarded)
        e.putString("place", writePlace(s.place))
        Vakit.entries.forEach { v ->
            e.putInt("adjust_${v.name}", s.adjust[v] ?: 0)
            val mode = s.notify[v]
            if (mode == null) e.remove("notify_${v.name}") else e.putString("notify_${v.name}", mode.name)
        }
        e.putInt("remindMinutes", s.remindMinutes)
        Namaz.entries.forEach { e.putBoolean("remindOff_${it.name}", it in s.remindOff) }
        e.putString("yatsiEnd", s.yatsiEnd.name)
        e.putBoolean("morningDua", s.morningDua)
        e.putBoolean("holyDays", s.holyDays)
        e.putInt("sahurMinutes", s.sahurMinutes)
        e.putString("widgetStyle", s.widgetStyle.name)
        e.putString("wallpaperMode", s.wallpaperMode.name)
        e.putString("wallpaperTarget", s.wallpaperTarget.name)
        e.putString("backdrop", s.backdrop)
        e.putString("backdropMode", s.backdropMode.name)
        e.putBoolean("wallpaperEffects", s.wallpaperEffects)
        e.putBoolean("wallpaperOverlay", s.wallpaperOverlay)
        e.putString("lockPanelPosition", s.overlayPosition.name)
        e.putString("textSize", s.textSize.name)
        e.putBoolean("eveningReminder", s.eveningReminder)
        e.putString("ezanVoice", s.ezanVoice)
        e.apply()
    }

    private fun writePlace(p: Place): String = JSONObject()
        .put("name", p.name).put("detail", p.detail)
        .put("lat", p.latitude).put("lon", p.longitude)
        .put("device", p.fromDevice)
        .put("zone", p.zone)
        .toString()

    private fun readPlace(json: String): Place? = runCatching {
        val o = JSONObject(json)
        Place(
            o.getString("name"), o.optString("detail"), o.getDouble("lat"), o.getDouble("lon"),
            o.optBoolean("device"), o.optString("zone"),
        )
    }.getOrNull()
}

/**
 * Before the daily change existed the picture was always the person's own choice: one other than the starting
 * picture was chosen by hand, so it stays fixed. (Those who kept the starting one move to the daily change.)
 */
fun backdropModeFrom(storedMode: String?, storedBackdrop: String?): BackdropMode {
    enumOrNull<BackdropMode>(storedMode)?.let { return it }
    val d = Settings()
    return if (storedBackdrop != null && storedBackdrop != d.backdrop) BackdropMode.FIXED else d.backdropMode
}

inline fun <reified T : Enum<T>> enumOrNull(name: String?): T? = enumValues<T>().firstOrNull { it.name == name }
