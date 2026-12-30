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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.kinetix.pulse.service.WearWorkoutUiState
import com.kinetix.pulse.ui.WearModeAccents
import com.kinetix.pulse.ui.components.WearCircularPillRing
import kotlin.math.roundToInt

/**
 * Material 3 Expressive Battle Ropes HIIT Interval screen for Google Pixel Watch 4.
 * Non-overlapping Column layout (`weight(1f)` content above `EdgeButtonSize.ExtraSmall`).
 */
@Composable
fun WearBattleRopesScreen(
    state: WearWorkoutUiState,
    isAmbient: Boolean,
    onFinishWorkout: () -> Unit
) {
    val cfg = state.battleRopesConfig
    val phaseTotal = (if (state.battleRopesWorking) cfg?.workSeconds else cfg?.restSeconds) ?: 30
    // Fill the circular pill from 0% -> 100% as the interval counts down
    val fillProgress = ((phaseTotal - state.battleRopesSecondsRemaining).toFloat() / phaseTotal.coerceAtLeast(1).toFloat())
        .coerceIn(0f, 1f)

    val accent = when {
        isAmbient -> Color.White
        state.battleRopesWorking -> WearModeAccents.OnlyCardio
        else -> MaterialTheme.colorScheme.primary
    }

    Box(modifier = Modifier.fillMaxSize()) {
        WearCircularPillRing(
            progress = fillProgress,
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
                        text = "BATTLE ROPES",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = accent
                    )
                    Text(
                        text = "ROUND ${state.battleRopesRound}/${state.battleRopesTotalRounds}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        fontWeight = FontWeight.Bold
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${state.battleRopesSecondsRemaining}s",
                        style = MaterialTheme.typography.displayMedium.copy(
                            fontSize = 36.sp,
                            lineHeight = 38.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                    Text(
                        text = if (state.battleRopesWorking) "GO · WORK" else "RECOVER · REST",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    RopeStat("HR", if (state.heartRateBpm > 0) "${state.heartRateBpm}" else "--")
                    RopeStat("KCAL", "${state.activeCalories.roundToInt()}")
                }
            }

            if (!isAmbient) {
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
}

@Composable
private fun RopeStat(label: String, value: String) {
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
