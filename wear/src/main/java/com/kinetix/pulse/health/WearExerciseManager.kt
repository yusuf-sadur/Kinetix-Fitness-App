package com.kinetix.pulse.health

import android.content.Context
import android.util.Log
import androidx.health.services.client.ExerciseUpdateCallback
import androidx.health.services.client.HealthServices
import androidx.health.services.client.data.Availability
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.ExerciseConfig
import androidx.health.services.client.data.ExerciseLapSummary
import androidx.health.services.client.data.ExerciseType
import androidx.health.services.client.data.ExerciseUpdate
import com.kinetix.pulse.shared.model.WorkoutMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlin.math.roundToInt

data class WearHealthMetrics(
    val heartRateBpm: Int = 0,
    val caloriesTotal: Double = 0.0,
    val distanceMeters: Double = 0.0,
    val swimLaps: Int = 0,
    val swimStrokes: Int = 0,
    val stepsTotal: Long = 0L,
    val isTrackingActive: Boolean = false
)

/**
 * Manages Wear OS Health Services ExerciseClient (v1.1.0) across all KINETIX modes,
 * including ExerciseType.SWIMMING_POOL configured explicitly with 25-meter pool length.
 */
class WearExerciseManager(context: Context) {

    private val exerciseClient = HealthServices.getClient(context).exerciseClient

    private val _metrics = MutableStateFlow(WearHealthMetrics())
    val metrics: StateFlow<WearHealthMetrics> = _metrics.asStateFlow()

    private var callbackRegistered = false
    private var configuredPoolLengthMeters = 25

    // Accumulated delta fallbacks for Wear OS HALs that emit IntervalDataPoint deltas instead of *_TOTAL
    private val deltaLock = Any()
    private var deltaSwimLapsTotal: Long = 0L
    private var lastSwimLapEndNanos: Long = -1L
    private var deltaSwimStrokesTotal: Long = 0L
    private var lastSwimStrokeEndNanos: Long = -1L
    private var deltaDistanceMetersTotal: Double = 0.0
    private var lastDistanceEndNanos: Long = -1L
    private var deltaStepsTotal: Long = 0L
    private var lastStepsEndNanos: Long = -1L
    private var deltaCaloriesTotal: Double = 0.0
    private var lastCaloriesEndNanos: Long = -1L

    private fun resetDeltaAccumulators() = synchronized(deltaLock) {
        deltaSwimLapsTotal = 0L
        lastSwimLapEndNanos = -1L
        deltaSwimStrokesTotal = 0L
        lastSwimStrokeEndNanos = -1L
        deltaDistanceMetersTotal = 0.0
        lastDistanceEndNanos = -1L
        deltaStepsTotal = 0L
        lastStepsEndNanos = -1L
        deltaCaloriesTotal = 0.0
        lastCaloriesEndNanos = -1L
    }

    private val updateCallback = object : ExerciseUpdateCallback {
        override fun onExerciseUpdateReceived(update: ExerciseUpdate) {
            val latest = update.latestMetrics

            val latestHr = latest.getData(DataType.HEART_RATE_BPM)
                .lastOrNull()?.value?.roundToInt()

            val totalCaloriesAgg = latest.getData(DataType.CALORIES_TOTAL)?.total
            val totalDistanceAgg = latest.getData(DataType.DISTANCE_TOTAL)?.total
            val totalSwimLapsAgg = latest.getData(DataType.SWIMMING_LAP_COUNT_TOTAL)?.total?.toInt()
            val totalSwimStrokesAgg = latest.getData(DataType.SWIMMING_STROKES_TOTAL)?.total?.toInt()
            val totalStepsAgg = latest.getData(DataType.STEPS_TOTAL)?.total

            // Accumulate delta IntervalDataPoints cleanly (sorted & deduped by endDurationFromBoot)
            // Used ONLY as fallback when the watch's Health Services HAL omits *_TOTAL aggregates.
            var resolvedDeltaLaps: Int
            var resolvedDeltaStrokes: Int
            var resolvedDeltaDistance: Double
            var resolvedDeltaSteps: Long
            var resolvedDeltaCalories: Double
            synchronized(deltaLock) {
                latest.getData(DataType.SWIMMING_LAP_COUNT)
                    .sortedBy { it.endDurationFromBoot }
                    .forEach { dp ->
                        val endNanos = dp.endDurationFromBoot.toNanos()
                        if (endNanos > lastSwimLapEndNanos) {
                            deltaSwimLapsTotal += dp.value.coerceAtLeast(0L)
                            lastSwimLapEndNanos = endNanos
                        }
                    }
                latest.getData(DataType.SWIMMING_STROKES)
                    .sortedBy { it.endDurationFromBoot }
                    .forEach { dp ->
                        val endNanos = dp.endDurationFromBoot.toNanos()
                        if (endNanos > lastSwimStrokeEndNanos) {
                            deltaSwimStrokesTotal += dp.value.coerceAtLeast(0L)
                            lastSwimStrokeEndNanos = endNanos
                        }
                    }
                latest.getData(DataType.DISTANCE)
                    .sortedBy { it.endDurationFromBoot }
                    .forEach { dp ->
                        val endNanos = dp.endDurationFromBoot.toNanos()
                        if (endNanos > lastDistanceEndNanos) {
                            deltaDistanceMetersTotal += dp.value.coerceAtLeast(0.0)
                            lastDistanceEndNanos = endNanos
                        }
                    }
                latest.getData(DataType.STEPS)
                    .sortedBy { it.endDurationFromBoot }
                    .forEach { dp ->
                        val endNanos = dp.endDurationFromBoot.toNanos()
                        if (endNanos > lastStepsEndNanos) {
                            deltaStepsTotal += dp.value.coerceAtLeast(0L)
                            lastStepsEndNanos = endNanos
                        }
                    }
                latest.getData(DataType.CALORIES)
                    .sortedBy { it.endDurationFromBoot }
                    .forEach { dp ->
                        val endNanos = dp.endDurationFromBoot.toNanos()
                        if (endNanos > lastCaloriesEndNanos) {
                            deltaCaloriesTotal += dp.value.coerceAtLeast(0.0)
                            lastCaloriesEndNanos = endNanos
                        }
                    }
                resolvedDeltaLaps = deltaSwimLapsTotal.toInt()
                resolvedDeltaStrokes = deltaSwimStrokesTotal.toInt()
                resolvedDeltaDistance = deltaDistanceMetersTotal
                resolvedDeltaSteps = deltaStepsTotal
                resolvedDeltaCalories = deltaCaloriesTotal
            }

            _metrics.update { current ->
                // Always trust the watch's native *_TOTAL aggregate when present; only fall back to delta sum if absent.
                val nativeLaps = totalSwimLapsAgg ?: resolvedDeltaLaps
                val nativeDistance = totalDistanceAgg ?: resolvedDeltaDistance
                val nativeStrokes = totalSwimStrokesAgg ?: resolvedDeltaStrokes
                val nativeCalories = totalCaloriesAgg ?: resolvedDeltaCalories
                val nativeSteps = totalStepsAgg ?: resolvedDeltaSteps

                val derivedLapsFromDistance = if (nativeLaps == 0 && configuredPoolLengthMeters > 0 && nativeDistance >= configuredPoolLengthMeters) {
                    (nativeDistance / configuredPoolLengthMeters).roundToInt()
                } else {
                    0
                }
                val resolvedLaps = maxOf(current.swimLaps, nativeLaps, derivedLapsFromDistance)
                val resolvedStrokes = maxOf(current.swimStrokes, nativeStrokes)
                val resolvedCalories = maxOf(current.caloriesTotal, nativeCalories)
                val resolvedSteps = maxOf(current.stepsTotal, nativeSteps)
                val resolvedDistance = when {
                    nativeDistance > 0.0 -> maxOf(current.distanceMeters, nativeDistance)
                    resolvedLaps > 0 -> maxOf(current.distanceMeters, (resolvedLaps * configuredPoolLengthMeters).toDouble())
                    else -> current.distanceMeters
                }
                current.copy(
                    heartRateBpm = latestHr?.takeIf { it > 0 } ?: current.heartRateBpm,
                    caloriesTotal = resolvedCalories,
                    distanceMeters = resolvedDistance,
                    swimLaps = resolvedLaps,
                    swimStrokes = resolvedStrokes,
                    stepsTotal = resolvedSteps,
                    isTrackingActive = true
                )
            }
        }

        override fun onLapSummaryReceived(lapSummary: ExerciseLapSummary) {
            val lapDist = lapSummary.lapMetrics.getData(DataType.DISTANCE_TOTAL)?.total ?: 0.0
            val lapStrokes = lapSummary.lapMetrics.getData(DataType.SWIMMING_STROKES_TOTAL)?.total?.toInt() ?: 0
            val lapCalories = lapSummary.lapMetrics.getData(DataType.CALORIES_TOTAL)?.total ?: 0.0
            _metrics.update { current ->
                val nextLaps = lapSummary.lapCount.coerceAtLeast(current.swimLaps)
                current.copy(
                    swimLaps = nextLaps,
                    swimStrokes = if (lapStrokes > 0) maxOf(current.swimStrokes, lapStrokes) else current.swimStrokes,
                    caloriesTotal = maxOf(current.caloriesTotal, lapCalories),
                    distanceMeters = maxOf(
                        current.distanceMeters,
                        lapDist,
                        (nextLaps * configuredPoolLengthMeters).toDouble()
                    )
                )
            }
        }

        override fun onRegistered() {
            Log.d(TAG, "ExerciseUpdateCallback registered")
        }

        override fun onRegistrationFailed(throwable: Throwable) {
            Log.w(TAG, "ExerciseUpdateCallback registration failed", throwable)
        }

        override fun onAvailabilityChanged(
            dataType: DataType<*, *>,
            availability: Availability
        ) {
            Log.d(TAG, "Availability changed for ${dataType.name}: $availability")
        }
    }

    suspend fun startExercise(mode: WorkoutMode, poolLengthMeters: Int = 25) {
        configuredPoolLengthMeters = poolLengthMeters
        resetDeltaAccumulators()
        _metrics.value = WearHealthMetrics()

        try {
            // End any lingering owned exercise session first so startExerciseAsync never fails with ExerciseAlreadyInProgress
            runCatching {
                val info = exerciseClient.getCurrentExerciseInfoAsync().await()
                if (info.exerciseTrackedStatus == androidx.health.services.client.data.ExerciseTrackedStatus.OWNED_EXERCISE_IN_PROGRESS) {
                    exerciseClient.endExerciseAsync().await()
                }
            }

            val capabilities = exerciseClient.getCapabilitiesAsync().await()
            val exerciseType = when (mode) {
                WorkoutMode.CARDIO_SWIMMING -> ExerciseType.SWIMMING_POOL
                WorkoutMode.ONLY_CARDIO -> {
                    if (ExerciseType.WALKING in capabilities.supportedExerciseTypes) {
                        ExerciseType.WALKING
                    } else {
                        ExerciseType.WORKOUT
                    }
                }
                WorkoutMode.UPPER_BODY, WorkoutMode.LOWER_BODY -> {
                    if (ExerciseType.STRENGTH_TRAINING in capabilities.supportedExerciseTypes) {
                        ExerciseType.STRENGTH_TRAINING
                    } else {
                        ExerciseType.WORKOUT
                    }
                }
            }

            if (exerciseType !in capabilities.supportedExerciseTypes) {
                Log.w(TAG, "ExerciseType $exerciseType not supported on this device/emulator")
                return
            }

            val typeCaps = capabilities.getExerciseTypeCapabilities(exerciseType)
            val desiredDataTypes: Set<DataType<*, *>> = when (mode) {
                WorkoutMode.CARDIO_SWIMMING -> setOf(
                    DataType.HEART_RATE_BPM,
                    DataType.CALORIES,
                    DataType.CALORIES_TOTAL,
                    DataType.DISTANCE,
                    DataType.DISTANCE_TOTAL,
                    DataType.SWIMMING_LAP_COUNT,
                    DataType.SWIMMING_LAP_COUNT_TOTAL,
                    DataType.SWIMMING_STROKES,
                    DataType.SWIMMING_STROKES_TOTAL
                )
                WorkoutMode.ONLY_CARDIO -> setOf(
                    DataType.HEART_RATE_BPM,
                    DataType.CALORIES,
                    DataType.CALORIES_TOTAL,
                    DataType.STEPS,
                    DataType.STEPS_TOTAL,
                    DataType.DISTANCE,
                    DataType.DISTANCE_TOTAL
                )
                WorkoutMode.UPPER_BODY, WorkoutMode.LOWER_BODY -> setOf(
                    DataType.HEART_RATE_BPM,
                    DataType.CALORIES,
                    DataType.CALORIES_TOTAL,
                    DataType.STEPS,
                    DataType.STEPS_TOTAL
                )
            }

            val supportedDataTypes = desiredDataTypes.intersect(typeCaps.supportedDataTypes)

            val configBuilder = ExerciseConfig.builder(exerciseType)
                .setDataTypes(supportedDataTypes)
                .setIsAutoPauseAndResumeEnabled(false)
                .setIsGpsEnabled(false)

            if (exerciseType == ExerciseType.SWIMMING_POOL) {
                configBuilder.setSwimmingPoolLengthMeters(poolLengthMeters.toFloat())
            }

            exerciseClient.setUpdateCallback(updateCallback)
            callbackRegistered = true
            exerciseClient.startExerciseAsync(configBuilder.build()).await()
            _metrics.update { it.copy(isTrackingActive = true) }
            Log.i(
                TAG,
                "Started ExerciseClient for $exerciseType (pool=${poolLengthMeters}m, types=${supportedDataTypes.joinToString { it.name }})"
            )
        } catch (t: Throwable) {
            Log.w(TAG, "Health Services ExerciseClient start fallback (emulator or missing permission)", t)
        }
    }

    suspend fun pauseExercise() {
        runCatching {
            val info = exerciseClient.getCurrentExerciseInfoAsync().await()
            if (info.exerciseTrackedStatus == androidx.health.services.client.data.ExerciseTrackedStatus.OWNED_EXERCISE_IN_PROGRESS) {
                exerciseClient.pauseExerciseAsync().await()
            }
        }.onFailure {
            Log.d(TAG, "ExerciseClient pauseExercise ignored", it)
        }
    }

    suspend fun resumeExercise() {
        runCatching {
            val info = exerciseClient.getCurrentExerciseInfoAsync().await()
            if (info.exerciseTrackedStatus == androidx.health.services.client.data.ExerciseTrackedStatus.OWNED_EXERCISE_IN_PROGRESS) {
                exerciseClient.resumeExerciseAsync().await()
            }
        }.onFailure {
            Log.d(TAG, "ExerciseClient resumeExercise ignored", it)
        }
    }

    suspend fun endExercise() {
        runCatching {
            val info = exerciseClient.getCurrentExerciseInfoAsync().await()
            if (info.exerciseTrackedStatus == androidx.health.services.client.data.ExerciseTrackedStatus.OWNED_EXERCISE_IN_PROGRESS) {
                exerciseClient.endExerciseAsync().await()
            }
        }.onFailure {
            Log.w(TAG, "ExerciseClient endExercise ignored", it)
        }

        if (callbackRegistered) {
            runCatching {
                exerciseClient.clearUpdateCallbackAsync(updateCallback).await()
            }
            callbackRegistered = false
        }
        _metrics.update { it.copy(isTrackingActive = false) }
    }

    companion object {
        private const val TAG = "KinetixWearExercise"
    }
}
