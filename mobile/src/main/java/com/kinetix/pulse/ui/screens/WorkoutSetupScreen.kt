package com.kinetix.pulse.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Pool
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kinetix.pulse.shared.data.ExerciseSeedData
import com.kinetix.pulse.shared.logic.CalorieAndTimerEngine
import com.kinetix.pulse.shared.model.BattleRopesConfig
import com.kinetix.pulse.shared.model.PlannedExercise
import com.kinetix.pulse.shared.model.TreadmillConfig
import com.kinetix.pulse.shared.model.UnitFormatter
import com.kinetix.pulse.shared.model.UpperBodySplit
import com.kinetix.pulse.shared.model.WeightUnit
import com.kinetix.pulse.shared.model.WorkoutMode
import com.kinetix.pulse.ui.ExpressiveModeColors
import com.kinetix.pulse.ui.KinetixMobileUiState
import com.kinetix.pulse.ui.components.ExerciseAnatomyDialog
import com.kinetix.pulse.ui.components.WorkoutDayAnatomyDialog
import com.kinetix.pulse.ui.rememberYskHaptics
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutSetupScreen(
    uiState: KinetixMobileUiState,
    onBack: () -> Unit,
    onSelectUpperSplit: (UpperBodySplit) -> Unit,
    onToggleTreadmill: (Boolean) -> Unit,
    onUpdateTreadmillSpeed: (Double) -> Unit,
    onAdjustTreadmillWarmup: (Int) -> Unit,
    onAdjustTreadmillMain: (Int) -> Unit,
    onAdjustTreadmillCooldown: (Int) -> Unit,
    onAdjustTreadmillIncline: (Int) -> Unit,
    onAddExerciseToSetup: (String) -> Unit,
    onRemoveExerciseFromSetup: (String) -> Unit,
    onToggleBattleRopes: (Boolean) -> Unit,
    onToggleCardioCoreFinisher: (Boolean) -> Unit,
    onAdjustBattleRopesRounds: (Int) -> Unit,
    onAdjustBattleRopesWork: (Int) -> Unit,
    onAdjustBattleRopesRest: (Int) -> Unit,
    onCompleteBattleRopesToday: () -> Unit,
    onAdjustSets: (String, Int) -> Unit,
    onAdjustReps: (String, Int) -> Unit,
    onAdjustWeight: (String, Double) -> Unit,
    onChangeWeightUnit: (String, WeightUnit) -> Unit,
    onAdjustRestSeconds: (String, Int) -> Unit,
    onSetRestSeconds: (String, Int) -> Unit,
    onLogSingleSetToday: (PlannedExercise) -> Unit,
    onCompleteExerciseToday: (PlannedExercise) -> Unit,
    onUndoExerciseToday: (String, WorkoutMode) -> Unit,
    onOpenExerciseHistory: (String) -> Unit,
    onStartWorkout: () -> Unit
) {
    val haptics = rememberYskHaptics()
    val mode = uiState.selectedMode
    val isCustom = uiState.isCustomSetupMode
    val isStrengthMode = isCustom || mode == WorkoutMode.UPPER_BODY || mode == WorkoutMode.LOWER_BODY
    var editingExerciseId by remember { mutableStateOf<String?>(null) }
    var anatomyExerciseId by remember { mutableStateOf<String?>(null) }
    var showDayAnatomyDialog by remember { mutableStateOf(false) }
    var showEditBattleRopesDialog by remember { mutableStateOf(false) }
    var showEditTreadmillDialog by remember { mutableStateOf(false) }
    var showAddExerciseDialog by remember { mutableStateOf(false) }
    val totalCount = if (isStrengthMode) uiState.editableExercises.size else 0
    val doneCount = if (isStrengthMode) {
        uiState.editableExercises.count { ex ->
            (uiState.completedSetsToday[ex.exerciseId] ?: 0) >= ex.targetSets
        }
    } else 0
    val isModeCompletedToday = if (isCustom) {
        false
    } else if (isStrengthMode && totalCount > 0) {
        doneCount == totalCount
    } else {
        mode in uiState.completedModesToday
    }

    val profileSummary = "${UnitFormatter.formatWeightDual(uiState.userProfile.weightKg, WeightUnit.KG)} · ${uiState.userProfile.heightCm.toInt()} cm · ${uiState.userProfile.ageYears}M"

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = when {
                                isCustom -> "Custom / Freestyle"
                                mode == WorkoutMode.UPPER_BODY -> "${mode.displayName} · ${uiState.selectedUpperSplit.label}"
                                else -> mode.displayName
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isCustom && uiState.editableExercises.isEmpty() && !uiState.includeTreadmillAddon && !uiState.battleRopesConfig.enabled) {
                                "Pick exercises now or decide as you go"
                            } else {
                                "~${uiState.estimatedCalories} kcal est." +
                                    if (totalCount > 0) " · $doneCount/$totalCount done today" else ""
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            haptics.tap()
                            onBack()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    if (!isCustom) {
                        FilledTonalIconButton(
                            onClick = {
                                haptics.tap()
                                showDayAnatomyDialog = true
                            },
                            modifier = Modifier.padding(end = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = "All muscles worked in this workout"
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 2.dp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    val canStart = !uiState.isLaunchingWorkout &&
                        (isCustom || mode != WorkoutMode.ONLY_CARDIO || uiState.includeTreadmillAddon || uiState.battleRopesConfig.enabled)
                    Button(
                        onClick = {
                            haptics.confirm()
                            onStartWorkout()
                        },
                        enabled = canStart,
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                    ) {
                        if (uiState.isLaunchingWorkout) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.5.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Launching Watch...", style = MaterialTheme.typography.titleMedium)
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            val ctaLabel = when {
                                isCustom && uiState.editableExercises.isEmpty() && !uiState.includeTreadmillAddon ->
                                    "Start Freestyle (Pick As You Go)"
                                isCustom -> "Start Custom Workout on Watch"
                                isModeCompletedToday -> "Start Another Round on Watch"
                                doneCount in 1 until totalCount -> "Continue Remaining on Watch (${totalCount - doneCount})"
                                else -> "Start Workout on Watch"
                            }
                            Text(ctaLabel, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 20.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Mode Completed Today Banner
            if (isModeCompletedToday) {
                item(key = "completed_banner") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(24.dp)
                            )
                            Column {
                                Text(
                                    text = "${mode.displayName} completed today",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Saved to Progress. You can still adjust weights or run another round.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }
            }

            // Optimal Upper Body A / B Split Selector (hidden in Custom mode)
            if (!isCustom && mode == WorkoutMode.UPPER_BODY) {
                item(key = "upper_split_selector") {
                    UpperSplitSelectorCard(
                        selectedSplit = uiState.selectedUpperSplit,
                        recommendedSplit = uiState.recommendedUpperSplit,
                        onSelectSplit = onSelectUpperSplit
                    )
                }
            }

            // Cardio / Treadmill / Battle Ropes / Swimming configuration
            when {
                isCustom -> {
                    item(key = "treadmill_custom") {
                        TreadmillSetupCard(
                            showToggle = true,
                            enabled = uiState.includeTreadmillAddon,
                            config = uiState.treadmillConfig,
                            estimatedKcal = uiState.estimatedTreadmillOnlyCalories,
                            profileText = profileSummary,
                            onToggle = onToggleTreadmill,
                            onSpeedChange = onUpdateTreadmillSpeed,
                            onCustomizeDurations = { showEditTreadmillDialog = true }
                        )
                    }
                    item(key = "battle_ropes_custom") {
                        BattleRopesSetupCard(
                            config = uiState.battleRopesConfig,
                            estimatedKcal = uiState.estimatedBattleRopesCalories,
                            isCompletedToday = uiState.battleRopesCompletedToday,
                            onToggle = onToggleBattleRopes,
                            onEditClick = { showEditBattleRopesDialog = true },
                            onMarkCompletedToday = onCompleteBattleRopesToday
                        )
                    }
                }
                mode == WorkoutMode.UPPER_BODY || mode == WorkoutMode.LOWER_BODY -> {
                    item(key = "treadmill_addon") {
                        TreadmillSetupCard(
                            showToggle = true,
                            enabled = uiState.includeTreadmillAddon,
                            config = uiState.treadmillConfig,
                            estimatedKcal = uiState.estimatedTreadmillOnlyCalories,
                            profileText = profileSummary,
                            onToggle = onToggleTreadmill,
                            onSpeedChange = onUpdateTreadmillSpeed,
                            onCustomizeDurations = { showEditTreadmillDialog = true }
                        )
                    }
                }
                mode == WorkoutMode.ONLY_CARDIO -> {
                    item(key = "treadmill_cardio") {
                        TreadmillSetupCard(
                            showToggle = true,
                            enabled = uiState.includeTreadmillAddon,
                            config = uiState.treadmillConfig,
                            estimatedKcal = uiState.estimatedTreadmillOnlyCalories,
                            profileText = profileSummary,
                            onToggle = onToggleTreadmill,
                            onSpeedChange = onUpdateTreadmillSpeed,
                            onCustomizeDurations = { showEditTreadmillDialog = true }
                        )
                    }
                    item(key = "battle_ropes_cardio") {
                        BattleRopesSetupCard(
                            config = uiState.battleRopesConfig,
                            estimatedKcal = uiState.estimatedBattleRopesCalories,
                            isCompletedToday = uiState.battleRopesCompletedToday,
                            onToggle = onToggleBattleRopes,
                            onEditClick = { showEditBattleRopesDialog = true },
                            onMarkCompletedToday = onCompleteBattleRopesToday
                        )
                    }
                    item(key = "cardio_core_finisher_toggle") {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(24.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "Optional Core Finisher",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Seated Ab Crunch Machine · 50 kg · 3 × 10–15 · 1:15",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = uiState.includeCardioCoreFinisher,
                                    onCheckedChange = {
                                        haptics.confirm()
                                        onToggleCardioCoreFinisher(it)
                                    }
                                )
                            }
                        }
                    }
                    if (uiState.includeCardioCoreFinisher && uiState.editableExercises.isNotEmpty()) {
                        items(
                            items = uiState.editableExercises,
                            key = { "cardio_core_${it.exerciseId}" },
                            contentType = { "exercise_card" }
                        ) { exercise ->
                            val completedSets = uiState.completedSetsToday[exercise.exerciseId] ?: 0
                            val isDoneToday = completedSets >= exercise.targetSets
                            ExerciseSetupCard(
                                exercise = exercise,
                                muscleHint = ExerciseSeedData.muscleHintFor(exercise.exerciseId),
                                categoryTag = ExerciseSeedData.categoryTagFor(exercise.exerciseId),
                                completedSetsToday = completedSets,
                                isDoneToday = isDoneToday,
                                onOpenEdit = { editingExerciseId = exercise.exerciseId },
                                onOpenAnatomy = { anatomyExerciseId = exercise.exerciseId },
                                onLogSingleSet = { onLogSingleSetToday(exercise) },
                                onCompleteAllSets = { onCompleteExerciseToday(exercise) },
                                onUndoDone = { onUndoExerciseToday(exercise.exerciseId, exercise.mode) }
                            )
                        }
                    }
                }
                mode == WorkoutMode.CARDIO_SWIMMING -> {
                    item(key = "swimming_setup") {
                        SwimmingSetupCard(
                            estimatedKcal = uiState.estimatedCalories,
                            profileText = profileSummary
                        )
                    }
                }
            }

            // Strength Exercises Editor with Per-Exercise Daily Completion + Add Any Exercise button
            if (isStrengthMode) {
                item(key = "exercises_header", contentType = "header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Exercises (${uiState.editableExercises.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        FilledTonalButton(
                            onClick = {
                                haptics.tap()
                                showAddExerciseDialog = true
                            },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add Exercise", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                if (isCustom && uiState.editableExercises.isEmpty()) {
                    item(key = "custom_empty_hint") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Text(
                                text = "Tap 'Add Exercise' to pre-build your list, or hit Start right away to pick any exercise live on Watch or Phone.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }

                items(
                    items = uiState.editableExercises,
                    key = { it.exerciseId },
                    contentType = { "exercise_card" }
                ) { exercise ->
                    val completedSets = uiState.completedSetsToday[exercise.exerciseId] ?: 0
                    val isDoneToday = completedSets >= exercise.targetSets

                    ExerciseSetupCard(
                        exercise = exercise,
                        muscleHint = ExerciseSeedData.muscleHintFor(exercise.exerciseId),
                        categoryTag = ExerciseSeedData.categoryTagFor(exercise.exerciseId),
                        completedSetsToday = completedSets,
                        isDoneToday = isDoneToday,
                        onOpenEdit = { editingExerciseId = exercise.exerciseId },
                        onOpenAnatomy = { anatomyExerciseId = exercise.exerciseId },
                        onLogSingleSet = { onLogSingleSetToday(exercise) },
                        onCompleteAllSets = { onCompleteExerciseToday(exercise) },
                        onUndoDone = { onUndoExerciseToday(exercise.exerciseId, exercise.mode) }
                    )
                }
            }
        }
    }

    // Full-Day Workout Muscles Anatomy Popup (Upper A, Upper B, Lower, Cardio + Ropes, Swimming)
    if (showDayAnatomyDialog) {
        WorkoutDayAnatomyDialog(
            mode = mode,
            initialUpperSplit = uiState.selectedUpperSplit,
            allowSplitToggle = mode == WorkoutMode.UPPER_BODY,
            includeCardioProtocol = uiState.includeTreadmillAddon,
            onDismiss = { showDayAnatomyDialog = false }
        )
    }

    // Muscles Worked & Form Cue Anatomy Popup (gym-machine style Front & Back body highlight)
    val anatomyExercise = anatomyExerciseId?.let { id ->
        uiState.editableExercises.firstOrNull { it.exerciseId == id }
    }
    if (anatomyExercise != null) {
        ExerciseAnatomyDialog(
            exercise = anatomyExercise,
            isCompound = ExerciseSeedData.isCompound(anatomyExercise.exerciseId),
            onDismiss = { anatomyExerciseId = null }
        )
    }

    // Tap-to-Edit Exercise Popup (Weight, Unit kg/lbs, Sets, Reps, Rest Timer + History)
    val editingExercise = editingExerciseId?.let { id ->
        uiState.editableExercises.firstOrNull { it.exerciseId == id }
    }
    if (editingExercise != null) {
        val historyCount = uiState.progressionsByExercise[editingExercise.exerciseId]?.size ?: 0
        ExerciseEditDialog(
            exercise = editingExercise,
            muscleHint = ExerciseSeedData.muscleHintFor(editingExercise.exerciseId),
            isCompound = ExerciseSeedData.isCompound(editingExercise.exerciseId),
            historyCount = historyCount,
            onAdjustWeight = { onAdjustWeight(editingExercise.exerciseId, it) },
            onChangeWeightUnit = { onChangeWeightUnit(editingExercise.exerciseId, it) },
            onAdjustSets = { onAdjustSets(editingExercise.exerciseId, it) },
            onAdjustReps = { onAdjustReps(editingExercise.exerciseId, it) },
            onAdjustRest = { onAdjustRestSeconds(editingExercise.exerciseId, it) },
            onSetRestPreset = { onSetRestSeconds(editingExercise.exerciseId, it) },
            onOpenHistory = {
                val id = editingExercise.exerciseId
                editingExerciseId = null
                onOpenExerciseHistory(id)
            },
            onDismiss = { editingExerciseId = null }
        )
    }

    // Tap-to-Edit Battle Ropes Popup
    if (showEditBattleRopesDialog) {
        BattleRopesEditDialog(
            config = uiState.battleRopesConfig,
            estimatedKcal = uiState.estimatedBattleRopesCalories,
            onAdjustRounds = onAdjustBattleRopesRounds,
            onAdjustWork = onAdjustBattleRopesWork,
            onAdjustRest = onAdjustBattleRopesRest,
            onDismiss = { showEditBattleRopesDialog = false }
        )
    }

    // Tap-to-Configure Treadmill Warm-up / Main Walk / Cool-down / Incline Dialog
    if (showEditTreadmillDialog) {
        TreadmillEditDialog(
            config = uiState.treadmillConfig,
            estimatedKcal = uiState.estimatedTreadmillOnlyCalories,
            onAdjustWarmup = onAdjustTreadmillWarmup,
            onAdjustMain = onAdjustTreadmillMain,
            onAdjustCooldown = onAdjustTreadmillCooldown,
            onAdjustIncline = onAdjustTreadmillIncline,
            onDismiss = { showEditTreadmillDialog = false }
        )
    }

    // Add / Remove Any Exercise from Full Library (for Custom or Extra Lifts!)
    if (showAddExerciseDialog) {
        val selectedIds = uiState.editableExercises.map { it.exerciseId }.toSet()
        AlertDialog(
            onDismissRequest = { showAddExerciseDialog = false },
            title = { Text("Add Exercises", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    uiState.allExercises.forEach { entity ->
                        val isAdded = entity.id in selectedIds
                        Surface(
                            onClick = {
                                if (isAdded) onRemoveExerciseFromSetup(entity.id)
                                else onAddExerciseToSetup(entity.id)
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isAdded) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            }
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
                                        text = "${entity.mode.shortTitle} · ${entity.unit.format(entity.currentWeight)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = if (isAdded) Icons.Rounded.CheckCircle else Icons.Rounded.Add,
                                    contentDescription = if (isAdded) "Added" else "Add",
                                    tint = if (isAdded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showAddExerciseDialog = false }) { Text("Done") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UpperSplitSelectorCard(
    selectedSplit: UpperBodySplit,
    recommendedSplit: UpperBodySplit,
    onSelectSplit: (UpperBodySplit) -> Unit
) {
    val splits = UpperBodySplit.entries

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Muscle-Balanced Split",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "Next: ${recommendedSplit.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                splits.forEachIndexed { index, split ->
                    SegmentedButton(
                        selected = split == selectedSplit,
                        onClick = { onSelectSplit(split) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = splits.size),
                        label = { Text(split.label) }
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = selectedSplit.focusSummary,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = selectedSplit.muscleGroups,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun BattleRopesSetupCard(
    config: BattleRopesConfig,
    estimatedKcal: Int,
    isCompletedToday: Boolean,
    onToggle: (Boolean) -> Unit,
    onEditClick: () -> Unit,
    onMarkCompletedToday: () -> Unit
) {
    Card(
        onClick = { if (config.enabled) onEditClick() },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isCompletedToday) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(ExpressiveModeColors.OnlyCardio.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = ExpressiveModeColors.OnlyCardio,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "HIIT Finisher · ${CalorieAndTimerEngine.formatTimer(config.totalSeconds.toLong())}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ExpressiveModeColors.OnlyCardio
                        )
                        Text(
                            text = "Battle Ropes",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Switch(checked = config.enabled, onCheckedChange = onToggle)
            }

            AnimatedVisibility(
                visible = config.enabled,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CleanMetricPill(
                            label = "Rounds",
                            value = "${config.rounds}",
                            modifier = Modifier.weight(1f)
                        )
                        CleanMetricPill(
                            label = "Work",
                            value = "${config.workSeconds}s",
                            modifier = Modifier.weight(1f)
                        )
                        CleanMetricPill(
                            label = "Rest",
                            value = "${config.restSeconds}s",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = "Tap to customize",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Tap card to edit · ~$estimatedKcal kcal",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        if (isCompletedToday) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Done Today",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                        } else {
                            FilledTonalButton(
                                onClick = onMarkCompletedToday,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Mark Done")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BattleRopesEditDialog(
    config: BattleRopesConfig,
    estimatedKcal: Int,
    onAdjustRounds: (Int) -> Unit,
    onAdjustWork: (Int) -> Unit,
    onAdjustRest: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Battle Ropes Settings", fontWeight = FontWeight.Bold)
                Text(
                    text = "Total ${CalorieAndTimerEngine.formatTimer(config.totalSeconds.toLong())} · ~$estimatedKcal kcal est.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DialogStepperRow(
                    label = "Rounds",
                    valueText = "${config.rounds} rounds",
                    onMinus = { onAdjustRounds(-1) },
                    onPlus = { onAdjustRounds(1) }
                )
                DialogStepperRow(
                    label = "Work Interval",
                    valueText = "${config.workSeconds}s",
                    onMinus = { onAdjustWork(-5) },
                    onPlus = { onAdjustWork(5) }
                )
                DialogStepperRow(
                    label = "Rest Interval",
                    valueText = "${config.restSeconds}s",
                    onMinus = { onAdjustRest(-5) },
                    onPlus = { onAdjustRest(5) }
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
private fun TreadmillEditDialog(
    config: TreadmillConfig,
    estimatedKcal: Int,
    onAdjustWarmup: (Int) -> Unit,
    onAdjustMain: (Int) -> Unit,
    onAdjustCooldown: (Int) -> Unit,
    onAdjustIncline: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Treadmill Walk Settings", fontWeight = FontWeight.Bold)
                Text(
                    text = "Total ${config.totalMinutes} min · ~$estimatedKcal kcal est.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DialogStepperRow(
                    label = "Warm-up (${config.warmupInclineRange})",
                    valueText = "${config.warmupMinutes} min",
                    onMinus = { onAdjustWarmup(-1) },
                    onPlus = { onAdjustWarmup(1) }
                )
                DialogStepperRow(
                    label = "Main Walk (${config.mainInclinePercent}%)",
                    valueText = "${config.mainBlockMinutes} min",
                    onMinus = { onAdjustMain(-5) },
                    onPlus = { onAdjustMain(5) }
                )
                DialogStepperRow(
                    label = "Cool-down (${config.cooldownInclineRange})",
                    valueText = "${config.cooldownMinutes} min",
                    onMinus = { onAdjustCooldown(-1) },
                    onPlus = { onAdjustCooldown(1) }
                )
                DialogStepperRow(
                    label = "Walk Incline",
                    valueText = "${config.mainInclinePercent}%",
                    onMinus = { onAdjustIncline(-1) },
                    onPlus = { onAdjustIncline(1) }
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
private fun TreadmillSetupCard(
    showToggle: Boolean,
    enabled: Boolean,
    config: TreadmillConfig,
    estimatedKcal: Int,
    profileText: String,
    onToggle: (Boolean) -> Unit,
    onSpeedChange: (Double) -> Unit,
    onCustomizeDurations: () -> Unit
) {
    val haptics = rememberYskHaptics()
    val speedKmh = config.mainSpeedKmh
    val isOptimal = abs(speedKmh - TreadmillConfig.OPTIMAL_SPEED_KMH) < 0.06

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (showToggle) "Cardio Protocol · Tracks First" else "${config.totalMinutes}-Min Incline Walk",
                        style = MaterialTheme.typography.labelMedium,
                        color = ExpressiveModeColors.OnlyCardio
                    )
                    Text(
                        text = "Include ${config.totalMinutes}-Min Treadmill Walk",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (showToggle) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = enabled,
                        onCheckedChange = {
                            haptics.confirm()
                            onToggle(it)
                        }
                    )
                }
            }

            AnimatedVisibility(
                visible = enabled,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CleanMetricPill(
                            label = "Warm-up",
                            value = "${config.warmupMinutes}m",
                            modifier = Modifier.weight(1f)
                        )
                        CleanMetricPill(
                            label = "Walk ${config.mainInclinePercent}%",
                            value = "${config.mainBlockMinutes}m",
                            modifier = Modifier.weight(1f)
                        )
                        CleanMetricPill(
                            label = "Cool-down",
                            value = "${config.cooldownMinutes}m",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    FilledTonalButton(
                        onClick = onCustomizeDurations,
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Configure Warm-up, Walk, Cool-down & Incline")
                    }

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${config.mainInclinePercent}% Incline Walk Speed",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = UnitFormatter.formatSpeedDual(speedKmh),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (isOptimal) {
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.primaryContainer
                                            ) {
                                                Text(
                                                    text = "Optimal",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilledTonalIconButton(
                                        onClick = { onSpeedChange(speedKmh - 0.1) },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(Icons.Rounded.Remove, contentDescription = "Slower", modifier = Modifier.size(18.dp))
                                    }
                                    FilledTonalIconButton(
                                        onClick = { onSpeedChange(speedKmh + 0.1) },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = "Faster", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }

                            Slider(
                                value = speedKmh.toFloat(),
                                onValueChange = { onSpeedChange(it.toDouble()) },
                                valueRange = TreadmillConfig.MIN_SPEED_KMH.toFloat()..TreadmillConfig.MAX_SPEED_KMH.toFloat(),
                                steps = 34
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("${UnitFormatter.formatSpeedShort(3.0)} km/h", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("${UnitFormatter.formatSpeedShort(4.0)} ★", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                Text("${UnitFormatter.formatSpeedShort(6.5)} km/h", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Est. burn ($profileText)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "~$estimatedKcal kcal",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SwimmingSetupCard(
    estimatedKcal: Int,
    profileText: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(ExpressiveModeColors.Swimming.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Pool,
                        contentDescription = null,
                        tint = ExpressiveModeColors.Swimming
                    )
                }
                Column {
                    Text(
                        text = "25m Pool Swimming",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Swimming only · Wear Health Services",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TonalMetricBox(
                    overline = "Pool Length",
                    headline = "25 m",
                    caption = "1 lap = 25m one-way",
                    modifier = Modifier.weight(1f)
                )
                TonalMetricBox(
                    overline = "Est. 35 min",
                    headline = "$estimatedKcal kcal",
                    caption = profileText,
                    modifier = Modifier.weight(1f)
                )
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = ExpressiveModeColors.Swimming
                    )
                    Column {
                        Text(
                            text = "Auto Water Lock",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Blocks accidental screen touches immediately on launch. Hold watch stem or unlock ring for 2s to exit.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExerciseSetupCard(
    exercise: PlannedExercise,
    muscleHint: String,
    categoryTag: String,
    completedSetsToday: Int,
    isDoneToday: Boolean,
    onOpenEdit: () -> Unit,
    onOpenAnatomy: () -> Unit,
    onLogSingleSet: () -> Unit,
    onCompleteAllSets: () -> Unit,
    onUndoDone: () -> Unit
) {
    val haptics = rememberYskHaptics()
    val containerColor = if (isDoneToday) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    val cleanWeightText = exercise.unit.format(exercise.weight)

    Card(
        onClick = {
            haptics.tap()
            onOpenEdit()
        },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (isDoneToday) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
            }
        ),
        colors = CardDefaults.cardColors(containerColor = containerColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isDoneToday) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Completed today",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Text(
                            text = exercise.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (muscleHint.isNotBlank()) {
                        Text(
                            text = muscleHint,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            haptics.tap()
                            onOpenAnatomy()
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = "Muscles worked",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            haptics.tap()
                            onOpenEdit()
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Edit weight, sets, reps & rest",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }

            // Clean zero-clutter summary pills (Clean Primary Weight, Sets x Rep Range, Rest Timer + Category Tag)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CleanMetricPill(
                    label = "Weight",
                    value = cleanWeightText,
                    secondaryValue = if (exercise.unit == WeightUnit.KG) "Primary · kg" else "Primary · lbs",
                    modifier = Modifier.weight(1.15f)
                )
                CleanMetricPill(
                    label = "Sets × Reps",
                    value = "${exercise.targetSets} × ${exercise.repRangeLabel}",
                    secondaryValue = "$completedSetsToday/${exercise.targetSets} done",
                    modifier = Modifier.weight(1.15f)
                )
                CleanMetricPill(
                    label = "Rest",
                    value = UnitFormatter.formatRestDuration(exercise.restSeconds),
                    secondaryValue = categoryTag,
                    modifier = Modifier.weight(1.05f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isDoneToday) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 9.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Done for Today",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }

                    FilledTonalIconButton(
                        onClick = {
                            haptics.destructive()
                            onUndoDone()
                        },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Reset today's sets",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                } else {
                    FilledTonalButton(
                        onClick = {
                            haptics.confirm()
                            onLogSingleSet()
                        },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Log Set (${completedSetsToday + 1}/${exercise.targetSets})")
                    }

                    Button(
                        onClick = {
                            haptics.confirm()
                            onCompleteAllSets()
                        },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Complete (${exercise.targetSets}×${exercise.targetReps})")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExerciseEditDialog(
    exercise: PlannedExercise,
    muscleHint: String,
    isCompound: Boolean,
    historyCount: Int,
    onAdjustWeight: (Double) -> Unit,
    onChangeWeightUnit: (WeightUnit) -> Unit,
    onAdjustSets: (Int) -> Unit,
    onAdjustReps: (Int) -> Unit,
    onAdjustRest: (Int) -> Unit,
    onSetRestPreset: (Int) -> Unit,
    onOpenHistory: () -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = rememberYskHaptics()
    val units = listOf(WeightUnit.KG, WeightUnit.LB)
    val restPresets = listOf(60, 90, 120, 150)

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
                    text = buildString {
                        if (muscleHint.isNotBlank()) append("$muscleHint · ")
                        append(if (isCompound) "Compound" else "Isolation")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
                // Weight + Input Unit Switcher (kg / lbs)
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Weight & Unit",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Step: ±${UnitFormatter.cleanNumber(exercise.unit.defaultStep)} ${exercise.unit.symbol}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            units.forEachIndexed { index, unit ->
                                SegmentedButton(
                                    selected = exercise.unit == unit,
                                    onClick = {
                                        haptics.tabSelect()
                                        onChangeWeightUnit(unit)
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index = index, count = units.size),
                                    label = {
                                        Text(if (unit == WeightUnit.KG) "kg (2 kg)" else "lbs (5 lb)")
                                    }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilledTonalIconButton(
                                onClick = {
                                    haptics.tick()
                                    onAdjustWeight(-exercise.unit.defaultStep)
                                },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Decrease weight")
                            }

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = UnitFormatter.formatWeightDual(exercise.weight, exercise.unit),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            FilledTonalIconButton(
                                onClick = {
                                    haptics.tick()
                                    onAdjustWeight(exercise.unit.defaultStep)
                                },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Increase weight")
                            }
                        }
                    }
                }

                // Sets & Reps
                DialogStepperRow(
                    label = "Target Sets",
                    valueText = "${exercise.targetSets} sets",
                    onMinus = { onAdjustSets(-1) },
                    onPlus = { onAdjustSets(1) }
                )

                DialogStepperRow(
                    label = "Log Reps (Target ${exercise.repRangeLabel})",
                    valueText = "${exercise.targetReps} reps",
                    onMinus = { onAdjustReps(-1) },
                    onPlus = { onAdjustReps(1) }
                )

                // Rest Timer + Quick Presets
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Timer,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Column {
                                    Text(
                                        text = "Rest Timer",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "${UnitFormatter.formatRestDuration(exercise.restSeconds)} (${exercise.restSeconds}s)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilledTonalIconButton(
                                    onClick = {
                                        haptics.tick()
                                        onAdjustRest(-15)
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "Minus 15s", modifier = Modifier.size(16.dp))
                                }
                                FilledTonalIconButton(
                                    onClick = {
                                        haptics.tick()
                                        onAdjustRest(15)
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Plus 15s", modifier = Modifier.size(16.dp))
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            restPresets.forEach { preset ->
                                val selected = exercise.restSeconds == preset
                                Surface(
                                    onClick = {
                                        haptics.tabSelect()
                                        onSetRestPreset(preset)
                                    },
                                    shape = CircleShape,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainer
                                    },
                                    contentColor = if (selected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 7.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = UnitFormatter.formatRestDuration(preset),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onOpenHistory) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ShowChart,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("History ($historyCount)")
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Done")
            }
        }
    )
}

@Composable
private fun DialogStepperRow(
    label: String,
    valueText: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    val haptics = rememberYskHaptics()
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilledTonalIconButton(
                    onClick = {
                        haptics.tick()
                        onMinus()
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Decrease $label", modifier = Modifier.size(16.dp))
                }
                FilledTonalIconButton(
                    onClick = {
                        haptics.tick()
                        onPlus()
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Increase $label", modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun CleanMetricPill(
    label: String,
    value: String,
    secondaryValue: String? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            if (secondaryValue != null) {
                Text(
                    text = secondaryValue,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun TonalMetricBox(
    overline: String,
    headline: String,
    caption: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = overline,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = headline,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = caption,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
