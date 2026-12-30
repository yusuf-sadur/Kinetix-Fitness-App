package com.kinetix.pulse.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kinetix.pulse.shared.logic.CalorieAndTimerEngine
import com.kinetix.pulse.shared.model.UnitFormatter
import com.kinetix.pulse.shared.model.WorkoutMode
import com.kinetix.pulse.shared.model.WorkoutSummaryPayload
import com.kinetix.pulse.ui.rememberYskHaptics
import kotlin.math.roundToInt

@Composable
fun WorkoutSummaryScreen(
    summary: WorkoutSummaryPayload,
    onDone: () -> Unit
) {
    val haptics = rememberYskHaptics()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "summary_hero") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = "${summary.mode.displayName} Complete",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${summary.totalCaloriesBurned.roundToInt()} kcal",
                        style = MaterialTheme.typography.displayMedium
                    )
                    Text(
                        text = "Marked complete for today & synced to Health Connect",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                }
            }
        }

        item(key = "metrics_row_1") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SummaryTile(
                    label = "Duration",
                    value = CalorieAndTimerEngine.formatTimer(summary.durationSeconds),
                    modifier = Modifier.weight(1f)
                )
                SummaryTile(
                    label = "Avg Heart Rate",
                    value = if (summary.avgHeartRateBpm > 0) "${summary.avgHeartRateBpm} bpm" else "--",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item(key = "metrics_row_2") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (summary.mode == WorkoutMode.CARDIO_SWIMMING || summary.swimMeters > 0 || summary.swimLaps > 0) {
                    SummaryTile(
                        label = "Swim Distance",
                        value = "${summary.swimMeters}m (${summary.swimLaps} laps)",
                        modifier = Modifier.weight(1f)
                    )
                    if (summary.swimStrokes > 0) {
                        SummaryTile(
                            label = "Strokes",
                            value = "${summary.swimStrokes}",
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        val pace100m = if (summary.swimMeters >= 25 && summary.durationSeconds > 0L) {
                            val secPer100 = (summary.durationSeconds.toDouble() / summary.swimMeters.toDouble() * 100.0).roundToInt()
                            "${CalorieAndTimerEngine.formatTimer(secPer100.toLong())} /100m"
                        } else "${summary.poolLengthMeters}m pool"
                        SummaryTile(
                            label = "Avg Pace",
                            value = pace100m,
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    SummaryTile(
                        label = "Sets Logged",
                        value = "${summary.completedSets.size}",
                        modifier = Modifier.weight(1f)
                    )
                    SummaryTile(
                        label = "Steps",
                        value = "${summary.totalSteps}",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (summary.treadmillCompleted) {
            val treadmillSecs = summary.treadmillWarmupSeconds + summary.treadmillMainSeconds
            item(key = "treadmill_done") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Incline Treadmill", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "${summary.treadmillInclinePercent}% incline · ${UnitFormatter.formatSpeedDual(summary.treadmillSpeedKmh)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = if (treadmillSecs > 0) CalorieAndTimerEngine.formatTimer(treadmillSecs.toLong()) else "Done",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        if (summary.transitionRestSeconds > 0) {
            item(key = "transition_rest_done") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Transition Rest", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "Recovery taken after treadmill",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = CalorieAndTimerEngine.formatTimer(summary.transitionRestSeconds.toLong()),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (summary.battleRopesCompleted) {
            item(key = "battle_ropes_done") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Battle Ropes", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "${summary.battleRopesRounds} HIIT rounds completed",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text("Done", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        if (summary.completedSets.isNotEmpty()) {
            item(key = "sets_header") {
                Text(
                    text = "Logged Sets",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            items(summary.completedSets) { setLog ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("${setLog.exerciseName} · Set ${setLog.setNumber}", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (setLog.autoDetected) "Auto-detected on watch" else "Confirmed",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "${setLog.actualReps} reps · ${setLog.unit.format(setLog.weight)}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        item(key = "done_button") {
            Spacer(modifier = Modifier.height(6.dp))
            Button(
                onClick = {
                    haptics.confirm()
                    onDone()
                },
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                Text("Done", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun SummaryTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
    }
}
