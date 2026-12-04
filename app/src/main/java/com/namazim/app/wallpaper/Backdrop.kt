package com.namazim.app.wallpaper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONArray
import org.json.JSONObject

/** A warm light at night: a centre and a size, all as fractions of the photo. */
data class Glow(val x: Float, val y: Float, val w: Float, val h: Float, val strength: Float)

/**
 * The picture that stays: one photograph with a mask of its sky. Everything that changes with the
 * hour and the weather is painted onto it by [SceneRenderer].
 */
data class Backdrop(
    val id: String,
    val title: String,
    /** The height to centre on when only part of the photo fits. */
    val focusY: Float,
    /** Where the sky meets the land. */
    val horizon: Float,
    val sunX: Float,
    val sunY: Float,
    val moonX: Float,
    val moonY: Float,
    /** Outline of the water, if the picture has any: x, y pairs. */
    val water: List<Pair<Float, Float>>,
    /** Floodlit parts of the building; [Glow.w] and [Glow.h] are radii here. */
    val floods: List<Glow>,
    /** Windows and lamps; [Glow.w] and [Glow.h] are their width and height. */
    val lamps: List<Glow>,
    val artist: String,
    val license: String,
    val licenseUrl: String,
    val source: String,
) {
    val photoPath: String get() = "scenes/$id.webp"
    val maskPath: String get() = "scenes/${id}_sky.png"

    companion object {
        fun parse(o: JSONObject): Backdrop {
            fun JSONArray.number(i: Int) = getDouble(i).toFloat()
            fun list(key: String): List<JSONArray> = o.optJSONArray(key)?.let { a -> (0 until a.length()).map { a.getJSONArray(it) } }.orEmpty()
            val sun = o.getJSONArray("sun")
            val moon = o.getJSONArray("moon")
            return Backdrop(
                id = o.getString("id"),
                title = o.getString("title"),
                focusY = o.getDouble("focusY").toFloat(),
                horizon = o.getDouble("horizon").toFloat(),
                sunX = sun.number(0),
                sunY = sun.number(1),
                moonX = moon.number(0),
                moonY = moon.number(1),
                water = list("water").map { it.number(0) to it.number(1) },
                floods = list("floods").map { Glow(it.number(0), it.number(1), it.number(2), it.number(3), it.number(4)) },
                lamps = list("lamps").map { Glow(it.number(0), it.number(1), it.number(2), it.number(3), 1f) },
                artist = o.getString("artist"),
                license = o.getString("license"),
                licenseUrl = o.optString("licenseUrl"),
                source = o.getString("source"),
            )
        }
    }
}

/** A backdrop's photo and sky mask in memory. */
class BackdropImage(val backdrop: Backdrop, val photo: Bitmap, val mask: Bitmap)

/** Loads a backdrop no larger than covering [width] × [height] needs. Call off the main thread. */
fun loadBackdrop(context: Context, backdrop: Backdrop, width: Int, height: Int): BackdropImage? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.assets.open(backdrop.photoPath).use { BitmapFactory.decodeStream(it, null, bounds) }
    val cover = maxOf(width.toFloat() / bounds.outWidth, height.toFloat() / bounds.outHeight)
    var sample = 1
    while (cover * sample * 2 <= 1f) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val photo = context.assets.open(backdrop.photoPath).use { BitmapFactory.decodeStream(it, null, options) }!!
    val mask = context.assets.open(backdrop.maskPath).use { BitmapFactory.decodeStream(it, null, options) }!!
    BackdropImage(backdrop, photo, mask)
}.getOrNull()
