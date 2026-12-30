package com.kinetix.pulse.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.FilledTonalIconButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.kinetix.pulse.R
import com.kinetix.pulse.service.WearWorkoutUiState
import com.kinetix.pulse.shared.model.UnitFormatter
import com.kinetix.pulse.shared.model.WorkoutMode
import com.kinetix.pulse.ui.WearModeAccents
import com.kinetix.pulse.ui.components.WearCircularPillRing
import kotlin.math.roundToInt

/**
 * Native Material 3 Expressive Strength screen for Google Pixel Watch 4:
 * Uses a non-overlapping Column layout (`weight(1f)` content above `EdgeButtonSize.ExtraSmall`)
 * so the bottom `Done Set` button can NEVER cover `End workout` or rep metrics on any round dial size.
 */
@Composable
fun WearStrengthScreen(
    state: WearWorkoutUiState,
    isAmbient: Boolean,
    onAdjustReps: (Int) -> Unit,
    onAdjustWeight: (Double) -> Unit,
    onCompleteSet: () -> Unit,
    onFinishWorkout: () -> Unit
) {
    val exercise = state.currentExercise
    val targetReps = exercise?.targetReps ?: 12
    val repRangeLabel = exercise?.repRangeLabel ?: "$targetReps"
    val totalSets = exercise?.targetSets ?: 3
    val weightText = exercise?.let { it.unit.format(it.weight) } ?: "--"
    val weightStep = exercise?.unit?.defaultStep ?: 2.0
    val exerciseName = exercise?.name ?: state.mode.displayName
    var editingWeight by remember(exercise?.exerciseId, state.currentSetNumber) { mutableStateOf(false) }

    val accent = if (isAmbient) Color.White else WearModeAccents.forMode(state.mode)
    val setProgress = (state.currentSetNumber.toFloat() / totalSets.coerceAtLeast(1).toFloat()).coerceIn(0.08f, 1f)

    Box(modifier = Modifier.fillMaxSize()) {
        WearCircularPillRing(
            progress = setProgress,
            accentColor = accent,
            isAmbient = isAmbient
        )

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(
                        top = 26.dp,
                        bottom = if (isAmbient) 18.dp else 4.dp,
                        start = 18.dp,
                        end = 18.dp
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceEvenly
            ) {
                // Exercise header with tappable per-set weight override
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "SET ${state.currentSetNumber}/$totalSets · ${repRangeLabel}r",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = accent,
                        maxLines = 1
                    )
                    Text(
                        text = exerciseName,
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    if (!isAmbient && editingWeight && exercise != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            FilledTonalIconButton(
                                onClick = { onAdjustWeight(-weightStep) },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_wear_remove),
                                    contentDescription = "Decrease weight",
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                            Text(
                                text = weightText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                fontWeight = FontWeight.Bold,
                                color = accent,
                                modifier = Modifier.clickable { editingWeight = false }
                            )
                            FilledTonalIconButton(
                                onClick = { onAdjustWeight(weightStep) },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_wear_add),
                                    contentDescription = "Increase weight",
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    } else {
                        Text(
                            text = if (!isAmbient && exercise != null) "$weightText  ✎" else weightText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = if (!isAmbient && exercise != null) {
                                Modifier
                                    .clickable { editingWeight = true }
                                    .padding(horizontal = 6.dp, vertical = 1.dp)
                            } else {
                                Modifier
                            }
                        )
                    }
                }

                // Central Rep Counter with crisp - / + buttons
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!isAmbient) {
                        FilledTonalIconButton(
                            onClick = { onAdjustReps(-1) },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_wear_remove),
                                contentDescription = "Minus 1 rep",
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "${state.currentReps}",
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontSize = 26.sp,
                                lineHeight = 28.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "TARGET $repRangeLabel REPS",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (!isAmbient) {
                        FilledTonalIconButton(
                            onClick = { onAdjustReps(1) },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_wear_add),
                                contentDescription = "Plus 1 rep",
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }

                if (!isAmbient) {
                    Text(
                        text = "End workout",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clickable(onClick = onFinishWorkout)
                            .padding(horizontal = 10.dp, vertical = 2.dp)
                    )
                }
            }

            if (!isAmbient) {
                EdgeButton(
                    onClick = onCompleteSet,
                    buttonSize = EdgeButtonSize.ExtraSmall,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = Color(0xFF0A1410)
                    )
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_wear_check),
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    Text(
                        text = "Log Set (${state.currentReps})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun WearRestScreen(
    state: WearWorkoutUiState,
    isAmbient: Boolean,
    onAdjustRest: (Int) -> Unit,
    onSkipRest: () -> Unit
) {
    val totalRest = state.restDurationSeconds.coerceAtLeast(1)
    // Fill the circular pill from 0% -> 100% as the break countdown progresses
    val fillProgress = ((totalRest - state.restSecondsRemaining).toFloat() / totalRest.toFloat()).coerceIn(0f, 1f)
    val exercise = state.currentExercise
    val nextUpLabel = if (exercise != null && state.completedSetsForExercise(exercise.exerciseId) < exercise.targetSets) {
        "${exercise.name} · Set ${state.completedSetsForExercise(exercise.exerciseId) + 1}"
    } else {
        "Pick Next Activity"
    }

    Box(modifier = Modifier.fillMaxSize()) {
        WearCircularPillRing(
            progress = fillProgress,
            accentColor = if (isAmbient) Color.White else MaterialTheme.colorScheme.primary,
            isAmbient = isAmbient
        )

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(
                        top = 26.dp,
                        bottom = if (isAmbient) 18.dp else 4.dp,
                        start = 16.dp,
                        end = 16.dp
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceEvenly
            ) {
                Text(
                    text = "REST · ${UnitFormatter.formatRestDuration(totalRest)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.primary
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!isAmbient) {
                        FilledTonalIconButton(
                            onClick = { onAdjustRest(-15) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_wear_remove),
                                contentDescription = "Minus 15s rest",
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Text(
                        text = UnitFormatter.formatRestDuration(state.restSecondsRemaining),
                        style = MaterialTheme.typography.displayMedium.copy(
                            fontSize = 32.sp,
                            lineHeight = 34.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        fontWeight = FontWeight.Bold
                    )
                    if (!isAmbient) {
                        FilledTonalIconButton(
                            onClick = { onAdjustRest(15) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_wear_add),
                                contentDescription = "Plus 15s rest",
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (nextUpLabel != null) {
                        Text(
                            text = "Next: $nextUpLabel",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                    if (state.heartRateBpm > 0) {
                        Text(
                            text = "${state.heartRateBpm} bpm",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = WearModeAccents.OnlyCardio
                        )
                    }
                }
            }

            if (!isAmbient) {
                EdgeButton(
                    onClick = onSkipRest,
                    buttonSize = EdgeButtonSize.ExtraSmall,
                    colors = ButtonDefaults.filledTonalButtonColors()
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_wear_skip),
                        contentDescription = "Skip rest",
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    Text("Skip", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}
