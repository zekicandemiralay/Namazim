package com.namazim.app.weather

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.sin

/** The pictures of the weather icon set, one per kind of sky. */
enum class Glyph { SUN, MOON, PARTLY_DAY, PARTLY_NIGHT, CLOUD, DRIZZLE, RAIN, SLEET, SNOW, STORM, FOG }

/** The colours of the icons; the light set has darker, outlined shapes that stay visible on a pale ground. */
private class Palette(
    val cloudTop: Int,
    val cloudBottom: Int,
    val rainTop: Int,
    val rainBottom: Int,
    val outline: Int?,
    val moonTop: Int,
    val moonBottom: Int,
    val flake: Int,
    val mist: Int,
) {
    companion object {
        val ON_DARK = Palette(
            cloudTop = Color.rgb(0xFF, 0xFF, 0xFF), cloudBottom = Color.rgb(0xCB, 0xD5, 0xE1),
            rainTop = Color.rgb(0xC9, 0xD2, 0xDD), rainBottom = Color.rgb(0x8E, 0x9A, 0xAA),
            outline = null,
            moonTop = Color.rgb(0xFF, 0xF6, 0xD2), moonBottom = Color.rgb(0xE8, 0xD9, 0xA0),
            flake = Color.WHITE, mist = Color.rgb(0xDD, 0xE4, 0xEC),
        )
        val ON_LIGHT = Palette(
            cloudTop = Color.rgb(0xF3, 0xF6, 0xFA), cloudBottom = Color.rgb(0xB4, 0xC3, 0xD6),
            rainTop = Color.rgb(0xA7, 0xB4, 0xC4), rainBottom = Color.rgb(0x6C, 0x7A, 0x8E),
            outline = Color.rgb(0x7E, 0x90, 0xA6),
            moonTop = Color.rgb(0xFB, 0xD3, 0x5C), moonBottom = Color.rgb(0xE9, 0xA6, 0x1E),
            flake = Color.rgb(0x5B, 0x9B, 0xD5), mist = Color.rgb(0x9F, 0xB0, 0xC2),
        )
    }
}

/**
 * The one icon set of the app. Everything is drawn here, so the app, the widgets and the wallpaper look the same
 * and no emoji (which every phone draws differently) is used anywhere.
 */
object WeatherGlyphs {
    fun of(code: Int, isDay: Boolean): Glyph = when (code) {
        0, 1 -> if (isDay) Glyph.SUN else Glyph.MOON
        2 -> if (isDay) Glyph.PARTLY_DAY else Glyph.PARTLY_NIGHT
        3 -> Glyph.CLOUD
        45, 48 -> Glyph.FOG
        51, 53, 55, 61, 80 -> Glyph.DRIZZLE
        63, 65, 81 -> Glyph.RAIN
        56, 57, 66, 67 -> Glyph.SLEET
        71, 73, 75, 77, 85, 86 -> Glyph.SNOW
        82, 95, 96, 99 -> Glyph.STORM
        else -> Glyph.CLOUD
    }

    /**
     * Draws [glyph] into the square whose top left corner is ([x], [y]) and whose side is [size].
     * [onLight] picks the colours for a pale ground instead of a dark or photographic one.
     */
    fun draw(canvas: Canvas, glyph: Glyph, x: Float, y: Float, size: Float, onLight: Boolean = false) {
        val c = if (onLight) Palette.ON_LIGHT else Palette.ON_DARK
        canvas.save()
        canvas.translate(x, y)
        canvas.scale(size, size)
        when (glyph) {
            Glyph.SUN -> sun(canvas, 0.5f, 0.5f, 1f)
            Glyph.MOON -> moon(canvas, 0.5f, 0.5f, 1f, stars = true, c)
            Glyph.PARTLY_DAY -> {
                sun(canvas, 0.37f, 0.36f, 0.66f)
                cloud(canvas, 0.14f, 0.36f, 0.82f, dark = false, c)
            }
            Glyph.PARTLY_NIGHT -> {
                moon(canvas, 0.37f, 0.36f, 0.66f, stars = false, c)
                cloud(canvas, 0.14f, 0.36f, 0.82f, dark = false, c)
            }
            Glyph.CLOUD -> cloud(canvas, 0.04f, 0.24f, 0.92f, dark = false, c)
            Glyph.DRIZZLE -> {
                cloud(canvas, 0.08f, 0.08f, 0.84f, dark = true, c)
                drops(canvas, floatArrayOf(0.32f, 0.5f, 0.68f), top = 0.7f, length = 0.12f, width = 0.055f)
            }
            Glyph.RAIN -> {
                cloud(canvas, 0.08f, 0.06f, 0.84f, dark = true, c)
                drops(canvas, floatArrayOf(0.28f, 0.46f, 0.64f, 0.82f), top = 0.68f, length = 0.24f, width = 0.065f)
            }
            Glyph.SLEET -> {
                cloud(canvas, 0.08f, 0.06f, 0.84f, dark = true, c)
                drops(canvas, floatArrayOf(0.30f, 0.66f), top = 0.68f, length = 0.22f, width = 0.065f)
                flake(canvas, 0.48f, 0.82f, 0.075f, c)
            }
            Glyph.SNOW -> {
                cloud(canvas, 0.08f, 0.06f, 0.84f, dark = true, c)
                flake(canvas, 0.30f, 0.80f, 0.075f, c)
                flake(canvas, 0.50f, 0.90f, 0.075f, c)
                flake(canvas, 0.70f, 0.80f, 0.075f, c)
            }
            Glyph.STORM -> {
                cloud(canvas, 0.08f, 0.04f, 0.84f, dark = true, c)
                bolt(canvas)
                drops(canvas, floatArrayOf(0.24f, 0.78f), top = 0.66f, length = 0.2f, width = 0.06f)
            }
            Glyph.FOG -> {
                cloud(canvas, 0.12f, 0.10f, 0.76f, dark = false, c)
                val paint = stroke(c.mist, 0.06f)
                canvas.drawLine(0.16f, 0.72f, 0.84f, 0.72f, paint)
                canvas.drawLine(0.26f, 0.83f, 0.94f, 0.83f, paint)
                canvas.drawLine(0.16f, 0.94f, 0.72f, 0.94f, paint)
            }
        }
        canvas.restore()
    }

    private val cache = HashMap<Long, Bitmap>()

    /** The glyph as a picture, for RemoteViews. Pictures are kept, there are only a few sizes. */
    @Synchronized
    fun bitmap(glyph: Glyph, sizePx: Int, onLight: Boolean = false): Bitmap =
        cache.getOrPut((glyph.ordinal * 2L + if (onLight) 1 else 0) * 100_000L + sizePx) {
            Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).also {
                draw(Canvas(it), glyph, 0f, 0f, sizePx.toFloat(), onLight)
            }
        }

    // --- parts -------------------------------------------------------------------------------------------------

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    private fun stroke(color: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = width
        strokeCap = Paint.Cap.ROUND
    }

    /** The sun: a disc with eight rays, [scale] 1 filling the square. */
    private fun sun(canvas: Canvas, cx: Float, cy: Float, scale: Float) {
        val disc = 0.2f * scale
        val rays = stroke(Color.rgb(0xFF, 0xC1, 0x2E), 0.06f * scale)
        for (i in 0 until 8) {
            val angle = Math.toRadians(i * 45.0)
            val c = cos(angle).toFloat()
            val s = sin(angle).toFloat()
            canvas.drawLine(cx + c * 0.30f * scale, cy + s * 0.30f * scale, cx + c * 0.43f * scale, cy + s * 0.43f * scale, rays)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx - disc * 0.3f, cy - disc * 0.3f, disc * 1.5f,
                Color.rgb(0xFF, 0xE0, 0x82), Color.rgb(0xFF, 0xA7, 0x26), Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(cx, cy, disc, paint)
    }

    /** A crescent moon, with a couple of stars when it stands alone. */
    private fun moon(canvas: Canvas, cx: Float, cy: Float, scale: Float, stars: Boolean, c: Palette) {
        val r = 0.33f * scale
        val body = Path().apply { addCircle(cx, cy, r, Path.Direction.CW) }
        val bite = Path().apply { addCircle(cx + r * 0.55f, cy - r * 0.35f, r * 0.9f, Path.Direction.CW) }
        body.op(bite, Path.Op.DIFFERENCE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cx - r, cy - r, cx + r, cy + r,
                c.moonTop, c.moonBottom, Shader.TileMode.CLAMP,
            )
        }
        canvas.drawPath(body, paint)
        if (stars) {
            val star = fill(c.moonTop)
            canvas.drawCircle(0.80f, 0.24f, 0.032f, star)
            canvas.drawCircle(0.70f, 0.80f, 0.024f, star)
            canvas.drawCircle(0.26f, 0.84f, 0.02f, star)
        }
    }

    /**
     * A cloud whose left edge is at [x], top at [y] and width [w]; it is 0.65 of its width high.
     * [dark] is the grey of a rain cloud, the other the white of a fair-weather one.
     */
    private fun cloud(canvas: Canvas, x: Float, y: Float, w: Float, dark: Boolean, c: Palette) {
        val shape = Path().apply { addRoundRect(RectF(0.04f, 0.30f, 0.96f, 0.65f), 0.175f, 0.175f, Path.Direction.CW) }
        for ((cx, cy, r) in listOf(Triple(0.32f, 0.36f, 0.20f), Triple(0.58f, 0.27f, 0.27f), Triple(0.78f, 0.40f, 0.17f))) {
            shape.op(Path().apply { addCircle(cx, cy, r, Path.Direction.CW) }, Path.Op.UNION)
        }
        // The shader lives in the cloud's own units (width 1), because it is drawn on the scaled canvas.
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0.05f, 0f, 0.65f,
                if (dark) c.rainTop else c.cloudTop, if (dark) c.rainBottom else c.cloudBottom, Shader.TileMode.CLAMP,
            )
        }
        canvas.save()
        canvas.translate(x, y)
        canvas.scale(w, w)
        canvas.drawPath(shape, paint)
        c.outline?.let { canvas.drawPath(shape, stroke(it, 0.022f / w.coerceAtLeast(0.3f))) }
        canvas.restore()
    }

    private fun drops(canvas: Canvas, xs: FloatArray, top: Float, length: Float, width: Float) {
        val paint = stroke(Color.rgb(0x4F, 0xC3, 0xF7), width)
        xs.forEachIndexed { i, x ->
            val dy = if (i % 2 == 0) 0f else 0.04f
            canvas.drawLine(x + 0.035f, top + dy, x - 0.035f, top + dy + length, paint)
        }
    }

    /** A small six-armed snowflake. */
    private fun flake(canvas: Canvas, cx: Float, cy: Float, r: Float, c: Palette) {
        val paint = stroke(c.flake, 0.035f)
        for (i in 0 until 3) {
            val angle = Math.toRadians(i * 60.0 + 90)
            val dx = cos(angle).toFloat() * r
            val dy = sin(angle).toFloat() * r
            canvas.drawLine(cx - dx, cy - dy, cx + dx, cy + dy, paint)
        }
    }

    private fun bolt(canvas: Canvas) {
        val path = Path().apply {
            moveTo(0.57f, 0.56f)
            lineTo(0.40f, 0.80f)
            lineTo(0.50f, 0.80f)
            lineTo(0.44f, 0.98f)
            lineTo(0.65f, 0.72f)
            lineTo(0.54f, 0.72f)
            lineTo(0.62f, 0.56f)
            close()
        }
        canvas.drawPath(path, fill(Color.rgb(0xFF, 0xD5, 0x4A)))
    }
}
