package com.kinetix.pulse

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kinetix.pulse.reminder.WorkoutReminderNotifier
import com.kinetix.pulse.shared.model.UpperBodySplit
import com.kinetix.pulse.shared.model.WorkoutMode
import com.kinetix.pulse.ui.KinetixMobileTheme
import com.kinetix.pulse.ui.KinetixMobileViewModel
import com.kinetix.pulse.ui.MobileScreen
import com.kinetix.pulse.ui.MobileTab
import com.kinetix.pulse.ui.components.ExpressiveBottomNavBar
import com.kinetix.pulse.ui.rememberYskHaptics
import com.kinetix.pulse.ui.screens.ActiveWorkoutMobileScreen
import com.kinetix.pulse.ui.screens.DashboardScreen
import com.kinetix.pulse.ui.screens.ExerciseProgressBottomSheet
import com.kinetix.pulse.ui.screens.ProgressInsightsScreen
import com.kinetix.pulse.ui.screens.SettingsScreen
import com.kinetix.pulse.ui.screens.WorkoutSetupScreen
import com.kinetix.pulse.ui.screens.WorkoutSummaryScreen
import com.kinetix.pulse.ui.screens.WorkoutsScreen

class MainActivity : ComponentActivity() {

    private val viewModel: KinetixMobileViewModel by viewModels {
        val app = application as KinetixMobileApp
        KinetixMobileViewModel.factory(
            appContext = app,
            repository = app.repository,
            healthConnectManager = app.healthConnectManager,
            wearableBridge = app.wearableBridge
        )
    }

    private val healthPermissionLauncher = registerForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) {
        viewModel.refreshEnvironmentStatus(autoSyncHistory = false)
        viewModel.syncHealthConnectHistory()
    }

    private val runtimePermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshEnvironmentStatus(autoSyncHistory = false)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        requestRuntimePermissions()
        handleReminderIntent(intent)
        viewModel.refreshForCurrentDateIfNeeded()

        setContent {
            KinetixMobileTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val haptics = rememberYskHaptics()
                val app = application as KinetixMobileApp
                val requestHealthPermissions = remember(app) {
                    {
                        runCatching {
                            healthPermissionLauncher.launch(
                                app.healthConnectManager.getPermissionsToRequest()
                            )
                        }
                        Unit
                    }
                }
                val onOpenWorkoutMode = remember(viewModel) {
                    { mode: WorkoutMode, split: UpperBodySplit? ->
                        viewModel.openWorkoutMode(mode, split)
                    }
                }
                val onRefreshWatch = remember(viewModel) {
                    { viewModel.refreshEnvironmentStatus(autoSyncHistory = false) }
                }
                val onOpenProgressTab = remember(viewModel) {
                    { viewModel.selectTab(MobileTab.PROGRESS) }
                }
                val onOpenWorkoutsTab = remember(viewModel) {
                    { viewModel.selectTab(MobileTab.WORKOUTS) }
                }

                val canNavigateBack = uiState.showScheduledLaunchPrompt ||
                    uiState.historySheetExerciseId != null ||
                    uiState.currentScreen != MobileScreen.MAIN_TABS ||
                    uiState.selectedTab != MobileTab.HOME

                BackHandler(enabled = canNavigateBack) {
                    viewModel.handleSystemBack()
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AnimatedContent(
                        targetState = uiState.currentScreen,
                        transitionSpec = {
                            fadeIn(animationSpec = tween(180)) togetherWith
                                fadeOut(animationSpec = tween(140))
                        },
                        label = "root_screen_transition"
                    ) { screen ->
                        when (screen) {
                            MobileScreen.MAIN_TABS -> {
                                Scaffold(
                                    containerColor = MaterialTheme.colorScheme.background,
                                    bottomBar = {
                                        ExpressiveBottomNavBar(
                                            selectedTab = uiState.selectedTab,
                                            onSelectTab = viewModel::selectTab
                                        )
                                    }
                                ) { innerPadding ->
                                    AnimatedContent(
                                        targetState = uiState.selectedTab,
                                        transitionSpec = {
                                            val forward = targetState.ordinal >= initialState.ordinal
                                            val slideOffset: (Int) -> Int = { fullWidth ->
                                                if (forward) fullWidth / 12 else -fullWidth / 12
                                            }
                                            (slideInHorizontally(animationSpec = tween(220), initialOffsetX = slideOffset) +
                                                fadeIn(animationSpec = tween(200))) togetherWith
                                                (slideOutHorizontally(
                                                    animationSpec = tween(160),
                                                    targetOffsetX = { -slideOffset(it) }
                                                ) + fadeOut(animationSpec = tween(140)))
                                        },
                                        label = "main_tab_transition"
                                    ) { tab ->
                                        when (tab) {
                                            MobileTab.HOME -> {
                                                DashboardScreen(
                                                    uiState = uiState,
                                                    contentPadding = innerPadding,
                                                    onSelectMode = onOpenWorkoutMode,
                                                    onBrowseWorkouts = onOpenWorkoutsTab,
                                                    onViewAllProgress = onOpenProgressTab,
                                                    onResumeActiveWorkout = viewModel::resumeActiveWorkoutScreen,
                                                    onRequestHealthPermissions = requestHealthPermissions,
                                                    onSyncHealthConnect = viewModel::syncHealthConnectHistory,
                                                    onRefreshWatch = onRefreshWatch,
                                                    onToggleReminders = viewModel::toggleSmartReminders,
                                                    onDeleteSession = viewModel::deleteWorkoutSession
                                                )
                                            }
                                            MobileTab.WORKOUTS -> {
                                                WorkoutsScreen(
                                                    uiState = uiState,
                                                    contentPadding = innerPadding,
                                                    onSelectMode = onOpenWorkoutMode,
                                                    onOpenCustomWorkout = viewModel::openCustomWorkoutSetup,
                                                    onResumeActiveWorkout = viewModel::resumeActiveWorkoutScreen
                                                )
                                            }
                                            MobileTab.PROGRESS -> {
                                                ProgressInsightsScreen(
                                                    uiState = uiState,
                                                    contentPadding = innerPadding,
                                                    onSelectCategory = viewModel::selectProgressCategory,
                                                    onSelectTimeRange = viewModel::selectProgressTimeRange,
                                                    onStepPeriod = viewModel::stepProgressPeriod,
                                                    onSelectDate = viewModel::selectCalendarDate,
                                                    onChangeMonth = viewModel::changeCalendarMonth,
                                                    onJumpToToday = viewModel::jumpCalendarToToday,
                                                    onSyncHealthConnect = viewModel::syncHealthConnectHistory,
                                                    onRequestHealthPermissions = requestHealthPermissions,
                                                    onReclassifySession = viewModel::reclassifyImportedSession,
                                                    onDeleteSession = viewModel::deleteWorkoutSession,
                                                    onEditSession = viewModel::editSavedWorkoutSession,
                                                    onEditSetLog = viewModel::editSavedSetLog,
                                                    onDeleteSetLog = viewModel::deleteSavedSetLog
                                                )
                                            }
                                            MobileTab.SETTINGS -> {
                                                SettingsScreen(
                                                    uiState = uiState,
                                                    contentPadding = innerPadding,
                                                    onUpdateUserProfile = viewModel::updateUserProfile,
                                                    onToggleReminders = viewModel::toggleSmartReminders,
                                                    onRequestHealthPermissions = requestHealthPermissions,
                                                    onSyncHealthConnect = viewModel::syncHealthConnectHistory,
                                                    onRefreshWatch = onRefreshWatch
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            MobileScreen.WORKOUT_SETUP -> {
                                WorkoutSetupScreen(
                                    uiState = uiState,
                                    onBack = viewModel::navigateBackToDashboard,
                                    onSelectUpperSplit = viewModel::selectUpperBodySplit,
                                    onToggleTreadmill = viewModel::setIncludeTreadmill,
                                    onUpdateTreadmillSpeed = viewModel::updateTreadmillSpeed,
                                    onAdjustTreadmillWarmup = viewModel::adjustTreadmillWarmupMinutes,
                                    onAdjustTreadmillMain = viewModel::adjustTreadmillMainMinutes,
                                    onAdjustTreadmillCooldown = viewModel::adjustTreadmillCooldownMinutes,
                                    onAdjustTreadmillIncline = viewModel::adjustTreadmillInclinePercent,
                                    onAddExerciseToSetup = viewModel::addExerciseToSetup,
                                    onRemoveExerciseFromSetup = viewModel::removeExerciseFromSetup,
                                    onToggleBattleRopes = viewModel::setBattleRopesEnabled,
                                    onToggleCardioCoreFinisher = viewModel::setIncludeCardioCoreFinisher,
                                    onAdjustBattleRopesRounds = viewModel::adjustBattleRopesRounds,
                                    onAdjustBattleRopesWork = viewModel::adjustBattleRopesWorkSec,
                                    onAdjustBattleRopesRest = viewModel::adjustBattleRopesRestSec,
                                    onCompleteBattleRopesToday = viewModel::markBattleRopesCompletedToday,
                                    onAdjustSets = viewModel::adjustExerciseSets,
                                    onAdjustReps = viewModel::adjustExerciseReps,
                                    onAdjustWeight = viewModel::adjustExerciseWeight,
                                    onChangeWeightUnit = viewModel::setExerciseWeightUnit,
                                    onAdjustRestSeconds = viewModel::adjustExerciseRestSeconds,
                                    onSetRestSeconds = viewModel::setExerciseRestSeconds,
                                    onLogSingleSetToday = viewModel::logSingleSetToday,
                                    onCompleteExerciseToday = viewModel::completeExerciseToday,
                                    onUndoExerciseToday = viewModel::undoExerciseCompletedToday,
                                    onOpenExerciseHistory = viewModel::openExerciseHistorySheet,
                                    onStartWorkout = viewModel::startWorkout
                                )
                            }

                            MobileScreen.ACTIVE_WORKOUT -> {
                                ActiveWorkoutMobileScreen(
                                    uiState = uiState,
                                    onTogglePause = viewModel::toggleActiveWorkoutPause,
                                    onUndoLastSet = viewModel::undoLastActiveSet,
                                    onAdjustActiveWeight = viewModel::adjustActiveExerciseWeight,
                                    onEditActiveSet = viewModel::editActiveSet,
                                    onAdvancePhase = viewModel::advanceActiveWorkoutPhase,
                                    onSelectActivity = viewModel::selectActiveWorkoutActivity,
                                    onLogLocalSet = viewModel::logLocalFallbackSet,
                                    onFinishWorkout = viewModel::finishActiveWorkoutFromPhone,
                                    onDiscardWorkout = viewModel::discardActiveWorkoutFromPhone
                                )
                            }

                            MobileScreen.WORKOUT_SUMMARY -> {
                                val summary = uiState.completedSummary
                                if (summary != null) {
                                    WorkoutSummaryScreen(
                                        summary = summary,
                                        onDone = viewModel::navigateBackToDashboard
                                    )
                                }
                            }
                        }
                    }

                    // Weight Progression Bottom Sheet
                    val sheetExerciseId = uiState.historySheetExerciseId
                    if (sheetExerciseId != null) {
                        val exercise = uiState.allExercises.firstOrNull { it.id == sheetExerciseId }
                        if (exercise != null) {
                            ExerciseProgressBottomSheet(
                                exercise = exercise,
                                progressions = uiState.progressionsByExercise[sheetExerciseId].orEmpty(),
                                onDismiss = viewModel::dismissExerciseHistorySheet
                            )
                        }
                    }

                    // Scheduled Training Day Launch Popup (e.g., Monday -> "Ready for Upper A?")
                    if (uiState.showScheduledLaunchPrompt) {
                        val plan = uiState.todaySchedulePlan
                        val primaryMode = plan.primaryMode
                        val secondaryMode = plan.secondaryMode
                        AlertDialog(
                            onDismissRequest = viewModel::dismissScheduledLaunchPrompt,
                            title = {
                                Text(
                                    text = "Ready for ${plan.title}?",
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = "${plan.fullDay}'s scheduled workout (${uiState.weeklyAchievedCount}/${uiState.weeklyTrainingTotal} achieved this week).",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Text(
                                        text = plan.detailSummary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (secondaryMode != null && primaryMode != null) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Button(
                                                onClick = {
                                                    haptics.confirm()
                                                    viewModel.openWorkoutMode(primaryMode, null)
                                                },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("Cardio + Ropes")
                                            }
                                            FilledTonalButton(
                                                onClick = {
                                                    haptics.confirm()
                                                    viewModel.openWorkoutMode(secondaryMode, null)
                                                },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("Swimming")
                                            }
                                        }
                                    }
                                }
                            },
                            confirmButton = {
                                if (secondaryMode == null && primaryMode != null) {
                                    Button(
                                        onClick = {
                                            haptics.confirm()
                                            viewModel.openWorkoutMode(primaryMode, plan.upperSplit)
                                        }
                                    ) {
                                        Text("Start ${plan.title}")
                                    }
                                }
                            },
                            dismissButton = {
                                TextButton(
                                    onClick = {
                                        haptics.tap()
                                        viewModel.dismissScheduledLaunchPrompt()
                                    }
                                ) {
                                    Text("Later")
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshEnvironmentStatus(autoSyncHistory = false)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleReminderIntent(intent)
    }

    private fun handleReminderIntent(launchIntent: Intent?) {
        val modeName = launchIntent?.getStringExtra(WorkoutReminderNotifier.EXTRA_REMINDER_MODE) ?: return
        val mode = runCatching { WorkoutMode.valueOf(modeName) }.getOrNull() ?: return
        val splitName = launchIntent.getStringExtra(WorkoutReminderNotifier.EXTRA_REMINDER_SPLIT)
        val split = splitName?.let { runCatching { UpperBodySplit.valueOf(it) }.getOrNull() }
        viewModel.openWorkoutMode(mode, split)
    }

    private fun requestRuntimePermissions() {
        val needed = buildList {
            add(Manifest.permission.BODY_SENSORS)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(Manifest.permission.ACTIVITY_RECOGNITION)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (needed.isNotEmpty()) {
            runtimePermissionsLauncher.launch(needed.toTypedArray())
        }
    }
}
