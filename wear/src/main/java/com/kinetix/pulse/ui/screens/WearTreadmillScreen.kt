package com.kinetix.pulse.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.kinetix.pulse.shared.logic.CalorieAndTimerEngine
import com.kinetix.pulse.shared.logic.TreadmillPhase
import com.kinetix.pulse.shared.model.UnitFormatter
import com.kinetix.pulse.ui.WearModeAccents
import com.kinetix.pulse.ui.components.WearCircularPillRing
import kotlin.math.roundToInt

/**
 * Material 3 Expressive 42-Min Incline Treadmill screen on Pixel Watch 4:
 * Uses a non-overlapping Column layout (`weight(1f)` content above `EdgeButtonSize.ExtraSmall`)
 * so bottom actions never block live stats or phase transition controls.
 */
@Composable
fun WearTreadmillScreen(
    state: WearWorkoutUiState,
    isAmbient: Boolean,
    onAdjustSpeed: (Double) -> Unit,
    onFinishTreadmillToRest: () -> Unit,
    onFinishWorkout: () -> Unit
) {
    val isWarmup = state.treadmillPhase == TreadmillPhase.WARMUP
    val isCooldown = state.treadmillPhase == TreadmillPhase.COOLDOWN
    val accent = when {
        isAmbient -> Color.White
        isWarmup -> WearModeAccents.Swimming
        isCooldown -> Color(0xFF5EE89D)
        else -> WearModeAccents.OnlyCardio
    }
    val totalSec = state.treadmillConfig.totalSeconds.coerceAtLeast(1)
    val overallProgress = (state.treadmillElapsedSeconds.toFloat() / totalSec.toFloat()).coerceIn(0f, 1f)
    val hasNextStage = state.plan?.isCustomWorkout == true || state.hasStrengthExercises || state.battleRopesConfig != null

    Box(modifier = Modifier.fillMaxSize()) {
        WearCircularPillRing(
            progress = overallProgress,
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
                        start = 16.dp,
                        end = 16.dp
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceEvenly
            ) {
                // Phase header
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = when {
                            isWarmup -> "WARM-UP · ${state.treadmillTargetInclineDisplay}"
                            isCooldown -> "COOL-DOWN · ${state.treadmillTargetInclineDisplay}"
                            else -> "${state.treadmillTargetInclineDisplay} INCLINE"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = accent
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (!isAmbient && !isWarmup && !isCooldown) {
                            FilledTonalIconButton(
                                onClick = { onAdjustSpeed(-0.1) },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(painter = painterResource(id = R.drawable.ic_wear_remove), contentDescription = "Slower", modifier = Modifier.size(13.dp))
                            }
                        }
                        Text(
                            text = UnitFormatter.formatSpeedDual(state.treadmillTargetSpeedKmh),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        if (!isAmbient && !isWarmup && !isCooldown) {
                            FilledTonalIconButton(
                                onClick = { onAdjustSpeed(0.1) },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(painter = painterResource(id = R.drawable.ic_wear_add), contentDescription = "Faster", modifier = Modifier.size(13.dp))
                            }
                        }
                    }
                }

                // Remaining phase timer
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = CalorieAndTimerEngine.formatTimer(state.treadmillPhaseRemainingSeconds.toLong()),
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 30.sp,
                            lineHeight = 32.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Elapsed ${CalorieAndTimerEngine.formatTimer(state.treadmillElapsedSeconds.toLong())}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Live HR, Steps & Active Calories
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    TreadmillStat("HR", if (state.heartRateBpm > 0) "${state.heartRateBpm}" else "--")
                    TreadmillStat("STEPS", "${state.steps}")
                    TreadmillStat("KCAL", "${state.activeCalories.roundToInt()}")
                }

                if (!isAmbient && hasNextStage) {
                    Text(
                        text = "End workout",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clickable(onClick = onFinishWorkout)
                            .padding(horizontal = 8.dp, vertical = 1.dp)
                    )
                }
            }

            if (!isAmbient) {
                if (hasNextStage) {
                    EdgeButton(
                        onClick = onFinishTreadmillToRest,
                        buttonSize = EdgeButtonSize.ExtraSmall,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accent,
                            contentColor = Color(0xFF0A1410)
                        )
                    ) {
                        Text(
                            text = if (state.hasStrengthExercises) "Done → Pick" else "Done → Ropes",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                } else {
                    EdgeButton(
                        onClick = onFinishWorkout,
                        buttonSize = EdgeButtonSize.ExtraSmall,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        )
                    ) {
                        Text("End", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        // High-contrast Material 3 Expressive phase transition alert
        AnimatedVisibility(
            visible = state.showTreadmillTransitionFlash && !isAmbient,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(if (isCooldown) Color(0xFF5EE89D) else WearModeAccents.OnlyCardio)
                    .padding(18.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (isCooldown) "LOWER INCLINE" else "RAISE INCLINE",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF141210)
                    )
                    Text(
                        text = if (isCooldown) "COOL-DOWN" else "${state.treadmillConfig.mainInclinePercent}% WALK",
                        style = MaterialTheme.typography.displaySmall.copy(fontSize = 30.sp),
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF141210)
                    )
                    Spacer(modifier = Modifier.size(2.dp))
                    Text(
                        text = if (isCooldown) {
                            "${state.treadmillConfig.cooldownInclineRange} · ${state.treadmillConfig.cooldownMinutes}m"
                        } else {
                            "${UnitFormatter.formatSpeedDual(state.treadmillConfig.mainSpeedKmh)} · ${state.treadmillConfig.mainBlockMinutes}m"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF141210),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun TreadmillStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 11.sp,
                fontFeatureSettings = "tnum"
            ),
            fontWeight = FontWeight.Bold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
