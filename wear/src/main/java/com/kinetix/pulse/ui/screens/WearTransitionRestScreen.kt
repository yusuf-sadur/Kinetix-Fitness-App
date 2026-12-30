package com.kinetix.pulse.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.kinetix.pulse.service.WearStage
import com.kinetix.pulse.service.WearWorkoutUiState
import com.kinetix.pulse.shared.logic.CalorieAndTimerEngine
import com.kinetix.pulse.ui.WearModeAccents
import com.kinetix.pulse.ui.components.WearCircularPillRing
import kotlin.math.roundToInt

/**
 * Post-Treadmill Transition Rest screen on Pixel Watch 4:
 * Non-overlapping Column layout (`weight(1f)` content above `EdgeButtonSize.ExtraSmall`).
 */
@Composable
fun WearTransitionRestScreen(
    state: WearWorkoutUiState,
    isAmbient: Boolean,
    onStartNextPhase: () -> Unit
) {
    val nextIsRopes = state.transitionNextStage == WearStage.BATTLE_ROPES_ACTIVE
    val accent = when {
        isAmbient -> Color.White
        nextIsRopes -> WearModeAccents.OnlyCardio
        else -> MaterialTheme.colorScheme.primary
    }
    val ringProgress = ((state.transitionRestSeconds % 60) / 60f).coerceIn(0.05f, 1f)
    val treadmillTrackedSec = maxOf(state.treadmillCompletedDurationSeconds, state.treadmillElapsedSeconds)
    val nextCtaLabel = if (nextIsRopes) {
        "Start Ropes"
    } else {
        when (state.plan?.splitTag) {
            "UPPER_A" -> "Start Upper A"
            "UPPER_B" -> "Start Upper B"
            else -> "Start Lifts"
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        WearCircularPillRing(
            progress = ringProgress,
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
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "TREADMILL · ${CalorieAndTimerEngine.formatTimer(treadmillTrackedSec.toLong())}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = WearModeAccents.UpperBody,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = if (nextIsRopes) "NEXT: BATTLE ROPES" else "NEXT: STRENGTH",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = CalorieAndTimerEngine.formatTimer(state.transitionRestSeconds.toLong()),
                        style = MaterialTheme.typography.displayMedium.copy(
                            fontSize = 34.sp,
                            lineHeight = 36.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                    Text(
                        text = "REST TIME TAKEN",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    TransitionStat("HR", if (state.heartRateBpm > 0) "${state.heartRateBpm}" else "--")
                    TransitionStat("KCAL", "${state.activeCalories.roundToInt()}")
                }
            }

            if (!isAmbient) {
                EdgeButton(
                    onClick = onStartNextPhase,
                    buttonSize = EdgeButtonSize.ExtraSmall,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = Color(0xFF061B14)
                    )
                ) {
                    Text(
                        text = nextCtaLabel,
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
private fun TransitionStat(label: String, value: String) {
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
