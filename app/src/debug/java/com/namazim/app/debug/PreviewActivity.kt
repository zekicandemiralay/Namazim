package com.namazim.app.debug

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.os.Bundle
import android.util.Log
import com.namazim.app.data.Content
import com.namazim.app.wallpaper.Backdrop
import com.namazim.app.wallpaper.Scene
import com.namazim.app.wallpaper.SceneRenderer
import com.namazim.app.wallpaper.TimeSlot
import com.namazim.app.wallpaper.loadBackdrop
import com.namazim.app.widget.Widgets
import com.namazim.app.weather.Glyph
import com.namazim.app.weather.WeatherGlyphs
import java.io.File
import kotlin.concurrent.thread

/**
 * Debug builds only: renders every picture under a range of hours and weathers into contact sheets,
 * to judge them by eye (when tuning or adding a picture).
 *
 *     adb shell am start -n com.namazim.app/.debug.PreviewActivity
 *     adb pull /sdcard/Android/data/com.namazim.app/files/previews
 */
class PreviewActivity : Activity() {
    private val conditions = listOf(
        TimeSlot.SEHER to 1,
        TimeSlot.GUNDUZ to 1,
        TimeSlot.AKSAM to 2,
        TimeSlot.GECE to 0,
        TimeSlot.GUNDUZ to 65,
        TimeSlot.GUNDUZ to 73,
        TimeSlot.GUNDUZ to 45,
        TimeSlot.GECE to 95,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        thread {
            val folder = File(getExternalFilesDir(null), "previews").apply { mkdirs() }
            icons(File(folder, "icons.png"))
            if (intent.getBooleanExtra("iconsOnly", false)) {
                runOnUiThread { finish() }
                return@thread
            }
            if (intent.getBooleanExtra("overlayOnly", false)) {
                overlays(File(folder, "overlay.png"))
                runOnUiThread { finish() }
                return@thread
            }
            if (intent.getBooleanExtra("widgetsOnly", false)) {
                runOnUiThread {
                    widgets(File(folder, "widgets.png"))
                    finish()
                }
                return@thread
            }
            for (backdrop in Content.backdrops(this)) {
                sheet(backdrop, File(folder, "${backdrop.id}.png"))
                Log.i("Previews", "done ${backdrop.id}")
            }
            Log.i("Previews", "finished")
            runOnUiThread { finish() }
        }
    }

    /** The prayer-times panel on every picture, at the three positions, under the real hour and weather. */
    private fun overlays(file: File) {
        val width = 1080
        val height = 2400
        val app = applicationContext as com.namazim.app.NamazimApp
        val settings = app.settings.value
        val now = System.currentTimeMillis()
        val timeline = app.timeline(settings)
        val forecast = app.weather.cached(settings.place)
        val overlay = com.namazim.app.wallpaper.Overlays.build(timeline, forecast, now)
        val scene = Scene.of(Scene.slotAt(now, timeline), forecast?.codeAt(now))
        val backdrops = Content.backdrops(this)
        val cols = com.namazim.app.wallpaper.OverlayPosition.entries.size
        val cellW = width / 2
        val cellH = height / 2
        val sheet = Bitmap.createBitmap(cols * cellW + (cols - 1) * 8, backdrops.size * (cellH + 8), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(Color.WHITE)
        val full = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val filtered = Paint(Paint.FILTER_BITMAP_FLAG)
        backdrops.forEachIndexed { row, backdrop ->
            val image = loadBackdrop(this, backdrop, width, height) ?: return@forEachIndexed
            com.namazim.app.wallpaper.OverlayPosition.entries.forEachIndexed { col, position ->
                SceneRenderer(scene, effects = true).draw(Canvas(full), image, width, height, time = 1.3f)
                val panel = com.namazim.app.wallpaper.OverlayPainter.render(overlay, width, height, position)
                Canvas(full).drawBitmap(panel.bitmap, panel.x, panel.y, null)
                val x = col * (cellW + 8)
                val y = row * (cellH + 8)
                canvas.drawBitmap(full, null, Rect(x, y, x + cellW, y + cellH), filtered)
            }
        }
        file.outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        full.recycle()
        sheet.recycle()
    }

    /** The two vakit widgets as the launcher would draw them, at a few sizes. */
    private fun widgets(file: File) {
        val density = resources.displayMetrics.density
        fun px(dp: Int) = (dp * density).toInt()
        val shots = listOf(
            "times 320x110" to (Widgets.times(this, Bundle().apply { putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 110) }) to (320 to 110)),
            "times 320x130" to (Widgets.times(this, Bundle().apply { putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 130) }) to (320 to 130)),
            "times 320x250" to (Widgets.times(this, Bundle().apply { putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 250) }) to (320 to 250)),
            "times 260x130" to (Widgets.times(this, Bundle().apply { putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 130) }) to (260 to 130)),
            "next 110x110" to (Widgets.next(this) to (110 to 110)),
        )
        val pad = 16
        val width = shots.maxOf { px(it.second.second.first) } + 2 * pad
        val height = shots.sumOf { px(it.second.second.second) + 48 + pad } + pad
        val sheet = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(Color.rgb(0x4A, 0x6A, 0x88))
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 30f }
        var y = pad
        for ((name, rest) in shots) {
            val (views, size) = rest
            val w = px(size.first)
            val h = px(size.second)
            val view = views.apply(this, android.widget.FrameLayout(this))
            view.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY))
            view.layout(0, 0, w, h)
            canvas.drawText(name, pad.toFloat(), (y + 32).toFloat(), text)
            canvas.save()
            canvas.translate(pad.toFloat(), (y + 48).toFloat())
            view.draw(canvas)
            canvas.restore()
            y += h + 48 + pad
        }
        file.outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        sheet.recycle()
    }

    /** Every weather icon at three sizes, on a dark and on a light ground. */
    private fun icons(file: File) {
        val glyphs = Glyph.entries
        val big = 200
        val gap = 24
        val label = 40
        val width = glyphs.size * (big + gap) + gap
        val sheet = Bitmap.createBitmap(width, 2 * (big + 60 + label) + 3 * gap, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 24f; textAlign = Paint.Align.CENTER }
        listOf(Color.rgb(0x1E, 0x2A, 0x38) to Color.WHITE, Color.rgb(0xF5, 0xF4, 0xEF) to Color.BLACK).forEachIndexed { row, (ground, ink) ->
            val light = row == 1
            val top = row * (big + 60 + label + gap)
            canvas.drawRect(0f, top.toFloat(), width.toFloat(), (top + big + 60 + label + gap).toFloat(), Paint().apply { color = ground })
            text.color = ink
            glyphs.forEachIndexed { i, glyph ->
                val x = gap + i * (big + gap)
                WeatherGlyphs.draw(canvas, glyph, x.toFloat(), (top + gap).toFloat(), big.toFloat(), light)
                WeatherGlyphs.draw(canvas, glyph, x.toFloat(), (top + gap + big + 4).toFloat(), 48f, light)
                WeatherGlyphs.draw(canvas, glyph, (x + 70).toFloat(), (top + gap + big + 4 + 16).toFloat(), 28f, light)
                WeatherGlyphs.draw(canvas, glyph, (x + 116).toFloat(), (top + gap + big + 4 + 24).toFloat(), 18f, light)
                canvas.drawText(glyph.name, x + big / 2f, (top + gap + big + 60 + 22).toFloat(), text)
            }
        }
        file.outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        sheet.recycle()
    }

    private fun sheet(backdrop: Backdrop, file: File) {
        val width = 1080
        val height = 2400
        val image = loadBackdrop(this, backdrop, width, height) ?: return
        val cellW = width / 2
        val cellH = height / 2
        val label = 64
        val columns = 4
        val rows = (conditions.size + columns - 1) / columns
        val sheet = Bitmap.createBitmap(columns * cellW + (columns - 1) * 8, rows * (cellH + label), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(Color.WHITE)
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 36f
            textAlign = Paint.Align.CENTER
        }
        val full = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val filtered = Paint(Paint.FILTER_BITMAP_FLAG)
        conditions.forEachIndexed { i, (slot, code) ->
            val scene = Scene.of(slot, code)
            SceneRenderer(scene, effects = true).draw(Canvas(full), image, width, height, time = 1.3f)
            val x = (i % columns) * (cellW + 8)
            val y = (i / columns) * (cellH + label)
            canvas.drawText(scene.title, x + cellW / 2f, y + 44f, text)
            canvas.drawBitmap(full, null, Rect(x, y + label, x + cellW, y + label + cellH), filtered)
        }
        file.outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        full.recycle()
        sheet.recycle()
    }
}
