package com.namazim.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp

val Gold = Color(0xFFE0BE6A)
val Emerald = Color(0xFF0F5C46)

private val Light = lightColorScheme(
    primary = Emerald,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEBDD),
    onPrimaryContainer = Color(0xFF042C20),
    secondary = Color(0xFF8A6B1E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF7E8BF),
    onSecondaryContainer = Color(0xFF2B2000),
    tertiary = Color(0xFF2F6485),
    background = Color(0xFFF6F4EE),
    onBackground = Color(0xFF191C1A),
    surface = Color(0xFFF6F4EE),
    onSurface = Color(0xFF191C1A),
    surfaceVariant = Color(0xFFE4E5DC),
    onSurfaceVariant = Color(0xFF444A45),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFEFEDE5),
    surfaceContainerHigh = Color(0xFFEAE8DF),
    surfaceContainerHighest = Color(0xFFFFFFFF),
    outline = Color(0xFF75796F),
    outlineVariant = Color(0xFFD3D5CB),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF7FD6B5),
    onPrimary = Color(0xFF00382A),
    primaryContainer = Color(0xFF11513F),
    onPrimaryContainer = Color(0xFFD3F4E6),
    secondary = Gold,
    onSecondary = Color(0xFF3A2C00),
    secondaryContainer = Color(0xFF4C3D12),
    onSecondaryContainer = Color(0xFFFBE8B4),
    tertiary = Color(0xFF9CCBEA),
    background = Color(0xFF0C1512),
    onBackground = Color(0xFFE1E6E2),
    surface = Color(0xFF0C1512),
    onSurface = Color(0xFFE1E6E2),
    surfaceVariant = Color(0xFF26352F),
    onSurfaceVariant = Color(0xFFBCC9C2),
    surfaceContainerLowest = Color(0xFF08100D),
    surfaceContainerLow = Color(0xFF14201C),
    surfaceContainer = Color(0xFF17241F),
    surfaceContainerHigh = Color(0xFF1C2A25),
    surfaceContainerHighest = Color(0xFF17251F),
    outline = Color(0xFF86948C),
    outlineVariant = Color(0xFF2F3F38),
)

private fun TextStyle.sized(size: Int, line: Int) = copy(fontSize = size.sp, lineHeight = line.sp)

/** Material's type scale, a size or two up: most people using the app are not young. */
private val Type = Typography().run {
    copy(
        headlineSmall = headlineSmall.sized(26, 34),
        titleLarge = titleLarge.sized(24, 30),
        titleMedium = titleMedium.sized(19, 26),
        titleSmall = titleSmall.sized(16, 22),
        bodyLarge = bodyLarge.sized(18, 26),
        bodyMedium = bodyMedium.sized(16, 23),
        bodySmall = bodySmall.sized(14, 19),
        labelLarge = labelLarge.sized(16, 22),
        labelMedium = labelMedium.sized(14, 18),
        labelSmall = labelSmall.sized(12, 16),
    )
}

@Composable
fun NamazimTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, typography = Type, content = content)
}
