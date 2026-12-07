package com.namazim.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.namazim.app.weather.WeatherCodes
import com.namazim.app.weather.WeatherGlyphs

/** The drawn weather icon for a WMO [code]; see [WeatherGlyphs]. [onLight] is for a pale ground. */
@Composable
fun WeatherIcon(code: Int, isDay: Boolean, size: Dp, modifier: Modifier = Modifier, onLight: Boolean = false) {
    val glyph = WeatherGlyphs.of(code, isDay)
    val description = WeatherCodes.title(code)
    Canvas(modifier.size(size).semantics { contentDescription = description }) {
        drawIntoCanvas { WeatherGlyphs.draw(it.nativeCanvas, glyph, 0f, 0f, this.size.minDimension, onLight) }
    }
}
