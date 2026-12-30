package com.kinetix.pulse.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kinetix.pulse.shared.datalayer.DataLayerContract
import com.kinetix.pulse.shared.logic.CalorieAndTimerEngine
import com.kinetix.pulse.shared.model.CompletedSetPayload
import com.kinetix.pulse.shared.model.PlannedExercise
import com.kinetix.pulse.shared.model.UnitFormatter
import com.kinetix.pulse.shared.model.WorkoutMode
import com.kinetix.pulse.ui.ExpressiveModeColors
import com.kinetix.pulse.ui.KinetixMobileUiState
import com.kinetix.pulse.ui.LocalActivePhase
import com.kinetix.pulse.ui.rememberYskHaptics
import kotlin.math.roundToInt

@Composable
fun ActiveWorkoutMobileScreen(
    uiState: KinetixMobileUiState,
    onTogglePause: () -> Unit,
    onUndoLastSet: () -> Unit,
    onAdjustActiveWeight: (exerciseId: String, delta: Double) -> Unit,
    onEditActiveSet: (completedAtEpochMs: Long, actualReps: Int, weight: Double, delete: Boolean) -> Unit,
    onAdvancePhase: () -> Unit,
    onSelectActivity: (String) -> Unit,
    onLogLocalSet: (PlannedExercise) -> Unit,
    onFinishWorkout: () -> Unit,
    onDiscardWorkout: () -> Unit
) {
    val haptics = rememberYskHaptics()
    val plan = uiState.activePlan
    val telemetry = uiState.liveTelemetry
    val mode = plan?.mode ?: uiState.selectedMode
    val isPaused = telemetry?.isPaused ?: uiState.isActiveWorkoutPaused
    val activeCompletedSets = remember(telemetry?.completedSets, uiState.localCompletedSets) {
        telemetry?.completedSets?.takeIf { it.isNotEmpty() } ?: uiState.localCompletedSets
    }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var showPickAnyExerciseDialog by remember { mutableStateOf(false) }
    var editingActiveSet by remember { mutableStateOf<CompletedSetPayload?>(null) }

    val elapsedSeconds = telemetry?.elapsedSeconds ?: uiState.localFallbackElapsedSeconds
    val liveHr = telemetry?.heartRateBpm ?: 0
    val liveKcal = telemetry?.activeCalories?.roundToInt()
        ?: ((elapsedSeconds / 60.0) * 10.5).roundToInt()

    val isTreadmillStage = telemetry?.isTreadmillActive
        ?: (uiState.localActivePhase == LocalActivePhase.TREADMILL)
    val isPickingActivityStage = telemetry?.isPickingActivity
        ?: (uiState.localActivePhase == LocalActivePhase.ACTIVITY_PICKER)
    val isTransitionRestStage = telemetry?.isTransitionRest
        ?: (uiState.localActivePhase == LocalActivePhase.TRANSITION_REST)
    val isBattleRopesStage = if (telemetry != null) {
        !telemetry.isTreadmillActive && !telemetry.isTransitionRest && !telemetry.isPickingActivity &&
            telemetry.battleRopesRound > 0 && telemetry.battleRopesTotalRounds > 0
    } else {
        uiState.localActivePhase == LocalActivePhase.BATTLE_ROPES
    }

    val treadmillTrackedSec = maxOf(
        telemetry?.treadmillElapsedSeconds ?: 0,
        uiState.localTreadmillElapsedSeconds
    )
    val transitionRestSec = telemetry?.transitionRestSeconds ?: uiState.localTransitionRestSeconds

    val hasStrengthExercises = plan?.isCustomWorkout == true || !plan?.exercises.isNullOrEmpty()
    val hasBattleRopes = plan?.battleRopesConfig?.enabled == true
    val hasNextAfterTreadmill = hasStrengthExercises || hasBattleRopes

    val nextPhaseName = telemetry?.nextPhaseTitle?.takeIf { it.isNotBlank() } ?: when {
        hasBattleRopes -> "Battle Ropes"
        hasStrengthExercises -> "Next Exercise"
        else -> ""
    }

    val treadmillTotalSec = plan?.treadmillConfig?.totalSeconds ?: (35 * 60)
    val treadmillRemainingSec = telemetry?.phaseRemainingSeconds
        ?: (treadmillTotalSec - treadmillTrackedSec).coerceAtLeast(0)

    val phaseHeaderLabel = telemetry?.phaseLabel ?: when {
        isPaused -> "PAUSED · ${mode.displayName}"
        isTreadmillStage -> "Treadmill Walk · Warm-up / Walk / Cool-down"
        isPickingActivityStage -> "Choose Next Activity"
        isTransitionRestStage -> "Rest Before $nextPhaseName"
        isBattleRopesStage -> "Battle Ropes · Round ${uiState.localBattleRopesRound}/${plan?.battleRopesConfig?.rounds ?: 6}"
        else -> mode.displayName
    }

    val ringProgress = when {
        telemetry?.isResting == true -> {
            val totalRest = telemetry.restDurationSeconds.coerceAtLeast(1).toFloat()
            1f - (telemetry.restSecondsRemaining / totalRest).coerceIn(0f, 1f)
        }
        isTransitionRestStage || isPickingActivityStage ->
            ((transitionRestSec % 60) / 60f).coerceIn(0.06f, 1f)
        isTreadmillStage ->
            (treadmillTrackedSec.toFloat() / treadmillTotalSec.coerceAtLeast(1).toFloat()).coerceIn(0.03f, 1f)
        isBattleRopesStage -> {
            val working = telemetry?.battleRopesWorking ?: uiState.localBattleRopesWorking
            val rem = telemetry?.phaseRemainingSeconds ?: uiState.localBattleRopesRemainingSeconds
            val totalInterval = (if (working) plan?.battleRopesConfig?.workSeconds else plan?.battleRopesConfig?.restSeconds) ?: 30
            (rem.toFloat() / totalInterval.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
        }
        telemetry != null && telemetry.targetReps > 0 ->
            (telemetry.currentReps.toFloat() / telemetry.targetReps.toFloat()).coerceIn(0f, 1f)
        else -> ((elapsedSeconds % 60L) / 60f).coerceIn(0.05f, 1f)
    }

    // Merge completed sets from watch telemetry & phone fallback
    fun completedCountFor(exerciseId: String): Int {
        val watchCount = telemetry?.completedSetsByExercise?.get(exerciseId) ?: 0
        val localCount = uiState.localCompletedSets.count { it.exerciseId == exerciseId }
        return maxOf(watchCount, localCount)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "watch_banner") {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Watch,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = uiState.watchLaunchBanner ?: "Live Workout Active",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }

        // Main Telemetry Card
        item(key = "telemetry_hero") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = phaseHeaderLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )

                    if ((isTransitionRestStage || isPickingActivityStage) && treadmillTrackedSec > 0) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFF133A27),
                            border = BorderStroke(1.dp, Color(0xFF39B97A).copy(alpha = 0.55f))
                        ) {
                            Text(
                                text = "Treadmill Done · ${CalorieAndTimerEngine.formatTimer(treadmillTrackedSec.toLong())}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFD6FDE6),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier.size(184.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            progress = { ringProgress },
                            modifier = Modifier.fillMaxSize(),
                            strokeWidth = 12.dp,
                            strokeCap = StrokeCap.Round,
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            when {
                                telemetry?.isResting == true -> {
                                    Text("Rest", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = UnitFormatter.formatRestDuration(telemetry.restSecondsRemaining),
                                        style = MaterialTheme.typography.displayMedium
                                    )
                                }
                                isPickingActivityStage -> {
                                    Text("REST TIME", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                    Text(
                                        text = CalorieAndTimerEngine.formatTimer(transitionRestSec.toLong()),
                                        style = MaterialTheme.typography.displayMedium
                                    )
                                    Text(
                                        text = "Pick next below",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                isTransitionRestStage -> {
                                    Text("REST TIME", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                    Text(
                                        text = CalorieAndTimerEngine.formatTimer(transitionRestSec.toLong()),
                                        style = MaterialTheme.typography.displayMedium
                                    )
                                    Text(
                                        text = "Next: $nextPhaseName",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                isTreadmillStage -> {
                                    Text(
                                        text = CalorieAndTimerEngine.formatTimer(treadmillRemainingSec.toLong()),
                                        style = MaterialTheme.typography.displaySmall
                                    )
                                    Text(
                                        text = "Treadmill · ${CalorieAndTimerEngine.formatTimer(treadmillTrackedSec.toLong())}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                isBattleRopesStage -> {
                                    val working = telemetry?.battleRopesWorking ?: uiState.localBattleRopesWorking
                                    val rem = telemetry?.phaseRemainingSeconds ?: uiState.localBattleRopesRemainingSeconds
                                    val round = telemetry?.battleRopesRound ?: uiState.localBattleRopesRound
                                    val totalRds = telemetry?.battleRopesTotalRounds ?: (plan?.battleRopesConfig?.rounds ?: 6)
                                    Text(
                                        text = if (working) "WORK" else "REST",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text("${rem}s", style = MaterialTheme.typography.displayMedium)
                                    Text(
                                        text = "Round $round/$totalRds",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                mode == WorkoutMode.CARDIO_SWIMMING -> {
                                    val laps = telemetry?.swimLaps ?: 0
                                    val strokes = telemetry?.swimStrokes ?: 0
                                    Text("${telemetry?.swimMeters ?: 0}m", style = MaterialTheme.typography.displayMedium)
                                    Text(
                                        text = if (strokes > 0) {
                                            "$laps laps · $strokes strokes"
                                        } else {
                                            "$laps ${if (laps == 1) "lap" else "laps"} · ${plan?.swimConfig?.poolLengthMeters ?: 25}m pool"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                telemetry != null && telemetry.currentExerciseName.isNotBlank() -> {
                                    val rangeSuffix = telemetry.targetRepRangeLabel.takeIf { it.isNotBlank() }
                                        ?: telemetry.targetReps.toString()
                                    Text("${telemetry.currentReps}", style = MaterialTheme.typography.displayMedium)
                                    Text(
                                        text = "Set ${telemetry.currentSet}/${telemetry.totalSets} · $rangeSuffix reps",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                else -> {
                                    Text(CalorieAndTimerEngine.formatTimer(elapsedSeconds), style = MaterialTheme.typography.displaySmall)
                                    Text("Elapsed", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }

                    // Pause / Resume + Undo Last Set controls (synced 2-way with Pixel Watch 4!)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                haptics.confirm()
                                onTogglePause()
                            },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isPaused) Color(0xFF1B7A4B) else Color(0xFFB56E0C),
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                        ) {
                            Icon(
                                imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = null,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isPaused) "Resume" else "Pause",
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (activeCompletedSets.isNotEmpty()) {
                            FilledTonalButton(
                                onClick = {
                                    haptics.destructive()
                                    onUndoLastSet()
                                },
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Undo,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Undo Set", maxLines = 1)
                            }
                        }
                    }

                    // Phase Transition Controls
                    if (isTreadmillStage && hasNextAfterTreadmill) {
                        FilledTonalButton(
                            onClick = {
                                haptics.confirm()
                                onAdvancePhase()
                            },
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                if (hasStrengthExercises) "Done Treadmill → Pick Next Exercise"
                                else "Done Treadmill → Rest for Battle Ropes"
                            )
                        }
                    } else if (isTransitionRestStage && nextPhaseName.isNotBlank()) {
                        Button(
                            onClick = {
                                haptics.confirm()
                                onAdvancePhase()
                            },
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Start $nextPhaseName", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                    }

                    if (!isTreadmillStage && !isTransitionRestStage && !isPickingActivityStage &&
                        telemetry?.currentExerciseName?.isNotBlank() == true
                    ) {
                        Text(
                            text = "${telemetry.currentExerciseName} · ${telemetry.currentWeightDisplay}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (telemetry?.isWaterLocked == true) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Water Lock active on watch",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        ActiveStat(
                            icon = Icons.Rounded.Favorite,
                            value = if (liveHr > 0) "$liveHr bpm" else "--",
                            label = "Heart Rate"
                        )
                        ActiveStat(
                            icon = Icons.Rounded.LocalFireDepartment,
                            value = "$liveKcal kcal",
                            label = "Active Burn"
                        )
                        ActiveStat(
                            icon = Icons.Rounded.Watch,
                            value = CalorieAndTimerEngine.formatTimer(elapsedSeconds),
                            label = "Total Time"
                        )
                    }
                }
            }
        }

        // Flexible Activity Picker (when picking next exercise/ropes — tap ANY planned OR any other exercise outside plan!)
        if (isPickingActivityStage && plan != null) {
            item(key = "picker_title") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Select next activity",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    FilledTonalButton(
                        onClick = { showPickAnyExerciseDialog = true },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Any Exercise", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            if (hasBattleRopes) {
                item(key = "picker_ropes") {
                    val cfg = plan.battleRopesConfig
                    Card(
                        onClick = { onSelectActivity(DataLayerContract.ACTIVITY_ID_BATTLE_ROPES) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Battle Ropes", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "${cfg?.rounds ?: 6} rounds · ${cfg?.workSeconds ?: 30}s work / ${cfg?.restSeconds ?: 30}s rest",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Start", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }

            val orderedForPicker = plan.exercises.sortedBy { completedCountFor(it.exerciseId) >= it.targetSets }
            items(orderedForPicker, key = { "pick_${it.exerciseId}" }) { exercise ->
                val doneSets = completedCountFor(exercise.exerciseId)
                val allDone = doneSets >= exercise.targetSets
                Card(
                    onClick = { onSelectActivity(exercise.exerciseId) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (allDone) {
                            Color(0xFF39B97A).copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                        }
                    ),
                    colors = CardDefaults.cardColors(
                        containerColor = if (allDone) Color(0xFF133A27) else MaterialTheme.colorScheme.surfaceContainer
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = exercise.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (allDone) Color(0xFFD6FDE6) else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${exercise.unit.format(exercise.weight)} · $doneSets/${exercise.targetSets} sets · ${exercise.repRangeLabel} reps",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (allDone) Color(0xFF8FE9B8) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (allDone) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Done",
                                tint = ExpressiveModeColors.Completed,
                                modifier = Modifier.size(20.dp)
                            )
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Start", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        } else if (plan != null && (plan.exercises.isNotEmpty() || plan.isCustomWorkout) && !isTreadmillStage && !isTransitionRestStage) {
            // Active Strength Exercise checklist (tap active exercise to log a set, tap another to switch, or add ANY exercise outside plan!)
            item(key = "checklist_title") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Tap active lift to log · tap others to switch",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalButton(
                        onClick = { showPickAnyExerciseDialog = true },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Other", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            items(plan.exercises, key = { it.exerciseId }) { exercise ->
                val doneSets = completedCountFor(exercise.exerciseId)
                val allDone = doneSets >= exercise.targetSets
                val isActiveLift = (telemetry?.currentExerciseName == exercise.name) ||
                    (telemetry == null && uiState.localSelectedExerciseId == exercise.exerciseId)
                Card(
                    onClick = {
                        if (isActiveLift && !allDone) {
                            haptics.confirm()
                            onLogLocalSet(exercise)
                        } else {
                            haptics.tap()
                            onSelectActivity(exercise.exerciseId)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    border = if (isActiveLift) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                    colors = CardDefaults.cardColors(
                        containerColor = when {
                            allDone -> Color(0xFF133A27)
                            isActiveLift -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            else -> MaterialTheme.colorScheme.surfaceContainer
                        }
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = exercise.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (allDone) Color(0xFFD6FDE6) else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${exercise.unit.format(exercise.weight)} · ${exercise.targetSets} × ${exercise.repRangeLabel} reps",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (allDone) Color(0xFF8FE9B8) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (isActiveLift && !allDone) "+1 Set ($doneSets/${exercise.targetSets})" else "$doneSets/${exercise.targetSets}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (allDone) ExpressiveModeColors.Completed else MaterialTheme.colorScheme.primary
                                )
                                if (allDone) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = ExpressiveModeColors.Completed,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        // Per-set manual weight override right on the active lift card (syncs live to Watch!)
                        if (isActiveLift && !allDone) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Set ${doneSets + 1} Weight",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilledTonalIconButton(
                                        onClick = {
                                            haptics.tick()
                                            onAdjustActiveWeight(exercise.exerciseId, -exercise.unit.defaultStep)
                                        },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(Icons.Rounded.Remove, contentDescription = "Decrease weight", modifier = Modifier.size(16.dp))
                                    }
                                    Text(
                                        text = exercise.unit.format(exercise.weight),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    FilledTonalIconButton(
                                        onClick = {
                                            haptics.tick()
                                            onAdjustActiveWeight(exercise.exerciseId, exercise.unit.defaultStep)
                                        },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = "Increase weight", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Logged Sets This Session (tap any set to edit reps/weight or undo it!)
        if (activeCompletedSets.isNotEmpty()) {
            item(key = "active_logged_sets_header") {
                Text(
                    text = "Logged Sets (${activeCompletedSets.size}) · Tap to edit or undo",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            items(activeCompletedSets.reversed(), key = { "logged_${it.completedAtEpochMs}_${it.setNumber}" }) { setLog ->
                Surface(
                    onClick = { editingActiveSet = setLog },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${setLog.exerciseName} · Set ${setLog.setNumber}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${setLog.actualReps} reps · ${setLog.unit.format(setLog.weight)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Edit set",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }

        item(key = "finish_cta") {
            Spacer(modifier = Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = {
                        haptics.confirm()
                        onFinishWorkout()
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Finish & Save Workout", style = MaterialTheme.typography.titleMedium)
                }

                OutlinedButton(
                    onClick = {
                        haptics.destructive()
                        showDiscardDialog = true
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Discard Workout", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }

    if (showPickAnyExerciseDialog) {
        val plannedIds = plan?.exercises?.map { it.exerciseId }?.toSet().orEmpty()
        val otherExercises = uiState.allExercises.filter { it.id !in plannedIds }
        AlertDialog(
            onDismissRequest = { showPickAnyExerciseDialog = false },
            title = { Text("Pick Any Activity", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Jump straight into any exercise or cardio outside your current plan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        onClick = {
                            showPickAnyExerciseDialog = false
                            onSelectActivity(DataLayerContract.ACTIVITY_ID_TREADMILL)
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Incline Treadmill Walk", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("Warm-up · Walk · Cool-down", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = ExpressiveModeColors.OnlyCardio)
                        }
                    }
                    Surface(
                        onClick = {
                            showPickAnyExerciseDialog = false
                            onSelectActivity(DataLayerContract.ACTIVITY_ID_BATTLE_ROPES)
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Battle Ropes HIIT", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("6 rounds · 30s work / 30s rest", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = ExpressiveModeColors.OnlyCardio)
                        }
                    }
                    otherExercises.forEach { entity ->
                        Surface(
                            onClick = {
                                showPickAnyExerciseDialog = false
                                onSelectActivity(entity.id)
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entity.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = "${entity.mode.displayName} · ${entity.unit.format(entity.currentWeight)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPickAnyExerciseDialog = false }) { Text("Close") }
            }
        )
    }

    editingActiveSet?.let { target ->
        var editedReps by remember(target.completedAtEpochMs) { mutableIntStateOf(target.actualReps) }
        var editedWeight by remember(target.completedAtEpochMs) { mutableDoubleStateOf(target.weight) }
        val step = target.unit.defaultStep
        AlertDialog(
            onDismissRequest = { editingActiveSet = null },
            title = { Text("Edit ${target.exerciseName} · S${target.setNumber}", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Reps", style = MaterialTheme.typography.titleSmall)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FilledTonalIconButton(
                                onClick = { editedReps = (editedReps - 1).coerceAtLeast(1) },
                                modifier = Modifier.size(34.dp)
                            ) { Icon(Icons.Rounded.Remove, contentDescription = "Less reps", modifier = Modifier.size(16.dp)) }
                            Text("$editedReps", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            FilledTonalIconButton(
                                onClick = { editedReps = (editedReps + 1).coerceAtMost(100) },
                                modifier = Modifier.size(34.dp)
                            ) { Icon(Icons.Rounded.Add, contentDescription = "More reps", modifier = Modifier.size(16.dp)) }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Weight", style = MaterialTheme.typography.titleSmall)
                            Text(target.unit.format(editedWeight), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FilledTonalIconButton(
                                onClick = { editedWeight = (editedWeight - step).coerceAtLeast(0.0) },
                                modifier = Modifier.size(34.dp)
                            ) { Icon(Icons.Rounded.Remove, contentDescription = "Less weight", modifier = Modifier.size(16.dp)) }
                            FilledTonalIconButton(
                                onClick = { editedWeight = (editedWeight + step).coerceAtMost(500.0) },
                                modifier = Modifier.size(34.dp)
                            ) { Icon(Icons.Rounded.Add, contentDescription = "More weight", modifier = Modifier.size(16.dp)) }
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            val ts = target.completedAtEpochMs
                            editingActiveSet = null
                            onEditActiveSet(ts, editedReps, editedWeight, true)
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Undo / Remove This Set")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val ts = target.completedAtEpochMs
                        editingActiveSet = null
                        onEditActiveSet(ts, editedReps, editedWeight, false)
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingActiveSet = null }) { Text("Cancel") }
            }
        )
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("Discard Workout?") },
            text = {
                Text("This cancels the active workout on both your phone and Pixel Watch without saving it.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onDiscardWorkout()
                    }
                ) {
                    Text("Discard", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text("Keep Going")
                }
            }
        )
    }
}

@Composable
private fun ActiveStat(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: String,
    label: String
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
