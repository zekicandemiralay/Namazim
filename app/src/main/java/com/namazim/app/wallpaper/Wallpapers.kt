package com.namazim.app.wallpaper

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.view.WindowManager
import com.namazim.app.app
import com.namazim.app.data.Content
import com.namazim.app.data.Settings
import com.namazim.app.data.WallpaperMode
import com.namazim.app.data.WallpaperTarget
import java.time.Instant
import kotlin.math.max

/** What should be on screen now: the chosen picture, the conditions to paint on it, and the panel if wanted. */
data class Current(val scene: Scene, val backdrop: Backdrop, val overlay: Overlay? = null)

/** The still wallpapers (the animated one is [NamazimWallpaperService]). */
object Wallpapers {
    private const val PREFS = "wallpaper"

    fun current(context: Context, settings: Settings = context.app.settings.value): Current {
        val app = context.app
        val now = System.currentTimeMillis()
        val timeline = app.timeline(settings)
        val forecast = app.weather.cached(settings.place)
        val scene = Scene.of(Scene.slotAt(now, timeline), forecast, now)
        val overlay = if (settings.wallpaperOverlay) Overlays.build(timeline, forecast, now) else null
        val today = Instant.ofEpochMilli(now).atZone(timeline.zone).toLocalDate()
        return Current(scene, Content.backdropOn(context, settings, today), overlay)
    }

    fun screenSize(context: Context): Pair<Int, Int> {
        val manager = context.getSystemService(WindowManager::class.java)
        val (w, h) = if (Build.VERSION.SDK_INT >= 30) {
            val bounds = manager.maximumWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val metrics = android.util.DisplayMetrics()
            @Suppress("DEPRECATION")
            manager.defaultDisplay.getRealMetrics(metrics)
            metrics.widthPixels to metrics.heightPixels
        }
        // Always upright, even if asked while the phone lies sideways.
        return minOf(w, h) to max(w, h)
    }

    private fun flags(target: WallpaperTarget): Int = when (target) {
        WallpaperTarget.HOME -> WallpaperManager.FLAG_SYSTEM
        WallpaperTarget.LOCK -> WallpaperManager.FLAG_LOCK
        WallpaperTarget.BOTH -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
    }

    /**
     * Changes the phone's wallpaper if the app is in charge of it and the picture is due to change.
     * [force] is used when the user asks for it by hand. Returns false if setting it failed.
     * Call from a background thread.
     */
    @Synchronized
    fun update(context: Context, force: Boolean = false): Boolean {
        val app = context.app
        val settings = app.settings.value
        val mode = settings.wallpaperMode
        if (mode != WallpaperMode.STILL) return true

        val manager = WallpaperManager.getInstance(context)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val which = flags(settings.wallpaperTarget)

        // The user picked another wallpaper themselves since our last one: leave theirs alone.
        if (!force && changedByUser(manager, prefs.getInt("idHome", 0), prefs.getInt("idLock", 0))) {
            releaseLockScreen(context)
            app.settings.update { it.copy(wallpaperMode = WallpaperMode.NONE) }
            prefs.edit().clear().putBoolean("stopped", true).apply()
            return true
        }

        val home = which and WallpaperManager.FLAG_SYSTEM
        val lock = which and WallpaperManager.FLAG_LOCK
        if (lock == 0) releaseLockScreen(context)

        val current = current(context, settings)
        // The panel is for the lock screen only: the home screen has icons and widgets of its own.
        val overlay = current.overlay.takeIf { lock != 0 }
        val (width, height) = screenSize(context)
        val scene = current.scene
        // "panel-on-lock" makes a wallpaper painted by an older version, with the panel on both, be redone.
        val key = listOf(
            "panel-on-lock", current.backdrop.id, scene,
            settings.wallpaperEffects, which, width, height, overlay, settings.overlayPosition,
        ).joinToString("|")
        if (!force && key == prefs.getString("key", null)) return true

        return runCatching {
            val image = loadBackdrop(context, current.backdrop, width, height) ?: error("picture missing")
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            SceneRenderer(scene, settings.wallpaperEffects).draw(canvas, image, width, height, time = STILL_TIME)
            if (overlay == null) {
                manager.setBitmap(bitmap, null, true, which)
            } else {
                // The home screen first, while the picture is still bare.
                if (home != 0) manager.setBitmap(bitmap, null, true, home)
                val panel = OverlayPainter.render(overlay, width, height, settings.overlayPosition)
                canvas.drawBitmap(panel.bitmap, panel.x, panel.y, null)
                panel.bitmap.recycle()
                manager.setBitmap(bitmap, null, true, lock)
            }
            bitmap.recycle()
            prefs.edit()
                .putString("key", key)
                .putInt("idHome", if (home != 0) manager.getWallpaperId(WallpaperManager.FLAG_SYSTEM) else 0)
                .putInt("idLock", if (lock != 0) manager.getWallpaperId(WallpaperManager.FLAG_LOCK) else 0)
                .putBoolean("panelOnLock", overlay != null)
                .putBoolean("stopped", false)
                .apply()
        }.isSuccess
    }

    /** [homeId] and [lockId] are what the system reported after our last change; 0 = not set by us. */
    private fun changedByUser(manager: WallpaperManager, homeId: Int, lockId: Int): Boolean {
        fun differs(id: Int, which: Int) = id > 0 && manager.getWallpaperId(which).let { it > 0 && it != id }
        return differs(homeId, WallpaperManager.FLAG_SYSTEM) || differs(lockId, WallpaperManager.FLAG_LOCK)
    }

    /**
     * Takes our lock-screen picture off again if it carries the panel and is still the one we set: once the app
     * stops repainting it, its times would be wrong. The lock screen then shows the home screen's wallpaper.
     */
    @Synchronized
    fun releaseLockScreen(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val ours = prefs.getInt("idLock", 0)
        if (ours <= 0 || !prefs.getBoolean("panelOnLock", true)) return
        val manager = WallpaperManager.getInstance(context)
        if (manager.getWallpaperId(WallpaperManager.FLAG_LOCK) == ours) {
            runCatching { manager.clear(WallpaperManager.FLAG_LOCK) }
        }
        prefs.edit().remove("idLock").remove("panelOnLock").remove("key").apply()
    }

    /** True after automatic changing was switched off because the user chose their own wallpaper. */
    fun stoppedByUser(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("stopped", false)

    /** Forgets the last picture so the next [update] sets it again. */
    fun reset(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }
}
