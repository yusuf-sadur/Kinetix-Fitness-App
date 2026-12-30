package com.kinetix.pulse.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kinetix.pulse.R
import com.kinetix.pulse.shared.data.DynamicMuscleActivation
import com.kinetix.pulse.shared.data.ExerciseAnatomyCatalog
import com.kinetix.pulse.shared.data.ExerciseSeedData
import com.kinetix.pulse.shared.model.PlannedExercise
import com.kinetix.pulse.shared.model.UnitFormatter
import com.kinetix.pulse.shared.model.UpperBodySplit
import com.kinetix.pulse.shared.model.WorkoutMode

private val PrimaryMuscleColor = Color(0xFFFF6B4A)   // Vivid gym-machine coral-orange
private val SecondaryMuscleColor = Color(0xFF6CE5C2) // Luminous mint secondary highlight
private val StudioBackdropColor = Color(0xFF121716)

@DrawableRes
fun anatomyDrawableForExercise(exerciseId: String): Int = when (exerciseId) {
    ExerciseSeedData.ID_CHEST_PRESS -> R.drawable.anatomy_chest_press
    ExerciseSeedData.ID_PEC_DECK_FLY -> R.drawable.anatomy_pec_deck_fly
    ExerciseSeedData.LEGACY_ID_INCLINE_DB_PRESS -> R.drawable.anatomy_chest_press
    ExerciseSeedData.ID_LAT_PULLDOWN -> R.drawable.anatomy_lat_pulldown
    ExerciseSeedData.ID_SEATED_ROW -> R.drawable.anatomy_seated_row
    ExerciseSeedData.ID_SHOULDER_PRESS -> R.drawable.anatomy_shoulder_press
    ExerciseSeedData.ID_REAR_DELT -> R.drawable.anatomy_rear_delt
    ExerciseSeedData.ID_LATERAL_RAISE -> R.drawable.anatomy_lateral_raise
    ExerciseSeedData.ID_TRICEP_MACHINE -> R.drawable.anatomy_tricep
    ExerciseSeedData.ID_BICEP_MACHINE,
    ExerciseSeedData.ID_DB_BICEP_CURL -> R.drawable.anatomy_bicep
    ExerciseSeedData.ID_HAMMER_CURL -> R.drawable.anatomy_hammer_curl
    "lower_leg_extension" -> R.drawable.anatomy_leg_extension
    "lower_leg_curl" -> R.drawable.anatomy_leg_curl
    "lower_leg_press" -> R.drawable.anatomy_leg_press
    "lower_inner_thigh" -> R.drawable.anatomy_inner_thigh
    ExerciseSeedData.ID_SEATED_AB_CRUNCH -> R.drawable.anatomy_ab_crunch
    else -> R.drawable.anatomy_base_front_back
}

fun isPerExerciseAnatomyDrawable(@DrawableRes drawableRes: Int): Boolean = drawableRes in setOf(
    R.drawable.anatomy_chest_press,
    R.drawable.anatomy_pec_deck_fly,
    R.drawable.anatomy_lat_pulldown,
    R.drawable.anatomy_seated_row,
    R.drawable.anatomy_shoulder_press,
    R.drawable.anatomy_rear_delt,
    R.drawable.anatomy_lateral_raise,
    R.drawable.anatomy_tricep,
    R.drawable.anatomy_bicep,
    R.drawable.anatomy_hammer_curl,
    R.drawable.anatomy_leg_extension,
    R.drawable.anatomy_leg_curl,
    R.drawable.anatomy_leg_press,
    R.drawable.anatomy_inner_thigh,
    R.drawable.anatomy_ab_crunch
)

@DrawableRes
fun anatomyDrawableForWorkoutDay(
    mode: WorkoutMode,
    upperSplit: UpperBodySplit
): Int = when (mode) {
    WorkoutMode.UPPER_BODY -> when (upperSplit) {
        UpperBodySplit.UPPER_A -> R.drawable.anatomy_day_upper_a
        UpperBodySplit.UPPER_B -> R.drawable.anatomy_day_upper_b
        UpperBodySplit.ALL -> R.drawable.anatomy_day_upper_a
    }
    WorkoutMode.LOWER_BODY -> R.drawable.anatomy_day_lower
    WorkoutMode.ONLY_CARDIO -> R.drawable.anatomy_plan_cardio_ropes
    WorkoutMode.CARDIO_SWIMMING -> R.drawable.anatomy_plan_swim
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExerciseAnatomyDialog(
    exercise: PlannedExercise,
    isCompound: Boolean,
    onDismiss: () -> Unit
) {
    val anatomy = ExerciseAnatomyCatalog.forExercise(exercise.exerciseId)
    val drawableRes = anatomyDrawableForExercise(exercise.exerciseId)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = exercise.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${ExerciseSeedData.categoryTagFor(exercise.exerciseId)} · ${exercise.targetSets} × ${exercise.repRangeLabel} · Rest ${UnitFormatter.formatRestDuration(exercise.restSeconds)}",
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
                AnatomyStudioImageCard(
                    drawableRes = drawableRes,
                    contentDescription = "Muscles worked during ${exercise.name}",
                    hasSecondary = anatomy.secondaryMuscles.isNotEmpty()
                )

                // Primary Muscles Tags
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Primary Target",
                        style = MaterialTheme.typography.labelMedium,
                        color = PrimaryMuscleColor,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        anatomy.primaryMuscles.forEach { muscle ->
                            MuscleTagPill(
                                label = muscle.displayName,
                                dotColor = PrimaryMuscleColor,
                                containerColor = PrimaryMuscleColor.copy(alpha = 0.16f)
                            )
                        }
                    }
                }

                // Secondary Muscles Tags
                if (anatomy.secondaryMuscles.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Secondary / Supporting",
                            style = MaterialTheme.typography.labelMedium,
                            color = SecondaryMuscleColor,
                            fontWeight = FontWeight.Bold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            anatomy.secondaryMuscles.forEach { muscle ->
                                MuscleTagPill(
                                    label = muscle.displayName,
                                    dotColor = SecondaryMuscleColor,
                                    containerColor = SecondaryMuscleColor.copy(alpha = 0.14f)
                                )
                            }
                        }
                    }
                }

                // Machine-style Form Cue
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Form Cue",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = anatomy.formCue,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Got it")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun WorkoutDayAnatomyDialog(
    mode: WorkoutMode,
    initialUpperSplit: UpperBodySplit = UpperBodySplit.UPPER_A,
    allowSplitToggle: Boolean = false,
    includeCardioProtocol: Boolean = mode.supportsTreadmillAddon,
    onDismiss: () -> Unit
) {
    var activeUpperSplit by remember(mode, initialUpperSplit) {
        mutableStateOf(
            if (initialUpperSplit == UpperBodySplit.ALL && allowSplitToggle) {
                UpperBodySplit.UPPER_A
            } else {
                initialUpperSplit
            }
        )
    }
    val effectiveSplit = if (mode == WorkoutMode.UPPER_BODY) activeUpperSplit else UpperBodySplit.UPPER_A
    val dayAnatomy = ExerciseAnatomyCatalog.forWorkoutDay(mode = mode, upperSplit = effectiveSplit)
    val plannedActivation = remember(mode, effectiveSplit, includeCardioProtocol) {
        ExerciseAnatomyCatalog.computePlannedMusclesForDay(
            mode = mode,
            upperSplit = effectiveSplit,
            includeCardioProtocol = includeCardioProtocol
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = dayAnatomy.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (includeCardioProtocol && (mode == WorkoutMode.UPPER_BODY || mode == WorkoutMode.LOWER_BODY)) {
                        "${dayAnatomy.subtitle} + Incline Treadmill"
                    } else {
                        dayAnatomy.subtitle
                    },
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
                if (mode == WorkoutMode.UPPER_BODY && allowSplitToggle) {
                    val splitOptions = listOf(UpperBodySplit.UPPER_A, UpperBodySplit.UPPER_B)
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        splitOptions.forEachIndexed { index, split ->
                            SegmentedButton(
                                selected = activeUpperSplit == split,
                                onClick = { activeUpperSplit = split },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = splitOptions.size
                                ),
                                label = { Text(split.label) }
                            )
                        }
                    }
                }

                DynamicMuscleHeatmapCard(
                    activation = plannedActivation,
                    studioDrawableRes = studioDrawableForPlannedDay(
                        mode = mode,
                        upperSplit = effectiveSplit,
                        includeCardioProtocol = includeCardioProtocol
                    ),
                    emptyHint = "No muscles selected"
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Workout Coverage",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = dayAnatomy.sessionOverview,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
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
private fun AnatomyStudioImageCard(
    @DrawableRes drawableRes: Int,
    contentDescription: String,
    hasSecondary: Boolean = true
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = StudioBackdropColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LegendDot("Primary", PrimaryMuscleColor)
                if (hasSecondary) {
                    Box(modifier = Modifier.size(16.dp))
                    LegendDot("Secondary", SecondaryMuscleColor)
                }
            }

            Image(
                painter = painterResource(id = drawableRes),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
                    .clip(RoundedCornerShape(14.dp))
            )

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
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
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
private fun MuscleTagPill(
    label: String,
    dotColor: Color,
    containerColor: Color
) {
    Surface(
        shape = CircleShape,
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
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
