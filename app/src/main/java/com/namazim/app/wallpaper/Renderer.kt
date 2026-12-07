package com.namazim.app.wallpaper

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.namazim.app.weather.Sky
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** The colours of one sky. */
private class Palette(val top: Int, val middle: Int, val low: Int, val cloud: Int, val cloudShade: Int)

private fun palette(scene: Scene): Palette {
    fun p(top: Long, middle: Long, low: Long, cloud: Long, shade: Long) =
        Palette(top.toInt(), middle.toInt(), low.toInt(), cloud.toInt(), shade.toInt())

    val night = scene.slot == TimeSlot.GECE
    val low = scene.slot == TimeSlot.SEHER || scene.slot == TimeSlot.AKSAM
    val colors = when {
        scene.storm && night -> p(0xFF05070C, 0xFF0D121C, 0xFF171E2B, 0xFF2A3241, 0xFF080A10)
        scene.storm -> p(0xFF1B222D, 0xFF343D4A, 0xFF626C78, 0xFF5D6878, 0xFF141923)
        scene.sky == Sky.YAGMUR -> when {
            night -> p(0xFF080C14, 0xFF121925, 0xFF212A39, 0xFF333D4F, 0xFF090D14)
            low -> p(0xFF343A4C, 0xFF55576B, 0xFF8C7F88, 0xFF85828F, 0xFF272A39)
            else -> p(0xFF4A5663, 0xFF687481, 0xFF9AA4AE, 0xFF98A3AE, 0xFF35404D)
        }
        scene.sky == Sky.KAR -> when {
            night -> p(0xFF1A2135, 0xFF2D3651, 0xFF505B78, 0xFF626C8A, 0xFF222A42)
            low -> p(0xFF5E6585, 0xFF928CA4, 0xFFD3C0C3, 0xFFDACED4, 0xFF6A6884)
            else -> p(0xFF93A3B8, 0xFFB5C0CD, 0xFFE2E7ED, 0xFFF1F3F6, 0xFF8F9CAF)
        }
        scene.sky == Sky.SIS -> when {
            night -> p(0xFF1E242D, 0xFF2E353F, 0xFF454C56, 0xFF4A525C, 0xFF232932)
            low -> p(0xFF858090, 0xFFA39AA0, 0xFFC8B9B3, 0xFFCFC2BD, 0xFF8A828E)
            else -> p(0xFFABB4BD, 0xFFC1C8CE, 0xFFD7DBDF, 0xFFE4E7EA, 0xFFA5AEB8)
        }
        scene.sky == Sky.BULUTLU -> when (scene.slot) {
            TimeSlot.SEHER -> p(0xFF55597A, 0xFF82809C, 0xFFC9ABA4, 0xFFC7B7BC, 0xFF53526C)
            TimeSlot.GUNDUZ -> p(0xFF8395AA, 0xFFA2B0C0, 0xFFCBD3DB, 0xFFD9DEE4, 0xFF6F7D90)
            TimeSlot.AKSAM -> p(0xFF4B4A68, 0xFF7C6578, 0xFFC4937E, 0xFFBE9A96, 0xFF47405A)
            TimeSlot.GECE -> p(0xFF111727, 0xFF1E273A, 0xFF30394D, 0xFF3F495E, 0xFF121825)
        }
        else -> when (scene.slot) {
            TimeSlot.SEHER -> p(0xFF1D2B5A, 0xFF6A6A9F, 0xFFF7B48C, 0xFFFFD2C2, 0xFF85689A)
            TimeSlot.GUNDUZ -> p(0xFF0650BE, 0xFF2587EA, 0xFFA6D8FA, 0xFFFFFFFF, 0xFF9FB4CE)
            TimeSlot.AKSAM -> p(0xFF252B6A, 0xFFA04E78, 0xFFFFAA4E, 0xFFFFC49A, 0xFF84446C)
            TimeSlot.GECE -> p(0xFF020722, 0xFF08153F, 0xFF1D3162, 0xFF43557E, 0xFF182444)
        }
    }
    if (!scene.dust) return colors
    val sand = if (night) 0xFF3B2E25.toInt() else 0xFFC9A777.toInt()
    fun dusty(color: Int) = mix(color, sand, 0.72f)
    return Palette(dusty(colors.top), dusty(colors.middle), dusty(colors.low), dusty(colors.cloud), dusty(colors.cloudShade))
}

/** How the building and ground are coloured for the hour and weather. */
private fun grade(scene: Scene): ColorMatrix {
    val night = scene.slot == TimeSlot.GECE
    var saturation: Float
    var red: Float
    var green: Float
    var blue: Float
    var lift = 0f
    when (scene.slot) {
        TimeSlot.SEHER -> { saturation = 0.85f; red = 0.80f; green = 0.69f; blue = 0.80f }
        TimeSlot.GUNDUZ -> { saturation = 1f; red = 1f; green = 1f; blue = 1f }
        TimeSlot.AKSAM -> { saturation = 0.95f; red = 1.00f; green = 0.76f; blue = 0.62f }
        TimeSlot.GECE -> { saturation = 0.55f; red = 0.19f; green = 0.25f; blue = 0.43f }
    }
    fun weather(s: Float, r: Float, g: Float, b: Float, up: Float = 0f) {
        saturation *= s; red *= r; green *= g; blue *= b; lift += up
    }
    when {
        scene.storm -> weather(0.5f, 0.50f, 0.55f, 0.66f)
        scene.fall == Fall.DRIZZLE -> weather(0.66f, 0.74f, 0.79f, 0.86f, if (night) 4f else 10f)
        scene.sky == Sky.YAGMUR -> weather(0.58f, 0.64f, 0.70f, 0.80f)
        scene.sky == Sky.KAR -> weather(0.45f, 0.95f, 0.99f, 1.07f, if (night) 8f else 24f)
        scene.sky == Sky.SIS -> weather(0.55f, 0.77f, 0.79f, 0.83f, if (night) 16f else 42f)
        scene.sky == Sky.BULUTLU -> weather(0.68f, 0.82f, 0.85f, 0.90f)
        scene.dust -> weather(0.7f, 1.02f, 0.88f, 0.70f, if (night) 4f else 14f)
        scene.frost -> weather(0.62f, 0.96f, 1.03f, 1.14f, if (night) 10f else 30f)
        scene.hot -> weather(1.08f, 1.10f, 1.02f, 0.88f, 8f)
        scene.cloud > 0.3f -> weather(0.96f, 0.96f, 0.96f, 0.98f)
        // Sunshine.
        scene.slot == TimeSlot.GUNDUZ -> weather(1.14f, 1.06f, 1.04f, 1.00f, 4f)
    }
    return tone(saturation, red, green, blue, lift)
}

private fun tone(saturation: Float, red: Float, green: Float, blue: Float, lift: Float = 0f): ColorMatrix {
    val matrix = ColorMatrix().apply { setSaturation(saturation) }
    matrix.postConcat(
        ColorMatrix(
            floatArrayOf(
                red, 0f, 0f, 0f, lift,
                0f, green, 0f, 0f, lift,
                0f, 0f, blue, 0f, lift,
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
    )
    return matrix
}

private fun alpha(color: Int, alpha: Float): Int =
    Color.argb((alpha.coerceIn(0f, 1f) * 255).roundToInt(), Color.red(color), Color.green(color), Color.blue(color))

private fun mix(a: Int, b: Int, share: Float): Int {
    fun channel(from: Int, to: Int) = (from + (to - from) * share).roundToInt()
    return Color.rgb(channel(Color.red(a), Color.red(b)), channel(Color.green(a), Color.green(b)), channel(Color.blue(a), Color.blue(b)))
}

/** Soft noise that repeats seamlessly: the stuff clouds are cut from (its alpha channel). */
private object CloudTexture {
    const val WIDTH = 1024
    const val HEIGHT = 512

    /** How many heaps of the coarsest size fit across and down the texture. */
    private const val ACROSS = 7
    private const val DOWN = 4

    private class Noise(val bitmap: Bitmap, val histogram: IntArray)

    private val noise: Noise by lazy {
        val random = Random(1453)
        val values = FloatArray(WIDTH * HEIGHT)
        var amplitude = 0.55f
        var cellsX = ACROSS
        var cellsY = DOWN
        val left = IntArray(WIDTH)
        val right = IntArray(WIDTH)
        val across = FloatArray(WIDTH)
        repeat(5) {
            val lattice = FloatArray(cellsX * cellsY) { random.nextFloat() }
            for (x in 0 until WIDTH) {
                val gx = x * cellsX.toFloat() / WIDTH
                val x0 = gx.toInt()
                across[x] = (gx - x0).let { t -> t * t * (3 - 2 * t) }
                left[x] = x0 % cellsX
                right[x] = (x0 + 1) % cellsX
            }
            for (y in 0 until HEIGHT) {
                val gy = y * cellsY.toFloat() / HEIGHT
                val y0 = gy.toInt()
                val ty = (gy - y0).let { t -> t * t * (3 - 2 * t) }
                val row0 = (y0 % cellsY) * cellsX
                val row1 = ((y0 + 1) % cellsY) * cellsX
                for (x in 0 until WIDTH) {
                    val tx = across[x]
                    val a = left[x]
                    val b = right[x]
                    val top = lattice[row0 + a] + (lattice[row0 + b] - lattice[row0 + a]) * tx
                    val bottom = lattice[row1 + a] + (lattice[row1 + b] - lattice[row1 + a]) * tx
                    values[y * WIDTH + x] += (top + (bottom - top) * ty) * amplitude
                }
            }
            amplitude *= 0.52f
            cellsX *= 2
            cellsY *= 2
        }
        var low = Float.MAX_VALUE
        var high = -Float.MAX_VALUE
        for (v in values) { low = min(low, v); high = max(high, v) }
        val histogram = IntArray(256)
        val pixels = IntArray(values.size) { i ->
            val level = ((values[i] - low) / (high - low) * 255).toInt()
            histogram[level]++
            (level shl 24) or 0x00FFFFFF
        }
        Noise(Bitmap.createBitmap(pixels, WIDTH, HEIGHT, Bitmap.Config.ARGB_8888), histogram)
    }

    val bitmap: Bitmap get() = noise.bitmap

    /** The level above which the given [share] of the noise lies. */
    fun level(share: Float): Int {
        var left = (share.coerceIn(0f, 1f) * WIDTH * HEIGHT).toInt()
        var level = 255
        while (level > 0 && left > 0) {
            left -= noise.histogram[level]
            level--
        }
        return level
    }
}

/**
 * Paints one [scene] onto a backdrop: its own sky behind the building, the building lit for the
 * hour, floodlights and windows at night, and the weather on top. The same code makes the still
 * wallpaper, the animated one, the picture on the home screen and the previews.
 *
 * Whatever does not move is prepared once per size; [draw] then only adds what does.
 * [time] is in seconds; for a still picture any fixed value will do.
 */
class SceneRenderer(private val scene: Scene, private val effects: Boolean) {
    private companion object {
        /** Where the cloud layers end, as a multiple of the horizon height. */
        const val CLOUDS_END = 1.1f

        /** From this much cover on, the sky is one closed deck of cloud. */
        const val OVERCAST = 0.85f
        const val TURN = 6.2831855f
    }

    private class Particle(val x: Float, val y: Float, val speed: Float, val size: Float, val phase: Float)

    private val random = Random(7)
    private fun particles(count: Int) = List(count) {
        Particle(random.nextFloat(), random.nextFloat(), 0.7f + random.nextFloat() * 0.6f, random.nextFloat(), random.nextFloat() * TURN)
    }

    private val fall = scene.fall
    private val wet = fall == Fall.DRIZZLE || fall == Fall.RAIN || fall == Fall.SLEET || fall == Fall.HAIL
    private val night = scene.slot == TimeSlot.GECE
    private val foggy = scene.sky == Sky.SIS
    private val overcast = !foggy && scene.cloud >= OVERCAST

    /** Sun or moon can be made out: an open or half open sky. */
    private val fair = !foggy && !overcast

    /** A sky with at most a few small clouds. */
    private val clear = fair && scene.cloud < 0.3f
    private val breezy = scene.windy && fall == Fall.NONE

    private fun count(base: Int, extra: Int) = if (effects) (base + extra * scene.intensity).roundToInt() else 0

    private val drops = particles(
        when (fall) {
            Fall.DRIZZLE -> count(380, 340)
            Fall.RAIN -> count(210, 340)
            Fall.SLEET -> count(100, 130)
            Fall.HAIL -> count(180, 0)
            else -> 0
        },
    )
    private val pellets = particles(
        when (fall) {
            Fall.SLEET -> count(130, 170)
            Fall.HAIL -> count(50, 90)
            else -> 0
        },
    )
    private val flakes = particles(
        when (fall) {
            Fall.SNOW -> count(240, 400)
            Fall.GRAINS -> count(420, 0)
            else -> 0
        },
    )
    private val ripples = particles(if (effects && wet) (if (fall == Fall.DRIZZLE) 22 else 46) else 0)
    private val stars = particles(if (night && !overcast) 360 else 0)
    private val gusts = particles(if (effects && breezy) 11 else 0)
    private val leaves = particles(if (effects && breezy) 28 else 0)
    private val glints = particles(if (effects && clear && !night) 60 else 0)
    private val crystals = particles(if (scene.frost) 260 else 0)

    private val colors = palette(scene)
    private val fx = Paint(Paint.ANTI_ALIAS_FLAG)
    private val filtered = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val shape = Path()
    private val brighten = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN) }
    private val thinOut = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }

    /** True when something falls or blows, so an animated wallpaper should draw smoothly. */
    val falling: Boolean = effects && (fall != Fall.NONE || scene.storm || scene.windy)

    /** True when anything at all moves slowly: clouds, stars, sun rays, fog, shimmer. */
    val animated: Boolean =
        effects && (falling || scene.cloud > 0f || foggy || night || scene.slot == TimeSlot.GUNDUZ || scene.frost)

    private class Prepared(
        val image: BackdropImage,
        val width: Int,
        val height: Int,
        val coverWidth: Float,
        val coverHeight: Float,
        /** The building and ground, lit, with a hole where the sky is. */
        val land: Bitmap,
    )

    /** Where the picture stands on the area being painted, in the picture's own coordinates. */
    private class View(
        /** The picture's size, scaled to cover the area. */
        val w: Float,
        val h: Float,
        /** The visible part. */
        val left: Float,
        val top: Float,
        val width: Float,
        val height: Float,
        /** Sun or moon. */
        val light: PointF,
    )

    private var prepared: Prepared? = null
    private var shade: Pair<Pair<Int, Int>, Paint>? = null

    /**
     * Fills [width] × [height]. [pan] 0..1 chooses which side of a wider photo shows. With [focus]
     * the backdrop's own centre height is kept in view (for areas shorter than the photo).
     * [readable] darkens top and bottom so that text and icons stand out.
     */
    fun draw(
        canvas: Canvas,
        image: BackdropImage?,
        width: Int,
        height: Int,
        time: Float,
        pan: Float = 0.5f,
        focus: Boolean = false,
        readable: Boolean = true,
    ) {
        if (width <= 0 || height <= 0) return
        if (image == null) {
            canvas.drawColor(colors.middle)
        } else {
            val ready = prepare(image, width, height)
            val backdrop = image.backdrop
            val left = (width - ready.coverWidth) * pan
            val top = if (focus) {
                (height / 2f - backdrop.focusY * ready.coverHeight).coerceIn(height - ready.coverHeight, 0f)
            } else {
                (height - ready.coverHeight) / 2f
            }
            val view = View(
                ready.coverWidth, ready.coverHeight, -left, -top, width.toFloat(), height.toFloat(),
                lightAt(backdrop, ready.coverWidth, ready.coverHeight, -left, -top, width.toFloat(), height.toFloat()),
            )
            canvas.save()
            canvas.translate(left, top)
            sky(canvas, backdrop, view, time)
            canvas.drawBitmap(ready.land, 0f, 0f, filtered)
            water(canvas, backdrop, view, time)
            sunlight(canvas, view)
            canvas.restore()
        }
        drawWeather(canvas, width, height, time)
        if (readable) readable(canvas, width, height)
    }

    /** The sun or moon as the picture places it, but never off the screen. */
    private fun lightAt(
        backdrop: Backdrop,
        w: Float,
        h: Float,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
    ): PointF {
        val low = backdrop.horizon * h * 0.72f
        val x: Float
        val y: Float
        when (scene.slot) {
            TimeSlot.GECE -> { x = backdrop.moonX * w; y = backdrop.moonY * h }
            TimeSlot.GUNDUZ -> { x = backdrop.sunX * w; y = backdrop.sunY * h }
            // A low sun: left in the morning, right in the evening.
            TimeSlot.SEHER -> { x = left; y = low }
            TimeSlot.AKSAM -> { x = left + width; y = low }
        }
        return PointF(x.coerceIn(left + width * 0.17f, left + width * 0.83f), max(y, top + height * 0.10f))
    }

    // ---------------------------------------------------------------- prepared once

    private fun prepare(image: BackdropImage, width: Int, height: Int): Prepared {
        prepared?.let { if (it.image === image && it.width == width && it.height == height) return it }
        val cover = max(width.toFloat() / image.photo.width, height.toFloat() / image.photo.height)
        val w = image.photo.width * cover
        val h = image.photo.height * cover
        val land = Bitmap.createBitmap(w.roundToInt(), h.roundToInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(land)
        val all = RectF(0f, 0f, w, h)
        val backdrop = image.backdrop

        val base = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(grade(scene)) }
        canvas.drawBitmap(image.photo, null, all, base)
        tintWater(canvas, backdrop, w, h)

        val flood = floodLevel()
        if (flood > 0f) floodlights(canvas, image, all, flood)
        val lamp = lampLevel()
        if (lamp > 0f) lamps(canvas, backdrop, w, h, lamp)

        // Cut the sky out.
        canvas.drawBitmap(image.mask, null, all, Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) })
        return Prepared(image, width, height, w, h, land).also { prepared = it }
    }

    private fun floodLevel(): Float = when {
        night -> if (foggy) 0.8f else 1f
        scene.slot == TimeSlot.AKSAM -> 0.28f
        scene.slot == TimeSlot.SEHER -> 0.22f
        scene.storm -> 0.2f
        else -> 0f
    }

    private fun lampLevel(): Float = when {
        night -> 1f
        scene.slot == TimeSlot.AKSAM -> 0.6f
        scene.slot == TimeSlot.SEHER -> 0.4f
        scene.storm || wet -> 0.3f
        else -> 0f
    }

    private fun waterPath(backdrop: Backdrop, w: Float, h: Float): Path? {
        if (backdrop.water.size < 3) return null
        return Path().apply {
            backdrop.water.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x * w, y * h) else lineTo(x * w, y * h) }
            close()
        }
    }

    /** Water mirrors the sky, so it takes the sky's colours. */
    private fun tintWater(canvas: Canvas, backdrop: Backdrop, w: Float, h: Float) {
        val path = waterPath(backdrop, w, h) ?: return
        if (scene.slot == TimeSlot.GUNDUZ && scene.sky == Sky.ACIK) return
        val top = backdrop.water.minOf { it.second } * h
        val strength = when (scene.slot) {
            TimeSlot.GUNDUZ -> 0.42f
            TimeSlot.GECE -> 0.38f
            else -> 0.34f
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, top, 0f, h,
                alpha(colors.low, strength), alpha(colors.top, strength + 0.1f), Shader.TileMode.CLAMP,
            )
        }
        canvas.drawPath(path, paint)
    }

    /** Shows the photo again in warm light where the building is floodlit. */
    private fun floodlights(canvas: Canvas, image: BackdropImage, all: RectF, level: Float) {
        val backdrop = image.backdrop
        if (backdrop.floods.isEmpty()) return
        val lit = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(tone(0.9f, 1.04f, 0.83f, 0.55f)) }
        canvas.saveLayer(all, null)
        canvas.drawBitmap(image.photo, null, all, lit)
        canvas.saveLayer(all, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) })
        val spot = Paint(Paint.ANTI_ALIAS_FLAG)
        for (f in backdrop.floods) {
            val cx = f.x * all.width()
            val cy = f.y * all.height()
            val rx = f.w * all.width() * 1.15f
            val ry = f.h * all.height() * 1.15f
            val strength = f.strength * level
            spot.shader = RadialGradient(
                0f, 0f, 1f,
                intArrayOf(alpha(Color.BLACK, strength), alpha(Color.BLACK, strength * 0.85f), Color.TRANSPARENT),
                floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP,
            )
            canvas.save()
            canvas.translate(cx, cy)
            canvas.scale(rx, ry)
            canvas.drawCircle(0f, 0f, 1f, spot)
            canvas.restore()
        }
        canvas.restore()
        canvas.restore()
    }

    private fun glow(canvas: Canvas, paint: Paint, cx: Float, cy: Float, rx: Float, ry: Float, color: Int, strength: Float) {
        paint.style = Paint.Style.FILL
        paint.color = Color.BLACK
        paint.shader = RadialGradient(
            0f, 0f, 1f,
            intArrayOf(alpha(color, strength), alpha(color, strength * 0.55f), alpha(color, 0f)),
            floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(rx, ry)
        canvas.drawCircle(0f, 0f, 1f, paint)
        canvas.restore()
    }

    /** Windows, lamps and the rings of light on minaret balconies, with their reflections. */
    private fun lamps(canvas: Canvas, backdrop: Backdrop, w: Float, h: Float, level: Float) {
        val add = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN) }
        val warm = Color.rgb(255, 188, 92)
        val core = Color.rgb(255, 226, 160)
        for (l in backdrop.lamps) {
            val cx = l.x * w
            val cy = l.y * h
            val rx = max(l.w * w, 3f) / 2
            val ry = max(l.h * h, 3f) / 2
            glow(canvas, add, cx, cy, rx * 1.15f, ry * 1.15f, core, 0.85f * level)
            glow(canvas, add, cx, cy, rx * 2.6f, max(ry * 2.2f, w * 0.008f), warm, 0.38f * level)
        }
        reflections(canvas, backdrop, w, h, add, warm, level)
    }

    /** Lights on the water: mirrored at the water line and broken into strokes by the ripples. */
    private fun reflections(canvas: Canvas, backdrop: Backdrop, w: Float, h: Float, add: Paint, color: Int, level: Float) {
        val path = waterPath(backdrop, w, h) ?: return
        val waterTop = backdrop.water.minOf { it.second }
        val chance = Random(41)
        val strokes = 18
        canvas.save()
        canvas.clipPath(path)
        for ((lights, flood) in listOf(backdrop.floods to true, backdrop.lamps to false)) {
            for (l in lights) {
                if (l.y >= waterTop) continue
                val centre = (2 * waterTop - l.y).coerceAtMost(0.97f) * h
                val half = max(l.w * w * (if (flood) 0.5f else 0.8f), w * 0.006f)
                val reach = max(l.h * h * (if (flood) 1.2f else 3.5f), h * 0.03f)
                val strength = (if (flood) 0.30f else 0.60f) * level
                for (i in 0 until strokes) {
                    val t = (i + chance.nextFloat()) / strokes
                    val y = centre + (t - 0.5f) * 2f * reach
                    val x = l.x * w + (chance.nextFloat() - 0.5f) * half * 0.9f
                    val rx = half * (0.45f + 0.9f * chance.nextFloat())
                    val ry = h * (0.0012f + 0.0022f * chance.nextFloat())
                    glow(canvas, add, x, y, rx, ry, color, strength * (1f - abs(t - 0.5f) * 1.5f))
                }
            }
        }
        canvas.restore()
    }

    // ---------------------------------------------------------------- every frame: the sky

    private var skyPaint: Pair<Float, Paint>? = null
    private var fadePaint: Pair<Float, Paint>? = null
    private val matrix = Matrix()

    /**
     * One layer of cloud cut from the noise. [cover] of it becomes cloud, with edges [soft] levels wide.
     * [stretch] and [tall] size the noise (picture widths, horizon heights); [speed] is in widths a second.
     */
    private class CloudLayer(
        val color: Int,
        val cover: Float,
        val soft: Float,
        val stretch: Float,
        val tall: Float,
        val speed: Float,
        val shift: Float,
        val raise: Float,
    )

    private val cloudLayers: List<CloudLayer> = when {
        foggy -> listOf(CloudLayer(colors.cloud, 0.45f, 130f, 4.0f, 0.9f, 0.003f, 0f, 0f))
        scene.cloud <= 0f -> emptyList()
        !overcast -> listOfNotNull(
            // Thin high streaks, then heaps over their own shaded undersides: the same noise twice, a little apart.
            if (scene.cloud >= 0.3f) {
                CloudLayer(mix(colors.middle, colors.cloud, 0.5f), scene.cloud * 0.55f, 130f, 5.0f, 0.3f, 0.003f, 0.55f, 0.05f)
            } else {
                null
            },
            CloudLayer(colors.cloudShade, scene.cloud, 52f, 1.6f, 0.62f, 0.007f, 0.12f, -0.012f),
            CloudLayer(colors.cloud, scene.cloud * 0.84f, 64f, 1.6f, 0.62f, 0.007f, 0.12f, 0.006f),
        )
        else -> listOfNotNull(
            // A closed deck: heavy dark bellies and paler breaks, nothing of the blue behind.
            CloudLayer(colors.cloudShade, 0.66f, 74f, 3.8f, 1.05f, 0.004f, 0f, 0f),
            CloudLayer(colors.cloud, 0.36f, 70f, 2.6f, 0.62f, 0.007f, 0.37f, 0.1f),
            CloudLayer(colors.cloudShade, 0.26f, 60f, 2.1f, 0.5f, 0.010f, 0.18f, -0.05f),
            if (wet || scene.storm) {
                CloudLayer(mix(colors.cloudShade, Color.BLACK, 0.18f), 0.22f, 44f, 1.9f, 0.38f, 0.016f, 0.71f, -0.16f)
            } else {
                null
            },
        )
    }

    private val cloudDrawing: List<Pair<Paint, BitmapShader>> by lazy {
        cloudLayers.map { layer ->
            val gain = 255f / layer.soft
            val paint = Paint(Paint.FILTER_BITMAP_FLAG)
            paint.colorFilter = ColorMatrixColorFilter(
                floatArrayOf(
                    0f, 0f, 0f, 0f, Color.red(layer.color).toFloat(),
                    0f, 0f, 0f, 0f, Color.green(layer.color).toFloat(),
                    0f, 0f, 0f, 0f, Color.blue(layer.color).toFloat(),
                    0f, 0f, 0f, gain, -gain * CloudTexture.level(layer.cover),
                ),
            )
            paint to BitmapShader(CloudTexture.bitmap, Shader.TileMode.REPEAT, Shader.TileMode.MIRROR)
        }
    }

    private fun fade(horizon: Float): Paint = fadePaint?.takeIf { it.first == horizon }?.second ?: Paint().apply {
        shader = LinearGradient(0f, horizon * 0.62f, 0f, horizon * CLOUDS_END, Color.BLACK, Color.TRANSPARENT, Shader.TileMode.CLAMP)
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    }.also { fadePaint = horizon to it }

    private fun sky(canvas: Canvas, backdrop: Backdrop, view: View, time: Float) {
        val horizon = backdrop.horizon * view.h
        val gradient = skyPaint?.takeIf { it.first == horizon }?.second ?: Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, horizon,
                intArrayOf(colors.top, colors.middle, colors.low), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP,
            )
        }.also { skyPaint = horizon to it }
        // Down to the bottom: gaps between leaves and columns may sit below the horizon.
        canvas.drawRect(0f, 0f, view.w, view.h, gradient)

        if (stars.isNotEmpty()) {
            if (clear) milkyWay(canvas, view, horizon)
            stars(canvas, view, horizon, time)
        }
        sunOrMoon(canvas, view, time)
        if (cloudLayers.isNotEmpty()) clouds(canvas, view, horizon, time)
        if (fair && !clear) {
            // Behind half the sky the sun or moon still shines through.
            val color = if (night) Color.rgb(200, 215, 255) else Color.rgb(255, 240, 200)
            glow(canvas, fx, view.light.x, view.light.y, view.width * 0.2f, view.width * 0.2f, color, if (night) 0.16f else 0.34f)
            fx.shader = null
        }
        if (overcast && (wet || scene.storm)) lowering(canvas, view, horizon)
        if (fall == Fall.RAIN || fall == Fall.HAIL) curtains(canvas, view, horizon, time)
        if (scene.storm && effects) bolt(canvas, view, horizon, time)
    }

    private fun clouds(canvas: Canvas, view: View, horizon: Float, time: Float) {
        // The fade below reaches a little past the clouds, or their last row of pixels shows as a line.
        val below = horizon * CLOUDS_END + 3f
        val layers = canvas.saveLayer(0f, 0f, view.w, below, null)
        cloudLayers.forEachIndexed { i, layer ->
            val (paint, shader) = cloudDrawing[i]
            val scaleX = view.width * layer.stretch / CloudTexture.WIDTH
            val scaleY = horizon * layer.tall / CloudTexture.HEIGHT
            val period = CloudTexture.WIDTH * scaleX
            matrix.setScale(scaleX, scaleY)
            val drift = (time * layer.speed * (1f + 4f * scene.wind) * view.width + layer.shift * period) % period
            matrix.postTranslate(drift, -layer.raise * horizon)
            shader.setLocalMatrix(matrix)
            paint.shader = shader
            canvas.drawRect(0f, 0f, view.w, horizon * CLOUDS_END, paint)
        }
        // Thinner around the sun or moon, so that it is seen behind half a sky of cloud.
        if (fair && !clear) {
            glow(canvas, thinOut, view.light.x, view.light.y, view.width * 0.2f, view.width * 0.2f, Color.BLACK, 0.92f)
        }
        // Fade out towards the land, so that no edge shows where the clouds stop.
        canvas.drawRect(0f, horizon * 0.62f, view.w, below, fade(horizon))
        canvas.restoreToCount(layers)
    }

    /** A rain sky hangs low: darkest overhead. */
    private fun lowering(canvas: Canvas, view: View, horizon: Float) {
        val paint = plain()
        paint.shader = LinearGradient(
            0f, 0f, 0f, horizon * 0.62f,
            alpha(colors.cloudShade, 0.5f), alpha(colors.cloudShade, 0f), Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, view.w, horizon * 0.62f, paint)
        paint.shader = null
    }

    /** Rain seen far off: pale slanting sheets hanging from the clouds. */
    private fun curtains(canvas: Canvas, view: View, horizon: Float, time: Float) {
        val paint = plain()
        val slant = 0.11f + 0.5f * scene.wind
        val top = horizon * 0.34f
        val bottom = horizon * 1.08f
        paint.shader = LinearGradient(
            0f, top, 0f, bottom,
            intArrayOf(alpha(colors.low, 0f), alpha(colors.low, 0.10f + 0.12f * scene.intensity), alpha(colors.low, 0f)),
            floatArrayOf(0f, 0.7f, 1f), Shader.TileMode.CLAMP,
        )
        val lean = (bottom - top) * slant
        val drift = if (effects) time * 0.012f else 0f
        for (i in 0 until 5) {
            val start = view.left + wrap(i * 0.27f + drift, 1.35f) * view.width - view.width * 0.1f
            // Several widths on top of each other, so that no sheet has a hard side.
            for (share in floatArrayOf(1f, 0.66f, 0.33f)) {
                val half = view.width * (0.035f + 0.018f * (i % 3)) * share
                shape.rewind()
                shape.moveTo(start - half, top)
                shape.lineTo(start + half, top)
                shape.lineTo(start + half - lean, bottom)
                shape.lineTo(start - half - lean, bottom)
                shape.close()
                canvas.drawPath(shape, paint)
            }
        }
        paint.shader = null
    }

    /** The shared paint, cleared of whatever the last user left on it. */
    private fun plain(): Paint = fx.apply {
        shader = null
        style = Paint.Style.FILL
        color = Color.BLACK
        strokeCap = Paint.Cap.ROUND
    }

    /** A faint band across a clear night, thick with tiny stars. */
    private fun milkyWay(canvas: Canvas, view: View, horizon: Float) {
        val unit = view.width / 1080f
        val paint = plain()
        val middle = view.left + view.width * 0.45f
        canvas.save()
        canvas.rotate(-38f, middle, horizon * 0.3f)
        for (i in -3..3) {
            val x = middle + view.width * i * 0.2f
            val y = horizon * 0.3f + sin(i * 2.3f) * view.width * 0.03f
            glow(canvas, paint, x, y, view.width * 0.24f, view.width * 0.13f, Color.rgb(150, 165, 235), 0.045f)
        }
        paint.shader = null
        val dust = Random(99)
        repeat(420) {
            val x = middle + (dust.nextFloat() - 0.5f) * view.width * 1.5f
            // Densest along the middle of the band.
            val y = horizon * 0.3f + (dust.nextFloat() - dust.nextFloat()) * view.width * 0.17f
            paint.color = alpha(Color.rgb(220, 228, 255), 0.18f + 0.34f * dust.nextFloat())
            canvas.drawCircle(x, y, (0.7f + 0.9f * dust.nextFloat()) * unit, paint)
        }
        canvas.restore()
    }

    private fun stars(canvas: Canvas, view: View, horizon: Float, time: Float) {
        val unit = view.width / 1080f
        val paint = plain()
        for ((i, p) in stars.withIndex()) {
            val twinkle = if (effects) 0.68f + 0.32f * sin(time * (0.7f + p.speed) + p.phase) else 0.88f
            val low = 1f - p.y * p.y * 0.75f
            val x = view.left + p.x * view.width
            val y = p.y * horizon * 0.92f
            val radius = (1.1f + 3.1f * p.size * p.size * p.size) * unit
            val color = if (i % 9 == 0) Color.rgb(200, 218, 255) else Color.rgb(255, 250, 235)
            paint.color = alpha(color, twinkle * low * (0.45f + 0.55f * p.size))
            canvas.drawCircle(x, y, radius, paint)
            // The brightest ones sparkle.
            if (p.size > 0.95f) {
                paint.strokeWidth = 1.2f * unit
                paint.color = alpha(color, 0.5f * twinkle * low)
                canvas.drawLine(x - radius * 4, y, x + radius * 4, y, paint)
                canvas.drawLine(x, y - radius * 4, x, y + radius * 4, paint)
            }
        }
        if (effects && clear) shootingStar(canvas, view, horizon, time)
    }

    private fun shootingStar(canvas: Canvas, view: View, horizon: Float, time: Float) {
        val cycle = time % 11f
        if (cycle > 0.8f) return
        val seed = Random(floor(time / 11f).toInt() + 5)
        val progress = cycle / 0.8f
        val x = view.left + view.width * (0.2f + 0.5f * seed.nextFloat()) + view.width * 0.28f * progress
        val y = horizon * (0.08f + 0.25f * seed.nextFloat()) + view.width * 0.13f * progress
        val paint = plain()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = view.width / 420f
        val tail = view.width * 0.11f
        paint.shader = LinearGradient(
            x - tail, y - tail * 0.46f, x, y,
            Color.TRANSPARENT, alpha(Color.WHITE, 0.9f * (1f - progress * 0.5f)), Shader.TileMode.CLAMP,
        )
        canvas.drawLine(x - tail, y - tail * 0.46f, x, y, paint)
        paint.shader = null
    }

    /** How much of the sun or moon gets through. */
    private val shine: Float = when {
        foggy -> 0.35f
        clear -> 1f
        fair -> 0.92f
        scene.sky == Sky.BULUTLU -> 0.16f
        else -> 0f
    }

    private fun sunOrMoon(canvas: Canvas, view: View, time: Float) {
        if (shine <= 0f) return
        when (scene.slot) {
            TimeSlot.GECE -> moon(canvas, view)
            TimeSlot.GUNDUZ -> sun(canvas, view, time)
            else -> lowSun(canvas, view)
        }
        fx.shader = null
    }

    private fun moon(canvas: Canvas, view: View) {
        val x = view.light.x
        val y = view.light.y
        val r = view.width * 0.062f
        val paint = plain()
        glow(canvas, paint, x, y, r * 7f, r * 7f, Color.rgb(160, 190, 255), 0.36f * shine)
        if (!fair) return
        glow(canvas, paint, x, y, r * 2.1f, r * 2.1f, Color.rgb(220, 232, 255), 0.42f * shine)
        paint.shader = null
        // The unlit part of the disk is faintly there.
        paint.color = alpha(Color.rgb(160, 178, 220), 0.20f * shine)
        canvas.drawCircle(x, y, r, paint)
        paint.color = alpha(Color.rgb(255, 250, 228), shine)
        val crescent = Path().apply { addCircle(x, y, r, Path.Direction.CW) }
        crescent.op(Path().apply { addCircle(x - r * 0.52f, y - r * 0.24f, r * 0.90f, Path.Direction.CW) }, Path.Op.DIFFERENCE)
        canvas.drawPath(crescent, paint)
    }

    private fun sun(canvas: Canvas, view: View, time: Float) {
        val x = view.light.x
        val y = view.light.y
        val unit = view.width
        val paint = plain()
        val warm = if (scene.hot) Color.rgb(255, 205, 105) else Color.rgb(255, 236, 170)
        glow(canvas, paint, x, y, unit * 0.78f, unit * 0.78f, warm, (if (scene.hot) 0.85f else 0.62f) * shine)
        if (!fair) return
        if (clear) rays(canvas, x, y, unit * if (scene.hot) 0.52f else 0.44f, time)
        glow(canvas, paint, x, y, unit * 0.19f, unit * 0.19f, Color.rgb(255, 246, 200), shine)
        disk(canvas, x, y, unit * if (scene.hot) 0.082f else 0.07f, Color.rgb(255, 253, 225), Color.rgb(255, 218, 84))
    }

    private fun disk(canvas: Canvas, x: Float, y: Float, radius: Float, centre: Int, rim: Int) {
        val paint = plain()
        paint.color = alpha(Color.BLACK, shine)
        paint.shader = RadialGradient(
            x, y, radius, intArrayOf(centre, mix(centre, rim, 0.35f), rim),
            floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(x, y, radius, paint)
        paint.shader = null
        paint.color = Color.BLACK
    }

    /** Long and short soft beams in turn, rotating very slowly. */
    private fun rays(canvas: Canvas, x: Float, y: Float, reach: Float, time: Float) {
        val paint = plain()
        val count = 12
        val turn = (if (effects) time * 0.03f else 0f) + 0.2f
        for ((first, length) in listOf(0 to reach, 1 to reach * 0.68f)) {
            // Each length fades out by its own tip, so that none ends in a hard edge.
            paint.shader = RadialGradient(
                x, y, length,
                intArrayOf(Color.argb(66, 255, 244, 190), Color.argb(34, 255, 236, 170), Color.argb(0, 255, 236, 170)),
                floatArrayOf(0.2f, 0.55f, 1f), Shader.TileMode.CLAMP,
            )
            // Wide and faint under narrow and brighter: soft sides.
            for (half in floatArrayOf(0.13f, 0.085f, 0.045f, 0.018f)) {
                shape.rewind()
                for (i in first until count step 2) {
                    val angle = i * TURN / count + turn
                    shape.moveTo(x, y)
                    shape.lineTo(x + cos(angle - half) * length, y + sin(angle - half) * length)
                    shape.lineTo(x + cos(angle + half) * length, y + sin(angle + half) * length)
                    shape.close()
                }
                canvas.drawPath(shape, paint)
            }
        }
        paint.shader = null
    }

    private fun lowSun(canvas: Canvas, view: View) {
        val x = view.light.x
        val y = view.light.y
        val unit = view.width
        val paint = plain()
        val warm = if (scene.slot == TimeSlot.SEHER) Color.rgb(255, 196, 160) else Color.rgb(255, 150, 60)
        glow(canvas, paint, x, y, unit * 0.95f, unit * 0.55f, warm, 0.85f * shine)
        if (!fair) return
        glow(canvas, paint, x, y, unit * 0.22f, unit * 0.22f, Color.rgb(255, 222, 165), 0.95f * shine)
        disk(canvas, x, y, unit * 0.075f, Color.rgb(255, 248, 215), Color.rgb(255, 196, 96))
    }

    /** On a clear day the light spills over the whole picture. */
    private fun sunlight(canvas: Canvas, view: View) {
        if (!clear || night) return
        val color = if (scene.slot == TimeSlot.GUNDUZ) Color.rgb(255, 230, 165) else Color.rgb(255, 160, 80)
        val reach = view.width * 1.05f
        glow(canvas, brighten, view.light.x, view.light.y, reach, reach, color, 0.22f)
    }

    // ---------------------------------------------------------------- every frame: water and lightning

    /** Shimmer on the water, glitter under the sun, and rings where rain drops land. */
    private fun water(canvas: Canvas, backdrop: Backdrop, view: View, time: Float) {
        if (!effects) return
        val w = view.w
        val h = view.h
        val path = waterPath(backdrop, w, h) ?: return
        val top = backdrop.water.minOf { it.second } * h
        canvas.save()
        canvas.clipPath(path)
        val paint = plain()
        paint.style = Paint.Style.STROKE
        if (night) {
            paint.strokeWidth = w / 520f
            val sources = backdrop.floods.filter { it.y * h < top }
            sources.forEachIndexed { s, light ->
                for (i in 0 until 14) {
                    val y = top + (h - top) * (i + 0.5f) / 15f
                    val sway = sin(time * 1.3f + i * 2.1f + s) * w * 0.012f
                    val half = w * light.w * (0.25f + 0.2f * sin(time * 0.9f + i * 1.7f + s * 3f))
                    paint.color = alpha(Color.rgb(255, 196, 110), 0.20f * (1f - i / 16f) * (0.5f + 0.5f * sin(time * 2f + i + s * 2)))
                    canvas.drawLine(light.x * w + sway - half, y, light.x * w + sway + half, y, paint)
                }
            }
        }
        if (glints.isNotEmpty()) {
            paint.strokeWidth = view.width / 330f
            val color = if (scene.slot == TimeSlot.GUNDUZ) Color.rgb(255, 250, 220) else Color.rgb(255, 186, 100)
            for (p in glints) {
                val twinkle = sin(time * 2.2f * p.speed + p.phase)
                if (twinkle <= 0f) continue
                val x = view.light.x + (p.x - 0.5f) * view.width * (0.15f + 0.55f * p.y)
                val y = top + (h - top) * p.y * 0.85f
                val half = view.width * (0.001f + 0.006f * p.size)
                paint.color = alpha(color, 0.7f * twinkle)
                canvas.drawLine(x - half, y, x + half, y, paint)
            }
        }
        if (ripples.isNotEmpty()) {
            paint.strokeWidth = w / 700f
            for (p in ripples) {
                val life = (time * (0.7f + 0.5f * p.speed) + p.phase) % 1f
                val y = top + (h - top) * p.y
                val radius = w * (0.006f + 0.03f * life) * (0.5f + p.y)
                paint.color = alpha(Color.rgb(215, 232, 250), 0.45f * (1f - life))
                canvas.drawOval(p.x * w - radius, y - radius * 0.28f, p.x * w + radius, y + radius * 0.28f, paint)
            }
        }
        paint.style = Paint.Style.FILL
        canvas.restore()
    }

    /** Seconds since the last lightning flash began, or null between flashes. */
    private fun flash(time: Float): Float? {
        val cycle = time % 7f
        return if (cycle < 0.09f || cycle in 0.17f..0.24f) cycle else null
    }

    /** The bolt is drawn with the sky, so it strikes behind the building. A still picture always has one. */
    private fun bolt(canvas: Canvas, view: View, horizon: Float, time: Float) {
        if (flash(time % 7f) == null && time != STILL_TIME) return
        val paint = plain()
        paint.color = Color.argb(38, 205, 218, 255)
        canvas.drawRect(0f, 0f, view.w, horizon * 1.4f, paint)
        val seed = Random(floor(time / 7f).toInt() + 11)
        var x = view.left + view.width * (0.2f + 0.6f * seed.nextFloat())
        var y = 0f
        val path = Path().apply { moveTo(x, y) }
        var step = 0
        val branch = Path()
        while (y < horizon * 0.85f) {
            x += (seed.nextFloat() - 0.5f) * view.width * 0.16f
            y += horizon * (0.05f + 0.07f * seed.nextFloat())
            path.lineTo(x, y)
            if (++step == 4) {
                var bx = x
                var by = y
                branch.moveTo(bx, by)
                repeat(3) {
                    bx += view.width * (0.03f + 0.05f * seed.nextFloat())
                    by += horizon * (0.03f + 0.05f * seed.nextFloat())
                    branch.lineTo(bx, by)
                }
            }
        }
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = view.width / 55f
        paint.color = Color.argb(60, 190, 205, 255)
        canvas.drawPath(path, paint)
        paint.strokeWidth = view.width / 500f
        paint.color = Color.argb(210, 225, 235, 255)
        canvas.drawPath(branch, paint)
        paint.strokeWidth = view.width / 210f
        paint.color = Color.rgb(245, 248, 255)
        canvas.drawPath(path, paint)
        paint.style = Paint.Style.FILL
    }

    // ---------------------------------------------------------------- every frame: what is in the air

    /** Only what is in the air: rain, snow, hail, wind, heat, fog and the light of a flash. */
    fun drawWeather(canvas: Canvas, width: Int, height: Int, time: Float) {
        if (foggy) fog(canvas, width, height, time)
        if (scene.hot) heat(canvas, width, height, time)
        if (scene.dust) dust(canvas, width, height)
        if (scene.frost) frost(canvas, width, height, time)
        if (!effects) return
        if (fall == Fall.RAIN || fall == Fall.SLEET || fall == Fall.HAIL) veil(canvas, width, height, 0.18f * scene.intensity + 0.07f)
        if (fall == Fall.DRIZZLE) veil(canvas, width, height, 0.22f)
        if (drops.isNotEmpty()) rain(canvas, width, height, time)
        if (pellets.isNotEmpty()) pellets(canvas, width, height, time)
        if (flakes.isNotEmpty()) snow(canvas, width, height, time)
        if (breezy) wind(canvas, width, height, time)
        if (scene.storm && flash(time) != null) {
            val paint = plain()
            paint.color = Color.argb(55, 215, 228, 255)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        }
    }

    /** A grey haze in the distance. */
    private fun veil(canvas: Canvas, width: Int, height: Int, strength: Float) {
        val paint = plain()
        paint.shader = LinearGradient(
            0f, 0f, 0f, height.toFloat(),
            intArrayOf(Color.TRANSPARENT, alpha(colors.low, strength), Color.TRANSPARENT),
            floatArrayOf(0.2f, 0.62f, 0.95f), Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = null
    }

    private fun wrap(value: Float, size: Float): Float = ((value % size) + size) % size

    private fun rain(canvas: Canvas, width: Int, height: Int, time: Float) {
        val unit = width / 1080f
        val fine = fall == Fall.DRIZZLE
        val slant = 0.11f + 0.5f * scene.wind
        val paint = plain()
        paint.style = Paint.Style.STROKE
        for (p in drops) {
            val speed = height * (if (fine) 0.5f else 1.15f) * p.speed
            val y = (p.y * height + time * speed) % (height * 1.1f) - height * 0.05f
            val x = wrap(p.x * width * 1.2f - y * slant, width.toFloat())
            val length = (if (fine) 9f + 15f * p.size else 28f + 62f * p.size) * unit
            paint.strokeWidth = (if (fine) 1.0f + 1.0f * p.size else 1.4f + 2.2f * p.size) * unit
            val strength = if (fine) 75 + 85 * p.size else 70 + 115 * p.size
            paint.color = Color.argb(strength.roundToInt(), 214, 230, 250)
            canvas.drawLine(x, y, x - length * slant, y + length, paint)
        }
        paint.style = Paint.Style.FILL
    }

    /** Ice: small pellets with freezing rain, big hailstones that bounce in a storm. */
    private fun pellets(canvas: Canvas, width: Int, height: Int, time: Float) {
        val unit = width / 1080f
        val hail = fall == Fall.HAIL
        val slant = 0.09f + 0.45f * scene.wind
        val paint = plain()
        for (p in pellets) {
            val speed = height * (if (hail) 1.05f else 0.6f) * p.speed
            val y = (p.y * height + time * speed) % (height * 1.1f) - height * 0.05f
            val x = wrap(p.x * width * 1.2f - y * slant, width.toFloat())
            val radius = (if (hail) 5f + 6.5f * p.size else 2.4f + 2.8f * p.size) * unit
            if (hail) {
                paint.strokeWidth = radius * 1.1f
                paint.color = Color.argb(55, 230, 240, 255)
                canvas.drawLine(x + radius * 6 * slant, y - radius * 6, x, y, paint)
            }
            paint.color = Color.argb(225, 232, 242, 255)
            canvas.drawCircle(x, y, radius, paint)
            paint.color = Color.WHITE
            canvas.drawCircle(x - radius * 0.3f, y - radius * 0.3f, radius * 0.42f, paint)
        }
        if (!hail) return
        // Stones jumping up where they land.
        for (p in pellets) {
            if (p.size < 0.45f) continue
            val life = (time * 1.7f * p.speed + p.phase) % 1f
            val ground = height * (0.84f + 0.15f * p.y)
            val x = p.x * width + (p.size - 0.72f) * 170f * unit * life
            val y = ground - sin(life * 3.14159f) * (30f + 60f * p.size) * unit
            paint.color = Color.argb((215 * (1f - life * 0.5f)).roundToInt(), 238, 245, 255)
            canvas.drawCircle(x, y, (3f + 4f * p.size) * unit, paint)
        }
    }

    private fun snow(canvas: Canvas, width: Int, height: Int, time: Float) {
        val unit = width / 1080f
        val grains = fall == Fall.GRAINS
        val push = scene.wind * width * 0.4f
        val paint = plain()
        for (p in flakes) {
            // Big flakes are near: they fall faster and look softer.
            val speed = height * (if (grains) 0.15f else 0.04f + 0.07f * p.size) * p.speed
            val y = (p.y * height + time * speed) % (height * 1.05f) - height * 0.025f
            val x = wrap(p.x * width + sin(time * 0.8f + p.phase) * (14f + 30f * p.size) * unit + time * push * p.speed, width.toFloat())
            val radius = (if (grains) 1.6f + 1.9f * p.size else 1.8f + 8f * p.size * p.size * p.size) * unit
            if (!grains && p.size > 0.8f) {
                paint.color = Color.argb(60, 255, 255, 255)
                canvas.drawCircle(x, y, radius * 1.8f, paint)
            }
            paint.color = Color.argb((130 + 110 * p.size).roundToInt(), 255, 255, 255)
            canvas.drawCircle(x, y, radius, paint)
        }
        if (!scene.windy) return
        // Driven snow skimming along.
        paint.style = Paint.Style.STROKE
        for ((i, p) in flakes.withIndex()) {
            if (i % 5 != 0) continue
            val x = wrap(p.x * width + time * width * (0.5f + 0.4f * p.speed), width * 1.3f) - width * 0.15f
            val y = height * (0.55f + 0.45f * p.y) + sin(time * 1.5f + p.phase) * 18f * unit
            paint.strokeWidth = (1.5f + 2f * p.size) * unit
            paint.color = Color.argb((45 + 70 * p.size).roundToInt(), 255, 255, 255)
            canvas.drawLine(x, y, x + (40f + 90f * p.size) * unit, y - 7f * unit, paint)
        }
        paint.style = Paint.Style.FILL
    }

    /** Wind in a dry sky: streaks of moving air and leaves carried along. */
    private fun wind(canvas: Canvas, width: Int, height: Int, time: Float) {
        val unit = width / 1080f
        val paint = plain()
        paint.style = Paint.Style.STROKE
        for (p in gusts) {
            val t = (time * (0.14f + 0.1f * p.speed) + p.x) % 1f
            val x = t * width * 1.6f - width * 0.4f
            val y = height * (0.06f + 0.82f * p.y)
            val length = width * (0.2f + 0.22f * p.size)
            shape.rewind()
            shape.moveTo(x, y)
            shape.cubicTo(x + length * 0.35f, y - 22f * unit, x + length * 0.7f, y + 16f * unit, x + length, y - 8f * unit)
            // A curl at the end.
            shape.cubicTo(x + length + 42f * unit, y - 22f * unit, x + length + 20f * unit, y - 58f * unit, x + length - 6f * unit, y - 40f * unit)
            paint.strokeWidth = (3.5f + 3.5f * p.size) * unit
            paint.color = Color.argb(if (night) 80 else 155, 255, 255, 255)
            canvas.drawPath(shape, paint)
        }
        paint.style = Paint.Style.FILL
        for ((i, p) in leaves.withIndex()) {
            val t = (time * (0.09f + 0.08f * p.speed) + p.x) % 1f
            val x = t * width * 1.2f - width * 0.1f
            val y = height * (0.2f + 0.74f * p.y) + sin(time * 1.7f + p.phase) * 46f * unit
            val size = (17f + 22f * p.size) * unit
            val base = if (i % 3 == 0) Color.rgb(196, 138, 46) else if (i % 3 == 1) Color.rgb(134, 142, 60) else Color.rgb(168, 94, 40)
            paint.color = if (night) mix(base, Color.BLACK, 0.55f) else base
            shape.rewind()
            shape.moveTo(-size, 0f)
            shape.quadTo(0f, -size * 0.75f, size, 0f)
            shape.quadTo(0f, size * 0.75f, -size, 0f)
            canvas.save()
            canvas.translate(x, y)
            canvas.rotate((time * 150f * p.speed + p.phase * 57f) % 360f)
            canvas.drawPath(shape, paint)
            canvas.restore()
        }
    }

    /** The air of a scorching day: a warm haze that breathes. */
    private fun heat(canvas: Canvas, width: Int, height: Int, time: Float) {
        val breath = if (effects) 0.85f + 0.15f * sin(time * 1.1f) else 1f
        val paint = plain()
        paint.shader = LinearGradient(
            0f, 0f, 0f, height.toFloat(),
            intArrayOf(Color.argb(26, 255, 190, 90), Color.argb((78 * breath).roundToInt(), 255, 180, 90), Color.argb(34, 255, 150, 70)),
            floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = null
    }

    /** A tan haze, thickest where one looks furthest. */
    private fun dust(canvas: Canvas, width: Int, height: Int) {
        val sand = if (night) Color.rgb(98, 76, 58) else Color.rgb(210, 172, 118)
        val paint = plain()
        paint.shader = LinearGradient(
            0f, 0f, 0f, height.toFloat(),
            intArrayOf(alpha(sand, 0.16f), alpha(sand, 0.38f), alpha(sand, 0.30f), alpha(sand, 0.14f)),
            floatArrayOf(0f, 0.45f, 0.72f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = null
    }

    /** Rime creeping in from the edges, with crystals that catch the light. */
    private fun frost(canvas: Canvas, width: Int, height: Int, time: Float) {
        val unit = width / 1080f
        val ice = if (night) Color.rgb(170, 196, 235) else Color.rgb(235, 245, 255)
        val paint = plain()
        for ((x, y) in listOf(0f to 0f, 1f to 0f, 0f to 1f, 1f to 1f)) {
            val reach = width * if (y > 0f) 0.66f else 0.46f
            glow(canvas, paint, x * width, y * height, reach, reach, ice, if (y > 0f) 0.62f else 0.5f)
        }
        paint.shader = null
        paint.strokeWidth = 2.2f * unit
        for (p in crystals) {
            // Gathered along the bottom and the sides.
            val x = if (p.size < 0.5f) p.x * width else (if (p.x < 0.5f) p.x * p.x else 1f - (1f - p.x) * (1f - p.x)) * width
            val y = height * (1f - p.y * p.y * if (p.size < 0.5f) 0.2f else 0.75f)
            val twinkle = if (effects) 0.55f + 0.45f * sin(time * (0.8f + p.speed) + p.phase) else 0.85f
            val arm = (7f + 22f * p.size * p.size) * unit
            paint.color = alpha(ice, 0.95f * twinkle)
            for (i in 0 until 3) {
                val angle = i * TURN / 6 + p.phase
                canvas.drawLine(x - cos(angle) * arm, y - sin(angle) * arm, x + cos(angle) * arm, y + sin(angle) * arm, paint)
            }
        }
    }

    private fun fog(canvas: Canvas, width: Int, height: Int, time: Float) {
        val w = width.toFloat()
        val h = height.toFloat()
        val mist = if (night) Color.rgb(96, 108, 124) else Color.rgb(218, 224, 231)
        val paint = plain()
        paint.shader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(alpha(mist, 0.14f), alpha(mist, 0.32f), alpha(mist, 0.48f), alpha(mist, 0.18f)),
            floatArrayOf(0f, 0.42f, 0.72f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, w, h, paint)
        for (i in 0 until 4) {
            val cy = h * (0.40f + 0.16f * i)
            val cx = w * (0.5f + 0.45f * sin(time * (0.05f + 0.013f * i) + i * 1.7f))
            val radius = w * (0.75f + 0.1f * i)
            paint.shader = RadialGradient(cx, cy, radius, alpha(mist, 0.28f), alpha(mist, 0f), Shader.TileMode.CLAMP)
            canvas.save()
            canvas.scale(1f, 0.38f, cx, cy)
            canvas.drawCircle(cx, cy, radius, paint)
            canvas.restore()
        }
        paint.shader = null
    }

    private fun readable(canvas: Canvas, width: Int, height: Int) {
        val paint = shade?.takeIf { it.first == width to height }?.second ?: Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, height.toFloat(),
                intArrayOf(Color.argb(80, 0, 0, 0), Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(95, 0, 0, 0)),
                floatArrayOf(0f, 0.2f, 0.78f, 1f), Shader.TileMode.CLAMP,
            )
        }.also { shade = (width to height) to it }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
    }
}

/** The moment painted into pictures that do not move. */
const val STILL_TIME = 1.3f
