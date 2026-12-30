package com.kinetix.pulse.shared.data

import com.kinetix.pulse.shared.model.PlannedExercise
import com.kinetix.pulse.shared.model.UpperBodySplit
import com.kinetix.pulse.shared.model.WeightUnit
import com.kinetix.pulse.shared.model.WorkoutMode
import java.util.concurrent.TimeUnit

data class SeedExerciseSpec(
    val id: String,
    val name: String,
    val mode: WorkoutMode,
    val unit: WeightUnit,
    val progressionWeights: List<Double>,
    val sortOrder: Int,
    val primaryMuscles: String,
    val defaultRestSeconds: Int,
    val isCompound: Boolean,
    val minReps: Int,
    val maxReps: Int,
    val defaultReps: Int,
    val categoryTag: String
)

/**
 * Full exercise catalog & exact historical progressions for YSK Fitness:
 *
 * Upper Body (11 total exercises, split into balanced Upper A & Upper B):
 *   - Chest Press:             50 -> 60 -> 70 -> 80 lb  (Upper A · Compound · 3 × 8–12 · 2:00)
 *   - Pec Deck Fly:            40 kg                    (Upper B · Isolation · 3 × 10–15 · 1:30)
 *   - Lat Pulldown:            85 -> 100 lb             (Upper A · Compound · 3 × 8–12 · 2:00)
 *   - Seated Row:              90 lb                    (Upper B · Compound · 3 × 8–12 · 2:00)
 *   - Shoulder Press:          32 -> 36 kg              (Upper A · Compound · 3 × 8–12 · 2:00)
 *   - Rear Delt:               80 lb                    (Upper B · Isolation · 3 × 10–15 · 1:30)
 *   - Dumbbell Lateral Raises: 8 kg                     (Upper A & B · Isolation · 3 × 10–15 · 1:15)
 *   - Tricep Machine:          32 kg                    (Upper A · Isolation · 3 × 10–15 · 1:30)
 *   - Bicep Machine:           85 lb                    (Upper A · Isolation · 3 × 10–15 · 1:30)
 *   - Dumbbell Bicep Curls:    12 kg                    (Upper B · Isolation · 3 × 10–15 · 1:30)
 *   - Hammer Curls:            12 kg                    (Upper B · Isolation · 3 × 10–15 · 1:15)
 *
 * Lower Body + Core (5 machines):
 *   - Leg Extension:           36 -> 41 kg              (Isolation · 3 × 10–15 · 1:30)
 *   - Leg Curl:                50 -> 59 kg              (Isolation · 3 × 10–15 · 1:30)
 *   - Leg Press:               64 -> 73 -> 82 kg        (Compound · 3 × 8–12 · 2:00)
 *   - Inner Thigh:             27 -> 32 kg              (Isolation · 3 × 10–15 · 1:30)
 *   - Seated Ab Crunch Machine: 50 kg                   (Core / Isolation · 3 × 10–15 · 1:15 · also optional Wed Cardio finisher)
 */
object ExerciseSeedData {

    const val ID_LAT_PULLDOWN = "upper_lat_pulldown"
    const val ID_SHOULDER_PRESS = "upper_shoulder_press"
    const val ID_REAR_DELT = "upper_rear_delt"
    const val ID_CHEST_PRESS = "upper_chest_press"
    const val ID_PEC_DECK_FLY = "upper_pec_deck_fly"
    const val LEGACY_ID_INCLINE_DB_PRESS = "upper_incline_db_press"
    const val ID_BICEP_MACHINE = "upper_bicep_curl" // preserves existing v1 history under renamed "Bicep Machine"
    const val ID_SEATED_ROW = "upper_seated_row"
    const val ID_TRICEP_MACHINE = "upper_tricep_machine"
    const val ID_DB_BICEP_CURL = "upper_db_bicep_curl"
    const val ID_HAMMER_CURL = "upper_hammer_curl"
    const val ID_LATERAL_RAISE = "upper_lateral_raise"
    const val ID_SEATED_AB_CRUNCH = "lower_seated_ab_crunch"

    /**
     * Optimal Upper Body A (Primary Horizontal Press, Vertical Pull & Machine Arms):
     * Chest Press + Lat Pulldown + Shoulder Press + Lateral Raises + Tricep Machine + Bicep Machine
     */
    val upperAOrder: List<String> = listOf(
        ID_CHEST_PRESS,
        ID_LAT_PULLDOWN,
        ID_SHOULDER_PRESS,
        ID_LATERAL_RAISE,
        ID_TRICEP_MACHINE,
        ID_BICEP_MACHINE
    )

    /**
     * Optimal Upper Body B (Horizontal Pull, Chest Fly, Rear/Side Delts & Free-Weight Arms):
     * Seated Row + Pec Deck Fly + Rear Delt + Lateral Raises + Dumbbell Bicep Curls + Hammer Curls
     */
    val upperBOrder: List<String> = listOf(
        ID_SEATED_ROW,
        ID_PEC_DECK_FLY,
        ID_REAR_DELT,
        ID_LATERAL_RAISE,
        ID_DB_BICEP_CURL,
        ID_HAMMER_CURL
    )

    val specs: List<SeedExerciseSpec> = listOf(
        // Upper Body (11 exercises) — Compounds = 3×8–12 (2:00), Isolations = 3×10–15 (1:15–1:30)
        SeedExerciseSpec(
            id = ID_CHEST_PRESS,
            name = "Chest Press",
            mode = WorkoutMode.UPPER_BODY,
            unit = WeightUnit.LB,
            progressionWeights = listOf(50.0, 60.0, 70.0, 80.0),
            sortOrder = 0,
            primaryMuscles = "Chest · Front Delts · Triceps",
            defaultRestSeconds = 120,
            isCompound = true,
            minReps = 8,
            maxReps = 12,
            defaultReps = 10,
            categoryTag = "Compound"
        ),
        SeedExerciseSpec(
            id = ID_PEC_DECK_FLY,
            name = "Pec Deck Fly",
            mode = WorkoutMode.UPPER_BODY,
            unit = WeightUnit.KG,
            progressionWeights = listOf(40.0),
            sortOrder = 1,
            primaryMuscles = "Chest · Front Delts",
            defaultRestSeconds = 90,
            isCompound = false,
            minReps = 10,
            maxReps = 15,
            defaultReps = 12,
            categoryTag = "Isolation"
        ),
        SeedExerciseSpec(
            id = ID_LAT_PULLDOWN,
            name = "Lat Pulldown",
            mode = WorkoutMode.UPPER_BODY,
            unit = WeightUnit.LB,
            progressionWeights = listOf(85.0, 100.0),
            sortOrder = 2,
            primaryMuscles = "Lats · Upper Back · Biceps",
            defaultRestSeconds = 120,
            isCompound = true,
            minReps = 8,
            maxReps = 12,
            defaultReps = 10,
            categoryTag = "Compound"
        ),
        SeedExerciseSpec(
            id = ID_SEATED_ROW,
            name = "Seated Row",
            mode = WorkoutMode.UPPER_BODY,
            unit = WeightUnit.LB,
            progressionWeights = listOf(90.0),
            sortOrder = 3,
            primaryMuscles = "Mid-Back · Rhomboids · Lats",
            defaultRestSeconds = 120,
            isCompound = true,
            minReps = 8,
            maxReps = 12,
            defaultReps = 10,
            categoryTag = "Compound"
        ),
        SeedExerciseSpec(
            id = ID_SHOULDER_PRESS,
            name = "Shoulder Press",
            mode = WorkoutMode.UPPER_BODY,
            unit = WeightUnit.KG,
            progressionWeights = listOf(32.0, 36.0),
            sortOrder = 4,
            primaryMuscles = "Anterior Delts · Triceps",
            defaultRestSeconds = 120,
            isCompound = true,
            minReps = 8,
            maxReps = 12,
            defaultReps = 10,
            categoryTag = "Compound"
        ),
        SeedExerciseSpec(
            id = ID_REAR_DELT,
            name = "Rear Delt",
            mode = WorkoutMode.UPPER_BODY,
            unit = WeightUnit.LB,
            progressionWeights = listOf(80.0),
            sortOrder = 5,
            primaryMuscles = "Posterior Delts · Upper Back",
            defaultRestSeconds = 90,
            isCompound = false,
            minReps = 10,
            maxReps = 15,
            defaultReps = 12,
            categoryTag = "Isolation"
        ),
        SeedExerciseSpec(
            id = ID_LATERAL_RAISE,
            name = "Dumbbell Lateral Raises",
            mode = WorkoutMode.UPPER_BODY,
            unit = WeightUnit.KG,
            progressionWeights = listOf(8.0),
            sortOrder = 6,
            primaryMuscles = "Side Delts (per dumbbell)",
            defaultRestSeconds = 75,
            isCompound = false,
            minReps = 10,
            maxReps = 15,
            defaultReps = 12,
            categoryTag = "Isolation"
        ),
        SeedExerciseSpec(
            id = ID_TRICEP_MACHINE,
            name = "Tricep Machine",
            mode = WorkoutMode.UPPER_BODY,
            unit = WeightUnit.KG,
            progressionWeights = listOf(32.0),
            sortOrder = 7,
            primaryMuscles = "Triceps Isolation",
            defaultRestSeconds = 90,
            isCompound = false,
            minReps = 10,
            maxReps = 15,
            defaultReps = 12,
            categoryTag = "Isolation"
        ),
        SeedExerciseSpec(
            id = ID_BICEP_MACHINE,
            name = "Bicep Machine",
            mode = WorkoutMode.UPPER_BODY,
            unit = WeightUnit.LB,
            progressionWeights = listOf(85.0),
            sortOrder = 8,
            primaryMuscles = "Biceps Machine Isolation",
            defaultRestSeconds = 90,
            isCompound = false,
            minReps = 10,
            maxReps = 15,
            defaultReps = 12,
            categoryTag = "Isolation"
        ),
        SeedExerciseSpec(
            id = ID_DB_BICEP_CURL,
            name = "Dumbbell Bicep Curls",
            mode = WorkoutMode.UPPER_BODY,
            unit = WeightUnit.KG,
            progressionWeights = listOf(12.0),
            sortOrder = 9,
            primaryMuscles = "Biceps Supinated (per dumbbell)",
            defaultRestSeconds = 90,
            isCompound = false,
            minReps = 10,
            maxReps = 15,
            defaultReps = 12,
            categoryTag = "Isolation"
        ),
        SeedExerciseSpec(
            id = ID_HAMMER_CURL,
            name = "Hammer Curls",
            mode = WorkoutMode.UPPER_BODY,
            unit = WeightUnit.KG,
            progressionWeights = listOf(12.0),
            sortOrder = 10,
            primaryMuscles = "Brachialis · Forearms (per dumbbell)",
            defaultRestSeconds = 75,
            isCompound = false,
            minReps = 10,
            maxReps = 15,
            defaultReps = 12,
            categoryTag = "Isolation"
        ),

        // Lower Body + Core (5 machines) — Leg Press Compound = 3×8–12 (2:00), Leg Isolations = 3×10–15 (1:30), Core = 3×10–15 (1:15)
        SeedExerciseSpec(
            id = "lower_leg_extension",
            name = "Leg Extension",
            mode = WorkoutMode.LOWER_BODY,
            unit = WeightUnit.KG,
            progressionWeights = listOf(36.0, 41.0),
            sortOrder = 0,
            primaryMuscles = "Quadriceps",
            defaultRestSeconds = 90,
            isCompound = false,
            minReps = 10,
            maxReps = 15,
            defaultReps = 12,
            categoryTag = "Isolation"
        ),
        SeedExerciseSpec(
            id = "lower_leg_curl",
            name = "Leg Curl",
            mode = WorkoutMode.LOWER_BODY,
            unit = WeightUnit.KG,
            progressionWeights = listOf(50.0, 59.0),
            sortOrder = 1,
            primaryMuscles = "Hamstrings",
            defaultRestSeconds = 90,
            isCompound = false,
            minReps = 10,
            maxReps = 15,
            defaultReps = 12,
            categoryTag = "Isolation"
        ),
        SeedExerciseSpec(
            id = "lower_leg_press",
            name = "Leg Press",
            mode = WorkoutMode.LOWER_BODY,
            unit = WeightUnit.KG,
            progressionWeights = listOf(64.0, 73.0, 82.0),
            sortOrder = 2,
            primaryMuscles = "Quads · Glutes · Hamstrings",
            defaultRestSeconds = 120,
            isCompound = true,
            minReps = 8,
            maxReps = 12,
            defaultReps = 10,
            categoryTag = "Compound"
        ),
        SeedExerciseSpec(
            id = "lower_inner_thigh",
            name = "Inner Thigh",
            mode = WorkoutMode.LOWER_BODY,
            unit = WeightUnit.KG,
            progressionWeights = listOf(27.0, 32.0),
            sortOrder = 3,
            primaryMuscles = "Hip Adductors",
            defaultRestSeconds = 90,
            isCompound = false,
            minReps = 10,
            maxReps = 15,
            defaultReps = 12,
            categoryTag = "Isolation"
        ),
        SeedExerciseSpec(
            id = ID_SEATED_AB_CRUNCH,
            name = "Seated Ab Crunch Machine",
            mode = WorkoutMode.LOWER_BODY,
            unit = WeightUnit.KG,
            progressionWeights = listOf(50.0),
            sortOrder = 4,
            primaryMuscles = "Rectus Abdominis · Dual-Pivot Core",
            defaultRestSeconds = 75,
            isCompound = false,
            minReps = 10,
            maxReps = 15,
            defaultReps = 12,
            categoryTag = "Core / Isolation"
        )
    )

    private val specById: Map<String, SeedExerciseSpec> = specs.associateBy { it.id }

    fun muscleHintFor(exerciseId: String): String = specById[exerciseId]?.primaryMuscles.orEmpty()

    fun isCompound(exerciseId: String): Boolean = specById[exerciseId]?.isCompound ?: false

    fun categoryTagFor(exerciseId: String): String = specById[exerciseId]?.categoryTag ?: "Isolation"

    fun repRangeFor(exerciseId: String): Pair<Int, Int> {
        val spec = specById[exerciseId]
        return if (spec != null) spec.minReps to spec.maxReps else 10 to 15
    }

    fun repRangeLabelFor(exerciseId: String): String {
        val (minR, maxR) = repRangeFor(exerciseId)
        return "$minR–$maxR"
    }

    fun defaultRepsFor(exerciseId: String): Int = specById[exerciseId]?.defaultReps ?: 12

    fun defaultRestSecondsFor(exerciseId: String): Int = specById[exerciseId]?.defaultRestSeconds ?: 90

    fun filterForUpperSplit(
        allUpperExercises: List<ExerciseEntity>,
        split: UpperBodySplit
    ): List<ExerciseEntity> {
        val byId = allUpperExercises.associateBy { it.id }
        return when (split) {
            UpperBodySplit.UPPER_A -> upperAOrder.mapNotNull { byId[it] }
            UpperBodySplit.UPPER_B -> upperBOrder.mapNotNull { byId[it] }
            UpperBodySplit.ALL -> allUpperExercises.sortedBy { it.sortOrder }
        }
    }

    fun buildSeedExercises(): List<ExerciseEntity> = specs.map { spec ->
        ExerciseEntity(
            id = spec.id,
            name = spec.name,
            mode = spec.mode,
            defaultSets = 3,
            defaultReps = spec.defaultReps,
            unit = spec.unit,
            currentWeight = spec.progressionWeights.last(),
            sortOrder = spec.sortOrder,
            defaultRestSeconds = spec.defaultRestSeconds
        )
    }

    fun buildSeedProgressionsForSpec(
        spec: SeedExerciseSpec,
        nowEpochMs: Long = System.currentTimeMillis()
    ): List<WeightProgressionEntity> {
        val dayMs = TimeUnit.DAYS.toMillis(1)
        val count = spec.progressionWeights.size
        return spec.progressionWeights.mapIndexed { index, weight ->
            val stepsFromLatest = (count - 1) - index
            val daysAgo = 3L + (stepsFromLatest * 12L)
            val note = when {
                index == 0 -> "Baseline Logged"
                index == count - 1 -> "Current Working Weight"
                else -> "Progressive Overload"
            }
            WeightProgressionEntity(
                exerciseId = spec.id,
                weight = weight,
                unit = spec.unit,
                recordedAtEpochMs = nowEpochMs - (daysAgo * dayMs),
                setsPerformed = 3,
                repsPerformed = spec.defaultReps,
                note = note
            )
        }
    }

    private val SEED_PROGRESSION_NOTES: Set<String> = setOf(
        "Baseline Logged",
        "Current Working Weight",
        "Progressive Overload"
    )

    /** True if this row was auto-seeded as baseline weight history rather than logged in a real workout. */
    fun isSeedProgression(entry: WeightProgressionEntity): Boolean =
        entry.note in SEED_PROGRESSION_NOTES

    fun buildSeedProgressions(nowEpochMs: Long = System.currentTimeMillis()): List<WeightProgressionEntity> =
        specs.flatMap { buildSeedProgressionsForSpec(it, nowEpochMs) }

    fun defaultPlannedExercises(
        mode: WorkoutMode,
        upperSplit: UpperBodySplit = UpperBodySplit.UPPER_A
    ): List<PlannedExercise> {
        val base = specs.filter { it.mode == mode }
        val ordered = if (mode == WorkoutMode.UPPER_BODY && upperSplit != UpperBodySplit.ALL) {
            val ids = if (upperSplit == UpperBodySplit.UPPER_A) upperAOrder else upperBOrder
            val map = base.associateBy { it.id }
            ids.mapNotNull { map[it] }
        } else {
            base.sortedBy { it.sortOrder }
        }
        return ordered.mapIndexed { idx, spec ->
            PlannedExercise(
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
                sortOrder = idx
            )
        }
    }

    fun defaultCardioCoreExercise(): PlannedExercise {
        val spec = specById.getValue(ID_SEATED_AB_CRUNCH)
        return PlannedExercise(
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
            sortOrder = 0
        )
    }
}
