package com.kinetix.pulse.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Circular bezel-hugging capsule ("pill") progress ring for Google Pixel Watch 4:
 * - Renders a rounded circular pill channel in a soft shade of [accentColor] with a crisp tinted border,
 *   wrapping 310° around the dial (starting at 295° and ending at 245° to keep the top clock clear).
 * - Smoothly fills the inside of the circular pill from 0% -> 100% as [progress] advances.
 */
@Composable
fun WearCircularPillRing(
    progress: Float,
    accentColor: Color,
    isAmbient: Boolean,
    modifier: Modifier = Modifier,
    startAngle: Float = 295f,
    sweepAngle: Float = 310f,
    pillThickness: Dp = 9.dp,
    outerPadding: Dp = 4.dp,
    smoothAnimate: Boolean = true
) {
    val clampedTarget = progress.coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = clampedTarget,
        animationSpec = tween(
            durationMillis = if (isAmbient || !smoothAnimate) 0 else 850,
            easing = LinearEasing
        ),
        label = "wear_circular_pill_fill"
    )
    val effectiveProgress = if (isAmbient || !smoothAnimate) clampedTarget else animatedProgress

    Canvas(modifier = modifier.fillMaxSize()) {
        val padPx = outerPadding.toPx()
        val thicknessPx = if (isAmbient) 3.dp.toPx() else pillThickness.toPx()
        val borderExtraPx = if (isAmbient) 0f else 2.dp.toPx()
        val inset = padPx + (thicknessPx + borderExtraPx) / 2f
        val arcWidth = (size.width - inset * 2f).coerceAtLeast(1f)
        val arcHeight = (size.height - inset * 2f).coerceAtLeast(1f)
        val topLeft = Offset(inset, inset)
        val arcSize = Size(arcWidth, arcHeight)

        if (isAmbient) {
            drawArc(
                color = Color.DarkGray,
                startAngle = startAngle,
                sweepAngle = sweepAngle,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = thicknessPx, cap = StrokeCap.Round)
            )
            if (effectiveProgress > 0.002f) {
                drawArc(
                    color = Color.White,
                    startAngle = startAngle,
                    sweepAngle = (sweepAngle * effectiveProgress).coerceAtLeast(1f),
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = thicknessPx, cap = StrokeCap.Round)
                )
            }
            return@Canvas
        }

        // 1. Outer tinted capsule rim forming the circular pill outline
        drawArc(
            color = accentColor.copy(alpha = 0.36f),
            startAngle = startAngle,
            sweepAngle = sweepAngle,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = thicknessPx + borderExtraPx, cap = StrokeCap.Round)
        )

        // 2. Pure OLED dark cutout + soft shaded accent interior (the empty pill track)
        drawArc(
            color = Color.Black,
            startAngle = startAngle,
            sweepAngle = sweepAngle,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = thicknessPx, cap = StrokeCap.Round)
        )
        drawArc(
            color = accentColor.copy(alpha = 0.22f),
            startAngle = startAngle,
            sweepAngle = sweepAngle,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = thicknessPx, cap = StrokeCap.Round)
        )

        // 3. Vivid animated fill nested cleanly inside the circular pill
        if (effectiveProgress > 0.002f) {
            val fillSweep = (sweepAngle * effectiveProgress).coerceAtLeast(1.5f)
            val innerFillWidth = (thicknessPx - 1.5.dp.toPx()).coerceAtLeast(2.dp.toPx())

            // Subtle ambient halo around the filled section
            drawArc(
                color = accentColor.copy(alpha = 0.24f),
                startAngle = startAngle,
                sweepAngle = fillSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = thicknessPx + 4.dp.toPx(), cap = StrokeCap.Round)
            )

            // Crisp solid fill inside the circular pill
            drawArc(
                color = accentColor,
                startAngle = startAngle,
                sweepAngle = fillSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = innerFillWidth, cap = StrokeCap.Round)
            )

            // Subtle luminous center highlight for a tactile capsule look
            drawArc(
                color = Color.White.copy(alpha = 0.22f),
                startAngle = startAngle,
                sweepAngle = fillSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = innerFillWidth * 0.30f, cap = StrokeCap.Round)
            )
        }
    }
}
