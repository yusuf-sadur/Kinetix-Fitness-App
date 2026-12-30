package com.kinetix.pulse.shared.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Animated KINETIX emblem: Deep obsidian core framed by a rotating glassmorphic highlight ring
 * with a luminescent cyan (#00F5D4) to electric indigo (#7B2CBF) pulse waveform shaping a
 * futuristic geometric "K".
 */
@Composable
fun KinetixLogoEmblem(
    modifier: Modifier = Modifier,
    size: Dp = 96.dp,
    animateEntrance: Boolean = true
) {
    var revealed by remember { mutableStateOf(!animateEntrance) }
    LaunchedEffect(animateEntrance) {
        if (animateEntrance) revealed = true
    }

    val revealProgress by animateFloatAsState(
        targetValue = if (revealed) 1f else 0f,
        animationSpec = KinetixMotion.floatSpring,
        label = "logoReveal"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "logoShimmer")
    val ringRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ringRotation"
    )
    val pulseGlow by infiniteTransition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseGlow"
    )

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h / 2f
        val outerR = (w.coerceAtMost(h) * 0.46f) * revealProgress.coerceIn(0.2f, 1.05f)

        // Deep obsidian circular core with inner cyan/indigo refraction
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    KinetixColors.ElectricIndigo.copy(alpha = 0.30f * pulseGlow),
                    KinetixColors.ObsidianElevated,
                    KinetixColors.Obsidian
                ),
                center = Offset(cx, cy),
                radius = outerR
            ),
            radius = outerR,
            center = Offset(cx, cy)
        )

        // Outer glassmorphic highlight ring (subtle rotating specular sweep)
        val angleRad = Math.toRadians(ringRotation.toDouble())
        val start = Offset(
            cx + (cos(angleRad) * outerR).toFloat(),
            cy + (sin(angleRad) * outerR).toFloat()
        )
        val end = Offset(
            cx - (cos(angleRad) * outerR).toFloat(),
            cy - (sin(angleRad) * outerR).toFloat()
        )
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(
                    KinetixColors.LuminescentCyan.copy(alpha = 0.92f),
                    Color.White.copy(alpha = 0.55f),
                    KinetixColors.ElectricIndigo.copy(alpha = 0.85f),
                    Color.White.copy(alpha = 0.14f)
                ),
                start = start,
                end = end
            ),
            radius = outerR,
            center = Offset(cx, cy),
            style = Stroke(width = w * 0.042f)
        )

        // Subtle inner glass rim
        drawCircle(
            color = Color.White.copy(alpha = 0.16f),
            radius = outerR * 0.87f,
            center = Offset(cx, cy),
            style = Stroke(width = w * 0.012f)
        )

        // Geometric "K" shaped from an energized pulse waveform
        val kStrokeWidth = w * 0.075f
        val kBrush = Brush.linearGradient(
            colors = listOf(
                KinetixColors.LuminescentCyan,
                KinetixColors.HyperAqua,
                KinetixColors.ElectricIndigo
            ),
            start = Offset(w * 0.24f, h * 0.22f),
            end = Offset(w * 0.78f, h * 0.80f)
        )

        // Left vertical energy spine of "K"
        val spinePath = Path().apply {
            moveTo(w * 0.33f, h * 0.25f)
            lineTo(w * 0.33f, h * (0.25f + 0.50f * revealProgress.coerceIn(0f, 1f)))
        }
        // Glow halo behind spine
        drawPath(
            path = spinePath,
            color = KinetixColors.LuminescentCyan.copy(alpha = 0.28f * pulseGlow),
            style = Stroke(width = kStrokeWidth * 2.1f, cap = StrokeCap.Round)
        )
        drawPath(
            path = spinePath,
            brush = kBrush,
            style = Stroke(width = kStrokeWidth, cap = StrokeCap.Round)
        )

        // Waveform diagonal arms forming the futuristic "K"
        val waveArmPath = Path().apply {
            moveTo(w * 0.20f, h * 0.52f)
            lineTo(w * 0.33f, h * 0.52f)
            lineTo(w * 0.43f, h * 0.43f)
            lineTo(w * 0.67f, h * 0.25f)
            moveTo(w * 0.44f, h * 0.46f)
            lineTo(w * 0.53f, h * 0.60f)
            lineTo(w * 0.61f, h * 0.53f)
            lineTo(w * 0.72f, h * 0.75f)
        }
        drawPath(
            path = waveArmPath,
            color = KinetixColors.ElectricIndigo.copy(alpha = 0.32f * pulseGlow),
            style = Stroke(
                width = kStrokeWidth * 2.1f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
        drawPath(
            path = waveArmPath,
            brush = kBrush,
            style = Stroke(
                width = kStrokeWidth,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )

        // Glowing node dot at waveform apex
        drawCircle(
            color = KinetixColors.LuminescentCyan.copy(alpha = 0.95f * pulseGlow),
            radius = w * 0.045f * revealProgress.coerceIn(0f, 1f),
            center = Offset(w * 0.67f, h * 0.25f)
        )
    }
}

/**
 * Animated circular progress ring with spring physics and a glowing head cap orb.
 */
@Composable
fun GlowingProgressRing(
    progress: Float,
    modifier: Modifier = Modifier,
    strokeWidth: Dp = 10.dp,
    startColor: Color = KinetixColors.LuminescentCyan,
    endColor: Color = KinetixColors.ElectricIndigo,
    trackColor: Color = Color.White.copy(alpha = 0.09f),
    content: @Composable BoxScope.() -> Unit = {}
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = KinetixMotion.floatSpring,
        label = "glowingRingProgress"
    )

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx * 1.15f
            val arcSize = Size(
                width = (size.width - inset * 2f).coerceAtLeast(1f),
                height = (size.height - inset * 2f).coerceAtLeast(1f)
            )
            val topLeft = Offset(inset, inset)

            // Base glass track
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            val sweepAngle = 360f * animatedProgress
            if (sweepAngle > 0.5f) {
                // Soft outer neon bloom behind active arc
                drawArc(
                    brush = Brush.sweepGradient(
                        0.0f to startColor.copy(alpha = 0.28f),
                        0.5f to endColor.copy(alpha = 0.28f),
                        1.0f to startColor.copy(alpha = 0.28f)
                    ),
                    startAngle = -90f,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx * 1.85f, cap = StrokeCap.Round)
                )

                // Primary active arc
                drawArc(
                    brush = Brush.sweepGradient(
                        0.0f to startColor,
                        0.55f to endColor,
                        1.0f to startColor
                    ),
                    startAngle = -90f,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )

                // Glowing head cap at the leading edge of the arc
                val headAngleRad = Math.toRadians((-90.0 + sweepAngle))
                val radius = arcSize.width / 2f
                val headCenter = Offset(
                    x = (size.width / 2f) + (cos(headAngleRad) * radius).toFloat(),
                    y = (size.height / 2f) + (sin(headAngleRad) * radius).toFloat()
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White,
                            startColor.copy(alpha = 0.85f),
                            startColor.copy(alpha = 0.0f)
                        ),
                        center = headCenter,
                        radius = strokePx * 1.35f
                    ),
                    radius = strokePx * 1.35f,
                    center = headCenter
                )
                drawCircle(
                    color = Color.White,
                    radius = strokePx * 0.38f,
                    center = headCenter
                )
            }
        }
        content()
    }
}

/**
 * Live Canvas heart-rate / calorie pulse waveform visualizer reacting smoothly to BPM / activity.
 */
@Composable
fun PulsingWaveformVisualizer(
    modifier: Modifier = Modifier,
    heartRateBpm: Int = 128,
    primaryColor: Color = KinetixColors.LuminescentCyan,
    secondaryColor: Color = KinetixColors.ElectricIndigo,
    isActive: Boolean = true
) {
    val cycleMs = ((60_000f / heartRateBpm.coerceIn(55, 195)) * 2.4f).toInt().coerceIn(750, 2600)
    val infiniteTransition = rememberInfiniteTransition(label = "pulseWave")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = cycleMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wavePhase"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val midY = h * 0.52f
        val amplitude = (h * (if (isActive) 0.34f else 0.14f))
        val steps = 72

        val primaryPath = Path()
        val harmonicPath = Path()

        for (i in 0..steps) {
            val t = i.toFloat() / steps.toFloat()
            val x = t * w
            val envelope = sin(t * PI).toFloat()
            // Synthetic ECG-inspired kinetic harmonic pulse
            val baseWave = sin((t * 4.0 * PI) - phase).toFloat()
            val sharpSpike = sin((t * 12.0 * PI) - (phase * 1.5f)).toFloat() * 0.38f
            val y1 = midY - ((baseWave * 0.65f + sharpSpike) * amplitude * envelope)
            val y2 = midY - ((sin((t * 3.0 * PI) - phase * 0.8f).toFloat()) * amplitude * 0.55f * envelope)

            if (i == 0) {
                primaryPath.moveTo(x, y1)
                harmonicPath.moveTo(x, y2)
            } else {
                primaryPath.lineTo(x, y1)
                harmonicPath.lineTo(x, y2)
            }
        }

        // Secondary ambient indigo harmonic
        drawPath(
            path = harmonicPath,
            color = secondaryColor.copy(alpha = 0.45f),
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Glowing cyan halo
        drawPath(
            path = primaryPath,
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    primaryColor.copy(alpha = 0.30f),
                    secondaryColor.copy(alpha = 0.30f),
                    Color.Transparent
                )
            ),
            style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Crisp foreground kinetic line
        drawPath(
            path = primaryPath,
            brush = Brush.horizontalGradient(
                colors = listOf(
                    primaryColor.copy(alpha = 0.12f),
                    primaryColor,
                    KinetixColors.HyperAqua,
                    secondaryColor.copy(alpha = 0.9f),
                    secondaryColor.copy(alpha = 0.12f)
                )
            ),
            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}
