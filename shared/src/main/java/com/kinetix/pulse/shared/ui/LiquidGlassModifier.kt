package com.kinetix.pulse.shared.ui

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Futuristic Liquid Glass modifier shared across Pixel 9 Pro XL (:mobile) and Pixel Watch 4 (:wear).
 *
 * Features:
 * - Translucent dark-slate (#111622 at 65% alpha) multi-layered refraction fill
 * - Subtle animated specular gradient border shifting continuously via rememberInfiniteTransition
 * - Soft inner glow highlight & ambient accent rim
 * - Optional RenderEffect.createBlurEffect on API 31+ (apply blurRadius > 0.dp on backdrop layers;
 *   keep 0.dp when applied directly on content containers so foreground text stays razor-sharp, or use
 *   [LiquidGlassSurface] which automatically renders a blurred glass backdrop layer underneath content).
 */
fun Modifier.liquidGlass(
    cornerRadius: Dp = 24.dp,
    accentColor: Color = KinetixColors.LuminescentCyan,
    secondaryAccent: Color = KinetixColors.ElectricIndigo,
    surfaceAlpha: Float = 0.65f,
    borderWidth: Dp = 1.25.dp,
    animateBorder: Boolean = true,
    backdropBlurRadius: Dp = 0.dp
): Modifier = composed {
    val shape: Shape = RoundedCornerShape(cornerRadius)
    val density = LocalDensity.current
    val cornerPx = with(density) { cornerRadius.toPx() }
    val strokePx = with(density) { borderWidth.toPx() }
    val blurPx = with(density) { backdropBlurRadius.toPx() }

    val borderPhase: Float = if (animateBorder) {
        val transition = rememberInfiniteTransition(label = "liquidGlassBorder")
        val phase by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 7200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "specularPhase"
        )
        phase
    } else {
        0.65f
    }

    val blurModifier = if (blurPx > 0f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Modifier.graphicsLayer {
            renderEffect = RenderEffect.createBlurEffect(
                blurPx,
                blurPx,
                Shader.TileMode.CLAMP
            ).asComposeRenderEffect()
        }
    } else {
        Modifier
    }

    this
        .clip(shape)
        .then(blurModifier)
        .background(
            color = KinetixColors.LiquidSlate.copy(alpha = surfaceAlpha),
            shape = shape
        )
        .drawWithContent {
            val w = size.width
            val h = size.height

            // 1. Multi-layered translucent glass sheen + inner glow shadow
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.09f),
                        Color.Transparent,
                        accentColor.copy(alpha = 0.07f)
                    )
                ),
                cornerRadius = CornerRadius(cornerPx, cornerPx)
            )

            // Soft top-left specular inner highlight
            drawRoundRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.14f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.16f, h * 0.08f),
                    radius = (w.coerceAtLeast(h) * 0.72f).coerceAtLeast(1f)
                ),
                cornerRadius = CornerRadius(cornerPx, cornerPx)
            )

            // Draw foreground children crisply over the glass layer
            drawContent()

            // 2. Soft inner glow shadow inset
            val inset = strokePx * 1.15f
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.14f),
                        Color.Transparent,
                        secondaryAccent.copy(alpha = 0.10f)
                    )
                ),
                topLeft = Offset(inset, inset),
                size = Size((w - inset * 2f).coerceAtLeast(0f), (h - inset * 2f).coerceAtLeast(0f)),
                cornerRadius = CornerRadius((cornerPx - inset).coerceAtLeast(0f)),
                style = Stroke(width = strokePx * 0.9f)
            )

            // 3. Slowly orbiting specular gradient border
            val cx = w * 0.5f
            val cy = h * 0.5f
            val radius = (w + h) * 0.45f
            val startOffset = Offset(
                x = cx + cos(borderPhase) * radius,
                y = cy + sin(borderPhase) * radius
            )
            val endOffset = Offset(
                x = cx - cos(borderPhase) * radius,
                y = cy - sin(borderPhase) * radius
            )

            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.72f),
                        Color.White.copy(alpha = 0.28f),
                        secondaryAccent.copy(alpha = 0.52f),
                        Color.White.copy(alpha = 0.08f),
                        accentColor.copy(alpha = 0.58f)
                    ),
                    start = startOffset,
                    end = endOffset
                ),
                topLeft = Offset(strokePx / 2f, strokePx / 2f),
                size = Size(
                    (w - strokePx).coerceAtLeast(0f),
                    (h - strokePx).coerceAtLeast(0f)
                ),
                cornerRadius = CornerRadius(cornerPx, cornerPx),
                style = Stroke(width = strokePx)
            )
        }
}

/**
 * Full-depth Liquid Glass container that places an API 31+ RenderEffect blurred refraction aura
 * strictly behind foreground content while keeping text and interactive elements 100% sharp.
 */
@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    accentColor: Color = KinetixColors.LuminescentCyan,
    secondaryAccent: Color = KinetixColors.ElectricIndigo,
    surfaceAlpha: Float = 0.65f,
    blurRadius: Dp = 18.dp,
    animateBorder: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .liquidGlass(
                cornerRadius = cornerRadius,
                accentColor = accentColor,
                secondaryAccent = secondaryAccent,
                surfaceAlpha = surfaceAlpha,
                animateBorder = animateBorder,
                backdropBlurRadius = 0.dp
            )
    ) {
        // Dedicated frosted refraction under-layer blurred via RenderEffect on API 31+
        Box(
            modifier = Modifier
                .matchParentSize()
                .liquidGlassBackdropBlur(blurRadius)
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.07f),
                            KinetixColors.LiquidSlate.copy(alpha = 0.22f),
                            secondaryAccent.copy(alpha = 0.09f)
                        )
                    )
                )
        )
        content()
    }
}

fun Modifier.liquidGlassBackdropBlur(radius: Dp): Modifier = composed {
    if (radius <= 0.dp || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        this
    } else {
        val radiusPx = with(LocalDensity.current) { radius.toPx() }
        this.graphicsLayer {
            renderEffect = RenderEffect.createBlurEffect(
                radiusPx,
                radiusPx,
                Shader.TileMode.CLAMP
            ).asComposeRenderEffect()
        }
    }
}

/**
 * Obsidian #07090E cosmic backdrop with slow-drifting luminescent cyan & electric indigo light fields
 * that refract cleanly through Liquid Glass cards on both Pixel 9 Pro XL and Pixel Watch 4.
 */
@Composable
fun ObsidianAmbientBackground(
    modifier: Modifier = Modifier,
    primaryGlow: Color = KinetixColors.LuminescentCyan,
    secondaryGlow: Color = KinetixColors.ElectricIndigo,
    intensity: Float = 1f,
    animate: Boolean = true
) {
    val drift: Float = if (animate) {
        val infiniteTransition = rememberInfiniteTransition(label = "obsidianAmbient")
        val value by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 16000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "ambientDrift"
        )
        value
    } else {
        0f
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(KinetixColors.Obsidian)
            .liquidGlassBackdropBlur(32.dp)
    ) {
        val w = size.width
        val h = size.height

        // Top-right luminescent cyan aura
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    primaryGlow.copy(alpha = (0.18f * intensity).coerceIn(0f, 0.45f)),
                    primaryGlow.copy(alpha = (0.04f * intensity).coerceIn(0f, 0.15f)),
                    Color.Transparent
                ),
                center = Offset(
                    x = w * (0.82f + 0.08f * cos(drift)),
                    y = h * (0.14f + 0.05f * sin(drift))
                ),
                radius = w * 0.85f
            ),
            radius = w * 0.85f,
            center = Offset(
                x = w * (0.82f + 0.08f * cos(drift)),
                y = h * (0.14f + 0.05f * sin(drift))
            )
        )

        // Bottom-left electric indigo aura
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    secondaryGlow.copy(alpha = (0.24f * intensity).coerceIn(0f, 0.48f)),
                    secondaryGlow.copy(alpha = (0.06f * intensity).coerceIn(0f, 0.18f)),
                    Color.Transparent
                ),
                center = Offset(
                    x = w * (0.16f + 0.07f * sin(drift)),
                    y = h * (0.76f + 0.06f * cos(drift))
                ),
                radius = w * 0.92f
            ),
            radius = w * 0.92f,
            center = Offset(
                x = w * (0.16f + 0.07f * sin(drift)),
                y = h * (0.76f + 0.06f * cos(drift))
            )
        )
    }
}
