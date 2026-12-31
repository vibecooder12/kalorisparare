package com.kalorisparare.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF1F6B4A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC9EBD8),
    onPrimaryContainer = Color(0xFF062D1C),
    secondary = Color(0xFF4C6358),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD5E8DC),
    onSecondaryContainer = Color(0xFF0A1F16),
    tertiary = Color(0xFF8A5A00),
    onTertiary = Color.White,
    background = Color(0xFFF7FAF7),
    onBackground = Color(0xFF181D1A),
    surface = Color(0xFFF7FAF7),
    onSurface = Color(0xFF181D1A),
    surfaceVariant = Color(0xFFDDE5DF),
    onSurfaceVariant = Color(0xFF424A45),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF1F5F1),
    surfaceContainer = Color(0xFFEBF0EC),
    surfaceContainerHigh = Color(0xFFE5EBE6),
    surfaceContainerHighest = Color(0xFFDFE6E1),
    outline = Color(0xFF727A75),
    outlineVariant = Color(0xFFC2CAC4),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7FD3A8),
    onPrimary = Color(0xFF003823),
    primaryContainer = Color(0xFF17523A),
    onPrimaryContainer = Color(0xFFC9EBD8),
    secondary = Color(0xFFB4CCBF),
    onSecondary = Color(0xFF20352B),
    secondaryContainer = Color(0xFF364B41),
    onSecondaryContainer = Color(0xFFD5E8DC),
    tertiary = Color(0xFFF5BD5B),
    onTertiary = Color(0xFF462B00),
    background = Color(0xFF101512),
    onBackground = Color(0xFFDFE4E0),
    surface = Color(0xFF101512),
    onSurface = Color(0xFFDFE4E0),
    surfaceVariant = Color(0xFF424A45),
    onSurfaceVariant = Color(0xFFC2CAC4),
    surfaceContainerLowest = Color(0xFF0B0F0D),
    surfaceContainerLow = Color(0xFF181D1A),
    surfaceContainer = Color(0xFF1C211E),
    surfaceContainerHigh = Color(0xFF262C28),
    surfaceContainerHighest = Color(0xFF313733),
    outline = Color(0xFF8C948F),
    outlineVariant = Color(0xFF424A45),
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content,
    )
}
