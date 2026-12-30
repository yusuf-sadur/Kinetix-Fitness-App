package com.kinetix.pulse.ui

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.kinetix.pulse.shared.model.WorkoutMode

/**
 * Curated Performance Crimson & Carbon-Obsidian Material 3 Expressive dark color scheme
 * for YSK Fitness on Google Pixel 9 Pro XL.
 */
private val ExpressiveCrimsonDarkColorScheme = darkColorScheme(
    primary = Color(0xFFE8424F),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF4F131B),
    onPrimaryContainer = Color(0xFFFFD9DC),
    secondary = Color(0xFFE2B7BC),
    onSecondary = Color(0xFF3E2226),
    secondaryContainer = Color(0xFF382326),
    onSecondaryContainer = Color(0xFFFFDCE0),
    tertiary = Color(0xFFFFB28B),
    onTertiary = Color(0xFF421C09),
    tertiaryContainer = Color(0xFF562814),
    onTertiaryContainer = Color(0xFFFFDBC9),
    background = Color(0xFF0D0A0B),
    onBackground = Color(0xFFF1EBEB),
    surface = Color(0xFF0D0A0B),
    onSurface = Color(0xFFF1EBEB),
    surfaceVariant = Color(0xFF473A3C),
    onSurfaceVariant = Color(0xFFC4B8BA),
    surfaceContainerLowest = Color(0xFF080607),
    surfaceContainerLow = Color(0xFF151112),
    surfaceContainer = Color(0xFF1B1617),
    surfaceContainerHigh = Color(0xFF241E20),
    surfaceContainerHighest = Color(0xFF2F282A),
    outline = Color(0xFF8E8082),
    outlineVariant = Color(0xFF3F3537),
    error = Color(0xFFFF8A80),
    onError = Color(0xFF560A0E),
    errorContainer = Color(0xFF6E161C),
    onErrorContainer = Color(0xFFFFDAD6)
)

object ExpressiveModeColors {
    val UpperBody = Color(0xFFFF5A66)     // Performance Crimson
    val LowerBody = Color(0xFFFF8F6B)     // Fiery Coral-Amber
    val OnlyCardio = Color(0xFFFFB76B)    // Electric Ember Gold
    val Swimming = Color(0xFF7ECBFF)      // Crisp Pool Sky
    val Completed = Color(0xFF5EE89D)     // Semantic Emerald (achieved workout days)

    fun forMode(mode: WorkoutMode): Color = when (mode) {
        WorkoutMode.UPPER_BODY -> UpperBody
        WorkoutMode.LOWER_BODY -> LowerBody
        WorkoutMode.ONLY_CARDIO -> OnlyCardio
        WorkoutMode.CARDIO_SWIMMING -> Swimming
    }
}

private val ExpressiveTypography = Typography(
    displayMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 40.sp,
        lineHeight = 44.sp,
        letterSpacing = (-1.1).sp,
        fontFeatureSettings = "tnum"
    ),
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.8).sp
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.6).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
        lineHeight = 27.sp,
        letterSpacing = (-0.3).sp,
        fontFeatureSettings = "tnum"
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontFeatureSettings = "tnum"
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.35.sp,
        fontFeatureSettings = "tnum"
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.45.sp,
        fontFeatureSettings = "tnum"
    )
)

@Composable
fun KinetixMobileTheme(
    useDynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = if (useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        dynamicDarkColorScheme(context)
    } else {
        ExpressiveCrimsonDarkColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = ExpressiveTypography,
        content = content
    )
}
