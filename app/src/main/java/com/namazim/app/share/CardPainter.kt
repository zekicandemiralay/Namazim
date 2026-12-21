package com.namazim.app.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import com.namazim.app.wallpaper.Backdrop

/**
 * What goes on a card. The religious texts come from the app's library, whole and as they are; a short wish
 * has no source line ([ref] empty) and is set larger ([large]).
 */
data class CardText(val heading: String, val arabic: String?, val text: String, val ref: String, val large: Boolean = false)

/** Paints a greeting card: a photograph, darkened, with the words on it. */
object CardPainter {
    private const val WIDTH = 1080
    private const val HEIGHT = 1350
    private const val MARGIN = 80
    private const val GOLD = 0xFFEBCB7A.toInt()
    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val SOFT = 0xCCFFFFFF.toInt()

    fun paint(context: Context, backdrop: Backdrop, card: CardText): Bitmap {
        val inner = WIDTH - 2 * MARGIN

        val heading = card.heading.takeIf { it.isNotBlank() }?.let { layout(it, paint(82f, GOLD, bold = true), inner) }
        val ref = card.ref.takeIf { it.isNotBlank() }?.let { layout(it, paint(36f, GOLD, italic = true), inner) }
        val brand = layout("Namazım", paint(34f, WHITE, bold = true), inner)
        // The licences of the photos ask for the name, the licence and a word that the photo was changed.
        val credit = layout(
            "Fotoğraf: ${backdrop.artist} · ${backdrop.license} (${backdrop.licenseUrl.removePrefix("https://")}) · değiştirilmiştir",
            paint(21f, SOFT),
            inner,
        )

        val top = 90
        val bottom = 40 + brand.height + 10 + credit.height
        val head = if (heading != null) heading.height + 70 else 0
        val refHeight = ref?.let { it.height + 40 } ?: 0
        val room = HEIGHT - top - head - bottom - refHeight - 50

        // The words shrink to fit; if they are still too long the card grows. Nothing is cut off.
        var scale = if (card.large) 1.5f else 1f
        var arabic: StaticLayout?
        var text: StaticLayout
        var block: Int
        while (true) {
            arabic = card.arabic?.let { layout(it, paint(56f * scale, WHITE), inner, rtl = true, spacing = 1.15f) }
            text = layout(card.text, paint(52f * scale, WHITE), inner, spacing = 1.15f)
            block = text.height + (arabic?.let { it.height + 50 } ?: 0)
            if (block <= room || scale <= 0.62f) break
            scale -= 0.04f
        }
        val height = HEIGHT + (block - room).coerceAtLeast(0)

        val bitmap = Bitmap.createBitmap(WIDTH, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        picture(context, canvas, backdrop, height)

        if (heading != null) {
            draw(canvas, heading, top)
            val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = GOLD
                strokeWidth = 4f
            }
            val y = top + heading.height + 34f
            canvas.drawLine(WIDTH / 2f - 90, y, WIDTH / 2f + 90, y, line)
            canvas.drawCircle(WIDTH / 2f, y, 9f, line)
        }

        // The words and their source sit in the middle of what is left.
        var y = top + head + (height - top - head - bottom - block - refHeight) / 2
        arabic?.let {
            draw(canvas, it, y)
            y += it.height + 50
        }
        draw(canvas, text, y)
        y += text.height + 40
        ref?.let { draw(canvas, it, y) }

        var foot = height - 40 - credit.height
        draw(canvas, credit, foot)
        foot -= brand.height + 10
        draw(canvas, brand, foot)
        return bitmap
    }

    private fun picture(context: Context, canvas: Canvas, backdrop: Backdrop, height: Int) {
        val options = BitmapFactory.Options()
        val photo = context.assets.open(backdrop.photoPath).use { BitmapFactory.decodeStream(it, null, options) }
        if (photo != null) {
            val cover = maxOf(WIDTH.toFloat() / photo.width, height.toFloat() / photo.height)
            val w = (WIDTH / cover).toInt()
            val h = (height / cover).toInt()
            val x = (photo.width - w) / 2
            val y = (photo.height * backdrop.focusY - h / 2).toInt().coerceIn(0, photo.height - h)
            canvas.drawBitmap(photo, Rect(x, y, x + w, y + h), Rect(0, 0, WIDTH, height), Paint(Paint.FILTER_BITMAP_FLAG))
            photo.recycle()
        } else {
            canvas.drawColor(0xFF0F5C46.toInt())
        }
        // Dark enough behind the words for any of the pictures.
        val shade = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, height.toFloat(),
                intArrayOf(0xC0000000.toInt(), 0x99000000.toInt(), 0x99000000.toInt(), 0xD0000000.toInt()),
                floatArrayOf(0f, 0.3f, 0.7f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), height.toFloat(), shade)
    }

    private fun paint(size: Float, color: Int, bold: Boolean = false, italic: Boolean = false) =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            val style = if (bold) Typeface.BOLD else if (italic) Typeface.ITALIC else Typeface.NORMAL
            typeface = Typeface.create(Typeface.SERIF, style)
            setShadowLayer(8f, 0f, 2f, 0x99000000.toInt())
        }

    private fun layout(text: String, paint: TextPaint, width: Int, rtl: Boolean = false, spacing: Float = 1f): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setTextDirection(if (rtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR)
            .setLineSpacing(0f, spacing)
            .build()

    private fun draw(canvas: Canvas, layout: StaticLayout, top: Int) {
        canvas.save()
        canvas.translate(MARGIN.toFloat(), top.toFloat())
        layout.draw(canvas)
        canvas.restore()
    }
}
