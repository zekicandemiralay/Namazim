package com.namazim.app.wallpaper

import android.app.KeyguardManager
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import androidx.core.content.ContextCompat
import com.namazim.app.app
import java.util.concurrent.Executors

/**
 * Whether the prayer-times panel belongs on the animated wallpaper just now. It is for the lock screen only; one
 * picture usually serves both screens, so then it depends on whether the phone is locked.
 */
internal fun panelShows(servesHome: Boolean, servesLock: Boolean, locked: Boolean): Boolean =
    servesLock && (!servesHome || locked)

/** The animated wallpaper: clouds drift, rain falls and snow settles while it is showing. */
class NamazimWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = SceneEngine()

    private inner class SceneEngine : Engine() {
        private val main = Handler(Looper.getMainLooper())
        private val loader = Executors.newSingleThreadExecutor()
        private var visible = false
        private var width = 0
        private var height = 0
        private var pan = 0.5f
        private var picture: BackdropImage? = null
        private var renderer: SceneRenderer? = null
        private var panel: OverlayPicture? = null
        private var shown: String? = null
        private var checkedAt = 0L
        private var loading = false
        private var destroyed = false
        private val frame = Runnable { draw() }
        /** Locking and unlocking change what belongs on the picture: redraw without waiting for the next frame. */
        private val lockChanges = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = draw()
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            ContextCompat.registerReceiver(this@NamazimWallpaperService, lockChanges, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        }

        private fun panelWanted(): Boolean {
            // Before Android 14 the system does not say which screens a picture serves: take it to be both.
            val screens = if (Build.VERSION.SDK_INT >= 34) {
                wallpaperFlags
            } else {
                WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
            }
            return panelShows(
                servesHome = screens and WallpaperManager.FLAG_SYSTEM != 0,
                servesLock = screens and WallpaperManager.FLAG_LOCK != 0,
                locked = getSystemService(KeyguardManager::class.java).isKeyguardLocked,
            )
        }

        override fun onVisibilityChanged(isVisible: Boolean) {
            visible = isVisible
            main.removeCallbacks(frame)
            if (isVisible) {
                checkedAt = 0
                draw()
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, w: Int, h: Int) {
            width = w
            height = h
            shown = null
            checkedAt = 0
            draw()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            visible = false
            main.removeCallbacks(frame)
        }

        override fun onDestroy() {
            destroyed = true
            unregisterReceiver(lockChanges)
            main.removeCallbacks(frame)
            loader.shutdown()
            super.onDestroy()
        }

        override fun onOffsetsChanged(x: Float, y: Float, xStep: Float, yStep: Float, xPixels: Int, yPixels: Int) {
            // Slide a little with the home screen pages.
            pan = if (xStep > 0f && xStep < 1f) 0.3f + 0.4f * x else 0.5f
            if (visible) draw()
        }

        /** Every half minute: has the hour or the weather moved on? Loads the new picture aside. */
        private fun check() {
            val now = SystemClock.elapsedRealtime()
            if (loading || (checkedAt != 0L && now - checkedAt < 30_000) || width == 0) return
            checkedAt = now
            loading = true
            val context: Context = this@NamazimWallpaperService
            val w = width
            val h = height
            val had = shown
            loader.execute {
                val settings = context.app.settings.value
                context.app.weather.refreshBlocking(settings.place)
                val current = Wallpapers.current(context, settings)
                val key = "${current.backdrop.id}|${current.scene}|${settings.wallpaperEffects}|$w|$h|" +
                    "${current.overlay}|${settings.overlayPosition}"
                val image = if (key != had) loadBackdrop(context, current.backdrop, w, h) else null
                val drawn = if (key != had) {
                    current.overlay?.let { OverlayPainter.render(it, w, h, settings.overlayPosition, live = true) }
                } else {
                    null
                }
                main.post {
                    loading = false
                    if (destroyed || key == shown) return@post
                    shown = key
                    picture = image
                    panel = drawn
                    renderer = SceneRenderer(current.scene, settings.wallpaperEffects)
                    if (visible) draw()
                }
            }
        }

        private fun draw() {
            main.removeCallbacks(frame)
            check()
            val holder = surfaceHolder
            val renderer = renderer
            if (renderer != null && width > 0) {
                val canvas = runCatching { holder.lockHardwareCanvas() }.getOrNull()
                if (canvas != null) {
                    try {
                        renderer.draw(canvas, picture, width, height, (SystemClock.elapsedRealtime() % 3_600_000L) / 1000f, pan)
                        panel?.takeIf { panelWanted() }?.let { canvas.drawBitmap(it.bitmap, it.x, it.y, null) }
                    } finally {
                        runCatching { holder.unlockCanvasAndPost(canvas) }
                    }
                }
            }
            if (!visible) return
            val saving = getSystemService(PowerManager::class.java).isPowerSaveMode
            // Rain and snow need a smooth picture; drifting clouds and stars are content with less.
            val delay = when {
                renderer == null -> 200L
                saving || !renderer.animated -> 30_000L
                renderer.falling -> 33L
                else -> 80L
            }
            main.postDelayed(frame, delay)
        }
    }
}
