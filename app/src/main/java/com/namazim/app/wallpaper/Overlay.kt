package com.namazim.app.wallpaper

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.namazim.app.core.Timeline
import com.namazim.app.core.Vakit
import com.namazim.app.ui.Format
import com.namazim.app.weather.Forecast
import com.namazim.app.weather.WeatherCodes
import com.namazim.app.weather.WeatherGlyphs

/** Where the prayer-times panel stands on the lock screen's wallpaper. */
enum class OverlayPosition(val title: String) { TOP("Üst"), MIDDLE("Orta"), BOTTOM("Alt") }

/** One vakit in the row of six. [code] and [temperature] are the weather expected then ([Timeline.weatherTime]). */
data class OverlayCell(
    val name: String,
    val clock: String,
    val code: Int?,
    val isDay: Boolean,
    val temperature: String?,
    val active: Boolean,
)

/** Everything the panel on the wallpaper says. A data class so that "did it change?" is a comparison. */
data class Overlay(
    /** The next ezan (Güneş has none) and its time. */
    val nextName: String,
    val nextClock: String,
    /** The weather expected at that ezan; null if the forecast does not say. */
    val nextCode: Int?,
    val nextIsDay: Boolean,
    val nextTemperature: String?,
    /** The weather now; null while there is no forecast. */
    val weatherCode: Int?,
    val weatherIsDay: Boolean,
    val weatherTemperature: String?,
    val cells: List<OverlayCell>,
)

object Overlays {
    /** Pure: the content for [now]. */
    fun build(timeline: Timeline, forecast: Forecast?, now: Long): Overlay {
        val moment = timeline.at(now)
        val zone = timeline.zone
        // "The next ezan": the sun's rising is a vakit but nobody calls to prayer for it.
        val next = timeline.events(moment.prayerDay, 3).first { it.at > now && it.vakit != Vakit.GUNES }
        val code = forecast?.codeAt(now)
        val temperature = forecast?.temperatureAt(now)
        val atNext = forecast?.hourAt(next.at)
        return Overlay(
            nextName = next.vakit.title,
            nextClock = Format.clock(next.at, zone),
            nextCode = atNext?.code,
            nextIsDay = atNext?.isDay ?: true,
            nextTemperature = atNext?.let { Format.degrees(it.temperature) },
            weatherCode = if (temperature != null) code else null,
            weatherIsDay = forecast?.isDayAt(now) ?: true,
            weatherTemperature = temperature?.let { Format.degrees(it) },
            cells = Vakit.entries.map { vakit ->
                val hour = forecast?.hourAt(timeline.weatherTime(moment, vakit))
                OverlayCell(
                    name = vakit.title,
                    clock = Format.clock(moment.day[vakit], zone),
                    code = hour?.code,
                    isDay = hour?.isDay ?: true,
                    temperature = hour?.let { Format.degrees(it.temperature) },
                    active = vakit == moment.current.vakit,
                )
            },
        )
    }
}

/** The panel as a picture and where to put it on the screen. */
class OverlayPicture(val bitmap: Bitmap, val x: Float, val y: Float)

/**
 * Paints the panel. Every size is a share of the screen width, so the small preview in the app and the real
 * wallpaper look alike.
 */
object OverlayPainter {
    // Design units: the screen is 1000 wide. The system enlarges a wallpaper by about a tenth, also behind the lock
    // screen, which pushes the edges off the screen: keep well inside.
    private const val MARGIN = 90f
    private const val PANEL_W = 1000f - 2 * MARGIN
    private const val PAD = 34f
    private const val HEADER_H = 128f
    private const val CELL_H = 166f
    private const val PANEL_H = PAD + HEADER_H + 20f + CELL_H + PAD

    private val GOLD = Color.rgb(0xE0, 0xBE, 0x6A)
    private val SOFT = Color.argb(0xD0, 0xFF, 0xFF, 0xFF)

    /** [live]: for the animated wallpaper, which is shown as drawn, while a still one is shown a little enlarged. */
    fun render(
        overlay: Overlay,
        width: Int,
        height: Int,
        position: OverlayPosition,
        live: Boolean = false,
    ): OverlayPicture {
        val u = width / 1000f
        val w = (PANEL_W * u).toInt().coerceAtLeast(1)
        val h = (PANEL_H * u).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(u, u)
        paint(canvas, overlay)
        val y = when (position) {
            // Below the status bar. Free when there are no notifications; the small clock sits here otherwise.
            OverlayPosition.TOP -> height * 0.14f
            // Free under a clock at the top; some phones put a very large clock here.
            OverlayPosition.MIDDLE -> (height - h) / 2f
            // Under that large clock and above the lock icon and the corner shortcuts. The enlargement of a still
            // picture carries it further down by itself.
            OverlayPosition.BOTTOM -> height * (if (live) 0.87f else 0.855f) - h
        }
        return OverlayPicture(bitmap, MARGIN * u, y)
    }

    private fun text(color: Int, size: Float, bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            textAlign = align
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }

    private fun paint(canvas: Canvas, o: Overlay) {
        // Glass: dark enough that white writing reads over a bright sky, light enough to show the picture.
        val glass = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(0x7A, 0x0A, 0x14, 0x1E) }
        val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(0x38, 0xFF, 0xFF, 0xFF)
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
        }
        val panel = RectF(0f, 0f, PANEL_W, PANEL_H)
        canvas.drawRoundRect(panel, 44f, 44f, glass)
        canvas.drawRoundRect(panel, 44f, 44f, edge)

        // Header, left: the next ezan.
        canvas.drawText("SIRADAKİ EZAN", PAD, PAD + 28f, text(GOLD, 25f, bold = true).apply { letterSpacing = 0.12f })
        val name = text(Color.WHITE, 46f)
        canvas.drawText(o.nextName, PAD, PAD + 104f, name)
        val nameWidth = name.measureText(o.nextName)
        val clock = text(Color.WHITE, 78f, bold = true)
        canvas.drawText(o.nextClock, PAD + nameWidth + 22f, PAD + 104f, clock)
        var leftEnd = PAD + nameWidth + 22f + clock.measureText(o.nextClock)
        // Beside it, small: the weather expected at that ezan.
        if (o.nextCode != null && o.nextTemperature != null) {
            val icon = 44f
            val start = leftEnd + 18f
            val small = text(SOFT, 32f)
            WeatherGlyphs.draw(canvas, WeatherGlyphs.of(o.nextCode, o.nextIsDay), start, PAD + 64f, icon)
            canvas.drawText(o.nextTemperature, start + icon + 6f, PAD + 98f, small)
            leftEnd = start + icon + 6f + small.measureText(o.nextTemperature)
        }

        // Header, right: the weather now.
        if (o.weatherCode != null && o.weatherTemperature != null) {
            val right = PANEL_W - PAD
            val temperature = text(Color.WHITE, 66f, bold = true, align = Paint.Align.RIGHT)
            canvas.drawText(o.weatherTemperature, right, PAD + 74f, temperature)
            val iconSize = 92f
            val iconLeft = right - temperature.measureText(o.weatherTemperature) - 12f - iconSize
            WeatherGlyphs.draw(canvas, WeatherGlyphs.of(o.weatherCode, o.weatherIsDay), iconLeft, PAD - 8f, iconSize)
            // A long description shrinks rather than run into the ezan's side.
            val title = WeatherCodes.title(o.weatherCode)
            val describe = text(SOFT, 27f, align = Paint.Align.RIGHT)
            val room = right - leftEnd - 18f
            val wanted = describe.measureText(title)
            if (wanted > room) describe.textSize *= room / wanted
            canvas.drawText(title, right, PAD + 112f, describe)
        }

        // The six vakits with the weather expected at each.
        val top = PAD + HEADER_H + 20f
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(0x30, 0xFF, 0xFF, 0xFF); strokeWidth = 1.5f }
        canvas.drawLine(PAD, top - 12f, PANEL_W - PAD, top - 12f, line)
        val cellW = (PANEL_W - 2 * PAD) / o.cells.size
        o.cells.forEachIndexed { i, cell ->
            val left = PAD + i * cellW
            val center = left + cellW / 2
            if (cell.active) {
                val mark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(0x2E, 0xE0, 0xBE, 0x6A) }
                canvas.drawRoundRect(RectF(left + 3f, top - 4f, left + cellW - 3f, top + CELL_H), 24f, 24f, mark)
                val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(0xA0, 0xE0, 0xBE, 0x6A)
                    style = Paint.Style.STROKE
                    strokeWidth = 2f
                }
                canvas.drawRoundRect(RectF(left + 3f, top - 4f, left + cellW - 3f, top + CELL_H), 24f, 24f, ring)
            }
            canvas.drawText(cell.name, center, top + 30f, text(SOFT, 27f, align = Paint.Align.CENTER))
            canvas.drawText(cell.clock, center, top + 76f, text(Color.WHITE, 38f, bold = true, align = Paint.Align.CENTER))
            if (cell.code != null && cell.temperature != null) {
                val temp = text(SOFT, 27f, align = Paint.Align.CENTER)
                val tempWidth = temp.measureText(cell.temperature)
                val icon = 40f
                val rowWidth = icon + 4f + tempWidth
                val start = center - rowWidth / 2
                WeatherGlyphs.draw(canvas, WeatherGlyphs.of(cell.code, cell.isDay), start, top + 96f, icon)
                canvas.drawText(cell.temperature, start + icon + 4f + tempWidth / 2, top + 96f + 30f, temp)
            }
        }
    }
}
