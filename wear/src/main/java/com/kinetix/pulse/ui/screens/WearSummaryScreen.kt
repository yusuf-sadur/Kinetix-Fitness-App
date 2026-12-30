package com.kinetix.pulse.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import com.kinetix.pulse.shared.logic.CalorieAndTimerEngine
import com.kinetix.pulse.shared.model.UnitFormatter
import com.kinetix.pulse.shared.model.WorkoutMode
import com.kinetix.pulse.shared.model.WorkoutSummaryPayload
import kotlin.math.roundToInt

@Composable
fun WearSummaryScreen(
    summary: WorkoutSummaryPayload,
    syncedToPhone: Boolean,
    onDone: () -> Unit
) {
    val listState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()

    ScreenScaffold(
        scrollState = listState,
        edgeButton = {
            EdgeButton(
                onClick = onDone,
                buttonSize = EdgeButtonSize.Small
            ) {
                Text("Done")
            }
        }
    ) { contentPadding ->
        TransformingLazyColumn(
            state = listState,
            contentPadding = contentPadding
        ) {
            item(key = "header") {
                ListHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Completed",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${summary.totalCaloriesBurned.roundToInt()} kcal",
                            style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            item(key = "details_card") {
                Card(
                    onClick = {},
                    enabled = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        StatLine("Time", CalorieAndTimerEngine.formatTimer(summary.durationSeconds))
                        if (summary.completedSets.isNotEmpty()) {
                            StatLine("Sets", "${summary.completedSets.size} logged")
                        }
                        if (summary.mode == WorkoutMode.CARDIO_SWIMMING || summary.swimMeters > 0 || summary.swimLaps > 0) {
                            StatLine("Distance", "${summary.swimMeters}m")
                            StatLine("Laps", "${summary.swimLaps} × ${summary.poolLengthMeters}m")
                            if (summary.swimStrokes > 0) {
                                StatLine("Strokes", "${summary.swimStrokes}")
                            }
                        }
                        if (summary.treadmillCompleted) {
                            StatLine("Incline", "${summary.treadmillInclinePercent}% · ${UnitFormatter.formatSpeedDual(summary.treadmillSpeedKmh)}")
                        }
                        if (summary.battleRopesCompleted) {
                            StatLine("Ropes", "${summary.battleRopesRounds} rounds")
                        }
                        if (summary.totalSteps > 0) {
                            StatLine("Steps", "${summary.totalSteps}")
                        }
                        if (summary.avgHeartRateBpm > 0) {
                            StatLine("Avg HR", "${summary.avgHeartRateBpm} bpm")
                        }
                    }
                }
            }

            item(key = "sync_status") {
                Text(
                    text = if (syncedToPhone) "Synced to phone ✓" else "Syncing to phone...",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (syncedToPhone) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun StatLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.Bold)
    }
}
