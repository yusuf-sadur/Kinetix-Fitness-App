package com.kinetix.pulse.service

import androidx.compose.runtime.Immutable
import com.kinetix.pulse.shared.logic.TreadmillPhase
import com.kinetix.pulse.shared.model.BattleRopesConfig
import com.kinetix.pulse.shared.model.CompletedSetPayload
import com.kinetix.pulse.shared.model.PlannedExercise
import com.kinetix.pulse.shared.model.TreadmillConfig
import com.kinetix.pulse.shared.model.WorkoutMode
import com.kinetix.pulse.shared.model.WorkoutPlanPayload
import com.kinetix.pulse.shared.model.WorkoutSummaryPayload
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class WearStage {
    IDLE,
    ACTIVITY_PICKER,
    STRENGTH_ACTIVE,
    REST_COUNTDOWN,
    TREADMILL_ACTIVE,
    TRANSITION_REST,
    BATTLE_ROPES_ACTIVE,
    SWIMMING_ACTIVE,
    SUMMARY
}

@Immutable
data class WearWorkoutUiState(
    val stage: WearStage = WearStage.IDLE,
    val plan: WorkoutPlanPayload? = null,
    val mode: WorkoutMode = WorkoutMode.UPPER_BODY,
    val currentExerciseIndex: Int = 0,
    val currentSetNumber: Int = 1,
    val currentReps: Int = 0,
    val autoIdleProgress: Float = 0f,
    val restSecondsRemaining: Int = 0,
    val restDurationSeconds: Int = 90,
    val completedSets: List<CompletedSetPayload> = emptyList(),
    // Treadmill telemetry (tracked separately before picker when enabled)
    val treadmillElapsedSeconds: Int = 0,
    val treadmillCompletedDurationSeconds: Int = 0,
    val treadmillPhase: TreadmillPhase = TreadmillPhase.WARMUP,
    val treadmillPhaseRemainingSeconds: Int = 120,
    val treadmillTargetInclineDisplay: String = "0%–3%",
    val treadmillTargetSpeedKmh: Double = 3.5,
    val showTreadmillTransitionFlash: Boolean = false,
    // Transition Rest / Picker rest timer (counts UP while resting & picking next activity)
    val transitionRestSeconds: Int = 0,
    val transitionNextStage: WearStage = WearStage.IDLE,
    val totalTransitionRestAccumulatedSeconds: Int = 0,
    // Battle Ropes HIIT telemetry
    val battleRopesRound: Int = 1,
    val battleRopesTotalRounds: Int = 6,
    val battleRopesWorking: Boolean = true,
    val battleRopesSecondsRemaining: Int = 30,
    val battleRopesCompletedRounds: Int = 0,
    // Swimming telemetry (25m pool + auto water lock)
    val poolLengthMeters: Int = 25,
    val swimLaps: Int = 0,
    val swimMeters: Int = 0,
    val swimStrokes: Int = 0,
    val isWaterLocked: Boolean = false,
    val waterUnlockProgress: Float = 0f,
    // Shared biometric & session telemetry
    val elapsedSeconds: Long = 0L,
    val isPaused: Boolean = false,
    val heartRateBpm: Int = 0,
    val steps: Int = 0,
    val activeCalories: Double = 0.0,
    val lastSummary: WorkoutSummaryPayload? = null,
    val syncedToPhone: Boolean = false
) {
    val currentExercise: PlannedExercise?
        get() = plan?.exercises?.getOrNull(currentExerciseIndex)

    val treadmillConfig: TreadmillConfig
        get() = plan?.treadmillConfig ?: TreadmillConfig()

    val battleRopesConfig: BattleRopesConfig?
        get() = plan?.battleRopesConfig?.takeIf { it.enabled }

    val hasStrengthExercises: Boolean
        get() = !plan?.exercises.isNullOrEmpty()

    fun completedSetsForExercise(exerciseId: String): Int =
        completedSets.count { it.exerciseId == exerciseId }
}

/** Direct zero-IPC in-process controller bound while [WearWorkoutService] is active. */
interface WearWorkoutController {
    fun adjustReps(delta: Int)
    fun adjustWeight(delta: Double)
    fun completeSet()
    fun undoLastSet()
    fun editActiveSet(command: com.kinetix.pulse.shared.model.EditActiveSetCommand)
    fun adjustRestSeconds(deltaSeconds: Int)
    fun skipRest()
    fun openActivityPicker()
    fun selectActivity(activityId: String)
    fun addAndSelectExercise(exercise: PlannedExercise)
    fun togglePause()
    fun setPaused(paused: Boolean)
    fun adjustTreadmillSpeed(deltaKmh: Double)
    fun finishTreadmillToRest()
    fun startNextPhaseAfterTransition()
    fun setWaterLock(locked: Boolean)
    fun addSwimLap()
    fun startBattleRopes()
    fun finishWorkout()
    fun discardWorkout(notifyPhone: Boolean = true)
}

/**
 * Process-wide reactive bridge between [WearWorkoutService], [WearMessageListenerService], and Compose UI.
 */
object WearSessionHolder {
    private val _state = MutableStateFlow(WearWorkoutUiState())
    val state: StateFlow<WearWorkoutUiState> = _state.asStateFlow()

    @Volatile
    var controller: WearWorkoutController? = null

    fun update(transform: (WearWorkoutUiState) -> WearWorkoutUiState) {
        _state.update(transform)
    }

    fun resetToIdle() {
        _state.value = WearWorkoutUiState(stage = WearStage.IDLE)
    }
}
