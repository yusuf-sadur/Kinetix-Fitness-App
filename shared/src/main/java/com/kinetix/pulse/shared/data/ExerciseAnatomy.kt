package com.kinetix.pulse.shared.data

import com.kinetix.pulse.shared.model.UpperBodySplit
import com.kinetix.pulse.shared.model.WorkoutMode

enum class MuscleRegion(val displayName: String) {
    CHEST("Chest (Pectorals)"),
    FRONT_DELTS("Front Delts"),
    SIDE_DELTS("Side Delts"),
    REAR_DELTS("Rear Delts"),
    UPPER_BACK("Upper Back & Traps"),
    LATS("Lats"),
    BICEPS("Biceps"),
    TRICEPS("Triceps"),
    FOREARMS("Forearms & Brachialis"),
    CORE("Abs (Rectus Abdominis)"),
    OBLIQUES("Obliques"),
    QUADS("Quadriceps"),
    ADDUCTORS("Inner Thigh (Adductors)"),
    GLUTES("Glutes"),
    HAMSTRINGS("Hamstrings"),
    CALVES("Calves")
}

data class ExerciseAnatomyInfo(
    val exerciseId: String,
    val primaryMuscles: Set<MuscleRegion>,
    val secondaryMuscles: Set<MuscleRegion>,
    val formCue: String
)

data class WorkoutDayAnatomyInfo(
    val title: String,
    val subtitle: String,
    val primaryMuscles: Set<MuscleRegion>,
    val secondaryMuscles: Set<MuscleRegion>,
    val sessionOverview: String
)

data class DynamicMuscleActivation(
    val primaryMuscles: Set<MuscleRegion>,
    val secondaryMuscles: Set<MuscleRegion>,
    val cardioMuscles: Set<MuscleRegion>,
    val sources: List<String>
) {
    val isEmpty: Boolean
        get() = primaryMuscles.isEmpty() && secondaryMuscles.isEmpty() && cardioMuscles.isEmpty()
}

/**
 * Gym-machine style anatomical muscle map & form cues for all 16 YSK Fitness strength exercises.
 */
object ExerciseAnatomyCatalog {

    private val anatomyById: Map<String, ExerciseAnatomyInfo> = listOf(
        ExerciseAnatomyInfo(
            exerciseId = ExerciseSeedData.ID_CHEST_PRESS,
            primaryMuscles = setOf(MuscleRegion.CHEST),
            secondaryMuscles = setOf(MuscleRegion.FRONT_DELTS, MuscleRegion.TRICEPS),
            formCue = "Set seat so handles align with mid-chest. Retract shoulder blades, press smoothly without slamming elbows into lockout, and control the return."
        ),
        ExerciseAnatomyInfo(
            exerciseId = ExerciseSeedData.ID_PEC_DECK_FLY,
            primaryMuscles = setOf(MuscleRegion.CHEST),
            secondaryMuscles = setOf(MuscleRegion.FRONT_DELTS),
            formCue = "Adjust seat so handles align with mid-chest. Keep shoulder blades retracted against the pad with a soft locked bend in your elbows, squeeze your chest together for 1 second, and control the stretch back."
        ),
        ExerciseAnatomyInfo(
            exerciseId = ExerciseSeedData.LEGACY_ID_INCLINE_DB_PRESS,
            primaryMuscles = setOf(MuscleRegion.CHEST, MuscleRegion.FRONT_DELTS),
            secondaryMuscles = setOf(MuscleRegion.TRICEPS),
            formCue = "Set bench to a 30° incline, retract shoulder blades, lower dumbbells smoothly to upper chest with elbows at ~45°, and press cleanly overhead."
        ),
        ExerciseAnatomyInfo(
            exerciseId = ExerciseSeedData.ID_LAT_PULLDOWN,
            primaryMuscles = setOf(MuscleRegion.LATS),
            secondaryMuscles = setOf(MuscleRegion.UPPER_BACK, MuscleRegion.BICEPS, MuscleRegion.FOREARMS),
            formCue = "Slight lean back, drive elbows down toward your hips, pause briefly at upper chest, and allow a full controlled stretch at the top."
        ),
        ExerciseAnatomyInfo(
            exerciseId = ExerciseSeedData.ID_SEATED_ROW,
            primaryMuscles = setOf(MuscleRegion.UPPER_BACK, MuscleRegion.LATS),
            secondaryMuscles = setOf(MuscleRegion.REAR_DELTS, MuscleRegion.BICEPS, MuscleRegion.FOREARMS),
            formCue = "Keep torso tall and chest braced. Pull handle toward lower ribs while squeezing your shoulder blades together for 1 second."
        ),
        ExerciseAnatomyInfo(
            exerciseId = ExerciseSeedData.ID_SHOULDER_PRESS,
            primaryMuscles = setOf(MuscleRegion.FRONT_DELTS, MuscleRegion.SIDE_DELTS),
            secondaryMuscles = setOf(MuscleRegion.TRICEPS, MuscleRegion.UPPER_BACK),
            formCue = "Brace lower back against the pad and press vertically overhead, stopping just short of hard elbow lockout."
        ),
        ExerciseAnatomyInfo(
            exerciseId = ExerciseSeedData.ID_REAR_DELT,
            primaryMuscles = setOf(MuscleRegion.REAR_DELTS),
            secondaryMuscles = setOf(MuscleRegion.UPPER_BACK),
            formCue = "Keep a soft bend in your elbows and sweep arms wide from the rear shoulders without shrugging your traps."
        ),
        ExerciseAnatomyInfo(
            exerciseId = ExerciseSeedData.ID_LATERAL_RAISE,
            primaryMuscles = setOf(MuscleRegion.SIDE_DELTS),
            secondaryMuscles = setOf(MuscleRegion.FRONT_DELTS, MuscleRegion.UPPER_BACK),
            formCue = "Stand tall with a slight forward lean, raise dumbbells slightly in front of your torso to shoulder height, leading with your elbows."
        ),
        ExerciseAnatomyInfo(
            exerciseId = ExerciseSeedData.ID_TRICEP_MACHINE,
            primaryMuscles = setOf(MuscleRegion.TRICEPS),
            secondaryMuscles = setOf(MuscleRegion.FRONT_DELTS, MuscleRegion.FOREARMS),
            formCue = "Keep elbows tucked close to your sides, press down to a full tricep squeeze, and control the weight slowly on the way up."
        ),
        ExerciseAnatomyInfo(
            exerciseId = ExerciseSeedData.ID_BICEP_MACHINE,
            primaryMuscles = setOf(MuscleRegion.BICEPS),
            secondaryMuscles = setOf(MuscleRegion.FOREARMS),
            formCue = "Keep upper arms anchored flat against the pad, curl smoothly to peak bicep tension, and lower slowly to a full stretch."
        ),
        ExerciseAnatomyInfo(
            exerciseId = ExerciseSeedData.ID_DB_BICEP_CURL,
            primaryMuscles = setOf(MuscleRegion.BICEPS),
            secondaryMuscles = setOf(MuscleRegion.FOREARMS),
            formCue = "Keep elbows pinned at your sides with palms facing up (supinated). Curl cleanly without swinging your lower back."
        ),
        ExerciseAnatomyInfo(
            exerciseId = ExerciseSeedData.ID_HAMMER_CURL,
            primaryMuscles = setOf(MuscleRegion.BICEPS, MuscleRegion.FOREARMS),
            secondaryMuscles = emptySet(),
            formCue = "Hold dumbbells with neutral palms-facing-in grip. Keep elbows locked to your sides and squeeze brachialis & forearms at the top."
        ),
        ExerciseAnatomyInfo(
            exerciseId = "lower_leg_extension",
            primaryMuscles = setOf(MuscleRegion.QUADS),
            secondaryMuscles = emptySet(),
            formCue = "Align your knee joint with the machine pivot, keep hips seated down, extend smoothly, and pause 1 second at full quad contraction."
        ),
        ExerciseAnatomyInfo(
            exerciseId = "lower_leg_curl",
            primaryMuscles = setOf(MuscleRegion.HAMSTRINGS),
            secondaryMuscles = setOf(MuscleRegion.CALVES, MuscleRegion.GLUTES),
            formCue = "Keep hips pressed firmly into the pad and curl through a full controlled range without bouncing at the bottom."
        ),
        ExerciseAnatomyInfo(
            exerciseId = "lower_leg_press",
            primaryMuscles = setOf(MuscleRegion.QUADS, MuscleRegion.GLUTES),
            secondaryMuscles = setOf(MuscleRegion.HAMSTRINGS, MuscleRegion.ADDUCTORS, MuscleRegion.CALVES),
            formCue = "Place feet shoulder-width on mid-sled, lower deep without your lower back peeling off the pad, and drive through heels without locking knees."
        ),
        ExerciseAnatomyInfo(
            exerciseId = "lower_inner_thigh",
            primaryMuscles = setOf(MuscleRegion.ADDUCTORS),
            secondaryMuscles = setOf(MuscleRegion.GLUTES),
            formCue = "Sit upright against the backrest, squeeze the pads smoothly together, hold 1 second at peak contraction, and open slowly."
        ),
        ExerciseAnatomyInfo(
            exerciseId = ExerciseSeedData.ID_SEATED_AB_CRUNCH,
            primaryMuscles = setOf(MuscleRegion.CORE),
            secondaryMuscles = setOf(MuscleRegion.OBLIQUES),
            formCue = "Anchor hips on the dual-pivot seat, exhale forcefully as you curl ribs down toward your pelvis (avoid pulling with arms), pause 1 second at peak contraction, and return slowly."
        )
    ).associateBy { it.exerciseId }

    fun forExercise(exerciseId: String): ExerciseAnatomyInfo = anatomyById[exerciseId]
        ?: ExerciseAnatomyInfo(
            exerciseId = exerciseId,
            primaryMuscles = setOf(MuscleRegion.CORE),
            secondaryMuscles = emptySet(),
            formCue = "Control both the lifting and lowering phases through a full, comfortable range of motion."
        )

    fun forWorkoutDay(
        mode: WorkoutMode,
        upperSplit: UpperBodySplit = UpperBodySplit.UPPER_A
    ): WorkoutDayAnatomyInfo = when (mode) {
        WorkoutMode.UPPER_BODY -> when (upperSplit) {
            UpperBodySplit.UPPER_A -> WorkoutDayAnatomyInfo(
                title = "Upper Body · Upper A",
                subtitle = "Monday · Push, Vertical Pull & Machine Arms (6 lifts)",
                primaryMuscles = setOf(
                    MuscleRegion.CHEST,
                    MuscleRegion.LATS,
                    MuscleRegion.FRONT_DELTS,
                    MuscleRegion.SIDE_DELTS,
                    MuscleRegion.TRICEPS,
                    MuscleRegion.BICEPS
                ),
                secondaryMuscles = setOf(
                    MuscleRegion.UPPER_BACK,
                    MuscleRegion.FOREARMS
                ),
                sessionOverview = "Combines Chest Press, Lat Pulldown, Shoulder Press, Lateral Raises, Tricep Machine, and Bicep Machine for balanced anterior/vertical upper hypertrophy."
            )
            UpperBodySplit.UPPER_B -> WorkoutDayAnatomyInfo(
                title = "Upper Body · Upper B",
                subtitle = "Thursday · Horizontal Pull, Chest Fly & Free-Weight Arms (6 lifts)",
                primaryMuscles = setOf(
                    MuscleRegion.UPPER_BACK,
                    MuscleRegion.LATS,
                    MuscleRegion.CHEST,
                    MuscleRegion.REAR_DELTS,
                    MuscleRegion.SIDE_DELTS,
                    MuscleRegion.BICEPS,
                    MuscleRegion.FOREARMS
                ),
                secondaryMuscles = setOf(
                    MuscleRegion.FRONT_DELTS
                ),
                sessionOverview = "Targets mid-back thickness, chest isolation, rear/side delts, and free-weight arms via Seated Row, Pec Deck Fly, Rear Delt, Lateral Raises, DB Curls, and Hammer Curls."
            )
            UpperBodySplit.ALL -> WorkoutDayAnatomyInfo(
                title = "Upper Body · Full Catalog",
                subtitle = "All 11 Upper Body Lifts",
                primaryMuscles = setOf(
                    MuscleRegion.CHEST,
                    MuscleRegion.LATS,
                    MuscleRegion.UPPER_BACK,
                    MuscleRegion.FRONT_DELTS,
                    MuscleRegion.SIDE_DELTS,
                    MuscleRegion.REAR_DELTS,
                    MuscleRegion.BICEPS,
                    MuscleRegion.TRICEPS,
                    MuscleRegion.FOREARMS
                ),
                secondaryMuscles = emptySet(),
                sessionOverview = "Complete upper body push, pull, shoulder, and arm musculature."
            )
        }
        WorkoutMode.LOWER_BODY -> WorkoutDayAnatomyInfo(
            title = "Lower Body + Core",
            subtitle = "Tuesday & Friday · 4 Leg Machines + Seated Ab Crunch (5 lifts)",
            primaryMuscles = setOf(
                MuscleRegion.QUADS,
                MuscleRegion.HAMSTRINGS,
                MuscleRegion.GLUTES,
                MuscleRegion.ADDUCTORS,
                MuscleRegion.CORE
            ),
            secondaryMuscles = setOf(MuscleRegion.OBLIQUES, MuscleRegion.CALVES),
            sessionOverview = "Hits every compartment of the lower body & core: Quadriceps (Leg Extension & Leg Press), Hamstrings (Leg Curl), Glutes (Leg Press), Hip Adductors (Inner Thigh), and Weighted Core (Seated Ab Crunch)."
        )
        WorkoutMode.ONLY_CARDIO -> WorkoutDayAnatomyInfo(
            title = "Cardio + Battle Ropes",
            subtitle = "Wednesday · 35m Incline Treadmill + Battle Ropes HIIT",
            primaryMuscles = setOf(
                MuscleRegion.GLUTES,
                MuscleRegion.HAMSTRINGS,
                MuscleRegion.QUADS,
                MuscleRegion.CALVES,
                MuscleRegion.FRONT_DELTS,
                MuscleRegion.SIDE_DELTS,
                MuscleRegion.CORE,
                MuscleRegion.FOREARMS
            ),
            secondaryMuscles = setOf(
                MuscleRegion.UPPER_BACK,
                MuscleRegion.LATS,
                MuscleRegion.BICEPS,
                MuscleRegion.TRICEPS
            ),
            sessionOverview = "15% incline climbing hammers posterior chain (glutes, hamstrings, calves) and quads for high calorie burn, while Battle Ropes ignite shoulders, core, and arms."
        )
        WorkoutMode.CARDIO_SWIMMING -> WorkoutDayAnatomyInfo(
            title = "Cardio & Swimming",
            subtitle = "Wednesday Option · 25m Pool Laps",
            primaryMuscles = setOf(
                MuscleRegion.LATS,
                MuscleRegion.FRONT_DELTS,
                MuscleRegion.SIDE_DELTS,
                MuscleRegion.CHEST,
                MuscleRegion.TRICEPS,
                MuscleRegion.CORE
            ),
            secondaryMuscles = setOf(
                MuscleRegion.UPPER_BACK,
                MuscleRegion.QUADS,
                MuscleRegion.HAMSTRINGS,
                MuscleRegion.GLUTES
            ),
            sessionOverview = "Zero-impact full-body aerobic conditioning driven by lats, shoulders, chest, triceps, and core stability with continuous leg kick propulsion."
        )
    }

    /** Muscles worked by Incline Treadmill / Walk cardio. */
    val treadmillPrimaryMuscles: Set<MuscleRegion> = setOf(
        MuscleRegion.GLUTES,
        MuscleRegion.HAMSTRINGS,
        MuscleRegion.QUADS,
        MuscleRegion.CALVES
    )
    val treadmillSecondaryMuscles: Set<MuscleRegion> = setOf(
        MuscleRegion.CORE
    )

    /** Muscles worked by Battle Ropes HIIT. */
    val battleRopesPrimaryMuscles: Set<MuscleRegion> = setOf(
        MuscleRegion.FRONT_DELTS,
        MuscleRegion.SIDE_DELTS,
        MuscleRegion.CORE,
        MuscleRegion.FOREARMS
    )
    val battleRopesSecondaryMuscles: Set<MuscleRegion> = setOf(
        MuscleRegion.UPPER_BACK,
        MuscleRegion.LATS,
        MuscleRegion.BICEPS,
        MuscleRegion.TRICEPS
    )

    /** Muscles worked by 25m Pool Swimming. */
    val swimmingPrimaryMuscles: Set<MuscleRegion> = setOf(
        MuscleRegion.LATS,
        MuscleRegion.FRONT_DELTS,
        MuscleRegion.SIDE_DELTS,
        MuscleRegion.CHEST,
        MuscleRegion.TRICEPS,
        MuscleRegion.CORE
    )
    val swimmingSecondaryMuscles: Set<MuscleRegion> = setOf(
        MuscleRegion.UPPER_BACK,
        MuscleRegion.QUADS,
        MuscleRegion.HAMSTRINGS,
        MuscleRegion.GLUTES,
        MuscleRegion.CALVES
    )

    /**
     * Computes the exact planned muscles for a scheduled day, INCLUDING the planned incline
     * treadmill / cardio walk muscles when cardio is part of the plan.
     */
    fun computePlannedMusclesForDay(
        mode: WorkoutMode?,
        upperSplit: UpperBodySplit = UpperBodySplit.UPPER_A,
        includeCardioProtocol: Boolean = true
    ): DynamicMuscleActivation {
        if (mode == null) {
            return DynamicMuscleActivation(emptySet(), emptySet(), emptySet(), emptyList())
        }
        val primary = linkedSetOf<MuscleRegion>()
        val secondary = linkedSetOf<MuscleRegion>()
        val cardio = linkedSetOf<MuscleRegion>()
        val sources = mutableListOf<String>()

        when (mode) {
            WorkoutMode.UPPER_BODY -> {
                val base = forWorkoutDay(mode, upperSplit)
                primary += base.primaryMuscles
                secondary += base.secondaryMuscles
                sources += "Upper Body (${upperSplit.label})"
                if (includeCardioProtocol) {
                    sources += "Incline Treadmill Walk (2+30+3m)"
                    cardio += treadmillPrimaryMuscles
                    cardio += treadmillSecondaryMuscles
                }
            }
            WorkoutMode.LOWER_BODY -> {
                val base = forWorkoutDay(mode, upperSplit)
                primary += base.primaryMuscles
                secondary += base.secondaryMuscles
                sources += "Lower Body + Core (5 Lifts)"
                if (includeCardioProtocol) {
                    sources += "Incline Treadmill Walk (2+30+3m)"
                    cardio += treadmillPrimaryMuscles
                    cardio += treadmillSecondaryMuscles
                }
            }
            WorkoutMode.ONLY_CARDIO -> {
                sources += "Incline Treadmill Walk (2+30+3m)"
                sources += "Battle Ropes HIIT"
                // Treadmill walk highlights legs + core in Electric Blue; Battle Ropes highlights upper body in Crimson/Amber
                cardio += treadmillPrimaryMuscles
                cardio += treadmillSecondaryMuscles
                primary += battleRopesPrimaryMuscles
                secondary += battleRopesSecondaryMuscles
            }
            WorkoutMode.CARDIO_SWIMMING -> {
                sources += "25m Pool Swimming"
                // Swimming highlights primary propulsion muscles in Electric Blue + kick/support in Amber
                cardio += swimmingPrimaryMuscles
                secondary += swimmingSecondaryMuscles
            }
        }
        secondary.removeAll(primary)
        secondary.removeAll(cardio)
        return DynamicMuscleActivation(
            primaryMuscles = primary,
            secondaryMuscles = secondary,
            cardioMuscles = cardio,
            sources = sources
        )
    }

    /**
     * Dynamically computes the EXACT muscles actually worked on a day based on every logged
     * strength set, treadmill/walk cardio, battle ropes, swimming, and imported sessions.
     */
    fun computeActualMusclesWorked(
        sessions: List<WorkoutSessionEntity>,
        setLogs: List<WorkoutSetLogEntity>,
        progressions: List<WeightProgressionEntity> = emptyList()
    ): DynamicMuscleActivation {
        val primary = linkedSetOf<MuscleRegion>()
        val secondary = linkedSetOf<MuscleRegion>()
        val cardio = linkedSetOf<MuscleRegion>()
        val sources = mutableListOf<String>()

        // 1. Exact logged strength sets (highest fidelity — includes any out-of-plan exercises!)
        val logsByExercise = setLogs.groupBy { it.exerciseId }
        val upperExerciseIds = ExerciseSeedData.specs
            .filter { it.mode == WorkoutMode.UPPER_BODY }
            .map { it.id }
            .toSet()
        val lowerLegExerciseIds = ExerciseSeedData.specs
            .filter { it.mode == WorkoutMode.LOWER_BODY && it.id != ExerciseSeedData.ID_SEATED_AB_CRUNCH }
            .map { it.id }
            .toSet()
        val hasAnyUpperSetLogs = logsByExercise.keys.any {
            it in upperExerciseIds || it == ExerciseSeedData.LEGACY_ID_INCLINE_DB_PRESS
        }
        val hasAnyLowerLegSetLogs = logsByExercise.keys.any { it in lowerLegExerciseIds }

        logsByExercise.forEach { (exerciseId, logs) ->
            val info = forExercise(exerciseId)
            primary += info.primaryMuscles
            secondary += info.secondaryMuscles
            val name = logs.firstOrNull()?.exerciseName ?: exerciseId
            sources += "$name (${logs.size} ${if (logs.size == 1) "set" else "sets"})"
        }

        // 2. Progression-only exercise logs (if sets weren't stored separately)
        progressions.forEach { prog ->
            if (prog.exerciseId !in logsByExercise && !ExerciseSeedData.isSeedProgression(prog)) {
                val info = forExercise(prog.exerciseId)
                primary += info.primaryMuscles
                secondary += info.secondaryMuscles
            }
        }

        // 3. Cardio, Walk/Treadmill, Battle Ropes, Swimming & imported sessions without per-set logs
        sessions.forEach { session ->
            val sessionLogs = setLogs.filter { it.sessionId == session.sessionId }

            if (session.treadmillIncluded) {
                cardio += treadmillPrimaryMuscles
                cardio += treadmillSecondaryMuscles
                val label = if (session.treadmillInclinePercent > 0) {
                    "${session.treadmillInclinePercent}% Incline Walk"
                } else {
                    "Treadmill / Walk"
                }
                if (label !in sources) sources += label
            } else if (session.mode == WorkoutMode.ONLY_CARDIO && !session.battleRopesIncluded) {
                // Imported walk / cardio session from Google Health -> electric blue Cardio / Walk highlight
                cardio += treadmillPrimaryMuscles
                cardio += treadmillSecondaryMuscles
                if ("Cardio / Walk" !in sources) sources += "Cardio / Walk"
            }

            if (session.battleRopesIncluded) {
                primary += battleRopesPrimaryMuscles
                secondary += battleRopesSecondaryMuscles
                val ropesLabel = if (session.battleRopesRounds > 0) {
                    "Battle Ropes (${session.battleRopesRounds} rds)"
                } else {
                    "Battle Ropes"
                }
                if (ropesLabel !in sources) sources += ropesLabel
            }

            if (session.mode == WorkoutMode.CARDIO_SWIMMING || session.swimMeters > 0) {
                cardio += swimmingPrimaryMuscles
                secondary += swimmingSecondaryMuscles
                val swimLabel = if (session.swimMeters > 0) {
                    "Swimming (${session.swimMeters}m)"
                } else {
                    "25m Pool Swimming"
                }
                if (swimLabel !in sources) sources += swimLabel
            }

            // Fallback for imported Google Health / Watch strength sessions with 0 per-exercise set logs
            // of their own mode — preserves the session's muscles even when an out-of-plan exercise
            // (e.g. Seated Ab Crunch Machine added to Upper B) DOES have individual set logs!
            val hasOwnModeStrengthLogs = when (session.mode) {
                WorkoutMode.UPPER_BODY -> sessionLogs.any {
                    it.exerciseId in upperExerciseIds || it.exerciseId == ExerciseSeedData.LEGACY_ID_INCLINE_DB_PRESS
                } || hasAnyUpperSetLogs
                WorkoutMode.LOWER_BODY -> sessionLogs.any { it.exerciseId in lowerLegExerciseIds } || hasAnyLowerLegSetLogs
                else -> true
            }
            val allowSessionModeFallback = !hasOwnModeStrengthLogs &&
                (session.mode == WorkoutMode.UPPER_BODY || session.mode == WorkoutMode.LOWER_BODY) &&
                !session.sessionId.startsWith("daily_") &&
                (session.source == SessionSource.HEALTH_CONNECT || (!session.treadmillIncluded && !session.battleRopesIncluded))

            if (allowSessionModeFallback) {
                val split = when (session.splitTag) {
                    UpperBodySplit.UPPER_B.name -> UpperBodySplit.UPPER_B
                    else -> UpperBodySplit.UPPER_A
                }
                val dayInfo = forWorkoutDay(session.mode, split)
                if (session.mode == WorkoutMode.LOWER_BODY &&
                    logsByExercise.isNotEmpty() &&
                    ExerciseSeedData.ID_SEATED_AB_CRUNCH !in logsByExercise
                ) {
                    primary += (dayInfo.primaryMuscles - MuscleRegion.CORE)
                    secondary += (dayInfo.secondaryMuscles - MuscleRegion.OBLIQUES)
                } else {
                    primary += dayInfo.primaryMuscles
                    secondary += dayInfo.secondaryMuscles
                }
                val label = if (session.mode == WorkoutMode.UPPER_BODY && session.splitTag.startsWith("UPPER_")) {
                    "Upper ${session.splitTag.removePrefix("UPPER_")}"
                } else {
                    session.mode.displayName
                }
                if (label !in sources) sources += label
            }
        }

        secondary.removeAll(primary)
        return DynamicMuscleActivation(
            primaryMuscles = primary,
            secondaryMuscles = secondary,
            cardioMuscles = cardio,
            sources = sources
        )
    }
}
