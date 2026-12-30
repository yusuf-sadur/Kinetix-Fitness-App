package com.kinetix.pulse.shared.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp

object KinetixColors {
    val Obsidian = Color(0xFF07090E)
    val ObsidianElevated = Color(0xFF0C101A)
    val LiquidSlate = Color(0xFF111622)
    val LiquidSlateSurface = Color(0xA6111622) // 65% alpha translucent slate
    val LiquidSlateStrong = Color(0xCC111622)  // 80% alpha for watch high-contrast glanceability

    val LuminescentCyan = Color(0xFF00F5D4)
    val ElectricIndigo = Color(0xFF7B2CBF)
    val HyperAqua = Color(0xFF00C2FF)
    val NeonCoral = Color(0xFFFF4D8D)
    val AmberFlame = Color(0xFFFF9E00)
    val EmeraldPulse = Color(0xFF10F5A0)

    val TextPrimary = Color(0xFFF3F7FF)
    val TextSecondary = Color(0xFF9AA7C0)
    val TextMuted = Color(0xFF63708B)

    val BorderHighlight = Color(0x55FFFFFF)
    val InnerGlowWhite = Color(0x24FFFFFF)
}

object KinetixMotion {
    const val DAMPING_RATIO = 0.72f
    const val STIFFNESS = 380f

    fun <T> kinetixSpring() = spring<T>(
        dampingRatio = DAMPING_RATIO,
        stiffness = STIFFNESS
    )

    val floatSpring = spring<Float>(
        dampingRatio = DAMPING_RATIO,
        stiffness = STIFFNESS
    )

    val dpSpring = spring<Dp>(
        dampingRatio = DAMPING_RATIO,
        stiffness = STIFFNESS
    )

    val quickSpring = spring<Float>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = 460f
    )
}

object KinetixTypographyTokens {
    val DisplayHero = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 32.sp,
        lineHeight = 36.sp,
        letterSpacing = (-1.1).sp,
        color = KinetixColors.TextPrimary
    )

    val SectionTitle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.5).sp,
        color = KinetixColors.TextPrimary
    )

    val CardTitle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 21.sp,
        letterSpacing = (-0.3).sp,
        color = KinetixColors.TextPrimary
    )

    val TabularHero = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Black,
        fontSize = 44.sp,
        lineHeight = 48.sp,
        letterSpacing = (-1.2).sp,
        fontFeatureSettings = "tnum",
        color = KinetixColors.TextPrimary
    )

    val TabularMetric = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.4).sp,
        fontFeatureSettings = "tnum",
        color = KinetixColors.TextPrimary
    )

    val TabularCompact = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        fontFeatureSettings = "tnum",
        color = KinetixColors.TextPrimary
    )

    val LabelOverline = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 1.4.sp,
        color = KinetixColors.TextSecondary
    )
}
