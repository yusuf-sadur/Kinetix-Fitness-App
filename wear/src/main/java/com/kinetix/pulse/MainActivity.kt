package com.kinetix.pulse

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.wear.ambient.AmbientLifecycleObserver
import androidx.wear.compose.foundation.BasicSwipeToDismissBox
import androidx.wear.compose.foundation.SwipeToDismissValue
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.foundation.rememberSwipeToDismissBoxState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable
import com.kinetix.pulse.service.WearSessionHolder
import com.kinetix.pulse.service.WearStage
import com.kinetix.pulse.service.WearWorkoutService
import com.kinetix.pulse.shared.data.ExerciseSeedData
import com.kinetix.pulse.shared.datalayer.DataLayerContract
import com.kinetix.pulse.shared.model.BattleRopesConfig
import com.kinetix.pulse.shared.model.SwimConfig
import com.kinetix.pulse.shared.model.TreadmillConfig
import com.kinetix.pulse.shared.model.UpperBodySplit
import com.kinetix.pulse.shared.model.WorkoutMode
import com.kinetix.pulse.shared.model.WorkoutPlanPayload
import com.kinetix.pulse.ui.KinetixWearTheme
import com.kinetix.pulse.ui.screens.WearActivityPickerScreen
import com.kinetix.pulse.ui.screens.WearBattleRopesScreen
import com.kinetix.pulse.ui.screens.WearIdleScreen
import com.kinetix.pulse.ui.screens.WearRestScreen
import com.kinetix.pulse.ui.screens.WearStrengthScreen
import com.kinetix.pulse.ui.screens.WearSummaryScreen
import com.kinetix.pulse.ui.screens.WearSwimmingScreen
import com.kinetix.pulse.ui.screens.WearTransitionRestScreen
import com.kinetix.pulse.ui.screens.WearTreadmillScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.UUID

class MainActivity : ComponentActivity(), AmbientLifecycleObserver.AmbientLifecycleCallback {

    private lateinit var ambientObserver: AmbientLifecycleObserver
    private val isAmbientState = mutableStateOf(false)
    private val stemUnlockProgressState = mutableFloatStateOf(0f)
    private var stemHoldJob: Job? = null

    private val backgroundBodySensorsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Background sensor permission result */ }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            results[Manifest.permission.BODY_SENSORS] == true &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.BODY_SENSORS_BACKGROUND) != PackageManager.PERMISSION_GRANTED
        ) {
            backgroundBodySensorsLauncher.launch(Manifest.permission.BODY_SENSORS_BACKGROUND)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        ambientObserver = AmbientLifecycleObserver(this, this)
        lifecycle.addObserver(ambientObserver)

        requestWearPermissionsIfNeeded()
        handleLaunchIntent(intent)

        setContent {
            KinetixWearTheme {
                // Observe only stage + Water Lock at root so 1Hz timer ticks never recompose SwipeBox/AppScaffold!
                val initialStageAndLock = remember {
                    val s = WearSessionHolder.state.value
                    s.stage to (s.stage == WearStage.SWIMMING_ACTIVE && s.isWaterLocked)
                }
                val stageAndWaterLock by remember {
                    WearSessionHolder.state
                        .map { it.stage to (it.stage == WearStage.SWIMMING_ACTIVE && it.isWaterLocked) }
                        .distinctUntilChanged()
                }.collectAsStateWithLifecycle(initialValue = initialStageAndLock)

                val stage = stageAndWaterLock.first
                val isWaterLocked = stageAndWaterLock.second
                var showExitConfirm by remember { mutableStateOf(false) }

                val isWorkoutRunning = stage != WearStage.IDLE && stage != WearStage.SUMMARY

                LaunchedEffect(stage) {
                    if (!isWorkoutRunning) showExitConfirm = false
                }

                LaunchedEffect(isWorkoutRunning) {
                    if (isWorkoutRunning) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }

                val swipeState = rememberSwipeToDismissBoxState()

                val handleBackOrSwipe: () -> Unit = {
                    when {
                        isWaterLocked -> Unit // Blocked while Water Lock is active
                        showExitConfirm -> showExitConfirm = false
                        stage == WearStage.SUMMARY -> WearSessionHolder.resetToIdle()
                        isWorkoutRunning -> showExitConfirm = true
                        else -> finish()
                    }
                }

                // Handles hardware Back key + Wear OS edge swipe cleanly without abruptly killing active workouts
                BackHandler(enabled = true) {
                    handleBackOrSwipe()
                }

                LaunchedEffect(swipeState.currentValue) {
                    if (swipeState.currentValue == SwipeToDismissValue.Dismissed) {
                        handleBackOrSwipe()
                        if (!isFinishing) {
                            swipeState.snapTo(SwipeToDismissValue.Default)
                        }
                    }
                }

                BasicSwipeToDismissBox(
                    state = swipeState,
                    modifier = Modifier.fillMaxSize(),
                    userSwipeEnabled = !isWaterLocked
                ) { isBackground ->
                    if (isBackground) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black)
                        )
                    } else {
                        AppScaffold(
                            timeText = {
                                if (!showExitConfirm) {
                                    TimeText()
                                }
                            }
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black)
                            ) {
                                if (stage == WearStage.IDLE) {
                                    WearIdleScreen(
                                        onStartQuickWorkout = { mode, split ->
                                            startStandaloneWatchWorkout(mode, split)
                                        },
                                        onStartCustomWorkout = {
                                            startStandaloneCustomWorkout()
                                        }
                                    )
                                } else {
                                    WearActiveWorkoutContent(
                                        isAmbient = isAmbientState.value,
                                        stemProgress = stemUnlockProgressState.floatValue,
                                        onRequestExitConfirm = { showExitConfirm = true }
                                    )
                                }

                                // Instant lightweight Exit / Pause / Undo / Switch overlay on swipe-back / End
                                if (showExitConfirm && isWorkoutRunning) {
                                    val liveState = WearSessionHolder.state.value
                                    val canSwitchActivity = stage != WearStage.ACTIVITY_PICKER &&
                                        stage != WearStage.SWIMMING_ACTIVE
                                    WearExitConfirmOverlay(
                                        isPaused = liveState.isPaused,
                                        canUndoSet = liveState.completedSets.isNotEmpty(),
                                        showSwitchActivity = canSwitchActivity,
                                        onTogglePause = {
                                            showExitConfirm = false
                                            dispatchDirectOrService(
                                                direct = { it.togglePause() },
                                                fallbackAction = WearWorkoutService.ACTION_TOGGLE_PAUSE
                                            )
                                        },
                                        onUndoLastSet = {
                                            showExitConfirm = false
                                            dispatchDirectOrService(
                                                direct = { it.undoLastSet() },
                                                fallbackAction = WearWorkoutService.ACTION_UNDO_LAST_SET
                                            )
                                        },
                                        onSwitchActivity = {
                                            showExitConfirm = false
                                            dispatchDirectOrService(
                                                direct = { it.openActivityPicker() },
                                                fallbackAction = WearWorkoutService.ACTION_OPEN_PICKER
                                            )
                                        },
                                        onKeepGoing = { showExitConfirm = false },
                                        onFinishAndSave = {
                                            showExitConfirm = false
                                            dispatchDirectOrService(
                                                direct = { it.finishWorkout() },
                                                fallbackAction = WearWorkoutService.ACTION_FINISH_WORKOUT
                                            )
                                        },
                                        onDiscard = {
                                            showExitConfirm = false
                                            dispatchDirectOrService(
                                                direct = { it.discardWorkout() },
                                                fallbackAction = WearWorkoutService.ACTION_DISCARD_WORKOUT
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun WearActiveWorkoutContent(
        isAmbient: Boolean,
        stemProgress: Float,
        onRequestExitConfirm: () -> Unit
    ) {
        val workoutState by WearSessionHolder.state.collectAsStateWithLifecycle()
        when (workoutState.stage) {
            WearStage.IDLE -> Unit
            WearStage.ACTIVITY_PICKER -> {
                WearActivityPickerScreen(
                    state = workoutState,
                    onSelectActivity = { activityId ->
                        dispatchDirectOrService(
                            direct = { it.selectActivity(activityId) },
                            fallbackAction = WearWorkoutService.ACTION_SELECT_ACTIVITY
                        ) { putExtra(WearWorkoutService.EXTRA_ACTIVITY_ID, activityId) }
                    },
                    onUndoLastSet = {
                        dispatchDirectOrService(
                            direct = { it.undoLastSet() },
                            fallbackAction = WearWorkoutService.ACTION_UNDO_LAST_SET
                        )
                    },
                    onFinishWorkout = onRequestExitConfirm
                )
            }
            WearStage.STRENGTH_ACTIVE -> {
                WearStrengthScreen(
                    state = workoutState,
                    isAmbient = isAmbient,
                    onAdjustReps = { delta ->
                        dispatchDirectOrService(
                            direct = { it.adjustReps(delta) },
                            fallbackAction = WearWorkoutService.ACTION_ADJUST_REPS
                        ) { putExtra(WearWorkoutService.EXTRA_DELTA, delta) }
                    },
                    onAdjustWeight = { delta ->
                        dispatchDirectOrService(
                            direct = { it.adjustWeight(delta) },
                            fallbackAction = WearWorkoutService.ACTION_ADJUST_WEIGHT
                        ) { putExtra(WearWorkoutService.EXTRA_WEIGHT_DELTA, delta) }
                    },
                    onCompleteSet = {
                        dispatchDirectOrService(
                            direct = { it.completeSet() },
                            fallbackAction = WearWorkoutService.ACTION_COMPLETE_SET
                        )
                    },
                    onFinishWorkout = onRequestExitConfirm
                )
            }
            WearStage.REST_COUNTDOWN -> {
                WearRestScreen(
                    state = workoutState,
                    isAmbient = isAmbient,
                    onAdjustRest = { delta ->
                        dispatchDirectOrService(
                            direct = { it.adjustRestSeconds(delta) },
                            fallbackAction = WearWorkoutService.ACTION_ADJUST_REST
                        ) { putExtra(WearWorkoutService.EXTRA_DELTA, delta) }
                    },
                    onSkipRest = {
                        dispatchDirectOrService(
                            direct = { it.skipRest() },
                            fallbackAction = WearWorkoutService.ACTION_SKIP_REST
                        )
                    }
                )
            }
            WearStage.TREADMILL_ACTIVE -> {
                WearTreadmillScreen(
                    state = workoutState,
                    isAmbient = isAmbient,
                    onAdjustSpeed = { delta ->
                        dispatchDirectOrService(
                            direct = { it.adjustTreadmillSpeed(delta) },
                            fallbackAction = WearWorkoutService.ACTION_ADJUST_TREADMILL_SPEED
                        ) { putExtra(WearWorkoutService.EXTRA_SPEED_DELTA, delta) }
                    },
                    onFinishTreadmillToRest = {
                        dispatchDirectOrService(
                            direct = { it.finishTreadmillToRest() },
                            fallbackAction = WearWorkoutService.ACTION_FINISH_TREADMILL_TO_REST
                        )
                    },
                    onFinishWorkout = onRequestExitConfirm
                )
            }
            WearStage.TRANSITION_REST -> {
                WearTransitionRestScreen(
                    state = workoutState,
                    isAmbient = isAmbient,
                    onStartNextPhase = {
                        dispatchDirectOrService(
                            direct = { it.startNextPhaseAfterTransition() },
                            fallbackAction = WearWorkoutService.ACTION_ADVANCE_PHASE
                        )
                    }
                )
            }
            WearStage.BATTLE_ROPES_ACTIVE -> {
                WearBattleRopesScreen(
                    state = workoutState,
                    isAmbient = isAmbient,
                    onFinishWorkout = onRequestExitConfirm
                )
            }
            WearStage.SWIMMING_ACTIVE -> {
                WearSwimmingScreen(
                    state = workoutState,
                    stemUnlockProgress = stemProgress,
                    isAmbient = isAmbient,
                    onUnlockWaterLock = {
                        dispatchDirectOrService(
                            direct = { it.setWaterLock(false) },
                            fallbackAction = WearWorkoutService.ACTION_SET_WATER_LOCK
                        ) { putExtra(WearWorkoutService.EXTRA_LOCKED, false) }
                    },
                    onRelockWaterLock = {
                        dispatchDirectOrService(
                            direct = { it.setWaterLock(true) },
                            fallbackAction = WearWorkoutService.ACTION_SET_WATER_LOCK
                        ) { putExtra(WearWorkoutService.EXTRA_LOCKED, true) }
                    },
                    onAddManualLap = {
                        dispatchDirectOrService(
                            direct = { it.addSwimLap() },
                            fallbackAction = WearWorkoutService.ACTION_ADD_SWIM_LAP
                        )
                    },
                    onFinishSwim = onRequestExitConfirm
                )
            }
            WearStage.SUMMARY -> {
                val summary = workoutState.lastSummary
                if (summary != null) {
                    WearSummaryScreen(
                        summary = summary,
                        syncedToPhone = workoutState.syncedToPhone,
                        onDone = { WearSessionHolder.resetToIdle() }
                    )
                }
            }
        }

        // Crisp tappable PAUSED pill so the user always sees & can 1-tap resume a paused workout
        if (workoutState.isPaused &&
            !isAmbient &&
            workoutState.stage != WearStage.IDLE &&
            workoutState.stage != WearStage.SUMMARY &&
            !(workoutState.stage == WearStage.SWIMMING_ACTIVE && workoutState.isWaterLocked)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.72f))
                    .clickable {
                        dispatchDirectOrService(
                            direct = { it.setPaused(false) },
                            fallbackAction = WearWorkoutService.ACTION_SET_PAUSED
                        ) { putExtra(WearWorkoutService.EXTRA_PAUSED, false) }
                    },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 24.dp)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_wear_pause),
                        contentDescription = "Paused",
                        tint = Color(0xFFFFB74D),
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = "WORKOUT PAUSED",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFFFE0B2)
                    )
                    Button(
                        onClick = {
                            dispatchDirectOrService(
                                direct = { it.setPaused(false) },
                                fallbackAction = WearWorkoutService.ACTION_SET_PAUSED
                            ) { putExtra(WearWorkoutService.EXTRA_PAUSED, false) }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF1B7A4B),
                            contentColor = Color.White
                        )
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_wear_play),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Resume", fontWeight = FontWeight.Bold)
                        }
                    }
                    Text(
                        text = "Options",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clickable(onClick = onRequestExitConfirm)
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }

    private fun dispatchDirectOrService(
        direct: (com.kinetix.pulse.service.WearWorkoutController) -> Unit,
        fallbackAction: String,
        extras: (Intent.() -> Unit)? = null
    ) {
        val controller = WearSessionHolder.controller
        if (controller != null) {
            direct(controller)
        } else {
            WearWorkoutService.sendAction(this, fallbackAction, extras)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleLaunchIntent(intent)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val state = WearSessionHolder.state.value
        val isWaterLockUnlockKey = keyCode == KeyEvent.KEYCODE_STEM_PRIMARY ||
            keyCode == KeyEvent.KEYCODE_STEM_1 ||
            keyCode == KeyEvent.KEYCODE_STEM_2 ||
            keyCode == KeyEvent.KEYCODE_BACK

        if (state.stage == WearStage.SWIMMING_ACTIVE && state.isWaterLocked && isWaterLockUnlockKey) {
            if (event?.repeatCount == 0 && stemHoldJob == null) {
                stemHoldJob = lifecycleScope.launch {
                    val steps = 20
                    val stepMs = 100L // 2.0 seconds exact hold
                    for (i in 1..steps) {
                        delay(stepMs)
                        stemUnlockProgressState.floatValue = i.toFloat() / steps.toFloat()
                    }
                    stemUnlockProgressState.floatValue = 0f
                    stemHoldJob = null
                    dispatchDirectOrService(
                        direct = { it.setWaterLock(false) },
                        fallbackAction = WearWorkoutService.ACTION_SET_WATER_LOCK
                    ) { putExtra(WearWorkoutService.EXTRA_LOCKED, false) }
                }
            }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (stemHoldJob != null) {
            stemHoldJob?.cancel()
            stemHoldJob = null
            stemUnlockProgressState.floatValue = 0f
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    override fun onEnterAmbient(ambientDetails: AmbientLifecycleObserver.AmbientDetails) {
        isAmbientState.value = true
    }

    override fun onExitAmbient() {
        isAmbientState.value = false
    }

    override fun onUpdateAmbient() = Unit

    private fun handleLaunchIntent(launchIntent: Intent?) {
        val explicitJson = launchIntent?.getStringExtra(DataLayerContract.EXTRA_WORKOUT_PLAN_JSON)
        if (!explicitJson.isNullOrBlank()) {
            runCatching { DataLayerContract.decodePlan(explicitJson) }
                .onSuccess { plan ->
                    if (WearSessionHolder.state.value.plan?.sessionId != plan.sessionId) {
                        WearWorkoutService.startWorkout(this, plan)
                    }
                }
            return
        }

        if (launchIntent?.data?.scheme == "kinetix") {
            lifecycleScope.launch(Dispatchers.IO) {
                fetchLatestPlanFromDataLayerIfIdle()
            }
        }
    }

    private suspend fun fetchLatestPlanFromDataLayerIfIdle() {
        if (WearSessionHolder.state.value.stage != WearStage.IDLE) return
        runCatching {
            val buffer = Wearable.getDataClient(this).dataItems.await()
            try {
                val matching = buffer.firstOrNull {
                    it.uri.path == DataLayerContract.PATH_WORKOUT_PLAN
                } ?: return
                val raw = DataMapItem.fromDataItem(matching).dataMap
                    .getString(DataLayerContract.KEY_PAYLOAD_JSON) ?: return
                val plan = DataLayerContract.decodePlan(raw)
                WearWorkoutService.startWorkout(this, plan)
            } finally {
                buffer.release()
            }
        }
    }

    private fun startStandaloneWatchWorkout(
        mode: WorkoutMode,
        upperSplit: UpperBodySplit = UpperBodySplit.UPPER_A
    ) {
        val plannedExercises = when (mode) {
            WorkoutMode.ONLY_CARDIO -> listOf(ExerciseSeedData.defaultCardioCoreExercise())
            else -> ExerciseSeedData.defaultPlannedExercises(mode, upperSplit)
        }
        val plan = WorkoutPlanPayload(
            sessionId = UUID.randomUUID().toString(),
            mode = mode,
            splitTag = if (mode == WorkoutMode.UPPER_BODY) upperSplit.name else "",
            createdAtEpochMs = System.currentTimeMillis(),
            exercises = plannedExercises,
            treadmillConfig = when (mode) {
                WorkoutMode.UPPER_BODY, WorkoutMode.LOWER_BODY, WorkoutMode.ONLY_CARDIO ->
                    TreadmillConfig(enabled = true)
                WorkoutMode.CARDIO_SWIMMING -> null
            },
            battleRopesConfig = if (mode == WorkoutMode.ONLY_CARDIO) {
                BattleRopesConfig(enabled = true)
            } else null,
            swimConfig = if (mode == WorkoutMode.CARDIO_SWIMMING) {
                SwimConfig(poolLengthMeters = 25, autoWaterLock = true)
            } else null,
            restDurationSeconds = plannedExercises.firstOrNull()?.restSeconds ?: 90
        )
        lifecycleScope.launch(Dispatchers.Default) {
            WearWorkoutService.startWorkout(this@MainActivity, plan)
        }
    }

    private fun startStandaloneCustomWorkout() {
        val plan = WorkoutPlanPayload(
            sessionId = UUID.randomUUID().toString(),
            mode = WorkoutMode.UPPER_BODY,
            splitTag = "CUSTOM",
            isCustomWorkout = true,
            createdAtEpochMs = System.currentTimeMillis(),
            exercises = emptyList(),
            treadmillConfig = null,
            battleRopesConfig = null,
            swimConfig = null,
            restDurationSeconds = 90
        )
        lifecycleScope.launch(Dispatchers.Default) {
            WearWorkoutService.startWorkout(this@MainActivity, plan)
        }
    }

    private fun requestWearPermissionsIfNeeded() {
        val needed = buildList {
            add(Manifest.permission.BODY_SENSORS)
            add(Manifest.permission.ACTIVITY_RECOGNITION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (needed.isNotEmpty()) {
            permissionLauncher.launch(needed.toTypedArray())
        }
    }
}

@Composable
private fun WearExitConfirmOverlay(
    isPaused: Boolean,
    canUndoSet: Boolean,
    showSwitchActivity: Boolean,
    onTogglePause: () -> Unit,
    onUndoLastSet: () -> Unit,
    onSwitchActivity: () -> Unit,
    onKeepGoing: () -> Unit,
    onFinishAndSave: () -> Unit,
    onDiscard: () -> Unit
) {
    val listState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        ScreenScaffold(scrollState = listState) {
            TransformingLazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    top = 26.dp,
                    bottom = 68.dp,
                    start = 14.dp,
                    end = 14.dp
                ),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item(key = "exit_header") {
                    ListHeader(
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec),
                        transformation = SurfaceTransformation(transformationSpec)
                    ) {
                        Text(
                            text = "Workout Options",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                item(key = "exit_pause") {
                    WearCenteredActionButton(
                        text = if (isPaused) "Resume" else "Pause",
                        iconRes = if (isPaused) R.drawable.ic_wear_play else R.drawable.ic_wear_pause,
                        containerColor = if (isPaused) Color(0xFF1967A0) else Color(0xFFB56E0C),
                        contentColor = Color.White,
                        iconTint = if (isPaused) Color(0xFFBAE6FF) else Color(0xFFFFE4B5),
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec),
                        transformation = SurfaceTransformation(transformationSpec),
                        onClick = onTogglePause
                    )
                }
                if (showSwitchActivity) {
                    item(key = "exit_pick") {
                        WearCenteredActionButton(
                            text = "Pick Activity",
                            iconRes = R.drawable.ic_wear_swap,
                            containerColor = Color(0xFF15496B),
                            contentColor = Color(0xFFD9F3FF),
                            iconTint = Color(0xFF56CCF2),
                            modifier = Modifier
                                .fillMaxWidth()
                                .transformedHeight(this, transformationSpec),
                            transformation = SurfaceTransformation(transformationSpec),
                            onClick = onSwitchActivity
                        )
                    }
                }
                if (canUndoSet) {
                    item(key = "exit_undo_set") {
                        WearCenteredActionButton(
                            text = "Undo Last Set",
                            iconRes = R.drawable.ic_wear_undo,
                            containerColor = Color(0xFF4A316E),
                            contentColor = Color(0xFFF0E4FF),
                            iconTint = Color(0xFFCBB2FF),
                            modifier = Modifier
                                .fillMaxWidth()
                                .transformedHeight(this, transformationSpec),
                            transformation = SurfaceTransformation(transformationSpec),
                            onClick = onUndoLastSet
                        )
                    }
                }
                item(key = "exit_finish") {
                    WearCenteredActionButton(
                        text = "Finish & Save",
                        iconRes = R.drawable.ic_wear_check,
                        containerColor = Color(0xFF1B7A4B),
                        contentColor = Color.White,
                        iconTint = Color(0xFFA7F5CB),
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec),
                        transformation = SurfaceTransformation(transformationSpec),
                        onClick = onFinishAndSave
                    )
                }
                item(key = "exit_keep_going") {
                    WearCenteredActionButton(
                        text = "Keep Going",
                        iconRes = R.drawable.ic_wear_play,
                        containerColor = Color(0xFF2B2C32),
                        contentColor = Color.White,
                        iconTint = Color(0xFFD4D6DE),
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec),
                        transformation = SurfaceTransformation(transformationSpec),
                        onClick = onKeepGoing
                    )
                }
                item(key = "exit_discard") {
                    WearCenteredActionButton(
                        text = "Discard",
                        iconRes = R.drawable.ic_wear_delete,
                        containerColor = Color(0xFFA61B29),
                        contentColor = Color.White,
                        iconTint = Color(0xFFFFCFD4),
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec),
                        transformation = SurfaceTransformation(transformationSpec),
                        onClick = onDiscard
                    )
                }
            }
        }
    }
}

@Composable
private fun WearCenteredActionButton(
    text: String,
    iconRes: Int,
    containerColor: Color,
    contentColor: Color,
    iconTint: Color,
    modifier: Modifier = Modifier,
    transformation: SurfaceTransformation,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        transformation = transformation,
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = contentColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
