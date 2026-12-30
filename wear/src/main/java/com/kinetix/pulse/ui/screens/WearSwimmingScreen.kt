package com.kinetix.pulse.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.FilledTonalIconButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ProgressIndicatorDefaults
import androidx.wear.compose.material3.Text
import com.kinetix.pulse.R
import com.kinetix.pulse.service.WearWorkoutUiState
import com.kinetix.pulse.shared.logic.CalorieAndTimerEngine
import com.kinetix.pulse.ui.WearModeAccents
import com.kinetix.pulse.ui.components.WearCircularPillRing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Material 3 Expressive 25-Meter Pool Swimming tracker with Automatic Water Lock:
 * - Immediate touch lock overlay blocks all stray water touches.
 * - Unlock requires a 2-second press-and-hold on the hardware stem/button OR the bottom unlock ring.
 */
@Composable
fun WearSwimmingScreen(
    state: WearWorkoutUiState,
    stemUnlockProgress: Float,
    isAmbient: Boolean,
    onUnlockWaterLock: () -> Unit,
    onRelockWaterLock: () -> Unit,
    onAddManualLap: () -> Unit,
    onFinishSwim: () -> Unit
) {
    var ringHoldProgress by remember { mutableFloatStateOf(0f) }
    val unlockProgress = maxOf(stemUnlockProgress, ringHoldProgress).coerceIn(0f, 1f)
    val coroutineScope = rememberCoroutineScope()

    val accent = when {
        isAmbient -> Color.White
        unlockProgress > 0.03f -> MaterialTheme.colorScheme.primary
        else -> WearModeAccents.Swimming
    }

    val isHoldingUnlock = state.isWaterLocked && unlockProgress > 0.02f
    val ringProgress = if (isHoldingUnlock) {
        unlockProgress
    } else {
        ((state.swimLaps % 20) / 20f).coerceAtLeast(0.06f)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        WearCircularPillRing(
            progress = ringProgress,
            accentColor = accent,
            isAmbient = isAmbient,
            smoothAnimate = !isHoldingUnlock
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
                        bottom = if (state.isWaterLocked) 52.dp else 4.dp,
                        start = 16.dp,
                        end = 16.dp
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceEvenly
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        painter = painterResource(
                            id = if (state.isWaterLocked) R.drawable.ic_wear_lock else R.drawable.ic_wear_lock_open
                        ),
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = if (state.isWaterLocked) "WATER LOCK · 25M" else "25M POOL",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = accent
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${state.swimMeters}m",
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 29.sp,
                            lineHeight = 31.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (state.swimStrokes > 0) {
                            "${state.swimLaps} ${if (state.swimLaps == 1) "lap" else "laps"} · ${state.swimStrokes} strokes"
                        } else {
                            "${state.swimLaps} ${if (state.swimLaps == 1) "lap" else "laps"} · ${state.poolLengthMeters}m pool"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = accent
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    SwimStat("ELAPSED", CalorieAndTimerEngine.formatTimer(state.elapsedSeconds))
                    SwimStat("KCAL", "${state.activeCalories.roundToInt()}")
                    SwimStat("HR", if (state.heartRateBpm > 0) "${state.heartRateBpm}" else "--")
                }

                if (!state.isWaterLocked && !isAmbient) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalIconButton(
                            onClick = onRelockWaterLock,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(painter = painterResource(id = R.drawable.ic_wear_lock), contentDescription = "Re-lock Water Lock", modifier = Modifier.size(14.dp))
                        }
                        FilledTonalIconButton(
                            onClick = onAddManualLap,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(painter = painterResource(id = R.drawable.ic_wear_add), contentDescription = "Add 25m lap", modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }

            if (!state.isWaterLocked && !isAmbient) {
                EdgeButton(
                    onClick = onFinishSwim,
                    buttonSize = EdgeButtonSize.ExtraSmall,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    )
                ) {
                    Text("End Swim", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        // AUTOMATIC WATER LOCK TOUCH SHIELD (blocks all accidental water taps)
        if (state.isWaterLocked && !isAmbient) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            waitForUpOrCancellation()
                        }
                    },
                contentAlignment = Alignment.BottomCenter
            ) {
                Column(
                    modifier = Modifier.padding(bottom = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    val holdJob = coroutineScope.launch {
                                        val steps = 20
                                        val stepMs = 100L // 20 * 100ms = 2.0 seconds exact
                                        for (i in 1..steps) {
                                            delay(stepMs)
                                            ringHoldProgress = i.toFloat() / steps.toFloat()
                                        }
                                        ringHoldProgress = 0f
                                        onUnlockWaterLock()
                                    }
                                    try {
                                        waitForUpOrCancellation()
                                    } finally {
                                        holdJob.cancel()
                                        ringHoldProgress = 0f
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            progress = { unlockProgress },
                            modifier = Modifier.fillMaxSize(),
                            strokeWidth = 3.dp,
                            colors = ProgressIndicatorDefaults.colors(
                                indicatorColor = MaterialTheme.colorScheme.primary,
                                trackColor = Color.Transparent
                            )
                        )
                        Icon(
                            painter = painterResource(id = R.drawable.ic_wear_lock),
                            contentDescription = "Hold 2s to unlock",
                            tint = accent,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = if (unlockProgress > 0.05f) {
                            "Unlocking ${(unlockProgress * 100).roundToInt()}%"
                        } else {
                            "Hold stem/ring 2s"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun SwimStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
