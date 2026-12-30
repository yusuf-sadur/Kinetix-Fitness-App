package com.kinetix.pulse.shared.logic

import com.kinetix.pulse.shared.data.WorkoutSetLogEntity
import com.kinetix.pulse.shared.model.UnitFormatter
import com.kinetix.pulse.shared.model.WeightUnit
import kotlin.math.roundToInt

/**
 * Smart default working-weight progression engine (Last Sets / Reps Rule):
 * Inspects an exercise's completed sets in chronological order (`Set 1` -> `Set N`).
 * - If the user bumped weight up during the session (e.g., on the last 1–2 sets or final reps)
 *   and completed them (`actualReps > 0`), returns the highest weight used in that session as
 *   the new default working weight for the next workout.
 * - Preserves the exercise's primary unit cleanly (snapping converted weights to clean 0.5 increments).
 */
object SmartWeightProgression {

    data class SetWeightSample(
        val setNumber: Int,
        val actualReps: Int,
        val weight: Double,
        val unit: WeightUnit,
        val completedAtEpochMs: Long = 0L
    )

    data class ProgressionDecision(
        val nextDefaultWeight: Double,
        val unit: WeightUnit,
        val progressedMidSession: Boolean
    )

    fun resolveNextDefaultWeight(
        setsInOrder: List<SetWeightSample>,
        preferredUnit: WeightUnit
    ): ProgressionDecision? {
        val completed = setsInOrder
            .sortedWith(compareBy<SetWeightSample> { it.setNumber }.thenBy { it.completedAtEpochMs })
            .filter { it.actualReps > 0 && it.weight > 0.0 }
        if (completed.isEmpty()) return null

        val firstKg = UnitFormatter.toKg(completed.first().weight, completed.first().unit)
        var highestSample = completed.first()
        var highestKg = firstKg

        for (sample in completed) {
            val sampleKg = UnitFormatter.toKg(sample.weight, sample.unit)
            if (sampleKg >= highestKg - 1e-6) {
                highestKg = sampleKg
                highestSample = sample
            }
        }

        val progressedMidSession = highestKg > firstKg + 0.01
        val normalizedWeight = if (highestSample.unit == preferredUnit) {
            highestSample.weight
        } else {
            val converted = when (preferredUnit) {
                WeightUnit.KG -> UnitFormatter.toKg(highestSample.weight, highestSample.unit)
                WeightUnit.LB -> UnitFormatter.toLbs(highestSample.weight, highestSample.unit)
            }
            (converted * 2.0).roundToInt() / 2.0
        }

        return ProgressionDecision(
            nextDefaultWeight = normalizedWeight,
            unit = preferredUnit,
            progressedMidSession = progressedMidSession
        )
    }

    fun resolveNextDefaultWeightFromLogs(
        logs: List<WorkoutSetLogEntity>,
        preferredUnit: WeightUnit
    ): ProgressionDecision? = resolveNextDefaultWeight(
        setsInOrder = logs.map {
            SetWeightSample(
                setNumber = it.setNumber,
                actualReps = it.actualReps,
                weight = it.weight,
                unit = it.unit,
                completedAtEpochMs = it.completedAtEpochMs
            )
        },
        preferredUnit = preferredUnit
    )
}
