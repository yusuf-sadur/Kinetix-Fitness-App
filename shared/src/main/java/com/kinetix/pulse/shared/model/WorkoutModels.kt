package com.kinetix.pulse.shared.model

import kotlinx.serialization.Serializable
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

object UnitFormatter {
    private const val LB_TO_KG = 0.45359237
    private const val KG_TO_LB = 2.20462262
    private const val KMH_TO_MPH = 0.62137119

    fun toKg(value: Double, unit: WeightUnit): Double = when (unit) {
        WeightUnit.KG -> value
        WeightUnit.LB -> value * LB_TO_KG
    }

    fun toLbs(value: Double, unit: WeightUnit): Double = when (unit) {
        WeightUnit.KG -> value * KG_TO_LB
        WeightUnit.LB -> value
    }

    fun kmhToMph(kmh: Double): Double = kmh * KMH_TO_MPH

    fun cleanNumber(value: Double): String {
        val rounded = (value * 10.0).roundToInt() / 10.0
        return if (abs(rounded % 1.0) < 0.001) {
            rounded.roundToInt().toString()
        } else {
            String.format(Locale.US, "%.1f", rounded)
        }
    }

    /**
     * Clean weight number formatter: hides noisy decimals and only shows `.5` when explicitly entered
     * (e.g., `90.0` -> `"90"`, `50.0` -> `"50"`, `12.5` -> `"12.5"`).
     */
    fun cleanWeightNumber(value: Double): String {
        val halfSnapped = (value * 2.0).roundToInt() / 2.0
        return if (abs(halfSnapped % 1.0) < 0.001) {
            halfSnapped.roundToInt().toString()
        } else {
            String.format(Locale.US, "%.1f", halfSnapped)
        }
    }

    /** Clean primary-unit weight formatting (e.g., `"90 lbs"`, `"50 kg"`, `"12.5 kg"`). */
    fun formatWeightClean(value: Double, unit: WeightUnit): String {
        val unitLabel = if (unit == WeightUnit.KG) "kg" else "lbs"
        return "${cleanWeightNumber(value)} $unitLabel"
    }

    /** Formats weight cleanly in its primary unit without noisy conversion decimals. */
    fun formatWeightDual(value: Double, unit: WeightUnit): String = formatWeightClean(value, unit)

    /** Two-line split for compact steppers/watch cards: Pair("50 kg", "") or Pair("90 lbs", ""). */
    fun formatWeightSplit(value: Double, unit: WeightUnit): Pair<String, String> {
        val unitLabel = if (unit == WeightUnit.KG) "kg" else "lbs"
        return "${cleanWeightNumber(value)} $unitLabel" to ""
    }

    fun formatWeightDeltaDual(delta: Double, unit: WeightUnit): String {
        val sign = if (delta >= 0.0) "+" else "-"
        val unitLabel = if (unit == WeightUnit.KG) "kg" else "lbs"
        return "$sign${cleanWeightNumber(abs(delta))} $unitLabel"
    }

    /** Primary in km/h, always with mph in brackets: e.g. "4.0 km/h (2.5 mph)". */
    fun formatSpeedDual(kmh: Double): String {
        val kmhText = String.format(Locale.US, "%.1f", kmh)
        val mphText = String.format(Locale.US, "%.1f", kmhToMph(kmh))
        return "$kmhText km/h ($mphText mph)"
    }

    /** Compact dual speed for slider ticks/watch: e.g. "4.0 (2.5)". */
    fun formatSpeedShort(kmh: Double): String {
        val kmhText = String.format(Locale.US, "%.1f", kmh)
        val mphText = String.format(Locale.US, "%.1f", kmhToMph(kmh))
        return "$kmhText ($mphText)"
    }

    /** Formats rest seconds cleanly: e.g. 120 -> "2:00", 150 -> "2:30", 90 -> "1:30", 45 -> "45s". */
    fun formatRestDuration(seconds: Int): String {
        val safe = seconds.coerceAtLeast(0)
        val mins = safe / 60
        val rem = safe % 60
        return if (mins > 0) String.format(Locale.US, "%d:%02d", mins, rem) else "${rem}s"
    }
}

@Serializable
enum class WorkoutMode(
    val displayName: String,
    val shortTitle: String,
    val subtitle: String,
    val supportsTreadmillAddon: Boolean,
    val accentHex: Long,
    val secondaryAccentHex: Long
) {
    UPPER_BODY(
        displayName = "Upper Body",
        shortTitle = "UPPER",
        subtitle = "Upper A & B splits · Manual sets + optional incline walk",
        supportsTreadmillAddon = true,
        accentHex = 0xFFFF5A66,
        secondaryAccentHex = 0xFFD93B48
    ),
    LOWER_BODY(
        displayName = "Lower Body",
        shortTitle = "LOWER",
        subtitle = "4 leg machines + Seated Ab Crunch · optional incline walk",
        supportsTreadmillAddon = true,
        accentHex = 0xFFFF8F6B,
        secondaryAccentHex = 0xFFE0714F
    ),
    ONLY_CARDIO(
        displayName = "Only Cardio",
        shortTitle = "CARDIO",
        subtitle = "Incline treadmill (2+30+3m) + Battle Ropes",
        supportsTreadmillAddon = true,
        accentHex = 0xFFFFB76B,
        secondaryAccentHex = 0xFFE59748
    ),
    CARDIO_SWIMMING(
        displayName = "Cardio & Swimming",
        shortTitle = "SWIM 25M",
        subtitle = "25m pool tracking · Auto Water Lock",
        supportsTreadmillAddon = false,
        accentHex = 0xFF7ECBFF,
        secondaryAccentHex = 0xFF5FB0E6
    )
}

/**
 * Optimal muscle-balanced Upper Body split eliminating redundant press & arm volume:
 * - UPPER_A (Push & Machine Focus): Chest Press, Lat Pulldown, Shoulder Press, Lateral Raises, Tricep Machine, Bicep Machine
 * - UPPER_B (Pull & Free-Weight Arms): Seated Row, Pec Deck Fly, Rear Delt, Lateral Raises, Dumbbell Bicep Curls, Hammer Curls
 * - ALL: Full catalog of all 11 Upper Body exercises
 */
@Serializable
enum class UpperBodySplit(
    val label: String,
    val focusSummary: String,
    val muscleGroups: String
) {
    UPPER_A(
        label = "Upper A",
        focusSummary = "Push & Machines (6 lifts)",
        muscleGroups = "Chest · Lats · Front/Side Delts · Triceps · Bicep Machine"
    ),
    UPPER_B(
        label = "Upper B",
        focusSummary = "Pull & Free-Weight Arms (6 lifts)",
        muscleGroups = "Mid-Back · Chest Fly · Rear/Side Delts · DB Biceps · Brachialis"
    ),
    ALL(
        label = "All (11)",
        focusSummary = "All Upper Body Exercises",
        muscleGroups = "Complete upper body machine & dumbbell catalog"
    )
}

@Serializable
enum class WeightUnit(val symbol: String, val defaultStep: Double) {
    LB(symbol = "lb", defaultStep = 5.0),
    KG(symbol = "kg", defaultStep = 2.0);

    fun toKg(value: Double): Double = UnitFormatter.toKg(value, this)

    fun format(value: Double): String = UnitFormatter.formatWeightClean(value, this)
}

@Serializable
data class UserProfile(
    val weightKg: Double = 97.0,
    val heightCm: Double = 178.0,
    val ageYears: Int = 25,
    val isMale: Boolean = true
)

@Serializable
data class TreadmillConfig(
    val enabled: Boolean = true,
    val warmupMinutes: Int = 2,
    val warmupInclineRange: String = "0%–3%",
    val warmupAvgInclinePercent: Double = 1.5,
    val warmupSpeedKmh: Double = 3.5,
    val mainBlockMinutes: Int = 30,
    val mainInclinePercent: Int = 15,
    val mainSpeedKmh: Double = 4.0,
    val cooldownMinutes: Int = 3,
    val cooldownInclineRange: String = "0%–2%",
    val cooldownAvgInclinePercent: Double = 1.0,
    val cooldownSpeedKmh: Double = 3.2
) {
    val totalMinutes: Int get() = warmupMinutes + mainBlockMinutes + cooldownMinutes
    val warmupSeconds: Int get() = warmupMinutes * 60
    val mainBlockSeconds: Int get() = mainBlockMinutes * 60
    val cooldownSeconds: Int get() = cooldownMinutes * 60
    val totalSeconds: Int get() = totalMinutes * 60

    companion object {
        const val MIN_SPEED_KMH = 3.0
        const val MAX_SPEED_KMH = 6.5
        const val OPTIMAL_SPEED_KMH = 4.0
    }
}

@Serializable
data class BattleRopesConfig(
    val enabled: Boolean = true,
    val rounds: Int = 6,
    val workSeconds: Int = 30,
    val restSeconds: Int = 30
) {
    val totalSeconds: Int
        get() = (rounds * workSeconds) + ((rounds - 1).coerceAtLeast(0) * restSeconds)
}

@Serializable
data class SwimConfig(
    val poolLengthMeters: Int = 25,
    val autoWaterLock: Boolean = true
)

@Serializable
data class PlannedExercise(
    val exerciseId: String,
    val name: String,
    val mode: WorkoutMode,
    val targetSets: Int = 3,
    val targetReps: Int = 12,
    val minReps: Int = 10,
    val maxReps: Int = 15,
    val weight: Double,
    val unit: WeightUnit,
    val restSeconds: Int = 90,
    val sortOrder: Int = 0
) {
    val repRangeLabel: String
        get() = if (minReps > 0 && maxReps > minReps) "$minReps–$maxReps" else "$targetReps"
}

@Serializable
data class WorkoutPlanPayload(
    val sessionId: String,
    val mode: WorkoutMode,
    val createdAtEpochMs: Long,
    val userProfile: UserProfile = UserProfile(),
    val splitTag: String = "",
    val isCustomWorkout: Boolean = false,
    val exercises: List<PlannedExercise> = emptyList(),
    val treadmillConfig: TreadmillConfig? = null,
    val battleRopesConfig: BattleRopesConfig? = null,
    val swimConfig: SwimConfig? = null,
    val restDurationSeconds: Int = 90
)

@Serializable
data class EditActiveSetCommand(
    val completedAtEpochMs: Long,
    val actualReps: Int,
    val weight: Double,
    val delete: Boolean = false
)

@Serializable
data class CompletedSetPayload(
    val exerciseId: String,
    val exerciseName: String,
    val setNumber: Int,
    val targetReps: Int,
    val actualReps: Int,
    val weight: Double,
    val unit: WeightUnit,
    val completedAtEpochMs: Long,
    val autoDetected: Boolean = false
)

@Serializable
data class WorkoutSummaryPayload(
    val sessionId: String,
    val mode: WorkoutMode,
    val splitTag: String = "",
    val startedAtEpochMs: Long,
    val finishedAtEpochMs: Long,
    val durationSeconds: Long,
    val completedSets: List<CompletedSetPayload> = emptyList(),
    val treadmillCompleted: Boolean = false,
    val treadmillWarmupSeconds: Int = 0,
    val treadmillMainSeconds: Int = 0,
    val treadmillInclinePercent: Int = 15,
    val treadmillSpeedKmh: Double = 4.0,
    val transitionRestSeconds: Int = 0,
    val battleRopesCompleted: Boolean = false,
    val battleRopesRounds: Int = 0,
    val swimLaps: Int = 0,
    val swimMeters: Int = 0,
    val swimStrokes: Int = 0,
    val poolLengthMeters: Int = 25,
    val totalSteps: Int = 0,
    val avgHeartRateBpm: Int = 0,
    val maxHeartRateBpm: Int = 0,
    val totalCaloriesBurned: Double = 0.0
)

@Serializable
data class LiveWorkoutTelemetry(
    val sessionId: String,
    val mode: WorkoutMode,
    val phaseLabel: String,
    val currentExerciseName: String = "",
    val currentWeightDisplay: String = "",
    val currentSet: Int = 0,
    val totalSets: Int = 0,
    val currentReps: Int = 0,
    val targetReps: Int = 0,
    val targetRepRangeLabel: String = "",
    val heartRateBpm: Int = 0,
    val activeCalories: Double = 0.0,
    val elapsedSeconds: Long = 0L,
    val phaseRemainingSeconds: Int = 0,
    val treadmillSpeedKmh: Double = 4.0,
    val treadmillInclinePercent: Int = 15,
    val battleRopesRound: Int = 0,
    val battleRopesTotalRounds: Int = 0,
    val battleRopesWorking: Boolean = false,
    val swimMeters: Int = 0,
    val swimLaps: Int = 0,
    val swimStrokes: Int = 0,
    val steps: Int = 0,
    val isResting: Boolean = false,
    val restSecondsRemaining: Int = 0,
    val restDurationSeconds: Int = 90,
    val isTreadmillActive: Boolean = false,
    val treadmillElapsedSeconds: Int = 0,
    val isTransitionRest: Boolean = false,
    val isPickingActivity: Boolean = false,
    val transitionRestSeconds: Int = 0,
    val nextPhaseTitle: String = "",
    val completedSetsByExercise: Map<String, Int> = emptyMap(),
    val completedSets: List<CompletedSetPayload> = emptyList(),
    val isPaused: Boolean = false,
    val isWaterLocked: Boolean = false
)
