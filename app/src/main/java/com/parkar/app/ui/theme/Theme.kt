package com.parkar.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// High-contrast palette: deep blue + amber, readable outdoors in sunlight.
private val Blue = Color(0xFF0B3D91)
private val BlueLight = Color(0xFFB8CCFF)
private val Amber = Color(0xFFFFB300)
private val Ink = Color(0xFF0A0A0A)

/** Colours used for status (GPS accuracy, arrival, timer). Same in light and dark. */
val SuccessGreen = Color(0xFF1B8A2E)
val WarningAmber = Color(0xFFB26A00)
val DangerRed = Color(0xFFC62828)

private val LightColors = lightColorScheme(
    primary = Blue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE4FF),
    onPrimaryContainer = Ink,
    secondary = Amber,
    onSecondary = Ink,
    background = Color.White,
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    surfaceVariant = Color(0xFFEDEFF4),
    onSurfaceVariant = Color(0xFF2B2F38),
    error = DangerRed,
    onError = Color.White,
)

private val DarkColors = darkColorScheme(
    primary = BlueLight,
    onPrimary = Ink,
    primaryContainer = Color(0xFF1C2F5E),
    onPrimaryContainer = Color.White,
    secondary = Amber,
    onSecondary = Ink,
    background = Color(0xFF000000),
    onBackground = Color.White,
    surface = Color(0xFF121212),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF23262D),
    onSurfaceVariant = Color(0xFFE3E6EE),
    error = Color(0xFFFF6E6E),
    onError = Ink,
)

/** No dynamic (wallpaper) colours on purpose: we want guaranteed contrast. */
@Composable
fun ParkArTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content,
    )
}
