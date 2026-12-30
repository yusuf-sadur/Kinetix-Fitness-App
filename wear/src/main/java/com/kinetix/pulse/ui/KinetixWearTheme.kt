package com.kinetix.pulse.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme
import com.kinetix.pulse.shared.model.WorkoutMode

/**
 * Pure OLED-black Performance Crimson Material 3 Expressive ColorScheme for Pixel Watch 4.
 * Zero blur layers, high contrast, minimal power draw, locked 60 FPS rendering.
 */
private val ExpressiveWearCrimsonColorScheme = ColorScheme(
    primary = Color(0xFFFF5A66),
    primaryDim = Color(0xFFD93B48),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF4F131B),
    onPrimaryContainer = Color(0xFFFFD9DC),
    secondary = Color(0xFFFF8F6B),
    secondaryDim = Color(0xFFE0714F),
    onSecondary = Color(0xFF3E1205),
    secondaryContainer = Color(0xFF562213),
    onSecondaryContainer = Color(0xFFFFDDD2),
    tertiary = Color(0xFF7ECBFF),
    tertiaryDim = Color(0xFF5FB0E6),
    onTertiary = Color(0xFF00344E),
    tertiaryContainer = Color(0xFF004B6F),
    onTertiaryContainer = Color(0xFFC7E7FF),
    surfaceContainerLow = Color(0xFF151112),
    surfaceContainer = Color(0xFF1D1719),
    surfaceContainerHigh = Color(0xFF282123),
    onSurface = Color(0xFFF2ECEC),
    onSurfaceVariant = Color(0xFFC2B5B7),
    background = Color.Black,
    onBackground = Color(0xFFF2ECEC),
    outline = Color(0xFF7D6F71),
    outlineVariant = Color(0xFF423739),
    error = Color(0xFFFF8A80),
    errorDim = Color(0xFFE56A60),
    onError = Color(0xFF560A0E),
    errorContainer = Color(0xFF6E161C),
    onErrorContainer = Color(0xFFFFDAD6)
)

object WearModeAccents {
    val UpperBody = Color(0xFFFF5A66)     // Performance Crimson
    val LowerBody = Color(0xFFFF8F6B)     // Fiery Coral-Amber
    val OnlyCardio = Color(0xFFFFB76B)    // Electric Ember Gold
    val Swimming = Color(0xFF7ECBFF)      // Crisp Pool Sky

    fun forMode(mode: WorkoutMode): Color = when (mode) {
        WorkoutMode.UPPER_BODY -> UpperBody
        WorkoutMode.LOWER_BODY -> LowerBody
        WorkoutMode.ONLY_CARDIO -> OnlyCardio
        WorkoutMode.CARDIO_SWIMMING -> Swimming
    }
}

@Composable
fun KinetixWearTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ExpressiveWearCrimsonColorScheme,
        content = content
    )
}
