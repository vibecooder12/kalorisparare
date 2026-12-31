package com.kalorisparare.app.ui

import com.kalorisparare.app.data.AppColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.runtime.remember
import androidx.compose.material3.ColorScheme
import android.app.UiModeManager
import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.kalorisparare.app.data.ThemeChoice

// The backgrounds are also in res/values/colors.xml and res/values-night/colors.xml, for the window that Android
// shows before the app has drawn anything.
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
    // The short messages at the bottom of the screen: dark on the light theme.
    inverseSurface = Color(0xFF2D322F),
    inverseOnSurface = Color(0xFFEEF2EE),
    inversePrimary = Color(0xFF7FD3A8),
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
    inverseSurface = Color(0xFFDFE4E0),
    inverseOnSurface = Color(0xFF2D322F),
    inversePrimary = Color(0xFF1F6B4A),
    surfaceContainerHigh = Color(0xFF262C28),
    surfaceContainerHighest = Color(0xFF313733),
    outline = Color(0xFF8C948F),
    outlineVariant = Color(0xFF424A45),
)

/**
 * The app's colours in [color], dark or light. The other colours are the green ones turned to another hue, so a
 * colour is as light or as dark as it is in the green theme. The warm third colour and the colour of errors are
 * the same in every theme.
 */
fun appColors(color: AppColor, dark: Boolean): ColorScheme {
    val green = if (dark) DarkColors else LightColors
    if (color == AppColor.GREEN) return green
    fun Color.turned() = Color(tinted(toArgb(), color.hue, color.chroma))
    return green.copy(
        primary = green.primary.turned(),
        onPrimary = green.onPrimary.turned(),
        primaryContainer = green.primaryContainer.turned(),
        onPrimaryContainer = green.onPrimaryContainer.turned(),
        secondary = green.secondary.turned(),
        onSecondary = green.onSecondary.turned(),
        secondaryContainer = green.secondaryContainer.turned(),
        onSecondaryContainer = green.onSecondaryContainer.turned(),
        background = green.background.turned(),
        onBackground = green.onBackground.turned(),
        surface = green.surface.turned(),
        onSurface = green.onSurface.turned(),
        surfaceVariant = green.surfaceVariant.turned(),
        onSurfaceVariant = green.onSurfaceVariant.turned(),
        surfaceContainerLowest = green.surfaceContainerLowest.turned(),
        surfaceContainerLow = green.surfaceContainerLow.turned(),
        surfaceContainer = green.surfaceContainer.turned(),
        surfaceContainerHigh = green.surfaceContainerHigh.turned(),
        surfaceContainerHighest = green.surfaceContainerHighest.turned(),
        inverseSurface = green.inverseSurface.turned(),
        inverseOnSurface = green.inverseOnSurface.turned(),
        inversePrimary = green.inversePrimary.turned(),
        outline = green.outline.turned(),
        outlineVariant = green.outlineVariant.turned(),
    )
}

/** The app's colours, dark or light. Everything the app draws takes its colours from here. */
@Composable
fun AppTheme(dark: Boolean, color: AppColor = AppColor.GREEN, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = remember(color, dark) { appColors(color, dark) },
        content = content,
    )
}

/** True when the user's choice gives the dark colours: their own choice, or else what the phone is set to. */
@Composable
fun ThemeChoice.isDark(): Boolean = when (this) {
    ThemeChoice.SYSTEM -> isSystemInDarkTheme()
    ThemeChoice.LIGHT -> false
    ThemeChoice.DARK -> true
}

// The choice that Android was told last, in this process.
private var nightModeGiven: ThemeChoice? = null

/**
 * Tells Android which theme the user chose for this app. Android remembers it, and uses it for what it draws on
 * the app's behalf: the window that shows while the app starts, and the picture in the list of recent apps. It
 * also restarts the screen that is open, which then comes back as it was.
 *
 * Before Android 12 there is no such setting. There the starting window follows the phone, and the app's own
 * colours follow the user's choice from the first frame.
 */
fun Context.giveNightMode(choice: ThemeChoice) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || nightModeGiven == choice) return
    nightModeGiven = choice
    getSystemService(UiModeManager::class.java).setApplicationNightMode(
        when (choice) {
            // "Auto" is no night mode of the app's own, which leaves the phone's.
            ThemeChoice.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
            ThemeChoice.LIGHT -> UiModeManager.MODE_NIGHT_NO
            ThemeChoice.DARK -> UiModeManager.MODE_NIGHT_YES
        },
    )
}
