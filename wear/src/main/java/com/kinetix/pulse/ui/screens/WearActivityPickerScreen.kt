package com.kinetix.pulse.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import com.kinetix.pulse.R
import com.kinetix.pulse.service.WearWorkoutUiState
import com.kinetix.pulse.shared.data.ExerciseSeedData
import com.kinetix.pulse.shared.datalayer.DataLayerContract
import com.kinetix.pulse.shared.logic.CalorieAndTimerEngine
import com.kinetix.pulse.ui.WearModeAccents
import kotlin.math.roundToInt

/**
 * Flexible Activity Picker on Pixel Watch 4:
 * - Shows planned exercises first so user picks ANY in any order.
 * - Includes "+ Any Other Exercise" toggle exposing the full catalog (Upper A/B, Lower, Treadmill, Ropes)
 *   so users can jump into ANY exercise outside their current plan or build a freestyle workout on the fly!
 */
@Composable
fun WearActivityPickerScreen(
    state: WearWorkoutUiState,
    onSelectActivity: (String) -> Unit,
    onUndoLastSet: () -> Unit,
    onFinishWorkout: () -> Unit
) {
    val listState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()
    val exercises = state.plan?.exercises.orEmpty()
    val plannedIds = remember(exercises) { exercises.map { it.exerciseId }.toSet() }
    val otherCatalogExercises = remember(plannedIds) {
        ExerciseSeedData.specs.filter { it.id !in plannedIds }
    }
    var showOtherExercises by remember(state.plan?.isCustomWorkout, exercises.isEmpty()) {
        mutableStateOf(state.plan?.isCustomWorkout == true || exercises.isEmpty())
    }

    val remaining = exercises.filter { state.completedSetsForExercise(it.exerciseId) < it.targetSets }
    val completed = exercises.filter { state.completedSetsForExercise(it.exerciseId) >= it.targetSets }
    val treadmillTrackedSec = maxOf(state.treadmillCompletedDurationSeconds, state.treadmillElapsedSeconds)
    val accent = WearModeAccents.forMode(state.mode)

    ScreenScaffold(scrollState = listState) { contentPadding ->
        TransformingLazyColumn(
            state = listState,
            contentPadding = contentPadding
        ) {
            item(key = "picker_header") {
                ListHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (remaining.isEmpty() && exercises.isNotEmpty()) {
                                "ALL SETS DONE ✓"
                            } else {
                                "PICK NEXT ACTIVITY"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (remaining.isEmpty() && exercises.isNotEmpty()) {
                                Color(0xFF5EE89D)
                            } else {
                                accent
                            }
                        )
                        Text(
                            text = "Rest ${CalorieAndTimerEngine.formatTimer(state.transitionRestSeconds.toLong())} · ${state.activeCalories.roundToInt()} kcal",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (treadmillTrackedSec > 0) {
                            Text(
                                text = "Treadmill ✓ ${CalorieAndTimerEngine.formatTimer(treadmillTrackedSec.toLong())}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = Color(0xFF5EE89D)
                            )
                        }
                    }
                }
            }

            // Battle Ropes option (when enabled in Cardio + Ropes mode)
            val ropesCfg = state.battleRopesConfig
            if (ropesCfg != null) {
                item(key = "pick_battle_ropes") {
                    val ropesDone = state.battleRopesCompletedRounds >= ropesCfg.rounds
                    FilledTonalButton(
                        onClick = { onSelectActivity(DataLayerContract.ACTIVITY_ID_BATTLE_ROPES) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec),
                        transformation = SurfaceTransformation(transformationSpec),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (ropesDone) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.primaryContainer,
                            contentColor = if (ropesDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        icon = {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_wear_run),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        label = {
                            Text(
                                text = if (ropesDone) "Battle Ropes ✓" else "Battle Ropes",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        secondaryLabel = {
                            Text(
                                text = "${ropesCfg.rounds} rds · ${ropesCfg.workSeconds}s/${ropesCfg.restSeconds}s",
                                maxLines = 1
                            )
                        }
                    )
                }
            }

            // Remaining exercises first (tap ANY in any order!)
            items(remaining, key = { it.exerciseId }) { ex ->
                val doneSets = state.completedSetsForExercise(ex.exerciseId)
                FilledTonalButton(
                    onClick = { onSelectActivity(ex.exerciseId) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        iconColor = accent
                    ),
                    icon = {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_wear_fitness),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    label = {
                        Text(
                            text = ex.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    secondaryLabel = {
                        Text(
                            text = "$doneSets/${ex.targetSets} · ${ex.repRangeLabel}r · ${ex.unit.format(ex.weight)}",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }

            // Completed exercises tucked cleanly below (still tappable for an extra bonus set)
            items(completed, key = { "done_${it.exerciseId}" }) { ex ->
                val doneSets = state.completedSetsForExercise(ex.exerciseId)
                FilledTonalButton(
                    onClick = { onSelectActivity(ex.exerciseId) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = Color(0xFF133A27),
                        contentColor = Color(0xFFD6FDE6),
                        secondaryContentColor = Color(0xFF8FE9B8),
                        iconColor = Color(0xFF5EE89D)
                    ),
                    icon = {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_wear_check),
                            contentDescription = "Done",
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text(
                            text = ex.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    secondaryLabel = {
                        Text(
                            text = "$doneSets/${ex.targetSets} done · Tap for bonus",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }

            // Pick ANY Other Exercise / Cardio Outside Current Plan!
            if (otherCatalogExercises.isNotEmpty() || state.plan?.isCustomWorkout == true) {
                item(key = "toggle_other_exercises") {
                    FilledTonalButton(
                        onClick = { showOtherExercises = !showOtherExercises },
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec),
                        transformation = SurfaceTransformation(transformationSpec),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = Color(0xFF1A3A4F),
                            contentColor = Color(0xFFD9F3FF),
                            iconColor = Color(0xFF56CCF2)
                        ),
                        icon = {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_wear_add),
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                        },
                        label = {
                            Text(
                                text = if (showOtherExercises) "Hide Other Exercises" else "Pick Any Other Exercise",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }

                if (showOtherExercises) {
                    item(key = "other_treadmill") {
                        FilledTonalButton(
                            onClick = { onSelectActivity(DataLayerContract.ACTIVITY_ID_TREADMILL) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .transformedHeight(this, transformationSpec),
                            transformation = SurfaceTransformation(transformationSpec),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                iconColor = WearModeAccents.OnlyCardio
                            ),
                            icon = {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_wear_run),
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                            },
                            label = { Text("Incline Treadmill", maxLines = 1) },
                            secondaryLabel = { Text("Warm-up · Walk · Cool-down", maxLines = 1) }
                        )
                    }
                    if (ropesCfg == null) {
                        item(key = "other_battle_ropes") {
                            FilledTonalButton(
                                onClick = { onSelectActivity(DataLayerContract.ACTIVITY_ID_BATTLE_ROPES) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .transformedHeight(this, transformationSpec),
                                transformation = SurfaceTransformation(transformationSpec),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    iconColor = WearModeAccents.OnlyCardio
                                ),
                                icon = {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_wear_run),
                                        contentDescription = null,
                                        modifier = Modifier.size(17.dp)
                                    )
                                },
                                label = { Text("Battle Ropes", maxLines = 1) },
                                secondaryLabel = { Text("6 rds · 30s/30s", maxLines = 1) }
                            )
                        }
                    }
                    items(otherCatalogExercises, key = { "other_${it.id}" }) { spec ->
                        FilledTonalButton(
                            onClick = { onSelectActivity(spec.id) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .transformedHeight(this, transformationSpec),
                            transformation = SurfaceTransformation(transformationSpec),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                iconColor = WearModeAccents.forMode(spec.mode)
                            ),
                            icon = {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_wear_fitness),
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = spec.name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            secondaryLabel = {
                                Text(
                                    text = "${spec.mode.shortTitle} · ${spec.unit.format(spec.progressionWeights.last())}",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }

            // Quick Undo Last Set button when sets have been logged
            if (state.completedSets.isNotEmpty()) {
                item(key = "undo_last_set_picker") {
                    val lastSet = state.completedSets.last()
                    FilledTonalButton(
                        onClick = onUndoLastSet,
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec),
                        transformation = SurfaceTransformation(transformationSpec),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = Color(0xFF422C63),
                            contentColor = Color(0xFFEDE0FF),
                            iconColor = Color(0xFFCBB2FF)
                        ),
                        icon = {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_wear_undo),
                                contentDescription = "Undo last set",
                                modifier = Modifier.size(17.dp)
                            )
                        },
                        label = { Text("Undo Last Set", maxLines = 1) },
                        secondaryLabel = {
                            Text(
                                text = "${lastSet.exerciseName} · S${lastSet.setNumber} (${lastSet.actualReps}r)",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }

            // Finish & Save / Options CTA at bottom
            item(key = "finish_workout_cta") {
                Button(
                    onClick = onFinishWorkout,
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (remaining.isEmpty() && exercises.isNotEmpty()) {
                            Color(0xFF1F7A4D)
                        } else {
                            MaterialTheme.colorScheme.errorContainer
                        },
                        contentColor = if (remaining.isEmpty() && exercises.isNotEmpty()) {
                            Color.White
                        } else {
                            MaterialTheme.colorScheme.onErrorContainer
                        }
                    ),
                    label = {
                        Text(
                            text = "Workout Options",
                            fontWeight = FontWeight.Bold
                        )
                    }
                )
            }
        }
    }
}
