package com.magaza.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF5B3FE0),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE6E0FF),
    onPrimaryContainer = Color(0xFF2A1A7A),
    background = Color(0xFFF6F4FF),
    onBackground = Color(0xFF1A1823),
    surface = Color(0xFFF6F4FF),
    onSurface = Color(0xFF1A1823),
    surfaceVariant = Color(0xFFFFFFFF),
    onSurfaceVariant = Color(0xFF625E73),
    secondaryContainer = Color(0xFFE6E0FF),
    onSecondaryContainer = Color(0xFF2A1A7A)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFB9A8FF),
    onPrimary = Color(0xFF2A1A7A),
    primaryContainer = Color(0xFF3F2FB0),
    onPrimaryContainer = Color(0xFFE6E0FF),
    background = Color(0xFF0F0F14),
    onBackground = Color(0xFFEDEAF7),
    surface = Color(0xFF0F0F14),
    onSurface = Color(0xFFEDEAF7),
    surfaceVariant = Color(0xFF1C1C26),
    onSurfaceVariant = Color(0xFFB4B0C4),
    secondaryContainer = Color(0xFF3F2FB0),
    onSecondaryContainer = Color(0xFFE6E0FF)
)

@Composable
fun StoreTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content
    )
}
