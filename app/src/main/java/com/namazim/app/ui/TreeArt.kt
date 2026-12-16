package com.namazim.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.min

// The tree a day's prayers grow. [growth] runs from 0 (a seed) to 5 (a tree in fruit), one step
// for each prayer; values in between are drawn too, so it can be seen growing.

private val SOIL = Color(0xFF7A5434)
private val SOIL_DARK = Color(0xFF5D3F27)
private val GRASS = Color(0xFF6FA04B)
private val SPROUT = Color(0xFF5E9E3F)
private val BARK = Color(0xFF7B5232)
private val LEAF_DARK = Color(0xFF2F6B3A)
private val LEAF = Color(0xFF43884A)
private val LEAF_LIGHT = Color(0xFF67A957)
private val FRUIT = Color(0xFFD0453B)
private val FRUIT_SHINE = Color(0xFFF6A08A)
private val SEED = Color(0xFFD9A75F)

/** A value read off six keyframes, one for each whole step of growth. */
private fun at(growth: Float, vararg steps: Float): Float {
    val g = growth.coerceIn(0f, 5f)
    val i = min(g.toInt(), 4)
    return steps[i] + (steps[i + 1] - steps[i]) * (g - i)
}

/** The tree with, if [sky], the sky behind it. It grows gently when [growth] changes. */
@Composable
fun Tree(growth: Int, description: String, modifier: Modifier = Modifier, sky: Boolean = false, animate: Boolean = false) {
    val shown by animateFloatAsState(growth.toFloat(), tween(if (animate) 1100 else 0), label = "growth")
    val night = isSystemInDarkTheme()
    Canvas(modifier.semantics { contentDescription = description }) {
        if (sky) sky(night)
        tree(if (animate) shown else growth.toFloat(), details = sky)
    }
}

private fun DrawScope.sky(night: Boolean) {
    val colors = if (night) listOf(Color(0xFF10233A), Color(0xFF1F4049)) else listOf(Color(0xFFBFE3F5), Color(0xFFFBF1D5))
    drawRect(Brush.verticalGradient(colors))
    val w = size.width
    val h = size.height
    if (night) {
        listOf(0.12f to 0.16f, 0.27f to 0.30f, 0.66f to 0.10f, 0.74f to 0.34f, 0.90f to 0.44f, 0.08f to 0.46f)
            .forEach { (x, y) -> drawCircle(Color(0xCCFFFFFF), h * 0.007f, Offset(w * x, h * y)) }
        drawCircle(Color(0xFFF3EBC9), h * 0.07f, Offset(w * 0.85f, h * 0.18f))
        drawCircle(Color(0xFF142B40), h * 0.064f, Offset(w * 0.85f - h * 0.035f, h * 0.162f))
    } else {
        drawCircle(Color(0x66FFD66B), h * 0.13f, Offset(w * 0.84f, h * 0.19f))
        drawCircle(Color(0xFFFFCE52), h * 0.075f, Offset(w * 0.84f, h * 0.19f))
        cloud(Offset(w * 0.17f, h * 0.20f), h * 0.055f)
        cloud(Offset(w * 0.68f, h * 0.38f), h * 0.040f)
    }
    // Far hills.
    val hills = Path().apply {
        moveTo(0f, h * 0.78f)
        quadraticTo(w * 0.22f, h * 0.66f, w * 0.48f, h * 0.77f)
        quadraticTo(w * 0.76f, h * 0.62f, w, h * 0.75f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(hills, if (night) Color(0xFF1D4A3A) else Color(0xFFA9CF8E))
    drawRect(if (night) Color(0xFF173C2C) else Color(0xFF8DBA6B), Offset(0f, h * 0.84f), Size(w, h * 0.16f))
}

private fun DrawScope.cloud(at: Offset, r: Float) {
    val white = Color(0xE6FFFFFF)
    drawCircle(white, r, at)
    drawCircle(white, r * 0.72f, at + Offset(-r * 1.1f, r * 0.28f))
    drawCircle(white, r * 0.8f, at + Offset(r * 1.15f, r * 0.22f))
}

/** Draws into the largest square that fits, standing on its bottom edge. */
private fun DrawScope.tree(g: Float, details: Boolean) {
    val s = min(size.width, size.height)
    val cx = size.width / 2
    val top = size.height - s
    fun y(f: Float) = top + s * f
    val ground = y(0.84f)

    // The mound the tree stands on.
    drawOval(SOIL_DARK, Offset(cx - s * 0.33f, ground - s * 0.045f), Size(s * 0.66f, s * 0.15f))
    drawOval(SOIL, Offset(cx - s * 0.29f, ground - s * 0.05f), Size(s * 0.58f, s * 0.11f))
    if (details) {
        for (i in -4..4) {
            val x = cx + i * s * 0.07f
            drawLine(GRASS, Offset(x, ground + s * 0.085f), Offset(x + i * s * 0.004f, ground + s * 0.05f), s * 0.01f, StrokeCap.Round)
        }
    }

    // The seed, until the sprout has come well out of it.
    if (g < 1f) {
        val fade = 1f - g
        rotate(-28f, Offset(cx, ground - s * 0.035f)) {
            drawOval(SEED, Offset(cx - s * 0.075f, ground - s * 0.085f), Size(s * 0.15f, s * 0.1f), alpha = fade)
            drawLine(SOIL_DARK, Offset(cx - s * 0.05f, ground - s * 0.035f), Offset(cx + s * 0.05f, ground - s * 0.035f), s * 0.008f, alpha = fade)
        }
    }
    if (g <= 0f) return

    val height = s * at(g, 0f, 0.15f, 0.27f, 0.36f, 0.41f, 0.43f)
    val width = s * at(g, 0f, 0.022f, 0.032f, 0.052f, 0.07f, 0.078f)
    val stemTop = ground - s * 0.03f - height
    val base = ground - s * 0.015f
    val bark = lerp(SPROUT, BARK, (g - 1.4f).coerceIn(0f, 1f))

    // The trunk narrows as it rises.
    val trunk = Path().apply {
        moveTo(cx - width * 0.75f, base)
        quadraticTo(cx - width * 0.35f, base - height * 0.3f, cx - width * 0.3f, stemTop)
        lineTo(cx + width * 0.3f, stemTop)
        quadraticTo(cx + width * 0.35f, base - height * 0.3f, cx + width * 0.75f, base)
        close()
    }
    drawPath(trunk, bark)

    // Young leaves on the stem, gone once the crown takes over.
    val leaf = s * at(g, 0f, 0.13f, 0.12f, 0.02f, 0f, 0f)
    if (leaf > s * 0.015f) {
        leaf(Offset(cx, stemTop + s * 0.008f), -35f, leaf)
        leaf(Offset(cx, stemTop + s * 0.008f), -145f, leaf)
        if (g > 1.3f) {
            val low = leaf * (g - 1.3f).coerceAtMost(1f) * 0.85f
            leaf(Offset(cx, base - height * 0.45f), -15f, low)
            leaf(Offset(cx, base - height * 0.45f), -165f, low)
        }
    }

    val r = s * at(g, 0f, 0f, 0.075f, 0.185f, 0.255f, 0.28f)
    if (r <= 0f) return
    val crown = Offset(cx, stemTop - r * 0.3f)

    if (g > 2.3f) {
        val reach = r * 0.6f
        drawLine(bark, Offset(cx, stemTop + height * 0.22f), Offset(cx - reach, crown.y + r * 0.2f), width * 0.34f, StrokeCap.Round)
        drawLine(bark, Offset(cx, stemTop + height * 0.14f), Offset(cx + reach, crown.y + r * 0.1f), width * 0.34f, StrokeCap.Round)
    }

    // A tree in fruit stands in a warm light.
    val glow = (g - 4f).coerceIn(0f, 1f)
    if (glow > 0f && details) {
        drawCircle(
            Brush.radialGradient(listOf(Color(0x99FFE08A), Color.Transparent), crown, r * 1.75f),
            r * 1.75f,
            crown,
            alpha = glow,
        )
    }

    fun clump(color: Color, x: Float, y: Float, part: Float) = drawCircle(color, r * part, crown + Offset(r * x, r * y))
    clump(LEAF_DARK, -0.64f, 0.16f, 0.60f)
    clump(LEAF_DARK, 0.66f, 0.14f, 0.62f)
    clump(LEAF_DARK, 0f, 0.28f, 0.66f)
    clump(LEAF, -0.36f, -0.32f, 0.66f)
    clump(LEAF, 0.40f, -0.30f, 0.64f)
    clump(LEAF, -0.55f, 0.06f, 0.50f)
    clump(LEAF, 0.55f, 0.06f, 0.50f)
    clump(LEAF, 0f, -0.02f, 0.72f)
    clump(LEAF_LIGHT, -0.20f, -0.52f, 0.38f)
    clump(LEAF_LIGHT, 0.34f, -0.36f, 0.26f)
    clump(LEAF_LIGHT, -0.58f, -0.14f, 0.24f)

    if (glow > 0f) {
        listOf(-0.62f to 0.14f, -0.24f to -0.34f, 0.30f to -0.50f, 0.64f to -0.02f, 0.14f to 0.16f, -0.28f to 0.44f, 0.46f to 0.40f)
            .forEach { (x, y) ->
                val at = crown + Offset(r * x, r * y)
                drawCircle(FRUIT, r * 0.115f * glow, at)
                drawCircle(FRUIT_SHINE, r * 0.038f * glow, at + Offset(-r * 0.035f, -r * 0.035f))
            }
    }

    // An outline keeps the crown apart from the hills behind it.
    if (details) drawCircle(Color(0x14000000), r * 0.72f, crown + Offset(0f, -r * 0.02f), style = Stroke(r * 0.015f))
}

/** One leaf pointing [angle] degrees from the stem point [from]. */
private fun DrawScope.leaf(from: Offset, angle: Float, length: Float) {
    rotate(angle, from) {
        val path = Path().apply {
            moveTo(from.x, from.y)
            quadraticTo(from.x + length * 0.5f, from.y - length * 0.42f, from.x + length, from.y)
            quadraticTo(from.x + length * 0.5f, from.y + length * 0.42f, from.x, from.y)
            close()
        }
        drawPath(path, LEAF_LIGHT)
        drawLine(LEAF_DARK, from, Offset(from.x + length * 0.8f, from.y), length * 0.05f, StrokeCap.Round)
    }
}
