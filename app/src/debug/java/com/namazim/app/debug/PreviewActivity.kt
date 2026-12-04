package com.namazim.app.debug

import android.app.Activity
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
            for (backdrop in Content.backdrops(this)) {
                sheet(backdrop, File(folder, "${backdrop.id}.png"))
                Log.i("Previews", "done ${backdrop.id}")
            }
            Log.i("Previews", "finished")
            runOnUiThread { finish() }
        }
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
