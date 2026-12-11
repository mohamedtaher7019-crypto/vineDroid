package com.vinedroid.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val VineBg = Color(0xFF0C1117)
val VineSurface = Color(0xFF161B22)
val VineSurfaceVariant = Color(0xFF21262D)
val VinePrimary = Color(0xFF2F9E68)
val VineSecondary = Color(0xFF58A6FF)
val VineText = Color(0xFFE6EDF3)
val VineMuted = Color(0xFF8B949E)
val VineWarn = Color(0xFFD29922)
val VineError = Color(0xFFF85149)

private val VineDarkScheme = darkColorScheme(
    primary = VinePrimary,
    onPrimary = Color.White,
    secondary = VineSecondary,
    onSecondary = Color.White,
    background = VineBg,
    onBackground = VineText,
    surface = VineSurface,
    onSurface = VineText,
    surfaceVariant = VineSurfaceVariant,
    onSurfaceVariant = VineMuted,
    error = VineError,
    onError = Color.White
)

@Composable
fun VineDroidTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = VineDarkScheme,
        content = content
    )
}
