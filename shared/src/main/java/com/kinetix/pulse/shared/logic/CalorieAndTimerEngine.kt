package com.kinetix.pulse.shared.logic

import com.kinetix.pulse.shared.model.BattleRopesConfig
import com.kinetix.pulse.shared.model.TreadmillConfig
import com.kinetix.pulse.shared.model.UserProfile
import com.kinetix.pulse.shared.model.WorkoutMode
import kotlin.math.max
import kotlin.math.roundToInt

enum class TreadmillPhase {
    WARMUP,
    MAIN_INCLINE,
    COOLDOWN,
    COMPLETED
}

data class TreadmillPhaseSnapshot(
    val phase: TreadmillPhase,
    val label: String,
    val targetInclineDisplay: String,
    val targetInclinePercent: Int,
    val targetSpeedKmh: Double,
    val phaseElapsedSeconds: Int,
    val phaseDurationSeconds: Int,
    val phaseRemainingSeconds: Int,
    val overallProgress: Float,
    val phaseProgress: Float
)

object CalorieAndTimerEngine {

    /**
     * ACSM metabolic walking equation for flat and incline treadmill walking:
     *   v (m/min) = speedKmh * 1000.0 / 60.0
     *   VO2 (mL/kg/min) = 3.5 + 0.1 * v + 1.8 * v * gradeDecimal
     *   kcal/min = (VO2 * weightKg) / 200.0
     *
     * For the default profile (97 kg, 178 cm, 25 yrs, Male):
     * - Warmup: 2 min @ 3.5 km/h, ~1.5% incline ≈ 10.6 kcal
     * - Main:  40 min @ 4.0 km/h, 15% incline ≈ 546.5 kcal
     * - Total: ≈ 557 kcal
     */
    fun treadmillKcalPerMinute(
        speedKmh: Double,
        inclinePercent: Double,
        profile: UserProfile = UserProfile()
    ): Double {
        val speedMetersPerMin = speedKmh * 1000.0 / 60.0
        val gradeDecimal = (inclinePercent / 100.0).coerceAtLeast(0.0)
        val vo2 = 3.5 + (0.1 * speedMetersPerMin) + (1.8 * speedMetersPerMin * gradeDecimal)
        val rawKcalPerMin = (vo2 * profile.weightKg) / 200.0
        // Slight height/age/sex metabolic adjustment normalized around standard adult reference
        val bmrReference = mifflinBmrPerMinute(profile)
        val referenceBaseline = 1.35
        val metabolicFactor = (bmrReference / referenceBaseline).coerceIn(0.92, 1.12)
        return rawKcalPerMin * metabolicFactor
    }

    fun estimateTreadmillTotalCalories(
        config: TreadmillConfig,
        profile: UserProfile = UserProfile()
    ): Double {
        val warmupKcal = treadmillKcalPerMinute(
            speedKmh = config.warmupSpeedKmh,
            inclinePercent = config.warmupAvgInclinePercent,
            profile = profile
        ) * config.warmupMinutes

        val mainKcal = treadmillKcalPerMinute(
            speedKmh = config.mainSpeedKmh,
            inclinePercent = config.mainInclinePercent.toDouble(),
            profile = profile
        ) * config.mainBlockMinutes

        val cooldownKcal = treadmillKcalPerMinute(
            speedKmh = config.cooldownSpeedKmh,
            inclinePercent = config.cooldownAvgInclinePercent,
            profile = profile
        ) * config.cooldownMinutes

        return warmupKcal + mainKcal + cooldownKcal
    }

    /**
     * Keytel et al. heart-rate based energy expenditure (kcal/min) when live BPM is available
     * from the Pixel Watch 4 optical HR sensor.
     */
    fun heartRateKcalPerMinute(
        heartRateBpm: Int,
        profile: UserProfile = UserProfile()
    ): Double {
        if (heartRateBpm < 55) return mifflinBmrPerMinute(profile)
        val kcalPerMin = if (profile.isMale) {
            ((-55.0969 + (0.6309 * heartRateBpm) + (0.1988 * profile.weightKg) + (0.2017 * profile.ageYears)) / 4.184)
        } else {
            ((-20.4022 + (0.4472 * heartRateBpm) - (0.1263 * profile.weightKg) + (0.074 * profile.ageYears)) / 4.184)
        }
        return max(kcalPerMin, mifflinBmrPerMinute(profile) * 1.2)
    }

    /**
     * MET-based calorie rate fallback for strength lifting & 25m pool swimming when HR is warming up.
     */
    fun metKcalPerMinute(
        met: Double,
        profile: UserProfile = UserProfile()
    ): Double = (met * 3.5 * profile.weightKg) / 200.0

    fun estimateStrengthSessionCalories(
        totalSets: Int,
        avgMinutesPerSetIncludingRest: Double = 1.6,
        profile: UserProfile = UserProfile()
    ): Double {
        val totalMinutes = totalSets * avgMinutesPerSetIncludingRest
        // Vigorous resistance training average MET ≈ 5.2 across lifting + 60s rest
        return metKcalPerMinute(met = 5.2, profile = profile) * totalMinutes
    }

    fun estimateSwimmingCalories(
        durationMinutes: Double = 35.0,
        profile: UserProfile = UserProfile()
    ): Double {
        // Moderate-to-vigorous 25m lap swimming ≈ 7.8 METs
        return metKcalPerMinute(met = 7.8, profile = profile) * durationMinutes
    }

    fun estimateBattleRopesCalories(
        config: BattleRopesConfig,
        profile: UserProfile = UserProfile()
    ): Double {
        if (!config.enabled || config.rounds <= 0) return 0.0
        val workMinutes = (config.rounds * config.workSeconds) / 60.0
        val restMinutes = ((config.rounds - 1).coerceAtLeast(0) * config.restSeconds) / 60.0
        // High-intensity Battle Ropes work (~10.3 METs) + active recovery rest (~3.0 METs)
        return (metKcalPerMinute(10.3, profile) * workMinutes) +
            (metKcalPerMinute(3.0, profile) * restMinutes)
    }

    fun estimateFullPlanCalories(
        mode: WorkoutMode,
        totalPlannedSets: Int,
        treadmillConfig: TreadmillConfig?,
        battleRopesConfig: BattleRopesConfig? = null,
        profile: UserProfile = UserProfile()
    ): Int {
        val base = when (mode) {
            WorkoutMode.UPPER_BODY, WorkoutMode.LOWER_BODY -> {
                val strengthKcal = estimateStrengthSessionCalories(totalPlannedSets, profile = profile)
                val cardioKcal = if (treadmillConfig?.enabled == true) {
                    estimateTreadmillTotalCalories(treadmillConfig, profile)
                } else {
                    0.0
                }
                strengthKcal + cardioKcal
            }
            WorkoutMode.ONLY_CARDIO -> {
                val treadmillKcal = if (treadmillConfig == null || treadmillConfig.enabled) {
                    estimateTreadmillTotalCalories(treadmillConfig ?: TreadmillConfig(), profile)
                } else {
                    0.0
                }
                val ropesKcal = if (battleRopesConfig?.enabled == true) {
                    estimateBattleRopesCalories(battleRopesConfig, profile)
                } else {
                    0.0
                }
                val coreSetsKcal = if (totalPlannedSets > 0) {
                    estimateStrengthSessionCalories(totalPlannedSets, profile = profile)
                } else {
                    0.0
                }
                treadmillKcal + ropesKcal + coreSetsKcal
            }
            WorkoutMode.CARDIO_SWIMMING -> {
                estimateSwimmingCalories(durationMinutes = 35.0, profile = profile)
            }
        }
        return base.roundToInt()
    }

    fun evaluateTreadmillPhase(
        elapsedSeconds: Int,
        config: TreadmillConfig
    ): TreadmillPhaseSnapshot {
        val safeElapsed = elapsedSeconds.coerceAtLeast(0)
        val warmupDur = config.warmupSeconds.coerceAtLeast(0)
        val mainDur = config.mainBlockSeconds.coerceAtLeast(0)
        val cooldownDur = config.cooldownSeconds.coerceAtLeast(0)
        val mainEnd = warmupDur + mainDur
        val totalDur = (warmupDur + mainDur + cooldownDur).coerceAtLeast(1)

        return when {
            warmupDur > 0 && safeElapsed < warmupDur -> {
                TreadmillPhaseSnapshot(
                    phase = TreadmillPhase.WARMUP,
                    label = "PHASE 1 · WARM-UP",
                    targetInclineDisplay = config.warmupInclineRange,
                    targetInclinePercent = 2,
                    targetSpeedKmh = config.warmupSpeedKmh,
                    phaseElapsedSeconds = safeElapsed,
                    phaseDurationSeconds = warmupDur,
                    phaseRemainingSeconds = (warmupDur - safeElapsed).coerceAtLeast(0),
                    overallProgress = (safeElapsed.toFloat() / totalDur.toFloat()).coerceIn(0f, 1f),
                    phaseProgress = (safeElapsed.toFloat() / warmupDur.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                )
            }
            mainDur > 0 && safeElapsed < mainEnd -> {
                val mainElapsed = safeElapsed - warmupDur
                TreadmillPhaseSnapshot(
                    phase = TreadmillPhase.MAIN_INCLINE,
                    label = "PHASE 2 · ${config.mainInclinePercent}% WALK",
                    targetInclineDisplay = "${config.mainInclinePercent}% MAX",
                    targetInclinePercent = config.mainInclinePercent,
                    targetSpeedKmh = config.mainSpeedKmh,
                    phaseElapsedSeconds = mainElapsed,
                    phaseDurationSeconds = mainDur,
                    phaseRemainingSeconds = (mainDur - mainElapsed).coerceAtLeast(0),
                    overallProgress = (safeElapsed.toFloat() / totalDur.toFloat()).coerceIn(0f, 1f),
                    phaseProgress = (mainElapsed.toFloat() / mainDur.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                )
            }
            cooldownDur > 0 && safeElapsed < totalDur -> {
                val cooldownElapsed = safeElapsed - mainEnd
                TreadmillPhaseSnapshot(
                    phase = TreadmillPhase.COOLDOWN,
                    label = "PHASE 3 · COOL-DOWN",
                    targetInclineDisplay = config.cooldownInclineRange,
                    targetInclinePercent = 1,
                    targetSpeedKmh = config.cooldownSpeedKmh,
                    phaseElapsedSeconds = cooldownElapsed,
                    phaseDurationSeconds = cooldownDur,
                    phaseRemainingSeconds = (cooldownDur - cooldownElapsed).coerceAtLeast(0),
                    overallProgress = (safeElapsed.toFloat() / totalDur.toFloat()).coerceIn(0f, 1f),
                    phaseProgress = (cooldownElapsed.toFloat() / cooldownDur.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                )
            }
            else -> {
                TreadmillPhaseSnapshot(
                    phase = TreadmillPhase.COMPLETED,
                    label = "TREADMILL COMPLETE",
                    targetInclineDisplay = config.cooldownInclineRange,
                    targetInclinePercent = 0,
                    targetSpeedKmh = config.cooldownSpeedKmh,
                    phaseElapsedSeconds = cooldownDur.takeIf { it > 0 } ?: mainDur,
                    phaseDurationSeconds = cooldownDur.takeIf { it > 0 } ?: mainDur,
                    phaseRemainingSeconds = 0,
                    overallProgress = 1f,
                    phaseProgress = 1f
                )
            }
        }
    }

    fun formatTimer(totalSeconds: Long): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        val hours = safe / 3600
        val minutes = (safe % 3600) / 60
        val seconds = safe % 60
        return if (hours > 0) {
            String.format("%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format("%02d:%02d", minutes, seconds)
        }
    }

    /** Resting Basal Metabolic Rate in kcal/min (Mifflin-St Jeor). */
    fun bmrKcalPerMinute(profile: UserProfile = UserProfile()): Double =
        mifflinBmrPerMinute(profile)

    /** Converts a gross kcal/min rate into strictly ACTIVE kcal/min by excluding resting BMR. */
    fun netActiveKcalPerMinute(
        grossKcalPerMin: Double,
        profile: UserProfile = UserProfile()
    ): Double = (grossKcalPerMin - mifflinBmrPerMinute(profile)).coerceAtLeast(0.5)

    /** Converts a gross total calorie value over [durationSeconds] to Active Calories (excluding resting BMR). */
    fun subtractBmrFromTotalCalories(
        totalCaloriesKcal: Double,
        durationSeconds: Long,
        profile: UserProfile = UserProfile()
    ): Double {
        if (totalCaloriesKcal <= 0.0) return 0.0
        val bmrForDuration = mifflinBmrPerMinute(profile) * (durationSeconds.coerceAtLeast(0L) / 60.0)
        return (totalCaloriesKcal - bmrForDuration).coerceAtLeast(0.0)
    }

    private fun mifflinBmrPerMinute(profile: UserProfile): Double {
        val sexOffset = if (profile.isMale) 5.0 else -161.0
        val dailyBmr = (10.0 * profile.weightKg) + (6.25 * profile.heightCm) - (5.0 * profile.ageYears) + sexOffset
        return dailyBmr / 1440.0
    }
}
