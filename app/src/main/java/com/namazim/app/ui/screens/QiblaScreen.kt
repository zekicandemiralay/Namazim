package com.namazim.app.ui.screens

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.namazim.app.app
import com.namazim.app.core.Qibla
import com.namazim.app.ui.Gold
import com.namazim.app.ui.ScrollPage
import kotlin.math.abs
import kotlin.math.roundToInt

/** Where the top of the screen points, in degrees from magnetic north; null until a sensor answers. */
private class Compass(val heading: Float, val accuracy: Int)

@Composable
private fun rememberCompass(): Pair<Boolean, Compass?> {
    val context = LocalContext.current
    val view = LocalView.current
    val manager = remember { context.getSystemService(Context.SENSOR_SERVICE) as SensorManager }
    val rotation = remember { manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) }
    val gravity = remember { manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) }
    val magnetic = remember { manager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) }
    var compass by remember { mutableStateOf<Compass?>(null) }
    var accuracy by remember { mutableIntStateOf(SensorManager.SENSOR_STATUS_ACCURACY_HIGH) }
    val available = magnetic != null && (rotation != null || gravity != null)

    DisposableEffect(Unit) {
        val matrix = FloatArray(9)
        val turned = FloatArray(9)
        val orientation = FloatArray(3)
        var lastGravity: FloatArray? = null
        var lastMagnetic: FloatArray? = null
        var smoothX = 0f
        var smoothY = 0f

        fun publish() {
            // Correct for the way the screen itself is turned.
            val (x, y) = when (view.display?.rotation) {
                Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
            }
            SensorManager.remapCoordinateSystem(matrix, x, y, turned)
            SensorManager.getOrientation(turned, orientation)
            // Smooth on the circle, so 359° and 1° average to 0° and not 180°.
            val angle = orientation[0]
            smoothX += 0.15f * (kotlin.math.cos(angle) - smoothX)
            smoothY += 0.15f * (kotlin.math.sin(angle) - smoothY)
            val degrees = Math.toDegrees(kotlin.math.atan2(smoothY, smoothX).toDouble()).toFloat()
            compass = Compass((degrees + 360f) % 360f, accuracy)
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(matrix, event.values)
                        publish()
                    }
                    Sensor.TYPE_ACCELEROMETER -> lastGravity = event.values.clone()
                    Sensor.TYPE_MAGNETIC_FIELD -> {
                        lastMagnetic = event.values.clone()
                        accuracy = event.accuracy
                    }
                }
                if (rotation == null) {
                    val g = lastGravity
                    val m = lastMagnetic
                    if (g != null && m != null && SensorManager.getRotationMatrix(matrix, null, g, m)) publish()
                }
            }

            override fun onAccuracyChanged(sensor: Sensor, value: Int) {
                if (sensor.type == Sensor.TYPE_MAGNETIC_FIELD) accuracy = value
            }
        }

        val rate = SensorManager.SENSOR_DELAY_GAME
        if (available) {
            // The magnetometer is listened to in any case: it says how trustworthy north is.
            manager.registerListener(listener, magnetic, rate)
            if (rotation != null) manager.registerListener(listener, rotation, rate)
            else manager.registerListener(listener, gravity, rate)
        }
        onDispose { manager.unregisterListener(listener) }
    }
    return available to compass
}

@Composable
fun QiblaScreen(onBack: () -> Unit) {
    val settings by LocalContext.current.app.settings.flow.collectAsStateWithLifecycle()
    val place = settings.place
    val bearing = remember(place) { Qibla.bearing(place.latitude, place.longitude) }
    val distance = remember(place) { Qibla.distanceKm(place.latitude, place.longitude) }
    val declination = remember(place) {
        GeomagneticField(place.latitude.toFloat(), place.longitude.toFloat(), 0f, System.currentTimeMillis()).declination
    }
    val (available, compass) = rememberCompass()
    val heading = compass?.let { (it.heading + declination + 360f) % 360f }
    val off = heading?.let { Qibla.angleDiff(bearing, it.toDouble()) }
    val aligned = off != null && abs(off) <= 3

    val haptics = LocalHapticFeedback.current
    DisposableEffect(aligned) {
        if (aligned) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        onDispose { }
    }

    ScrollPage("Kıble Pusulası", onBack) {
        Text(
            when {
                !available -> "Bu telefonda pusula algılayıcısı yok."
                off == null -> "Pusula hazırlanıyor…"
                aligned -> "Kıbleye döndünüz 🕋"
                off > 0 -> "Sağa dönün: ${off.roundToInt()}°"
                else -> "Sola dönün: ${(-off).roundToInt()}°"
            },
            Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (aligned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )

        val ink = MaterialTheme.colorScheme.onSurface
        val ring = if (aligned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        val face = if (aligned) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow
        val north = MaterialTheme.colorScheme.error
        Canvas(Modifier.fillMaxWidth().padding(24.dp).aspectRatio(1f)) {
            val radius = size.minDimension / 2
            drawCircle(face, radius)
            drawCircle(ring, radius, style = Stroke(6.dp.toPx()))
            // The dial turns with the earth; the mark at the top is where the phone points.
            rotate(-(heading ?: 0f)) {
                for (degree in 0 until 360 step 15) {
                    rotate(degree.toFloat()) {
                        val long = degree % 90 == 0
                        drawLine(
                            if (degree == 0) north else ink.copy(alpha = 0.5f),
                            Offset(center.x, center.y - radius + 8.dp.toPx()),
                            Offset(center.x, center.y - radius + (if (long) 22 else 15).dp.toPx()),
                            strokeWidth = (if (long) 3 else 1).dp.toPx(),
                        )
                    }
                }
                val paint = android.graphics.Paint().apply {
                    isAntiAlias = true
                    textAlign = android.graphics.Paint.Align.CENTER
                    textSize = 18.sp.toPx()
                    isFakeBoldText = true
                }
                listOf("K" to 0, "D" to 90, "G" to 180, "B" to 270).forEach { (letter, degree) ->
                    rotate(degree.toFloat()) {
                        paint.color = (if (degree == 0) north else ink).toArgb()
                        drawContext.canvas.nativeCanvas.drawText(letter, center.x, center.y - radius + 44.dp.toPx(), paint)
                    }
                }
                // The needle to the Kaaba.
                rotate(bearing.toFloat()) {
                    val tip = center.y - radius * 0.62f
                    val needle = Path().apply {
                        moveTo(center.x, tip)
                        lineTo(center.x + 18.dp.toPx(), center.y)
                        lineTo(center.x - 18.dp.toPx(), center.y)
                        close()
                    }
                    drawPath(needle, Gold)
                    paint.textSize = 30.sp.toPx()
                    drawContext.canvas.nativeCanvas.drawText("🕋", center.x, tip - 8.dp.toPx(), paint)
                }
            }
            drawCircle(ink, 6.dp.toPx())
            // Fixed mark: the direction the phone faces.
            val mark = Path().apply {
                moveTo(center.x, center.y - radius + 10.dp.toPx())
                lineTo(center.x + 10.dp.toPx(), center.y - radius - 12.dp.toPx())
                lineTo(center.x - 10.dp.toPx(), center.y - radius - 12.dp.toPx())
                close()
            }
            drawPath(mark, ring)
        }

        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Kıble açısı: kuzeyden ${bearing.roundToInt()}°", style = MaterialTheme.typography.titleMedium)
            Text("${place.name} · Kâbe'ye ${distance.roundToInt()} km", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            if (compass != null && compass.accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW) {
                Text(
                    "Pusula hassasiyeti düşük: telefonu havada birkaç kez 8 çizecek şekilde hareket ettirin.",
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
            }
            Text(
                "Telefonu yere paralel tutun; mıknatıs ve metal eşyalardan uzak durun.",
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
