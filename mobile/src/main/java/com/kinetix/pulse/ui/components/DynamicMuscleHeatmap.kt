package com.kinetix.pulse.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.kinetix.pulse.R
import com.kinetix.pulse.shared.data.DynamicMuscleActivation
import com.kinetix.pulse.shared.data.ExerciseAnatomyCatalog
import com.kinetix.pulse.shared.data.ExerciseSeedData
import com.kinetix.pulse.shared.data.MuscleRegion
import com.kinetix.pulse.shared.model.UpperBodySplit
import com.kinetix.pulse.shared.model.WorkoutMode
import kotlin.math.roundToInt

private val HeatmapPrimaryGlow = Color(0xFFFF3B4E)   // Vivid Studio Crimson
private val HeatmapCardioGlow = Color(0xFF1EB8FF)    // Vivid Studio Electric Cyan-Blue
private val HeatmapSecondaryGlow = Color(0xFFFFA74A) // Luminous Studio Amber-Gold
private val SingleExercisePrimaryGlow = Color(0xFFFF6B4A)   // Per-exercise Coral-Orange
private val SingleExerciseSecondaryGlow = Color(0xFF6CE5C2) // Per-exercise Luminous Mint
private val HeatmapBackdrop = Color(0xFF121716)      // Exact studio render background

/**
 * Selects the exact high-resolution pre-rendered studio 3D anatomy image for any planned workout day.
 */
@DrawableRes
fun studioDrawableForPlannedDay(
    mode: WorkoutMode?,
    upperSplit: UpperBodySplit = UpperBodySplit.UPPER_A,
    includeCardioProtocol: Boolean = true
): Int? = when (mode) {
    null -> null
    WorkoutMode.UPPER_BODY -> when (upperSplit) {
        UpperBodySplit.UPPER_B -> if (includeCardioProtocol) R.drawable.anatomy_plan_upper_b_cardio else R.drawable.anatomy_day_upper_b
        else -> if (includeCardioProtocol) R.drawable.anatomy_plan_upper_a_cardio else R.drawable.anatomy_day_upper_a
    }
    WorkoutMode.LOWER_BODY ->
        if (includeCardioProtocol) R.drawable.anatomy_plan_lower_cardio else R.drawable.anatomy_day_lower
    WorkoutMode.ONLY_CARDIO -> R.drawable.anatomy_plan_cardio_ropes
    WorkoutMode.CARDIO_SWIMMING -> R.drawable.anatomy_plan_swim
}

/**
 * Automatically matches a dynamic [DynamicMuscleActivation] (from Actual Done or Progress history)
 * to a razor-sharp studio 3D render whenever the worked muscles correspond to a full workout day,
 * pure cardio/walk, swimming, or a single exercise — falling back to precision-sculpted anatomical
 * muscle polygons ONLY for arbitrary custom/partial multi-exercise combinations.
 */
@DrawableRes
private fun resolveStudioDrawableForActivation(activation: DynamicMuscleActivation): Int? {
    if (activation.isEmpty) return R.drawable.anatomy_base_front_back

    val primary = activation.primaryMuscles
    val cardio = activation.cardioMuscles
    val pureSecondary = activation.secondaryMuscles - primary - cardio
    val treadmillAll = ExerciseAnatomyCatalog.treadmillPrimaryMuscles + ExerciseAnatomyCatalog.treadmillSecondaryMuscles
    val hasExactTreadmill = cardio == treadmillAll
    val hasNoCardio = cardio.isEmpty()

    // 1. Pure Incline Treadmill / Walk only
    if (primary.isEmpty() && pureSecondary.isEmpty() && hasExactTreadmill) {
        return R.drawable.anatomy_plan_treadmill_only
    }

    // 2. Swimming only
    if (primary.isEmpty() &&
        cardio == ExerciseAnatomyCatalog.swimmingPrimaryMuscles &&
        pureSecondary == (ExerciseAnatomyCatalog.swimmingSecondaryMuscles - cardio)
    ) {
        return R.drawable.anatomy_plan_swim
    }

    // 3. Cardio + Battle Ropes (exact match; if extra out-of-plan exercises like Ab Crunch/Obliques
    //    or Arms were added, fall through to dynamic multi-muscle renderer so every muscle shows!)
    val ropesSecondary = ExerciseAnatomyCatalog.battleRopesSecondaryMuscles -
        ExerciseAnatomyCatalog.battleRopesPrimaryMuscles - treadmillAll
    if (hasExactTreadmill &&
        primary == ExerciseAnatomyCatalog.battleRopesPrimaryMuscles &&
        pureSecondary == ropesSecondary
    ) {
        return R.drawable.anatomy_plan_cardio_ropes
    }

    // 4. Full Upper A / Upper B / Lower Body (with exact matching primary, secondary & cardio sets —
    //    any extra out-of-plan exercise like Seated Ab Crunch added to Upper B will diverge and
    //    automatically render via the dynamic pixel-calibrated 3D heatmap!)
    val upperA = ExerciseAnatomyCatalog.forWorkoutDay(WorkoutMode.UPPER_BODY, UpperBodySplit.UPPER_A)
    val upperB = ExerciseAnatomyCatalog.forWorkoutDay(WorkoutMode.UPPER_BODY, UpperBodySplit.UPPER_B)
    val lower = ExerciseAnatomyCatalog.forWorkoutDay(WorkoutMode.LOWER_BODY)

    if (primary == upperA.primaryMuscles &&
        pureSecondary == (upperA.secondaryMuscles - upperA.primaryMuscles - cardio) &&
        (hasNoCardio || hasExactTreadmill)
    ) {
        return if (hasExactTreadmill) R.drawable.anatomy_plan_upper_a_cardio else R.drawable.anatomy_day_upper_a
    }
    if (primary == upperB.primaryMuscles &&
        pureSecondary == (upperB.secondaryMuscles - upperB.primaryMuscles - cardio) &&
        (hasNoCardio || hasExactTreadmill)
    ) {
        return if (hasExactTreadmill) R.drawable.anatomy_plan_upper_b_cardio else R.drawable.anatomy_day_upper_b
    }
    if (primary == lower.primaryMuscles &&
        pureSecondary == (lower.secondaryMuscles - lower.primaryMuscles - cardio) &&
        (hasNoCardio || hasExactTreadmill)
    ) {
        return if (hasExactTreadmill) R.drawable.anatomy_plan_lower_cardio else R.drawable.anatomy_day_lower
    }

    // 5. Single logged exercise (with no extra cardio) -> exact per-exercise studio 3D render
    if (hasNoCardio && activation.sources.size == 1) {
        val label = activation.sources.first().lowercase()
        val matchedExerciseId = ExerciseSeedData.specs.firstOrNull { spec ->
            label.startsWith(spec.name.lowercase())
        }?.id
        if (matchedExerciseId != null) {
            return anatomyDrawableForExercise(matchedExerciseId)
        }
    }

    return null
}

/**
 * Normalized point (0..1 across full 4:3 Front+Back figure) used to build precision-sculpted
 * anatomical muscle polygons aligned strictly to `anatomy_base_front_back.jpg`.
 */
private data class Pt(val x: Float, val y: Float)

private fun mirrorFront(points: List<Pt>): List<Pt> = points.map { Pt(0.50f - it.x, it.y) }
private fun mirrorBack(points: List<Pt>): List<Pt> = points.map { Pt(1.50f - it.x, it.y) }

private fun buildSmoothPolygonPath(points: List<Pt>, w: Float, h: Float): Path {
    val path = Path()
    if (points.size < 3) return path
    val n = points.size
    val firstMidX = ((points[n - 1].x + points[0].x) * 0.5f) * w
    val firstMidY = ((points[n - 1].y + points[0].y) * 0.5f) * h
    path.moveTo(firstMidX, firstMidY)
    for (i in 0 until n) {
        val cur = points[i]
        val next = points[(i + 1) % n]
        val midX = ((cur.x + next.x) * 0.5f) * w
        val midY = ((cur.y + next.y) * 0.5f) * h
        path.quadraticTo(cur.x * w, cur.y * h, midX, midY)
    }
    path.close()
    return path
}

/**
 * Precision-contoured anatomical muscle silhouettes (NOT fuzzy circles!) pixel-calibrated to the
 * exact sculpted musculature of `drawable-nodpi/anatomy_base_front_back.jpg` (Front x=0.250, Back x=0.750).
 */
private val ANATOMICAL_POLYGONS: Map<MuscleRegion, List<List<Pt>>> = run {
    val leftChest = listOf(
        Pt(0.246f, 0.214f), Pt(0.205f, 0.206f), Pt(0.178f, 0.228f),
        Pt(0.180f, 0.276f), Pt(0.212f, 0.302f), Pt(0.246f, 0.296f)
    )
    val leftFrontDelt = listOf(
        Pt(0.182f, 0.200f), Pt(0.156f, 0.204f), Pt(0.140f, 0.236f),
        Pt(0.154f, 0.272f), Pt(0.178f, 0.258f), Pt(0.184f, 0.224f)
    )
    val leftSideDeltFront = listOf(
        Pt(0.160f, 0.202f), Pt(0.136f, 0.224f), Pt(0.132f, 0.268f),
        Pt(0.148f, 0.284f), Pt(0.160f, 0.252f)
    )
    val leftSideDeltBack = listOf(
        Pt(0.662f, 0.206f), Pt(0.640f, 0.226f), Pt(0.634f, 0.268f),
        Pt(0.650f, 0.282f), Pt(0.664f, 0.248f)
    )
    val leftRearDelt = listOf(
        Pt(0.696f, 0.208f), Pt(0.658f, 0.212f), Pt(0.646f, 0.242f),
        Pt(0.654f, 0.268f), Pt(0.686f, 0.262f), Pt(0.702f, 0.236f)
    )
    val upperBackYoke = listOf(
        Pt(0.750f, 0.160f), Pt(0.714f, 0.188f), Pt(0.692f, 0.206f),
        Pt(0.706f, 0.264f), Pt(0.750f, 0.316f), Pt(0.794f, 0.264f),
        Pt(0.808f, 0.206f), Pt(0.786f, 0.188f)
    )
    val leftLat = listOf(
        Pt(0.742f, 0.308f), Pt(0.706f, 0.264f), Pt(0.674f, 0.274f),
        Pt(0.680f, 0.340f), Pt(0.696f, 0.398f), Pt(0.740f, 0.376f)
    )
    val leftBicep = listOf(
        Pt(0.166f, 0.270f), Pt(0.134f, 0.278f), Pt(0.114f, 0.328f),
        Pt(0.118f, 0.362f), Pt(0.140f, 0.360f), Pt(0.162f, 0.312f)
    )
    val leftTricep = listOf(
        Pt(0.664f, 0.268f), Pt(0.634f, 0.276f), Pt(0.614f, 0.332f),
        Pt(0.618f, 0.364f), Pt(0.642f, 0.360f), Pt(0.664f, 0.312f)
    )
    val leftForearmFront = listOf(
        Pt(0.138f, 0.358f), Pt(0.114f, 0.360f), Pt(0.094f, 0.406f),
        Pt(0.085f, 0.454f), Pt(0.100f, 0.460f), Pt(0.122f, 0.414f)
    )
    val leftForearmBack = listOf(
        Pt(0.636f, 0.360f), Pt(0.612f, 0.362f), Pt(0.594f, 0.408f),
        Pt(0.585f, 0.456f), Pt(0.600f, 0.462f), Pt(0.620f, 0.416f)
    )
    // 6 sculpted rectus abdominis tiles (strictly above pelvis/pubic crest)
    val abTopLeft = listOf(Pt(0.247f, 0.305f), Pt(0.211f, 0.307f), Pt(0.213f, 0.342f), Pt(0.247f, 0.342f))
    val abMidLeft = listOf(Pt(0.247f, 0.347f), Pt(0.213f, 0.347f), Pt(0.215f, 0.386f), Pt(0.247f, 0.386f))
    val abLowLeft = listOf(
        Pt(0.247f, 0.391f), Pt(0.216f, 0.392f), Pt(0.225f, 0.434f),
        Pt(0.240f, 0.452f), Pt(0.247f, 0.452f)
    )
    // External obliques hugging the side waist flanks
    val leftOblique = listOf(
        Pt(0.209f, 0.306f), Pt(0.188f, 0.306f), Pt(0.193f, 0.370f),
        Pt(0.198f, 0.418f), Pt(0.218f, 0.438f), Pt(0.213f, 0.386f)
    )

    val leftQuad = listOf(
        Pt(0.220f, 0.484f), Pt(0.190f, 0.468f), Pt(0.175f, 0.542f),
        Pt(0.180f, 0.622f), Pt(0.196f, 0.658f), Pt(0.220f, 0.658f),
        Pt(0.232f, 0.624f), Pt(0.228f, 0.546f)
    )
    val leftAdductor = listOf(
        Pt(0.245f, 0.496f), Pt(0.225f, 0.504f), Pt(0.226f, 0.584f),
        Pt(0.236f, 0.608f), Pt(0.245f, 0.556f)
    )
    val leftGlute = listOf(
        Pt(0.748f, 0.440f), Pt(0.706f, 0.438f), Pt(0.684f, 0.480f),
        Pt(0.690f, 0.534f), Pt(0.734f, 0.540f), Pt(0.748f, 0.512f)
    )
    val leftHamstring = listOf(
        Pt(0.736f, 0.542f), Pt(0.688f, 0.542f), Pt(0.678f, 0.610f),
        Pt(0.690f, 0.676f), Pt(0.722f, 0.676f), Pt(0.736f, 0.612f)
    )
    val leftCalfBack = listOf(
        Pt(0.714f, 0.704f), Pt(0.682f, 0.726f), Pt(0.676f, 0.786f),
        Pt(0.694f, 0.862f), Pt(0.712f, 0.860f), Pt(0.726f, 0.782f)
    )
    val leftShinFront = listOf(
        Pt(0.204f, 0.706f), Pt(0.180f, 0.728f), Pt(0.178f, 0.790f),
        Pt(0.190f, 0.872f), Pt(0.206f, 0.872f), Pt(0.218f, 0.788f),
        Pt(0.218f, 0.728f)
    )

    mapOf(
        MuscleRegion.CHEST to listOf(leftChest, mirrorFront(leftChest)),
        MuscleRegion.FRONT_DELTS to listOf(leftFrontDelt, mirrorFront(leftFrontDelt)),
        MuscleRegion.SIDE_DELTS to listOf(
            leftSideDeltFront, mirrorFront(leftSideDeltFront),
            leftSideDeltBack, mirrorBack(leftSideDeltBack)
        ),
        MuscleRegion.REAR_DELTS to listOf(leftRearDelt, mirrorBack(leftRearDelt)),
        MuscleRegion.UPPER_BACK to listOf(upperBackYoke),
        MuscleRegion.LATS to listOf(leftLat, mirrorBack(leftLat)),
        MuscleRegion.BICEPS to listOf(leftBicep, mirrorFront(leftBicep)),
        MuscleRegion.TRICEPS to listOf(leftTricep, mirrorBack(leftTricep)),
        MuscleRegion.FOREARMS to listOf(
            leftForearmFront, mirrorFront(leftForearmFront),
            leftForearmBack, mirrorBack(leftForearmBack)
        ),
        MuscleRegion.CORE to listOf(
            abTopLeft, mirrorFront(abTopLeft),
            abMidLeft, mirrorFront(abMidLeft),
            abLowLeft, mirrorFront(abLowLeft)
        ),
        MuscleRegion.OBLIQUES to listOf(leftOblique, mirrorFront(leftOblique)),
        MuscleRegion.QUADS to listOf(leftQuad, mirrorFront(leftQuad)),
        MuscleRegion.ADDUCTORS to listOf(leftAdductor, mirrorFront(leftAdductor)),
        MuscleRegion.GLUTES to listOf(leftGlute, mirrorBack(leftGlute)),
        MuscleRegion.HAMSTRINGS to listOf(leftHamstring, mirrorBack(leftHamstring)),
        MuscleRegion.CALVES to listOf(
            leftCalfBack, mirrorBack(leftCalfBack),
            leftShinFront, mirrorFront(leftShinFront)
        )
    )
}

/**
 * Studio-grade 3D anatomical muscle map:
 * - Uses crisp, museum-grade studio 3D renders whenever [studioDrawableRes] is supplied or when
 *   [activation] matches a full planned/actual split, cardio, swimming, or single exercise.
 * - For arbitrary custom/partial workout mixes, draws precision-contoured anatomical Bezier
 *   muscle polygons with studio subsurface shading (zero blurry blobs).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DynamicMuscleHeatmapCard(
    activation: DynamicMuscleActivation,
    emptyHint: String = "No muscles worked yet for this view.",
    @DrawableRes studioDrawableRes: Int? = null,
    modifier: Modifier = Modifier
) {
    val resolvedStudioRes = remember(activation, studioDrawableRes) {
        studioDrawableRes ?: resolveStudioDrawableForActivation(activation)
    }
    val usesSingleExercisePalette = resolvedStudioRes != null && isPerExerciseAnatomyDrawable(resolvedStudioRes)
    val primaryColor = if (usesSingleExercisePalette) SingleExercisePrimaryGlow else HeatmapPrimaryGlow
    val secondaryColor = if (usesSingleExercisePalette) SingleExerciseSecondaryGlow else HeatmapSecondaryGlow
    val overlapPrimaryAndCardio = activation.primaryMuscles intersect activation.cardioMuscles
    val purePrimaryOnly = activation.primaryMuscles - overlapPrimaryAndCardio
    val pureCardioOnly = activation.cardioMuscles - activation.primaryMuscles
    val pureSecondaryOnly = activation.secondaryMuscles - activation.primaryMuscles - activation.cardioMuscles

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = HeatmapBackdrop,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val showPrimaryLegend = activation.primaryMuscles.isNotEmpty() || activation.isEmpty
                val showCardioLegend = activation.cardioMuscles.isNotEmpty()
                val showSecondaryLegend = pureSecondaryOnly.isNotEmpty()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (showPrimaryLegend) {
                        HeatmapLegendDot("Primary", primaryColor)
                    }
                    if (showCardioLegend) {
                        HeatmapLegendDot("Cardio / Walk", HeatmapCardioGlow)
                    }
                    if (showSecondaryLegend) {
                        HeatmapLegendDot("Secondary", secondaryColor)
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(4f / 3f)
                        .clip(RoundedCornerShape(14.dp))
                ) {
                    if (resolvedStudioRes != null) {
                        // Razor-sharp studio-rendered 3D anatomical figure
                        Image(
                            painter = painterResource(id = resolvedStudioRes),
                            contentDescription = "3D studio muscle anatomy map",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        // Precision-sculpted anatomical muscle polygon renderer for arbitrary custom/partial mixes
                        val baseBitmap = ImageBitmap.imageResource(id = R.drawable.anatomy_base_front_back)
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                        ) {
                            val w = size.width
                            val h = size.height

                            drawImage(
                                image = baseBitmap,
                                dstOffset = IntOffset.Zero,
                                dstSize = IntSize(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1))
                            )

                            fun drawSculptedMuscle(
                                region: MuscleRegion,
                                color: Color,
                                fillAlpha: Float,
                                glowAlpha: Float,
                                outerHaloColor: Color? = null
                            ) {
                                val polygons = ANATOMICAL_POLYGONS[region].orEmpty()
                                val brightCore = Color(
                                    red = (color.red + (1f - color.red) * 0.42f).coerceIn(0f, 1f),
                                    green = (color.green + (1f - color.green) * 0.42f).coerceIn(0f, 1f),
                                    blue = (color.blue + (1f - color.blue) * 0.42f).coerceIn(0f, 1f),
                                    alpha = 1f
                                )
                                polygons.forEach { pts ->
                                    val path = buildSmoothPolygonPath(pts, w, h)
                                    val minY = pts.minOf { it.y } * h
                                    val maxY = pts.maxOf { it.y } * h
                                    val cx = pts.map { it.x }.average().toFloat() * w

                                    // Optional outer halo for dual-activated strength + cardio muscles
                                    if (outerHaloColor != null) {
                                        drawPath(
                                            path = path,
                                            color = outerHaloColor.copy(alpha = 0.34f),
                                            style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                                            blendMode = BlendMode.Screen
                                        )
                                    }

                                    // 1. Soft studio rim glow hugging the sculpted muscle contour
                                    drawPath(
                                        path = path,
                                        color = color.copy(alpha = glowAlpha * 0.28f),
                                        style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                                        blendMode = BlendMode.Screen
                                    )

                                    // 2. Translucent studio top-lit gradient preserving 3D muscle striations underneath
                                    val gradient = Brush.verticalGradient(
                                        colors = listOf(
                                            brightCore.copy(alpha = fillAlpha * 0.88f),
                                            color.copy(alpha = fillAlpha * 0.78f),
                                            color.copy(alpha = fillAlpha * 0.58f)
                                        ),
                                        startY = minY,
                                        endY = maxY.coerceAtLeast(minY + 1f)
                                    )
                                    drawPath(path = path, brush = gradient, blendMode = BlendMode.SrcOver)

                                    // 3. Subsurface luminance pass bringing out sculpted 3D studio depth
                                    drawPath(
                                        path = path,
                                        brush = Brush.radialGradient(
                                            colors = listOf(
                                                brightCore.copy(alpha = glowAlpha * 0.56f),
                                                color.copy(alpha = glowAlpha * 0.22f),
                                                Color.Transparent
                                            ),
                                            center = Offset(cx, (minY + maxY) * 0.44f),
                                            radius = ((maxY - minY) * 0.68f).coerceAtLeast(8f)
                                        ),
                                        blendMode = BlendMode.Screen
                                    )

                                    // 4. Delicate anatomical crease seam
                                    drawPath(
                                        path = path,
                                        color = Color(0x44101414),
                                        style = Stroke(width = 0.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                                        blendMode = BlendMode.SrcOver
                                    )
                                }
                            }

                            pureSecondaryOnly.forEach { region ->
                                drawSculptedMuscle(region, HeatmapSecondaryGlow, fillAlpha = 0.72f, glowAlpha = 0.65f)
                            }
                            pureCardioOnly.forEach { region ->
                                drawSculptedMuscle(region, HeatmapCardioGlow, fillAlpha = 0.80f, glowAlpha = 0.82f)
                            }
                            overlapPrimaryAndCardio.forEach { region ->
                                drawSculptedMuscle(
                                    region = region,
                                    color = HeatmapPrimaryGlow,
                                    fillAlpha = 0.82f,
                                    glowAlpha = 0.80f,
                                    outerHaloColor = HeatmapCardioGlow
                                )
                            }
                            purePrimaryOnly.forEach { region ->
                                drawSculptedMuscle(region, HeatmapPrimaryGlow, fillAlpha = 0.84f, glowAlpha = 0.82f)
                            }
                        }
                    }

                    if (activation.isEmpty) {
                        Surface(
                            modifier = Modifier.align(Alignment.Center),
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.78f)
                        ) {
                            Text(
                                text = emptyHint,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFD0D4DC),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "FRONT",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF9EB0AA),
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "BACK",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF9EB0AA),
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (activation.primaryMuscles.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = "Primary Worked",
                    style = MaterialTheme.typography.labelSmall,
                    color = primaryColor,
                    fontWeight = FontWeight.Bold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    activation.primaryMuscles.forEach { m ->
                        HeatmapTagPill(m.displayName, primaryColor)
                    }
                }
            }
        }

        if (activation.cardioMuscles.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = "Cardio / Walk Activated",
                    style = MaterialTheme.typography.labelSmall,
                    color = HeatmapCardioGlow,
                    fontWeight = FontWeight.Bold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    activation.cardioMuscles.forEach { m ->
                        HeatmapTagPill(m.displayName, HeatmapCardioGlow)
                    }
                }
            }
        }

        if (pureSecondaryOnly.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = "Secondary / Supporting",
                    style = MaterialTheme.typography.labelSmall,
                    color = secondaryColor,
                    fontWeight = FontWeight.Bold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    pureSecondaryOnly.forEach { m ->
                        HeatmapTagPill(m.displayName, secondaryColor)
                    }
                }
            }
        }

        if (activation.sources.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Included Activities",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = activation.sources.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/**
 * Home Page Info Popup:
 * Shows Planned (strength + cardio walk studio 3D render!) vs Actual Done muscles with a crisp Segmented Toggle!
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeDayMusclesDialog(
    dayHeading: String,
    planTitle: String,
    plannedActivation: DynamicMuscleActivation,
    actualActivation: DynamicMuscleActivation,
    @DrawableRes plannedStudioDrawableRes: Int? = null,
    onDismiss: () -> Unit
) {
    var showActualTab by remember { mutableStateOf(!actualActivation.isEmpty && plannedActivation.isEmpty) }
    val activeActivation = if (showActualTab) actualActivation else plannedActivation

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Muscles Worked · $dayHeading",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (showActualTab) "Actual muscles hit so far" else "Planned: $planTitle (incl. cardio)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = !showActualTab,
                        onClick = { showActualTab = false },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        label = { Text("Planned") }
                    )
                    SegmentedButton(
                        selected = showActualTab,
                        onClick = { showActualTab = true },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        label = { Text("Actual Done") }
                    )
                }

                DynamicMuscleHeatmapCard(
                    activation = activeActivation,
                    studioDrawableRes = if (showActualTab) null else plannedStudioDrawableRes,
                    emptyHint = if (showActualTab) {
                        "No workouts completed yet on this day"
                    } else {
                        "Rest & active recovery day"
                    }
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Got it")
            }
        }
    )
}

@Composable
private fun HeatmapLegendDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFFDCE5E1)
        )
    }
}

@Composable
private fun HeatmapTagPill(label: String, color: Color) {
    Surface(
        shape = CircleShape,
        color = color.copy(alpha = 0.16f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
