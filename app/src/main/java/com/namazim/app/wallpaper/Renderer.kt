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
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.namazim.app.weather.Sky
import kotlin.math.abs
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
    return when {
        scene.storm && night -> p(0xFF05070C, 0xFF0D121C, 0xFF171E2B, 0xFF232A38, 0xFF080A10)
        scene.storm -> p(0xFF1F2631, 0xFF37404D, 0xFF626C78, 0xFF566171, 0xFF181D27)
        scene.sky == Sky.YAGMUR -> when {
            night -> p(0xFF080C14, 0xFF121925, 0xFF212A39, 0xFF2D3647, 0xFF0C1018)
            low -> p(0xFF323749, 0xFF55566A, 0xFF8E7F86, 0xFF807D8C, 0xFF2F3140)
            else -> p(0xFF46525F, 0xFF66727F, 0xFF9AA4AE, 0xFF909BA7, 0xFF404A57)
        }
        scene.sky == Sky.KAR -> when {
            night -> p(0xFF1A2135, 0xFF2D3651, 0xFF505B78, 0xFF5C6684, 0xFF222A42)
            low -> p(0xFF5E6585, 0xFF928CA4, 0xFFD3C0C3, 0xFFDACED4, 0xFF6A6884)
            else -> p(0xFF93A3B8, 0xFFB5C0CD, 0xFFE2E7ED, 0xFFF1F3F6, 0xFF96A3B6)
        }
        scene.sky == Sky.SIS -> when {
            night -> p(0xFF1E242D, 0xFF2E353F, 0xFF454C56, 0xFF4A525C, 0xFF232932)
            low -> p(0xFF858090, 0xFFA39AA0, 0xFFC8B9B3, 0xFFCFC2BD, 0xFF8A828E)
            else -> p(0xFFABB4BD, 0xFFC1C8CE, 0xFFD7DBDF, 0xFFE4E7EA, 0xFFA5AEB8)
        }
        scene.sky == Sky.BULUTLU -> when (scene.slot) {
            TimeSlot.SEHER -> p(0xFF4A4E6B, 0xFF7C7690, 0xFFC9A9A0, 0xFFC9B6B8, 0xFF54526C)
            TimeSlot.GUNDUZ -> p(0xFF76889E, 0xFF9AA9BA, 0xFFCDD4DC, 0xFFE2E6EB, 0xFF6E7C8F)
            TimeSlot.AKSAM -> p(0xFF43425F, 0xFF7A5F73, 0xFFCC9276, 0xFFC99D93, 0xFF4C4059)
            TimeSlot.GECE -> p(0xFF0D121F, 0xFF1A2233, 0xFF2D3649, 0xFF3B4458, 0xFF151B28)
        }
        else -> when (scene.slot) {
            TimeSlot.SEHER -> p(0xFF1D2B5A, 0xFF6A6A9F, 0xFFF4B692, 0xFFF6C8BA, 0xFF756294)
            TimeSlot.GUNDUZ -> p(0xFF1C63BA, 0xFF4F9BE0, 0xFFC3E1F6, 0xFFFFFFFF, 0xFFB4C6D9)
            TimeSlot.AKSAM -> p(0xFF262D68, 0xFF99527A, 0xFFFFAC5A, 0xFFFFC096, 0xFF8A486B)
            TimeSlot.GECE -> p(0xFF040A1D, 0xFF0B1939, 0xFF223459, 0xFF3A4A70, 0xFF101930)
        }
    }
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
        scene.sky == Sky.YAGMUR -> weather(0.6f, 0.66f, 0.72f, 0.81f)
        scene.sky == Sky.KAR -> weather(0.45f, 0.95f, 0.99f, 1.07f, if (night) 8f else 24f)
        scene.sky == Sky.SIS -> weather(0.55f, 0.77f, 0.79f, 0.83f, if (night) 16f else 42f)
        scene.sky == Sky.BULUTLU -> weather(0.72f, 0.84f, 0.87f, 0.92f)
        scene.cloud > 0.4f -> weather(0.95f, 0.96f, 0.96f, 0.98f)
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

/** Soft noise that repeats seamlessly: the stuff clouds are cut from (its alpha channel). */
private object CloudTexture {
    const val WIDTH = 512
    const val HEIGHT = 256

    val bitmap: Bitmap by lazy {
        val random = Random(1453)
        val values = FloatArray(WIDTH * HEIGHT)
        var amplitude = 0.55f
        var cellsX = 4
        var cellsY = 4
        repeat(5) {
            val lattice = FloatArray(cellsX * cellsY) { random.nextFloat() }
            for (y in 0 until HEIGHT) {
                val gy = y * cellsY.toFloat() / HEIGHT
                val y0 = gy.toInt()
                val ty = (gy - y0).let { t -> t * t * (3 - 2 * t) }
                val row0 = (y0 % cellsY) * cellsX
                val row1 = ((y0 + 1) % cellsY) * cellsX
                for (x in 0 until WIDTH) {
                    val gx = x * cellsX.toFloat() / WIDTH
                    val x0 = gx.toInt()
                    val tx = (gx - x0).let { t -> t * t * (3 - 2 * t) }
                    val a = x0 % cellsX
                    val b = (x0 + 1) % cellsX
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
        val pixels = IntArray(values.size) { i ->
            (((values[i] - low) / (high - low) * 255).toInt() shl 24) or 0x00FFFFFF
        }
        Bitmap.createBitmap(pixels, WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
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
    }

    private class Particle(val x: Float, val y: Float, val speed: Float, val size: Float, val phase: Float)

    private val random = Random(7)
    private fun particles(count: Int) = List(count) {
        Particle(random.nextFloat(), random.nextFloat(), 0.7f + random.nextFloat() * 0.6f, random.nextFloat(), random.nextFloat() * 6.28f)
    }

    private val wet = scene.sky == Sky.YAGMUR
    private val snowy = scene.sky == Sky.KAR
    private val night = scene.slot == TimeSlot.GECE
    private val rainDrops = particles(if (effects && wet) (150 + 280 * scene.intensity).roundToInt() else 0)
    private val flakes = particles(if (effects && snowy) (150 + 260 * scene.intensity).roundToInt() else 0)
    private val ripples = particles(if (effects && wet) 46 else 0)
    private val stars = particles(if (night && scene.cloud < 0.7f) 170 else 0)

    private val colors = palette(scene)
    private val fx = Paint(Paint.ANTI_ALIAS_FLAG)
    private val filtered = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    /** True when rain or snow is falling, so an animated wallpaper should draw smoothly. */
    val falling: Boolean = effects && (wet || snowy || scene.storm)

    /** True when anything at all moves slowly: clouds, stars, fog, shimmer. */
    val animated: Boolean = effects && (falling || scene.cloud > 0f || stars.isNotEmpty() || scene.sky == Sky.SIS || night)

    private class Prepared(
        val image: BackdropImage,
        val width: Int,
        val height: Int,
        val coverWidth: Float,
        val coverHeight: Float,
        /** The building and ground, lit, with a hole where the sky is. */
        val land: Bitmap,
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
            canvas.save()
            canvas.translate(left, top)
            sky(canvas, backdrop, ready.coverWidth, ready.coverHeight, time)
            canvas.drawBitmap(ready.land, 0f, 0f, filtered)
            water(canvas, backdrop, ready.coverWidth, ready.coverHeight, time)
            canvas.restore()
        }
        drawWeather(canvas, width, height, time)
        if (readable) readable(canvas, width, height)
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
        night -> if (scene.sky == Sky.SIS) 0.8f else 1f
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

    // ---------------------------------------------------------------- every frame

    private var skyPaint: Pair<Float, Paint>? = null
    private val cloudPaints = Array(2) { Paint(Paint.FILTER_BITMAP_FLAG) }
    private val cloudShaders by lazy {
        Array(2) { BitmapShader(CloudTexture.bitmap, Shader.TileMode.REPEAT, Shader.TileMode.MIRROR) }
    }
    private val matrix = Matrix()
    private var fadePaint: Pair<Float, Paint>? = null

    private fun fade(horizon: Float): Paint = fadePaint?.takeIf { it.first == horizon }?.second ?: Paint().apply {
        shader = LinearGradient(0f, horizon * 0.6f, 0f, horizon * CLOUDS_END, Color.BLACK, Color.TRANSPARENT, Shader.TileMode.CLAMP)
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    }.also { fadePaint = horizon to it }

    private fun sky(canvas: Canvas, backdrop: Backdrop, w: Float, h: Float, time: Float) {
        val horizon = backdrop.horizon * h
        val gradient = skyPaint?.takeIf { it.first == horizon }?.second ?: Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, horizon,
                intArrayOf(colors.top, colors.middle, colors.low), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP,
            )
        }.also { skyPaint = horizon to it }
        // Down to the bottom: gaps between leaves and columns may sit below the horizon.
        canvas.drawRect(0f, 0f, w, h, gradient)

        if (stars.isNotEmpty()) stars(canvas, w, horizon, time)
        sunOrMoon(canvas, backdrop, w, h)
        if (scene.cloud > 0f) {
            val layers = canvas.saveLayer(0f, 0f, w, horizon * CLOUDS_END, null)
            clouds(canvas, 0, w, horizon, time, speed = 0.0045f, stretch = 2.1f, raise = 0.0f)
            clouds(canvas, 1, w, horizon, time, speed = 0.0095f, stretch = 1.25f, raise = 0.12f)
            // Fade out towards the land, so that no edge shows where the clouds stop.
            canvas.drawRect(0f, horizon * 0.6f, w, horizon * CLOUDS_END, fade(horizon))
            canvas.restoreToCount(layers)
        }
        if (scene.storm && effects) bolt(canvas, w, horizon, time)
    }

    /** One layer of clouds; the second is smaller, lighter and faster, which gives depth. */
    private fun clouds(canvas: Canvas, layer: Int, w: Float, horizon: Float, time: Float, speed: Float, stretch: Float, raise: Float) {
        val shader = cloudShaders[layer]
        val scaleX = w * stretch / CloudTexture.WIDTH
        val scaleY = horizon * (if (layer == 0) 1.0f else 0.62f) / CloudTexture.HEIGHT
        matrix.setScale(scaleX, scaleY)
        val drift = (time * speed * w + layer * 217f) % (CloudTexture.WIDTH * scaleX)
        matrix.postTranslate(drift, -raise * horizon)
        shader.setLocalMatrix(matrix)

        // How much of the noise becomes cloud: more cover, lower threshold.
        val threshold = (0.68f - 0.50f * scene.cloud + layer * 0.06f) * 255f
        val gain = if (scene.cloud > 0.8f) 2.6f else 3.4f
        val color = if (layer == 0) colors.cloudShade else colors.cloud
        val opacity = when {
            scene.sky == Sky.SIS -> 0.5f
            night && scene.cloud < 0.7f -> 0.6f
            else -> if (layer == 0) 0.92f else 0.78f
        }
        val paint = cloudPaints[layer]
        paint.shader = shader
        paint.colorFilter = ColorMatrixColorFilter(
            floatArrayOf(
                0f, 0f, 0f, 0f, Color.red(color).toFloat(),
                0f, 0f, 0f, 0f, Color.green(color).toFloat(),
                0f, 0f, 0f, 0f, Color.blue(color).toFloat(),
                0f, 0f, 0f, gain * opacity, -threshold * gain * opacity,
            ),
        )
        canvas.drawRect(0f, 0f, w, horizon * CLOUDS_END, paint)
    }

    private fun stars(canvas: Canvas, w: Float, horizon: Float, time: Float) {
        val unit = w / 1080f
        fx.shader = null
        fx.style = Paint.Style.FILL
        val visible = 1f - scene.cloud
        for (p in stars) {
            val twinkle = if (effects) 0.65f + 0.35f * sin(time * (0.7f + p.speed) + p.phase) else 0.85f
            val fade = 1f - p.y * p.y * 0.8f
            fx.color = alpha(Color.rgb(255, 250, 235), twinkle * fade * visible * (0.35f + 0.65f * p.size))
            canvas.drawCircle(p.x * w, p.y * horizon * 0.9f, (0.9f + 2.1f * p.size * p.size) * unit, fx)
        }
    }

    private fun sunOrMoon(canvas: Canvas, backdrop: Backdrop, w: Float, h: Float) {
        val clearness = when (scene.sky) {
            Sky.ACIK -> 1f - scene.cloud * 0.5f
            Sky.BULUTLU -> 0.22f
            Sky.SIS -> 0.3f
            else -> 0f
        }
        if (clearness <= 0f) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        when (scene.slot) {
            TimeSlot.GECE -> {
                val x = backdrop.moonX * w
                val y = backdrop.moonY * h
                val r = w * 0.036f
                glow(canvas, paint, x, y, r * 6f, r * 6f, Color.rgb(170, 195, 255), 0.30f * clearness)
                paint.shader = null
                paint.color = alpha(Color.rgb(252, 247, 224), clearness)
                val crescent = Path().apply { addCircle(x, y, r, Path.Direction.CW) }
                crescent.op(Path().apply { addCircle(x - r * 0.55f, y - r * 0.25f, r * 0.92f, Path.Direction.CW) }, Path.Op.DIFFERENCE)
                canvas.drawPath(crescent, paint)
            }
            TimeSlot.GUNDUZ -> {
                val x = backdrop.sunX * w
                val y = backdrop.sunY * h
                glow(canvas, paint, x, y, w * 0.34f, w * 0.34f, Color.rgb(255, 246, 214), 0.75f * clearness)
                glow(canvas, paint, x, y, w * 0.06f, w * 0.06f, Color.WHITE, clearness)
            }
            else -> {
                // A low sun just above the land: left in the morning, right in the evening.
                val x = w * if (scene.slot == TimeSlot.SEHER) 0.12f else 0.88f
                val y = backdrop.horizon * h * 0.86f
                val warm = if (scene.slot == TimeSlot.SEHER) Color.rgb(255, 205, 170) else Color.rgb(255, 170, 80)
                glow(canvas, paint, x, y, w * 0.75f, w * 0.42f, warm, 0.80f * clearness)
                glow(canvas, paint, x, y, w * 0.09f, w * 0.09f, Color.rgb(255, 236, 200), 0.95f * clearness)
            }
        }
    }

    /** Shimmer on the water, and rings where rain drops land. */
    private fun water(canvas: Canvas, backdrop: Backdrop, w: Float, h: Float, time: Float) {
        if (!effects) return
        val path = waterPath(backdrop, w, h) ?: return
        val top = backdrop.water.minOf { it.second } * h
        canvas.save()
        canvas.clipPath(path)
        fx.shader = null
        if (night) {
            fx.style = Paint.Style.STROKE
            fx.strokeCap = Paint.Cap.ROUND
            fx.strokeWidth = w / 520f
            val sources = backdrop.floods.filter { it.y * h < top }
            sources.forEachIndexed { s, light ->
                for (i in 0 until 14) {
                    val y = top + (h - top) * (i + 0.5f) / 15f
                    val sway = sin(time * 1.3f + i * 2.1f + s) * w * 0.012f
                    val half = w * light.w * (0.25f + 0.2f * sin(time * 0.9f + i * 1.7f + s * 3f))
                    fx.color = alpha(Color.rgb(255, 196, 110), 0.20f * (1f - i / 16f) * (0.5f + 0.5f * sin(time * 2f + i + s * 2)))
                    canvas.drawLine(light.x * w + sway - half, y, light.x * w + sway + half, y, fx)
                }
            }
        }
        if (ripples.isNotEmpty()) {
            fx.style = Paint.Style.STROKE
            fx.strokeWidth = w / 700f
            for (p in ripples) {
                val life = (time * (0.7f + 0.5f * p.speed) + p.phase) % 1f
                val y = top + (h - top) * p.y
                val radius = w * (0.006f + 0.03f * life) * (0.5f + p.y)
                fx.color = alpha(Color.rgb(215, 232, 250), 0.45f * (1f - life))
                canvas.drawOval(p.x * w - radius, y - radius * 0.28f, p.x * w + radius, y + radius * 0.28f, fx)
            }
        }
        fx.style = Paint.Style.FILL
        canvas.restore()
    }

    /** Seconds since the last lightning flash began, or null between flashes. */
    private fun flash(time: Float): Float? {
        val cycle = time % 7f
        return if (cycle < 0.09f || cycle in 0.17f..0.24f) cycle else null
    }

    /** The bolt is drawn with the sky, so it strikes behind the building. */
    private fun bolt(canvas: Canvas, w: Float, horizon: Float, time: Float) {
        if (flash(time) == null) return
        fx.shader = null
        fx.style = Paint.Style.FILL
        fx.color = Color.argb(90, 205, 218, 255)
        canvas.drawRect(0f, 0f, w, horizon * 1.4f, fx)
        val seed = Random(floor(time / 7f).toInt() + 11)
        var x = w * (0.15f + 0.7f * seed.nextFloat())
        var y = 0f
        val path = Path().apply { moveTo(x, y) }
        while (y < horizon * 0.85f) {
            x += (seed.nextFloat() - 0.5f) * w * 0.11f
            y += horizon * (0.05f + 0.07f * seed.nextFloat())
            path.lineTo(x, y)
        }
        fx.style = Paint.Style.STROKE
        fx.strokeWidth = w / 130f
        fx.color = Color.argb(80, 190, 205, 255)
        canvas.drawPath(path, fx)
        fx.strokeWidth = w / 420f
        fx.color = Color.rgb(245, 248, 255)
        canvas.drawPath(path, fx)
        fx.style = Paint.Style.FILL
    }

    /** Only what is in the air: rain, snow, fog and the light of a flash. */
    fun drawWeather(canvas: Canvas, width: Int, height: Int, time: Float) {
        if (scene.sky == Sky.SIS) fog(canvas, width, height, time)
        if (!effects) return
        if (wet) rain(canvas, width, height, time)
        if (snowy) snow(canvas, width, height, time)
        if (scene.storm && flash(time) != null) {
            fx.shader = null
            fx.style = Paint.Style.FILL
            fx.color = Color.argb(55, 215, 228, 255)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fx)
        }
    }

    private fun rain(canvas: Canvas, width: Int, height: Int, time: Float) {
        val unit = width / 1080f
        // A grey veil in the distance.
        fx.style = Paint.Style.FILL
        fx.shader = LinearGradient(
            0f, 0f, 0f, height.toFloat(),
            intArrayOf(Color.TRANSPARENT, alpha(colors.low, 0.18f * scene.intensity + 0.06f), Color.TRANSPARENT),
            floatArrayOf(0.2f, 0.62f, 0.95f), Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fx)
        fx.shader = null
        fx.style = Paint.Style.STROKE
        fx.strokeCap = Paint.Cap.ROUND
        for (p in rainDrops) {
            val speed = height * 1.15f * p.speed
            val y = (p.y * height + time * speed) % (height * 1.1f) - height * 0.05f
            val x = ((p.x * width * 1.2f - y * 0.12f) % width + width) % width
            val length = (22f + 52f * p.size) * unit
            fx.strokeWidth = (1.1f + 1.9f * p.size) * unit
            fx.color = Color.argb((50 + 105 * p.size).roundToInt(), 208, 224, 246)
            canvas.drawLine(x, y, x - length * 0.12f, y + length, fx)
        }
        fx.style = Paint.Style.FILL
    }

    private fun snow(canvas: Canvas, width: Int, height: Int, time: Float) {
        val unit = width / 1080f
        fx.shader = null
        fx.style = Paint.Style.FILL
        for (p in flakes) {
            // Big flakes are near: they fall faster and look softer.
            val speed = height * (0.04f + 0.07f * p.size) * p.speed
            val y = (p.y * height + time * speed) % (height * 1.05f) - height * 0.025f
            val x = p.x * width + sin(time * 0.8f + p.phase) * (14f + 30f * p.size) * unit
            val radius = (1.8f + 8f * p.size * p.size * p.size) * unit
            if (p.size > 0.8f) {
                fx.color = Color.argb(60, 255, 255, 255)
                canvas.drawCircle(x, y, radius * 1.8f, fx)
            }
            fx.color = Color.argb((130 + 110 * p.size).roundToInt(), 255, 255, 255)
            canvas.drawCircle(x, y, radius, fx)
        }
    }

    private fun fog(canvas: Canvas, width: Int, height: Int, time: Float) {
        val w = width.toFloat()
        val h = height.toFloat()
        val mist = if (night) Color.rgb(96, 108, 124) else Color.rgb(218, 224, 231)
        fx.style = Paint.Style.FILL
        fx.shader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(alpha(mist, 0.10f), alpha(mist, 0.27f), alpha(mist, 0.42f), alpha(mist, 0.16f)),
            floatArrayOf(0f, 0.42f, 0.72f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, w, h, fx)
        for (i in 0 until 4) {
            val cy = h * (0.40f + 0.16f * i)
            val cx = w * (0.5f + 0.45f * sin(time * (0.05f + 0.013f * i) + i * 1.7f))
            val radius = w * (0.75f + 0.1f * i)
            fx.shader = RadialGradient(cx, cy, radius, alpha(mist, 0.25f), alpha(mist, 0f), Shader.TileMode.CLAMP)
            canvas.save()
            canvas.scale(1f, 0.38f, cx, cy)
            canvas.drawCircle(cx, cy, radius, fx)
            canvas.restore()
        }
        fx.shader = null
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
