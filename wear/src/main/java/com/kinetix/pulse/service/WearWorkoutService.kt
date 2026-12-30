package com.kinetix.pulse.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import com.kinetix.pulse.KinetixWearApp
import com.kinetix.pulse.MainActivity
import com.kinetix.pulse.R
import com.kinetix.pulse.health.WearExerciseManager
import com.kinetix.pulse.sensor.WearHapticEngine
import com.kinetix.pulse.shared.data.ExerciseSeedData
import com.kinetix.pulse.shared.datalayer.DataLayerContract
import com.kinetix.pulse.shared.logic.CalorieAndTimerEngine
import com.kinetix.pulse.shared.logic.TreadmillPhase
import com.kinetix.pulse.shared.model.BattleRopesConfig
import com.kinetix.pulse.shared.model.CompletedSetPayload
import com.kinetix.pulse.shared.model.EditActiveSetCommand
import com.kinetix.pulse.shared.model.LiveWorkoutTelemetry
import com.kinetix.pulse.shared.model.PlannedExercise
import com.kinetix.pulse.shared.model.TreadmillConfig
import com.kinetix.pulse.shared.model.UnitFormatter
import com.kinetix.pulse.shared.model.WorkoutMode
import com.kinetix.pulse.shared.model.WorkoutPlanPayload
import com.kinetix.pulse.shared.model.WorkoutSummaryPayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

class WearWorkoutService : LifecycleService(), SensorEventListener, WearWorkoutController {

    private lateinit var sensorManager: SensorManager
    private lateinit var hapticEngine: WearHapticEngine
    private lateinit var exerciseManager: WearExerciseManager
    private lateinit var sensorThread: HandlerThread
    private lateinit var sensorHandler: Handler

    private var wakeLock: PowerManager.WakeLock? = null
    private var tickerJob: Job? = null
    private var exerciseMetricsJob: Job? = null
    private var telemetrySyncJob: Job? = null

    private var sessionStartEpochMs: Long = 0L
    private var sessionStartElapsedRealtime: Long = 0L
    @Volatile private var initialStepCounterBaseline: Float = -1f
    @Volatile private var sensorStepDelta: Int = 0
    @Volatile private var sensorHeartRateBpm: Int = 0
    private val hrLock = Any()
    private var hrSum: Long = 0L
    private var hrCount: Int = 0
    private var hrMax: Int = 0
    private var lastTreadmillPhase: TreadmillPhase = TreadmillPhase.WARMUP
    @Volatile private var manualSwimLapsAdded: Int = 0
    @Volatile private var lastNativeSwimLaps: Int = 0
    // Separate accumulators prevent watch Health Services calories and manual formula calories from ever double-counting
    @Volatile private var sensorActiveCaloriesMax: Double = 0.0
    @Volatile private var formulaActiveCalories: Double = 0.0

    private fun resetHrStats() = synchronized(hrLock) {
        hrSum = 0L
        hrCount = 0
        hrMax = 0
    }

    private fun recordHrSample(bpm: Int) = synchronized(hrLock) {
        hrSum += bpm
        hrCount++
        if (bpm > hrMax) hrMax = bpm
    }

    private fun snapshotHrStats(fallbackBpm: Int): Pair<Int, Int> = synchronized(hrLock) {
        if (hrCount > 0) {
            (hrSum.toDouble() / hrCount.toDouble()).roundToInt() to hrMax
        } else {
            fallbackBpm to fallbackBpm
        }
    }

    override fun onCreate() {
        super.onCreate()
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        hapticEngine = WearHapticEngine(this)
        exerciseManager = WearExerciseManager(this)
        // Dedicated background thread so 50 Hz accelerometer callbacks NEVER touch the UI thread!
        sensorThread = HandlerThread("YskSensorThread", Process.THREAD_PRIORITY_BACKGROUND).apply { start() }
        sensorHandler = Handler(sensorThread.looper)
        WearSessionHolder.controller = this
        createNotificationChannel()
    }

    override fun adjustReps(delta: Int) = adjustCurrentReps(delta)
    override fun adjustWeight(delta: Double) = adjustCurrentWeight(delta)
    override fun completeSet() = completeCurrentSet(autoDetected = false)
    override fun undoLastSet() = undoLastCompletedSet()
    override fun editActiveSet(command: EditActiveSetCommand) = applyEditActiveSet(command)
    override fun adjustRestSeconds(deltaSeconds: Int) = adjustCurrentRestSeconds(deltaSeconds)
    override fun skipRest() = advanceAfterRest()
    override fun openActivityPicker() = enterActivityPicker(resetRestCounter = true)
    override fun selectActivity(activityId: String) = selectAndStartActivity(activityId)
    override fun addAndSelectExercise(exercise: PlannedExercise) = addAndSelectExerciseInternal(exercise)
    override fun togglePause() = setPausedInternal(!WearSessionHolder.state.value.isPaused)
    override fun setPaused(paused: Boolean) = setPausedInternal(paused)
    override fun adjustTreadmillSpeed(deltaKmh: Double) = adjustTreadmillSpeedInternal(deltaKmh)
    override fun finishTreadmillToRest() = completeTreadmillAndAdvance()
    override fun startNextPhaseAfterTransition() = startPhaseAfterTransitionRest()
    override fun setWaterLock(locked: Boolean) = setWaterLockInternal(locked)
    override fun addSwimLap() {
        manualSwimLapsAdded++
        updateSwimTotals()
    }
    override fun startBattleRopes() = transitionToBattleRopes()
    override fun finishWorkout() = finishWorkoutSession()
    override fun discardWorkout(notifyPhone: Boolean) = discardWorkoutSession(notifyPhone)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_START_SESSION -> {
                val rawPlan = intent.getStringExtra(DataLayerContract.EXTRA_WORKOUT_PLAN_JSON)
                if (!rawPlan.isNullOrBlank()) {
                    runCatching { DataLayerContract.decodePlan(rawPlan) }
                        .onSuccess { startWorkoutSession(it) }
                        .onFailure { Log.e(TAG, "Failed decoding workout plan", it) }
                }
            }
            ACTION_ADJUST_REPS -> {
                val delta = intent.getIntExtra(EXTRA_DELTA, 0)
                adjustCurrentReps(delta)
            }
            ACTION_ADJUST_WEIGHT -> {
                val delta = intent.getDoubleExtra(EXTRA_WEIGHT_DELTA, 0.0)
                adjustCurrentWeight(delta)
            }
            ACTION_COMPLETE_SET -> {
                completeCurrentSet(autoDetected = false)
            }
            ACTION_ADJUST_REST -> {
                val delta = intent.getIntExtra(EXTRA_DELTA, 0)
                adjustCurrentRestSeconds(delta)
            }
            ACTION_SKIP_REST -> {
                advanceAfterRest()
            }
            ACTION_ADJUST_TREADMILL_SPEED -> {
                val deltaSpeed = intent.getDoubleExtra(EXTRA_SPEED_DELTA, 0.0)
                adjustTreadmillSpeedInternal(deltaSpeed)
            }
            ACTION_SET_WATER_LOCK -> {
                val locked = intent.getBooleanExtra(EXTRA_LOCKED, true)
                setWaterLockInternal(locked)
            }
            ACTION_ADD_SWIM_LAP -> {
                manualSwimLapsAdded++
                updateSwimTotals()
            }
            ACTION_START_BATTLE_ROPES -> {
                transitionToBattleRopes()
            }
            ACTION_FINISH_TREADMILL_TO_REST -> {
                completeTreadmillAndAdvance()
            }
            ACTION_ADVANCE_PHASE -> {
                handleAdvancePhaseCommand()
            }
            ACTION_OPEN_PICKER -> {
                enterActivityPicker(resetRestCounter = true)
            }
            ACTION_SELECT_ACTIVITY -> {
                val activityId = intent.getStringExtra(EXTRA_ACTIVITY_ID).orEmpty()
                if (activityId.isNotBlank()) {
                    selectAndStartActivity(activityId)
                }
            }
            ACTION_SET_PAUSED -> {
                val paused = intent.getBooleanExtra(EXTRA_PAUSED, false)
                setPausedInternal(paused)
            }
            ACTION_TOGGLE_PAUSE -> {
                setPausedInternal(!WearSessionHolder.state.value.isPaused)
            }
            ACTION_UNDO_LAST_SET -> {
                undoLastCompletedSet()
            }
            ACTION_ADD_AND_SELECT_EXERCISE -> {
                val rawEx = intent.getStringExtra(EXTRA_PLANNED_EXERCISE_JSON).orEmpty()
                if (rawEx.isNotBlank()) {
                    runCatching { DataLayerContract.decodePlannedExercise(rawEx) }
                        .onSuccess { addAndSelectExerciseInternal(it) }
                }
            }
            ACTION_EDIT_ACTIVE_SET -> {
                val rawCmd = intent.getStringExtra(EXTRA_EDIT_SET_JSON).orEmpty()
                if (rawCmd.isNotBlank()) {
                    runCatching { DataLayerContract.decodeEditActiveSet(rawCmd) }
                        .onSuccess { applyEditActiveSet(it) }
                }
            }
            ACTION_FINISH_WORKOUT -> {
                finishWorkoutSession()
            }
            ACTION_DISCARD_WORKOUT -> {
                val notifyPhone = intent.getBooleanExtra(EXTRA_NOTIFY_PHONE, true)
                discardWorkoutSession(notifyPhone)
            }
        }
        return START_STICKY
    }

    private fun startWorkoutSession(plan: WorkoutPlanPayload) {
        stopInternalLoops()
        acquireWakeLock()

        sessionStartEpochMs = System.currentTimeMillis()
        sessionStartElapsedRealtime = SystemClock.elapsedRealtime()
        initialStepCounterBaseline = -1f
        sensorStepDelta = 0
        sensorHeartRateBpm = 0
        resetHrStats()
        manualSwimLapsAdded = 0
        lastNativeSwimLaps = 0
        sensorActiveCaloriesMax = 0.0
        formulaActiveCalories = 0.0
        lastTreadmillPhase = TreadmillPhase.WARMUP

        val hasTreadmill = plan.treadmillConfig?.enabled == true
        val hasStrength = (plan.mode == WorkoutMode.UPPER_BODY || plan.mode == WorkoutMode.LOWER_BODY) &&
            plan.exercises.isNotEmpty()
        val hasBattleRopes = plan.mode == WorkoutMode.ONLY_CARDIO && plan.battleRopesConfig?.enabled == true

        // Cardio protocol runs FIRST when enabled; otherwise open Activity Picker so user chooses ANY exercise/activity (no forced order!)
        val initialStage = when {
            plan.isCustomWorkout ->
                if (hasTreadmill) WearStage.TREADMILL_ACTIVE else WearStage.ACTIVITY_PICKER
            plan.mode == WorkoutMode.UPPER_BODY || plan.mode == WorkoutMode.LOWER_BODY ->
                if (hasTreadmill) WearStage.TREADMILL_ACTIVE
                else if (hasStrength) WearStage.ACTIVITY_PICKER
                else WearStage.TREADMILL_ACTIVE
            plan.mode == WorkoutMode.ONLY_CARDIO ->
                if (hasTreadmill) WearStage.TREADMILL_ACTIVE
                else if (hasBattleRopes) WearStage.ACTIVITY_PICKER
                else WearStage.TREADMILL_ACTIVE
            else -> WearStage.SWIMMING_ACTIVE
        }

        // All strength exercises use manual rep logging pre-filled with the exercise's target reps
        val initialReps = plan.exercises.firstOrNull()?.targetReps ?: 12

        val poolMeters = plan.swimConfig?.poolLengthMeters ?: 25
        val engageWaterLockImmediately = plan.mode == WorkoutMode.CARDIO_SWIMMING &&
            (plan.swimConfig?.autoWaterLock ?: true)

        val treadmillCfg = plan.treadmillConfig
        val initialTreadmillSnapshot = treadmillCfg?.let {
            CalorieAndTimerEngine.evaluateTreadmillPhase(0, it)
        }

        WearSessionHolder.update {
            WearWorkoutUiState(
                stage = initialStage,
                plan = plan,
                mode = plan.mode,
                currentExerciseIndex = 0,
                currentSetNumber = 1,
                currentReps = initialReps,
                autoIdleProgress = 0f,
                restSecondsRemaining = 0,
                restDurationSeconds = plan.exercises.firstOrNull()?.restSeconds ?: plan.restDurationSeconds,
                completedSets = emptyList(),
                treadmillElapsedSeconds = 0,
                treadmillCompletedDurationSeconds = 0,
                treadmillPhase = initialTreadmillSnapshot?.phase ?: TreadmillPhase.WARMUP,
                treadmillPhaseRemainingSeconds = initialTreadmillSnapshot?.phaseRemainingSeconds ?: 120,
                treadmillTargetInclineDisplay = initialTreadmillSnapshot?.targetInclineDisplay ?: "0%–3%",
                treadmillTargetSpeedKmh = initialTreadmillSnapshot?.targetSpeedKmh ?: 3.5,
                showTreadmillTransitionFlash = false,
                transitionRestSeconds = 0,
                transitionNextStage = WearStage.IDLE,
                totalTransitionRestAccumulatedSeconds = 0,
                battleRopesRound = 1,
                battleRopesTotalRounds = plan.battleRopesConfig?.rounds ?: 6,
                battleRopesWorking = true,
                battleRopesSecondsRemaining = plan.battleRopesConfig?.workSeconds ?: 30,
                battleRopesCompletedRounds = 0,
                poolLengthMeters = poolMeters,
                swimLaps = 0,
                swimMeters = 0,
                swimStrokes = 0,
                isWaterLocked = engageWaterLockImmediately,
                waterUnlockProgress = 0f,
                elapsedSeconds = 0L,
                heartRateBpm = 0,
                steps = 0,
                activeCalories = 0.0,
                lastSummary = null,
                syncedToPhone = false
            )
        }

        val notification = buildOngoingWorkoutNotification(plan.mode.displayName)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        if (engageWaterLockImmediately) {
            hapticEngine.vibrateWaterLockToggle()
        }

        registerSensorsForStage(plan.mode, initialStage)

        lifecycleScope.launch(Dispatchers.IO) {
            exerciseManager.startExercise(plan.mode, poolMeters)
        }

        startExerciseMetricsCollector()
        startSessionTicker()
        startTelemetrySyncLoop()
    }

    private fun registerSensorsForStage(mode: WorkoutMode, stage: WearStage) {
        sensorManager.unregisterListener(this)

        // Note: Custom IMU auto-rep counting and custom IMU swim heuristics are intentionally disabled.
        // Strength workouts use manual rep/set confirmation; Pool Swimming uses the watch's native
        // Wear Health Services ExerciseType.SWIMMING_POOL hardware pool-swim tracker exclusively.

        // Step counter active for treadmill & general workouts (off main thread!)
        if (mode != WorkoutMode.CARDIO_SWIMMING) {
            sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)?.let { stepSensor ->
                sensorManager.registerListener(this, stepSensor, SensorManager.SENSOR_DELAY_UI, sensorHandler)
            }
        }

        // Direct HR sensor fallback alongside Health Services ExerciseClient (off main thread!)
        sensorManager.getDefaultSensor(Sensor.TYPE_HEART_RATE)?.let { hrSensor ->
            sensorManager.registerListener(this, hrSensor, SensorManager.SENSOR_DELAY_NORMAL, sensorHandler)
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        val state = WearSessionHolder.state.value
        if (state.isPaused) return
        when (event.sensor.type) {
            Sensor.TYPE_STEP_COUNTER -> {
                val totalSinceBoot = event.values.firstOrNull() ?: return
                if (initialStepCounterBaseline < 0f) {
                    initialStepCounterBaseline = totalSinceBoot
                }
                sensorStepDelta = (totalSinceBoot - initialStepCounterBaseline).toInt().coerceAtLeast(0)
                val hsSteps = exerciseManager.metrics.value.stepsTotal.toInt()
                WearSessionHolder.update { it.copy(steps = maxOf(sensorStepDelta, hsSteps)) }
            }
            Sensor.TYPE_HEART_RATE -> {
                val bpm = event.values.firstOrNull()?.roundToInt() ?: 0
                if (bpm in 35..225) {
                    sensorHeartRateBpm = bpm
                    if (exerciseManager.metrics.value.heartRateBpm == 0) {
                        recordHrSample(bpm)
                        WearSessionHolder.update { it.copy(heartRateBpm = bpm) }
                    }
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun startExerciseMetricsCollector() {
        exerciseMetricsJob?.cancel()
        exerciseMetricsJob = lifecycleScope.launch {
            exerciseManager.metrics.collect { metrics ->
                val resolvedHr = metrics.heartRateBpm.takeIf { it > 0 } ?: sensorHeartRateBpm
                if (resolvedHr in 35..225) {
                    recordHrSample(resolvedHr)
                }
                if (metrics.swimLaps > lastNativeSwimLaps) {
                    lastNativeSwimLaps = metrics.swimLaps
                    hapticEngine.vibrateRepTick()
                }
                WearSessionHolder.update { current ->
                    // Pure native watch Pool Swim lap & distance counts (+ optional manual lap adjustments)
                    val totalLaps = (metrics.swimLaps + manualSwimLapsAdded).coerceAtLeast(0)
                    val totalStrokes = metrics.swimStrokes.coerceAtLeast(0)
                    val nativeMeters = metrics.distanceMeters.roundToInt()
                    val swimMeters = if (manualSwimLapsAdded > 0) {
                        maxOf(nativeMeters + (manualSwimLapsAdded * current.poolLengthMeters), totalLaps * current.poolLengthMeters)
                    } else if (nativeMeters > 0) {
                        nativeMeters
                    } else {
                        totalLaps * current.poolLengthMeters
                    }
                    val profile = current.plan?.userProfile ?: com.kinetix.pulse.shared.model.UserProfile()
                    // Convert Wear OS Health Services total calories to strictly ACTIVE calories (excluding resting BMR)
                    // and never stack formula calories on top of watch sensor readings!
                    val resolvedActiveCalories = if (metrics.caloriesTotal > 0.0) {
                        val netSensorActive = CalorieAndTimerEngine.subtractBmrFromTotalCalories(
                            totalCaloriesKcal = metrics.caloriesTotal,
                            durationSeconds = current.elapsedSeconds,
                            profile = profile
                        )
                        if (netSensorActive > sensorActiveCaloriesMax) {
                            sensorActiveCaloriesMax = netSensorActive
                        }
                        sensorActiveCaloriesMax
                    } else {
                        current.activeCalories
                    }
                    current.copy(
                        heartRateBpm = resolvedHr,
                        steps = maxOf(current.steps, metrics.stepsTotal.toInt(), sensorStepDelta),
                        swimLaps = totalLaps,
                        swimMeters = swimMeters,
                        swimStrokes = totalStrokes,
                        activeCalories = resolvedActiveCalories
                    )
                }
            }
        }
    }

    private fun startSessionTicker() {
        tickerJob?.cancel()
        tickerJob = lifecycleScope.launch {
            while (true) {
                delay(1000L)
                val state = WearSessionHolder.state.value
                val plan = state.plan ?: continue
                if (state.stage == WearStage.IDLE || state.stage == WearStage.SUMMARY || state.isPaused) continue

                val nextElapsed = state.elapsedSeconds + 1L

                // Compute per-second incremental calories using live HR (Keytel) or ACSM/MET equations
                val kcalPerMin = when {
                    state.heartRateBpm >= 65 ->
                        CalorieAndTimerEngine.heartRateKcalPerMinute(state.heartRateBpm, plan.userProfile)
                    state.stage == WearStage.TREADMILL_ACTIVE -> {
                        val incline = when (state.treadmillPhase) {
                            TreadmillPhase.WARMUP -> state.treadmillConfig.warmupAvgInclinePercent
                            TreadmillPhase.COOLDOWN -> state.treadmillConfig.cooldownAvgInclinePercent
                            else -> state.treadmillConfig.mainInclinePercent.toDouble()
                        }
                        CalorieAndTimerEngine.treadmillKcalPerMinute(
                            speedKmh = state.treadmillTargetSpeedKmh,
                            inclinePercent = incline,
                            profile = plan.userProfile
                        )
                    }
                    state.stage == WearStage.BATTLE_ROPES_ACTIVE ->
                        CalorieAndTimerEngine.metKcalPerMinute(
                            if (state.battleRopesWorking) 10.3 else 3.0,
                            plan.userProfile
                        )
                    state.stage == WearStage.SWIMMING_ACTIVE ->
                        CalorieAndTimerEngine.metKcalPerMinute(7.8, plan.userProfile)
                    state.stage == WearStage.REST_COUNTDOWN ||
                        state.stage == WearStage.TRANSITION_REST ||
                        state.stage == WearStage.ACTIVITY_PICKER ->
                        CalorieAndTimerEngine.metKcalPerMinute(2.6, plan.userProfile)
                    else ->
                        CalorieAndTimerEngine.metKcalPerMinute(5.6, plan.userProfile)
                }
                // Compute strictly ACTIVE formula kcal/min (excluding resting BMR) as fallback only when sensor calories aren't reporting
                val activeFormulaKcalPerMin = CalorieAndTimerEngine.netActiveKcalPerMinute(kcalPerMin, plan.userProfile)
                formulaActiveCalories += activeFormulaKcalPerMin / 60.0
                val hsTotalCalories = exerciseManager.metrics.value.caloriesTotal
                val nextCalories = if (hsTotalCalories > 0.0) {
                    val netSensor = CalorieAndTimerEngine.subtractBmrFromTotalCalories(
                        totalCaloriesKcal = hsTotalCalories,
                        durationSeconds = nextElapsed,
                        profile = plan.userProfile
                    )
                    if (netSensor > sensorActiveCaloriesMax) {
                        sensorActiveCaloriesMax = netSensor
                    }
                    sensorActiveCaloriesMax
                } else {
                    formulaActiveCalories
                }

                when (state.stage) {
                    WearStage.REST_COUNTDOWN -> {
                        val remaining = (state.restSecondsRemaining - 1).coerceAtLeast(0)
                        WearSessionHolder.update {
                            it.copy(
                                elapsedSeconds = nextElapsed,
                                restSecondsRemaining = remaining,
                                activeCalories = nextCalories
                            )
                        }
                        if (remaining == 0) {
                            hapticEngine.vibrateRestComplete()
                            advanceAfterRest()
                        }
                    }
                    WearStage.TREADMILL_ACTIVE -> {
                        val nextTreadmillSec = state.treadmillElapsedSeconds + 1
                        val snapshot = CalorieAndTimerEngine.evaluateTreadmillPhase(
                            elapsedSeconds = nextTreadmillSec,
                            config = state.treadmillConfig
                        )
                        val transitionedPhase = (lastTreadmillPhase == TreadmillPhase.WARMUP &&
                            snapshot.phase == TreadmillPhase.MAIN_INCLINE) ||
                            (lastTreadmillPhase == TreadmillPhase.MAIN_INCLINE &&
                                snapshot.phase == TreadmillPhase.COOLDOWN)

                        if (transitionedPhase) {
                            lastTreadmillPhase = snapshot.phase
                            hapticEngine.vibrateTreadmillPhaseTransition()
                            WearSessionHolder.update {
                                it.copy(
                                    elapsedSeconds = nextElapsed,
                                    treadmillElapsedSeconds = nextTreadmillSec,
                                    treadmillPhase = snapshot.phase,
                                    treadmillPhaseRemainingSeconds = snapshot.phaseRemainingSeconds,
                                    treadmillTargetInclineDisplay = snapshot.targetInclineDisplay,
                                    treadmillTargetSpeedKmh = snapshot.targetSpeedKmh,
                                    showTreadmillTransitionFlash = true,
                                    activeCalories = nextCalories
                                )
                            }
                            lifecycleScope.launch {
                                delay(3500L)
                                WearSessionHolder.update { it.copy(showTreadmillTransitionFlash = false) }
                            }
                        } else if (snapshot.phase == TreadmillPhase.COMPLETED) {
                            WearSessionHolder.update {
                                it.copy(
                                    elapsedSeconds = nextElapsed,
                                    treadmillElapsedSeconds = nextTreadmillSec,
                                    treadmillPhase = TreadmillPhase.COMPLETED,
                                    treadmillPhaseRemainingSeconds = 0,
                                    activeCalories = nextCalories
                                )
                            }
                            completeTreadmillAndAdvance()
                        } else {
                            WearSessionHolder.update {
                                it.copy(
                                    elapsedSeconds = nextElapsed,
                                    treadmillElapsedSeconds = nextTreadmillSec,
                                    treadmillPhase = snapshot.phase,
                                    treadmillPhaseRemainingSeconds = snapshot.phaseRemainingSeconds,
                                    treadmillTargetInclineDisplay = snapshot.targetInclineDisplay,
                                    treadmillTargetSpeedKmh = snapshot.targetSpeedKmh,
                                    activeCalories = nextCalories
                                )
                            }
                        }
                    }
                    WearStage.TRANSITION_REST, WearStage.ACTIVITY_PICKER -> {
                        WearSessionHolder.update {
                            it.copy(
                                elapsedSeconds = nextElapsed,
                                transitionRestSeconds = it.transitionRestSeconds + 1,
                                totalTransitionRestAccumulatedSeconds = it.totalTransitionRestAccumulatedSeconds + 1,
                                activeCalories = nextCalories
                            )
                        }
                    }
                    WearStage.BATTLE_ROPES_ACTIVE -> {
                        val ropesCfg = state.battleRopesConfig
                        val remaining = (state.battleRopesSecondsRemaining - 1).coerceAtLeast(0)
                        if (remaining > 0) {
                            WearSessionHolder.update {
                                it.copy(
                                    elapsedSeconds = nextElapsed,
                                    battleRopesSecondsRemaining = remaining,
                                    activeCalories = nextCalories
                                )
                            }
                        } else if (state.battleRopesWorking) {
                            val completedRds = state.battleRopesRound
                            if (state.battleRopesRound >= state.battleRopesTotalRounds) {
                                val hasRemainingCoreOrStrength = plan.exercises.any { ex ->
                                    state.completedSetsForExercise(ex.exerciseId) < ex.targetSets
                                }
                                WearSessionHolder.update {
                                    it.copy(
                                        elapsedSeconds = nextElapsed,
                                        battleRopesCompletedRounds = completedRds,
                                        battleRopesSecondsRemaining = 0,
                                        activeCalories = nextCalories
                                    )
                                }
                                if (hasRemainingCoreOrStrength) {
                                    hapticEngine.vibrateSetCompleteDoublePulse()
                                    enterActivityPicker(resetRestCounter = true)
                                } else {
                                    finishWorkoutSession()
                                }
                            } else {
                                hapticEngine.vibrateSetCompleteDoublePulse()
                                WearSessionHolder.update {
                                    it.copy(
                                        elapsedSeconds = nextElapsed,
                                        battleRopesWorking = false,
                                        battleRopesCompletedRounds = completedRds,
                                        battleRopesSecondsRemaining = ropesCfg?.restSeconds ?: 30,
                                        activeCalories = nextCalories
                                    )
                                }
                            }
                        } else {
                            hapticEngine.vibrateRestComplete()
                            WearSessionHolder.update {
                                it.copy(
                                    elapsedSeconds = nextElapsed,
                                    battleRopesWorking = true,
                                    battleRopesRound = state.battleRopesRound + 1,
                                    battleRopesSecondsRemaining = ropesCfg?.workSeconds ?: 30,
                                    activeCalories = nextCalories
                                )
                            }
                        }
                    }
                    else -> {
                        WearSessionHolder.update {
                            it.copy(
                                elapsedSeconds = nextElapsed,
                                activeCalories = nextCalories
                            )
                        }
                    }
                }
            }
        }
    }

    private fun buildLiveTelemetry(state: WearWorkoutUiState, plan: WorkoutPlanPayload): LiveWorkoutTelemetry {
        val exercise = state.currentExercise
        val basePhaseLabel = when (state.stage) {
            WearStage.STRENGTH_ACTIVE -> {
                val activeExMode = exercise?.mode ?: state.mode
                if (activeExMode == WorkoutMode.UPPER_BODY) "UPPER BODY · STRENGTH" else "LOWER BODY · STRENGTH"
            }
            WearStage.REST_COUNTDOWN -> "RECOVERY REST · ${UnitFormatter.formatRestDuration(state.restDurationSeconds)}"
            WearStage.TREADMILL_ACTIVE -> when (state.treadmillPhase) {
                TreadmillPhase.WARMUP -> "Treadmill Warm-up · ${state.treadmillConfig.warmupInclineRange}"
                TreadmillPhase.COOLDOWN -> "Treadmill Cool-down · ${state.treadmillConfig.cooldownInclineRange}"
                else -> "${state.treadmillConfig.mainInclinePercent}% Walk · ${UnitFormatter.formatSpeedDual(state.treadmillTargetSpeedKmh)}"
            }
            WearStage.ACTIVITY_PICKER -> "CHOOSE NEXT ACTIVITY"
            WearStage.TRANSITION_REST -> {
                val nextLabel = nextPhaseLabelFor(state)
                "REST BEFORE ${nextLabel.uppercase()}"
            }
            WearStage.BATTLE_ROPES_ACTIVE ->
                "Battle Ropes · R${state.battleRopesRound}/${state.battleRopesTotalRounds} (${if (state.battleRopesWorking) "WORK" else "REST"})"
            WearStage.SWIMMING_ACTIVE -> "25M POOL SWIM · ${if (state.isWaterLocked) "WATER LOCK" else "UNLOCKED"}"
            else -> state.mode.displayName
        }
        val phaseLabel = if (state.isPaused) "PAUSED · $basePhaseLabel" else basePhaseLabel
        val setsMap = state.completedSets.groupingBy { it.exerciseId }.eachCount()

        return LiveWorkoutTelemetry(
            sessionId = plan.sessionId,
            mode = state.mode,
            phaseLabel = phaseLabel,
            currentExerciseName = if (state.stage == WearStage.STRENGTH_ACTIVE || state.stage == WearStage.REST_COUNTDOWN) {
                exercise?.name.orEmpty()
            } else "",
            currentWeightDisplay = if (state.stage == WearStage.STRENGTH_ACTIVE || state.stage == WearStage.REST_COUNTDOWN) {
                exercise?.let { it.unit.format(it.weight) }.orEmpty()
            } else "",
            currentSet = state.currentSetNumber,
            totalSets = exercise?.targetSets ?: 0,
            currentReps = state.currentReps,
            targetReps = exercise?.targetReps ?: 0,
            targetRepRangeLabel = exercise?.repRangeLabel.orEmpty(),
            heartRateBpm = state.heartRateBpm,
            activeCalories = state.activeCalories,
            elapsedSeconds = state.elapsedSeconds,
            phaseRemainingSeconds = if (state.stage == WearStage.BATTLE_ROPES_ACTIVE) {
                state.battleRopesSecondsRemaining
            } else {
                state.treadmillPhaseRemainingSeconds
            },
            treadmillSpeedKmh = state.treadmillTargetSpeedKmh,
            treadmillInclinePercent = state.treadmillConfig.mainInclinePercent,
            battleRopesRound = if (state.stage == WearStage.BATTLE_ROPES_ACTIVE) state.battleRopesRound else state.battleRopesCompletedRounds,
            battleRopesTotalRounds = state.battleRopesTotalRounds,
            battleRopesWorking = state.stage == WearStage.BATTLE_ROPES_ACTIVE && state.battleRopesWorking,
            swimMeters = state.swimMeters,
            swimLaps = state.swimLaps,
            swimStrokes = state.swimStrokes,
            steps = state.steps,
            isResting = state.stage == WearStage.REST_COUNTDOWN,
            restSecondsRemaining = state.restSecondsRemaining,
            restDurationSeconds = state.restDurationSeconds,
            isTreadmillActive = state.stage == WearStage.TREADMILL_ACTIVE,
            treadmillElapsedSeconds = maxOf(state.treadmillElapsedSeconds, state.treadmillCompletedDurationSeconds),
            isTransitionRest = state.stage == WearStage.TRANSITION_REST,
            isPickingActivity = state.stage == WearStage.ACTIVITY_PICKER,
            transitionRestSeconds = state.transitionRestSeconds,
            nextPhaseTitle = nextPhaseLabelFor(state),
            completedSetsByExercise = setsMap,
            completedSets = state.completedSets,
            isPaused = state.isPaused,
            isWaterLocked = state.isWaterLocked
        )
    }

    private fun pushTelemetrySnapshotNow() {
        val state = WearSessionHolder.state.value
        val plan = state.plan ?: return
        if (state.stage == WearStage.IDLE || state.stage == WearStage.SUMMARY) return
        val app = application as KinetixWearApp
        val telemetry = buildLiveTelemetry(state, plan)
        lifecycleScope.launch(Dispatchers.IO) {
            app.wearDataSync.sendLiveTelemetry(telemetry)
        }
    }

    private fun startTelemetrySyncLoop() {
        telemetrySyncJob?.cancel()
        telemetrySyncJob = lifecycleScope.launch(Dispatchers.IO) {
            val app = application as KinetixWearApp
            while (true) {
                delay(2000L)
                val state = WearSessionHolder.state.value
                val plan = state.plan ?: continue
                if (state.stage == WearStage.IDLE || state.stage == WearStage.SUMMARY) continue
                app.wearDataSync.sendLiveTelemetry(buildLiveTelemetry(state, plan))
            }
        }
    }

    private fun adjustCurrentReps(delta: Int) {
        WearSessionHolder.update { state ->
            val updated = (state.currentReps + delta).coerceIn(1, 50)
            state.copy(currentReps = updated, autoIdleProgress = 0f)
        }
    }

    /** Per-set weight manual override on Watch: bumps active exercise working weight without altering already-logged earlier sets. */
    private fun adjustCurrentWeight(delta: Double) {
        var changed = false
        WearSessionHolder.update { state ->
            val plan = state.plan ?: return@update state
            val idx = state.currentExerciseIndex
            val ex = plan.exercises.getOrNull(idx) ?: return@update state
            val nextWeight = (((ex.weight + delta).coerceIn(0.0, 500.0)) * 2.0).roundToInt() / 2.0
            if (nextWeight == ex.weight) return@update state
            changed = true
            val updatedExercises = plan.exercises.mapIndexed { i, item ->
                if (i == idx) item.copy(weight = nextWeight) else item
            }
            state.copy(plan = plan.copy(exercises = updatedExercises))
        }
        if (changed) {
            hapticEngine.vibrateRepTick()
            pushTelemetrySnapshotNow()
        }
    }

    private fun adjustCurrentRestSeconds(deltaSeconds: Int) {
        WearSessionHolder.update { state ->
            if (state.stage != WearStage.REST_COUNTDOWN) return@update state
            val updatedRemaining = (state.restSecondsRemaining + deltaSeconds).coerceIn(5, 600)
            state.copy(
                restSecondsRemaining = updatedRemaining,
                restDurationSeconds = maxOf(state.restDurationSeconds, updatedRemaining)
            )
        }
    }

    private fun completeCurrentSet(autoDetected: Boolean) {
        val state = WearSessionHolder.state.value
        val exercise = state.currentExercise ?: return
        if (state.stage != WearStage.STRENGTH_ACTIVE) return

        val actualReps = when {
            state.currentReps > 0 -> state.currentReps
            else -> exercise.targetReps
        }

        val completedLog = CompletedSetPayload(
            exerciseId = exercise.exerciseId,
            exerciseName = exercise.name,
            setNumber = state.currentSetNumber,
            targetReps = exercise.targetReps,
            actualReps = actualReps,
            weight = exercise.weight,
            unit = exercise.unit,
            completedAtEpochMs = System.currentTimeMillis(),
            autoDetected = autoDetected
        )

        hapticEngine.vibrateSetCompleteDoublePulse()

        val plan = state.plan
        val updatedSets = state.completedSets + completedLog
        val doneForThisExercise = updatedSets.count { it.exerciseId == exercise.exerciseId }
        val isExerciseDone = doneForThisExercise >= exercise.targetSets
        val allExercisesDone = plan != null && plan.exercises.all { ex ->
            updatedSets.count { it.exerciseId == ex.exerciseId } >= ex.targetSets
        }

        if (isExerciseDone) {
            // Never auto-select or auto-start the next exercise! Let the user rest & pick which activity comes next.
            WearSessionHolder.update {
                it.copy(
                    stage = WearStage.ACTIVITY_PICKER,
                    completedSets = updatedSets,
                    transitionRestSeconds = 0,
                    restSecondsRemaining = 0,
                    autoIdleProgress = 0f
                )
            }
            registerSensorsForStage(state.mode, WearStage.ACTIVITY_PICKER)
            if (allExercisesDone) {
                hapticEngine.vibrateWorkoutFinished()
            }
        } else {
            // Between sets of the SAME exercise: run hypertrophy rest countdown (user can also switch activity anytime)
            val restSec = exercise.restSeconds.coerceIn(15, 600)
            WearSessionHolder.update {
                it.copy(
                    stage = WearStage.REST_COUNTDOWN,
                    completedSets = updatedSets,
                    restSecondsRemaining = restSec,
                    restDurationSeconds = restSec,
                    autoIdleProgress = 0f
                )
            }
            registerSensorsForStage(state.mode, WearStage.REST_COUNTDOWN)
        }
    }

    private fun advanceAfterRest() {
        val state = WearSessionHolder.state.value
        val plan = state.plan ?: return
        val exercise = state.currentExercise ?: return

        val doneForThis = state.completedSets.count { it.exerciseId == exercise.exerciseId }
        if (doneForThis >= exercise.targetSets) {
            enterActivityPicker(resetRestCounter = true)
            return
        }

        val nextSet = (doneForThis + 1).coerceAtMost(exercise.targetSets)
        val initialReps = exercise.targetReps

        WearSessionHolder.update {
            it.copy(
                stage = WearStage.STRENGTH_ACTIVE,
                currentSetNumber = nextSet,
                currentReps = initialReps,
                autoIdleProgress = 0f,
                restSecondsRemaining = 0
            )
        }
        registerSensorsForStage(state.mode, WearStage.STRENGTH_ACTIVE)
    }

    private fun nextPhaseLabelFor(state: WearWorkoutUiState): String {
        val targetStage = when (state.stage) {
            WearStage.TRANSITION_REST -> state.transitionNextStage
            WearStage.TREADMILL_ACTIVE -> when {
                state.hasStrengthExercises -> WearStage.STRENGTH_ACTIVE
                state.battleRopesConfig != null -> WearStage.BATTLE_ROPES_ACTIVE
                else -> WearStage.SUMMARY
            }
            else -> WearStage.IDLE
        }
        return when (targetStage) {
            WearStage.BATTLE_ROPES_ACTIVE -> "Battle Ropes"
            WearStage.STRENGTH_ACTIVE -> when (state.plan?.splitTag) {
                "UPPER_A" -> "Upper A Lifts"
                "UPPER_B" -> "Upper B Lifts"
                else -> "${state.mode.displayName} Lifts"
            }
            else -> ""
        }
    }

    private fun handleAdvancePhaseCommand() {
        when (WearSessionHolder.state.value.stage) {
            WearStage.TREADMILL_ACTIVE -> completeTreadmillAndAdvance()
            WearStage.TRANSITION_REST -> startPhaseAfterTransitionRest()
            else -> Unit
        }
    }

    private fun completeTreadmillAndAdvance() {
        val state = WearSessionHolder.state.value
        val plan = state.plan ?: return
        if (state.stage != WearStage.TREADMILL_ACTIVE) return

        val trackedTreadmillSec = state.treadmillElapsedSeconds
        val hasStrength = plan.isCustomWorkout || plan.exercises.isNotEmpty()
        val hasRopes = plan.battleRopesConfig?.enabled == true

        if (!hasStrength && !hasRopes) {
            finishWorkoutSession()
            return
        }

        hapticEngine.vibrateSetCompleteDoublePulse()
        if (hasStrength) {
            // Open Activity Picker with live count-up rest timer so user selects ANY exercise in any order!
            WearSessionHolder.update {
                it.copy(
                    stage = WearStage.ACTIVITY_PICKER,
                    treadmillCompletedDurationSeconds = trackedTreadmillSec,
                    transitionRestSeconds = 0,
                    transitionNextStage = WearStage.STRENGTH_ACTIVE,
                    showTreadmillTransitionFlash = false
                )
            }
            registerSensorsForStage(state.mode, WearStage.ACTIVITY_PICKER)
        } else {
            // Cardio + Battle Ropes: dedicated Transition Rest screen counting up until user taps Start Ropes
            WearSessionHolder.update {
                it.copy(
                    stage = WearStage.TRANSITION_REST,
                    treadmillCompletedDurationSeconds = trackedTreadmillSec,
                    transitionRestSeconds = 0,
                    transitionNextStage = WearStage.BATTLE_ROPES_ACTIVE,
                    showTreadmillTransitionFlash = false
                )
            }
            registerSensorsForStage(state.mode, WearStage.TRANSITION_REST)
        }
    }

    private fun enterActivityPicker(resetRestCounter: Boolean) {
        val state = WearSessionHolder.state.value
        if (state.plan == null || state.stage == WearStage.IDLE || state.stage == WearStage.SUMMARY) return
        WearSessionHolder.update {
            it.copy(
                stage = WearStage.ACTIVITY_PICKER,
                transitionRestSeconds = if (resetRestCounter) 0 else it.transitionRestSeconds,
                restSecondsRemaining = 0,
                autoIdleProgress = 0f,
                showTreadmillTransitionFlash = false
            )
        }
        registerSensorsForStage(state.mode, WearStage.ACTIVITY_PICKER)
    }

    private fun setPausedInternal(paused: Boolean) {
        val current = WearSessionHolder.state.value
        if (current.stage == WearStage.IDLE || current.stage == WearStage.SUMMARY) return
        if (current.isPaused == paused) return
        hapticEngine.vibrateWaterLockToggle()
        WearSessionHolder.update { it.copy(isPaused = paused) }
        lifecycleScope.launch(Dispatchers.IO) {
            if (paused) exerciseManager.pauseExercise() else exerciseManager.resumeExercise()
        }
        pushTelemetrySnapshotNow()
    }

    private fun undoLastCompletedSet() {
        val state = WearSessionHolder.state.value
        val plan = state.plan ?: return
        if (state.completedSets.isEmpty()) return
        val removed = state.completedSets.last()
        val remaining = state.completedSets.dropLast(1)
        val exIdx = plan.exercises.indexOfFirst { it.exerciseId == removed.exerciseId }
        val doneForEx = remaining.count { it.exerciseId == removed.exerciseId }
        val targetEx = plan.exercises.getOrNull(exIdx)
        val nextSetNum = (doneForEx + 1).coerceAtLeast(1)
        val initReps = targetEx?.targetReps ?: 12

        hapticEngine.vibrateRepTick()

        WearSessionHolder.update { s ->
            if (exIdx >= 0 && (s.stage == WearStage.REST_COUNTDOWN || s.stage == WearStage.ACTIVITY_PICKER || s.stage == WearStage.STRENGTH_ACTIVE)) {
                s.copy(
                    stage = WearStage.STRENGTH_ACTIVE,
                    currentExerciseIndex = exIdx,
                    currentSetNumber = nextSetNum,
                    currentReps = initReps,
                    completedSets = remaining,
                    restSecondsRemaining = 0,
                    autoIdleProgress = 0f
                )
            } else {
                s.copy(completedSets = remaining)
            }
        }
        registerSensorsForStage(state.mode, WearSessionHolder.state.value.stage)
        pushTelemetrySnapshotNow()
    }

    private fun applyEditActiveSet(cmd: EditActiveSetCommand) {
        val state = WearSessionHolder.state.value
        val updated = if (cmd.delete) {
            state.completedSets.filterNot { it.completedAtEpochMs == cmd.completedAtEpochMs }
        } else {
            state.completedSets.map { log ->
                if (log.completedAtEpochMs == cmd.completedAtEpochMs) {
                    log.copy(
                        actualReps = cmd.actualReps.coerceIn(1, 100),
                        weight = cmd.weight.coerceAtLeast(0.0)
                    )
                } else {
                    log
                }
            }
        }
        WearSessionHolder.update { it.copy(completedSets = updated) }
        pushTelemetrySnapshotNow()
    }

    private fun addAndSelectExerciseInternal(exercise: PlannedExercise) {
        val state = WearSessionHolder.state.value
        val plan = state.plan ?: return
        val existingIndex = plan.exercises.indexOfFirst { it.exerciseId == exercise.exerciseId }
        val updatedPlan = if (existingIndex >= 0) {
            plan
        } else {
            plan.copy(exercises = plan.exercises + exercise.copy(sortOrder = plan.exercises.size))
        }
        val targetIndex = updatedPlan.exercises.indexOfFirst { it.exerciseId == exercise.exerciseId }
        if (targetIndex < 0) return
        val target = updatedPlan.exercises[targetIndex]
        val alreadyDone = state.completedSets.count { it.exerciseId == target.exerciseId }
        val nextSet = (alreadyDone + 1).coerceAtLeast(1)
        val initialReps = target.targetReps

        hapticEngine.vibrateRestComplete()
        WearSessionHolder.update {
            it.copy(
                plan = updatedPlan,
                stage = WearStage.STRENGTH_ACTIVE,
                isPaused = false,
                currentExerciseIndex = targetIndex,
                currentSetNumber = nextSet,
                currentReps = initialReps,
                autoIdleProgress = 0f,
                restSecondsRemaining = 0,
                restDurationSeconds = target.restSeconds,
                showTreadmillTransitionFlash = false
            )
        }
        registerSensorsForStage(target.mode, WearStage.STRENGTH_ACTIVE)
        pushTelemetrySnapshotNow()
    }

    private fun selectAndStartActivity(activityId: String) {
        val state = WearSessionHolder.state.value
        val plan = state.plan ?: return
        if (activityId == DataLayerContract.ACTIVITY_ID_BATTLE_ROPES) {
            if (plan.battleRopesConfig == null) {
                WearSessionHolder.update {
                    it.copy(plan = plan.copy(battleRopesConfig = BattleRopesConfig(enabled = true)))
                }
            }
            transitionToBattleRopes()
            pushTelemetrySnapshotNow()
            return
        }
        if (activityId == DataLayerContract.ACTIVITY_ID_TREADMILL) {
            val cfg = plan.treadmillConfig ?: TreadmillConfig(enabled = true)
            val updatedPlan = if (plan.treadmillConfig == null) plan.copy(treadmillConfig = cfg) else plan
            val snapshot = CalorieAndTimerEngine.evaluateTreadmillPhase(state.treadmillElapsedSeconds, cfg)
            lastTreadmillPhase = snapshot.phase
            WearSessionHolder.update {
                it.copy(
                    plan = updatedPlan,
                    stage = WearStage.TREADMILL_ACTIVE,
                    isPaused = false,
                    treadmillPhase = snapshot.phase,
                    treadmillPhaseRemainingSeconds = snapshot.phaseRemainingSeconds,
                    treadmillTargetInclineDisplay = snapshot.targetInclineDisplay,
                    treadmillTargetSpeedKmh = snapshot.targetSpeedKmh,
                    showTreadmillTransitionFlash = false
                )
            }
            registerSensorsForStage(WorkoutMode.ONLY_CARDIO, WearStage.TREADMILL_ACTIVE)
            pushTelemetrySnapshotNow()
            return
        }
        val exIndex = plan.exercises.indexOfFirst { it.exerciseId == activityId }
        if (exIndex < 0) {
            // Allow picking ANY exercise from the full catalog even outside the current plan!
            val spec = ExerciseSeedData.specs.firstOrNull { it.id == activityId } ?: return
            val adHoc = PlannedExercise(
                exerciseId = spec.id,
                name = spec.name,
                mode = spec.mode,
                targetSets = 3,
                targetReps = spec.defaultReps,
                minReps = spec.minReps,
                maxReps = spec.maxReps,
                weight = spec.progressionWeights.last(),
                unit = spec.unit,
                restSeconds = spec.defaultRestSeconds,
                sortOrder = plan.exercises.size
            )
            addAndSelectExerciseInternal(adHoc)
            return
        }
        val ex = plan.exercises[exIndex]
        val alreadyDone = state.completedSets.count { it.exerciseId == ex.exerciseId }
        val nextSet = (alreadyDone + 1).coerceAtLeast(1)
        val initialReps = ex.targetReps
        hapticEngine.vibrateRestComplete()
        WearSessionHolder.update {
            it.copy(
                stage = WearStage.STRENGTH_ACTIVE,
                isPaused = false,
                currentExerciseIndex = exIndex,
                currentSetNumber = nextSet,
                currentReps = initialReps,
                autoIdleProgress = 0f,
                restSecondsRemaining = 0,
                restDurationSeconds = ex.restSeconds,
                showTreadmillTransitionFlash = false
            )
        }
        registerSensorsForStage(ex.mode, WearStage.STRENGTH_ACTIVE)
        pushTelemetrySnapshotNow()
    }

    private fun startPhaseAfterTransitionRest() {
        val state = WearSessionHolder.state.value
        if (state.stage != WearStage.TRANSITION_REST) return
        when (state.transitionNextStage) {
            WearStage.BATTLE_ROPES_ACTIVE -> transitionToBattleRopes()
            WearStage.STRENGTH_ACTIVE -> enterActivityPicker(resetRestCounter = false)
            else -> finishWorkoutSession()
        }
    }

    private fun transitionToBattleRopes() {
        val state = WearSessionHolder.state.value
        val cfg = state.battleRopesConfig ?: return
        hapticEngine.vibrateTreadmillPhaseTransition()
        WearSessionHolder.update {
            it.copy(
                stage = WearStage.BATTLE_ROPES_ACTIVE,
                treadmillCompletedDurationSeconds = maxOf(it.treadmillCompletedDurationSeconds, it.treadmillElapsedSeconds),
                battleRopesRound = 1,
                battleRopesTotalRounds = cfg.rounds,
                battleRopesWorking = true,
                battleRopesSecondsRemaining = cfg.workSeconds,
                battleRopesCompletedRounds = 0,
                showTreadmillTransitionFlash = false
            )
        }
        registerSensorsForStage(state.mode, WearStage.BATTLE_ROPES_ACTIVE)
    }

    private fun adjustTreadmillSpeedInternal(delta: Double) {
        WearSessionHolder.update { state ->
            val currentPlan = state.plan ?: return@update state
            val cfg = state.treadmillConfig
            val updatedSpeed = (((cfg.mainSpeedKmh + delta) * 10.0).roundToInt() / 10.0)
                .coerceIn(com.kinetix.pulse.shared.model.TreadmillConfig.MIN_SPEED_KMH, com.kinetix.pulse.shared.model.TreadmillConfig.MAX_SPEED_KMH)
            val updatedCfg = cfg.copy(mainSpeedKmh = updatedSpeed)
            val snapshot = CalorieAndTimerEngine.evaluateTreadmillPhase(state.treadmillElapsedSeconds, updatedCfg)
            state.copy(
                plan = currentPlan.copy(treadmillConfig = updatedCfg),
                treadmillTargetSpeedKmh = snapshot.targetSpeedKmh
            )
        }
    }

    private fun setWaterLockInternal(locked: Boolean) {
        hapticEngine.vibrateWaterLockToggle()
        WearSessionHolder.update {
            it.copy(
                isWaterLocked = locked,
                waterUnlockProgress = 0f
            )
        }
    }

    private fun updateSwimTotals() {
        val hsMetrics = exerciseManager.metrics.value
        WearSessionHolder.update { current ->
            val laps = (hsMetrics.swimLaps + manualSwimLapsAdded).coerceAtLeast(0)
            val nativeMeters = hsMetrics.distanceMeters.roundToInt()
            val meters = if (manualSwimLapsAdded > 0) {
                maxOf(nativeMeters + (manualSwimLapsAdded * current.poolLengthMeters), laps * current.poolLengthMeters)
            } else if (nativeMeters > 0) {
                nativeMeters
            } else {
                laps * current.poolLengthMeters
            }
            current.copy(
                swimLaps = laps,
                swimMeters = meters,
                swimStrokes = hsMetrics.swimStrokes.coerceAtLeast(0)
            )
        }
    }

    private fun finishWorkoutSession() {
        val state = WearSessionHolder.state.value
        val plan = state.plan ?: return
        if (state.stage == WearStage.SUMMARY) return

        stopInternalLoops()
        hapticEngine.vibrateWorkoutFinished()

        val finishedMs = System.currentTimeMillis()
        val (avgHr, maxHr) = snapshotHrStats(state.heartRateBpm)
        val totalTreadmillSecs = maxOf(state.treadmillElapsedSeconds, state.treadmillCompletedDurationSeconds)
        val treadmillDone = totalTreadmillSecs > 0
        val warmupSecs = totalTreadmillSecs.coerceAtMost(state.treadmillConfig.warmupSeconds)
        val mainSecs = (totalTreadmillSecs - state.treadmillConfig.warmupSeconds).coerceAtLeast(0)

        val ropesDone = state.battleRopesCompletedRounds > 0 || state.stage == WearStage.BATTLE_ROPES_ACTIVE
        val ropesRounds = maxOf(
            state.battleRopesCompletedRounds,
            if (state.stage == WearStage.BATTLE_ROPES_ACTIVE) state.battleRopesRound else 0
        )

        val summary = WorkoutSummaryPayload(
            sessionId = plan.sessionId,
            mode = state.mode,
            splitTag = plan.splitTag,
            startedAtEpochMs = sessionStartEpochMs,
            finishedAtEpochMs = finishedMs,
            durationSeconds = state.elapsedSeconds.coerceAtLeast(1L),
            completedSets = state.completedSets,
            treadmillCompleted = treadmillDone,
            treadmillWarmupSeconds = warmupSecs,
            treadmillMainSeconds = mainSecs,
            treadmillInclinePercent = state.treadmillConfig.mainInclinePercent,
            treadmillSpeedKmh = state.treadmillConfig.mainSpeedKmh,
            transitionRestSeconds = state.totalTransitionRestAccumulatedSeconds,
            battleRopesCompleted = ropesDone,
            battleRopesRounds = ropesRounds,
            swimLaps = state.swimLaps,
            swimMeters = state.swimMeters,
            swimStrokes = state.swimStrokes,
            poolLengthMeters = state.poolLengthMeters,
            totalSteps = state.steps,
            avgHeartRateBpm = avgHr,
            maxHeartRateBpm = maxHr,
            totalCaloriesBurned = state.activeCalories
        )

        WearSessionHolder.update {
            it.copy(
                stage = WearStage.SUMMARY,
                isWaterLocked = false,
                lastSummary = summary,
                syncedToPhone = false
            )
        }

        lifecycleScope.launch(Dispatchers.IO) {
            exerciseManager.endExercise()
            val app = application as KinetixWearApp
            val synced = app.wearDataSync.syncCompletedWorkoutSummary(summary)
            withContext(Dispatchers.Main) {
                val currentState = WearSessionHolder.state.value
                if (currentState.stage == WearStage.SUMMARY &&
                    currentState.lastSummary?.sessionId == summary.sessionId
                ) {
                    WearSessionHolder.update { it.copy(syncedToPhone = synced) }
                }
                if (currentState.stage == WearStage.IDLE || currentState.stage == WearStage.SUMMARY) {
                    releaseWakeLock()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                }
            }
        }
    }

    private fun discardWorkoutSession(notifyPhone: Boolean = true) {
        val discardedSessionId = WearSessionHolder.state.value.plan?.sessionId.orEmpty()
        stopInternalLoops()
        lastNativeSwimLaps = 0
        manualSwimLapsAdded = 0
        resetHrStats()
        WearSessionHolder.resetToIdle()

        lifecycleScope.launch(Dispatchers.IO) {
            exerciseManager.endExercise()
            if (notifyPhone && discardedSessionId.isNotBlank()) {
                val app = application as KinetixWearApp
                app.wearDataSync.sendDiscardWorkout(discardedSessionId)
            }
            withContext(Dispatchers.Main) {
                val currentState = WearSessionHolder.state.value
                if (currentState.stage == WearStage.IDLE || currentState.stage == WearStage.SUMMARY) {
                    releaseWakeLock()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                }
            }
        }
    }

    private fun buildOngoingWorkoutNotification(modeLabel: String): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notificationBuilder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("YSK Fitness · $modeLabel")
            .setContentText("Active workout tracking")
            .setSmallIcon(R.drawable.ic_kinetix_ongoing)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setContentIntent(pendingIntent)

        val ongoingStatus = Status.Builder()
            .addTemplate("#mode# · #time#")
            .addPart("mode", Status.TextPart(modeLabel))
            .addPart("time", Status.StopwatchPart(sessionStartElapsedRealtime))
            .build()

        val ongoingActivity = OngoingActivity.Builder(
            applicationContext,
            NOTIFICATION_ID,
            notificationBuilder
        )
            .setStaticIcon(R.drawable.ic_kinetix_ongoing)
            .setTouchIntent(pendingIntent)
            .setStatus(ongoingStatus)
            .build()

        ongoingActivity.apply(applicationContext)
        return notificationBuilder.build()
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "YSK Fitness Active Workout",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps workout timers, heart rate, and native 25m pool swim tracking active."
        }
        manager.createNotificationChannel(channel)
    }

    private fun acquireWakeLock() {
        releaseWakeLock()
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Kinetix::WearWorkoutWakeLock").apply {
            acquire(3 * 60 * 60 * 1000L) // up to 3 hours max safety cap
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { wl ->
            if (wl.isHeld) runCatching { wl.release() }
        }
        wakeLock = null
    }

    private fun stopInternalLoops() {
        tickerJob?.cancel()
        exerciseMetricsJob?.cancel()
        telemetrySyncJob?.cancel()
        sensorManager.unregisterListener(this)
    }

    override fun onDestroy() {
        if (WearSessionHolder.controller === this) {
            WearSessionHolder.controller = null
        }
        stopInternalLoops()
        if (::sensorThread.isInitialized) {
            sensorThread.quitSafely()
        }
        releaseWakeLock()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "KinetixWearService"
        private const val CHANNEL_ID = "kinetix_wear_workout_channel"
        private const val NOTIFICATION_ID = 4201

        const val ACTION_START_SESSION = "com.kinetix.pulse.wear.START_SESSION"
        const val ACTION_ADJUST_REPS = "com.kinetix.pulse.wear.ADJUST_REPS"
        const val ACTION_ADJUST_WEIGHT = "com.kinetix.pulse.wear.ADJUST_WEIGHT"
        const val ACTION_COMPLETE_SET = "com.kinetix.pulse.wear.COMPLETE_SET"
        const val ACTION_ADJUST_REST = "com.kinetix.pulse.wear.ADJUST_REST"
        const val ACTION_SKIP_REST = "com.kinetix.pulse.wear.SKIP_REST"
        const val ACTION_ADJUST_TREADMILL_SPEED = "com.kinetix.pulse.wear.ADJUST_TREADMILL_SPEED"
        const val ACTION_SET_WATER_LOCK = "com.kinetix.pulse.wear.SET_WATER_LOCK"
        const val ACTION_ADD_SWIM_LAP = "com.kinetix.pulse.wear.ADD_SWIM_LAP"
        const val ACTION_START_BATTLE_ROPES = "com.kinetix.pulse.wear.START_BATTLE_ROPES"
        const val ACTION_FINISH_TREADMILL_TO_REST = "com.kinetix.pulse.wear.FINISH_TREADMILL_TO_REST"
        const val ACTION_ADVANCE_PHASE = "com.kinetix.pulse.wear.ADVANCE_PHASE"
        const val ACTION_OPEN_PICKER = "com.kinetix.pulse.wear.OPEN_PICKER"
        const val ACTION_SELECT_ACTIVITY = "com.kinetix.pulse.wear.SELECT_ACTIVITY"
        const val ACTION_SET_PAUSED = "com.kinetix.pulse.wear.SET_PAUSED"
        const val ACTION_TOGGLE_PAUSE = "com.kinetix.pulse.wear.TOGGLE_PAUSE"
        const val ACTION_UNDO_LAST_SET = "com.kinetix.pulse.wear.UNDO_LAST_SET"
        const val ACTION_ADD_AND_SELECT_EXERCISE = "com.kinetix.pulse.wear.ADD_AND_SELECT_EXERCISE"
        const val ACTION_EDIT_ACTIVE_SET = "com.kinetix.pulse.wear.EDIT_ACTIVE_SET"
        const val ACTION_FINISH_WORKOUT = "com.kinetix.pulse.wear.FINISH_WORKOUT"
        const val ACTION_DISCARD_WORKOUT = "com.kinetix.pulse.wear.DISCARD_WORKOUT"

        const val EXTRA_DELTA = "extra_delta"
        const val EXTRA_WEIGHT_DELTA = "extra_weight_delta"
        const val EXTRA_SPEED_DELTA = "extra_speed_delta"
        const val EXTRA_LOCKED = "extra_locked"
        const val EXTRA_NOTIFY_PHONE = "extra_notify_phone"
        const val EXTRA_ACTIVITY_ID = "extra_activity_id"
        const val EXTRA_PAUSED = "extra_paused"
        const val EXTRA_PLANNED_EXERCISE_JSON = "extra_planned_exercise_json"
        const val EXTRA_EDIT_SET_JSON = "extra_edit_set_json"

        fun startWorkout(context: Context, plan: WorkoutPlanPayload) {
            val intent = Intent(context, WearWorkoutService::class.java).apply {
                action = ACTION_START_SESSION
                putExtra(DataLayerContract.EXTRA_WORKOUT_PLAN_JSON, DataLayerContract.encodePlan(plan))
            }
            context.startForegroundService(intent)
        }

        fun sendAction(context: Context, action: String, extras: (Intent.() -> Unit)? = null) {
            val intent = Intent(context, WearWorkoutService::class.java).apply {
                this.action = action
                extras?.invoke(this)
            }
            context.startService(intent)
        }
    }
}
