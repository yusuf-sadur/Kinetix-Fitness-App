package com.kinetix.pulse.shared

import com.kinetix.pulse.shared.data.ExerciseAnatomyCatalog
import com.kinetix.pulse.shared.data.ExerciseSeedData
import com.kinetix.pulse.shared.data.MuscleRegion
import com.kinetix.pulse.shared.data.SessionSource
import com.kinetix.pulse.shared.data.WorkoutSessionEntity
import com.kinetix.pulse.shared.data.WorkoutSetLogEntity
import com.kinetix.pulse.shared.datalayer.DataLayerContract
import com.kinetix.pulse.shared.logic.CalorieAndTimerEngine
import com.kinetix.pulse.shared.logic.SmartWeightProgression
import com.kinetix.pulse.shared.logic.TreadmillPhase
import com.kinetix.pulse.shared.model.BattleRopesConfig
import com.kinetix.pulse.shared.model.TreadmillConfig
import com.kinetix.pulse.shared.model.UnitFormatter
import com.kinetix.pulse.shared.model.UpperBodySplit
import com.kinetix.pulse.shared.model.UserProfile
import com.kinetix.pulse.shared.model.WeeklySchedule
import com.kinetix.pulse.shared.model.WeightUnit
import com.kinetix.pulse.shared.model.WorkoutMode
import com.kinetix.pulse.shared.model.WorkoutPlanPayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek

class CalorieAndSeedTest {

    @Test
    fun seedDataMatchesSplitsInclinePressAndSeatedAbCrunch() {
        val exercises = ExerciseSeedData.buildSeedExercises()
        assertEquals(16, exercises.size)

        val upper = exercises.filter { it.mode == WorkoutMode.UPPER_BODY }
        val lower = exercises.filter { it.mode == WorkoutMode.LOWER_BODY }
        assertEquals(11, upper.size)
        assertEquals(5, lower.size)

        val upperA = ExerciseSeedData.filterForUpperSplit(upper, UpperBodySplit.UPPER_A)
        val upperB = ExerciseSeedData.filterForUpperSplit(upper, UpperBodySplit.UPPER_B)
        assertEquals(6, upperA.size)
        assertEquals(6, upperB.size)

        // Upper A keeps Chest Press; Upper B uses Pec Deck Fly (40 kg, 3x10-15, 1:30, Isolation)
        assertTrue(upperA.any { it.id == ExerciseSeedData.ID_CHEST_PRESS })
        assertFalse(upperA.any { it.id == ExerciseSeedData.ID_PEC_DECK_FLY })
        assertFalse(upperB.any { it.id == ExerciseSeedData.ID_CHEST_PRESS })
        val pecDeck = upperB.firstOrNull { it.id == ExerciseSeedData.ID_PEC_DECK_FLY }
        assertNotNull(pecDeck)
        assertEquals("Pec Deck Fly", pecDeck!!.name)
        assertEquals(40.0, pecDeck.currentWeight, 0.001)
        assertEquals(WeightUnit.KG, pecDeck.unit)
        assertEquals(90, pecDeck.defaultRestSeconds)
        assertEquals("10–15", ExerciseSeedData.repRangeLabelFor(pecDeck.id))
        assertEquals("Isolation", ExerciseSeedData.categoryTagFor(pecDeck.id))
        assertEquals("Chest · Front Delts", ExerciseSeedData.muscleHintFor(pecDeck.id))

        // Seated Ab Crunch Machine sits at the end of Lower Body (50 kg, 3x10-15, 1:15 rest, Core / Isolation)
        val lastLower = lower.sortedBy { it.sortOrder }.last()
        assertEquals(ExerciseSeedData.ID_SEATED_AB_CRUNCH, lastLower.id)
        assertEquals("Seated Ab Crunch Machine", lastLower.name)
        assertEquals(50.0, lastLower.currentWeight, 0.001)
        assertEquals(WeightUnit.KG, lastLower.unit)
        assertEquals(75, lastLower.defaultRestSeconds)
        assertEquals("10–15", ExerciseSeedData.repRangeLabelFor(lastLower.id))
        assertEquals("Core / Isolation", ExerciseSeedData.categoryTagFor(lastLower.id))

        // Compound vs Isolation rep ranges and rest timers
        assertEquals("8–12", ExerciseSeedData.repRangeLabelFor(ExerciseSeedData.ID_CHEST_PRESS))
        assertEquals(120, ExerciseSeedData.defaultRestSecondsFor(ExerciseSeedData.ID_CHEST_PRESS))
        assertEquals("8–12", ExerciseSeedData.repRangeLabelFor("lower_leg_press"))
        assertEquals(120, ExerciseSeedData.defaultRestSecondsFor("lower_leg_press"))
        assertEquals("10–15", ExerciseSeedData.repRangeLabelFor(ExerciseSeedData.ID_LATERAL_RAISE))
        assertEquals(75, ExerciseSeedData.defaultRestSecondsFor(ExerciseSeedData.ID_LATERAL_RAISE))
    }

    @Test
    fun smartWeightProgressionSavesHighestWeightWhenBumpedOnLastSet() {
        val sets = listOf(
            SmartWeightProgression.SetWeightSample(setNumber = 1, actualReps = 10, weight = 36.0, unit = WeightUnit.KG, completedAtEpochMs = 1_000L),
            SmartWeightProgression.SetWeightSample(setNumber = 2, actualReps = 10, weight = 36.0, unit = WeightUnit.KG, completedAtEpochMs = 2_000L),
            SmartWeightProgression.SetWeightSample(setNumber = 3, actualReps = 9, weight = 40.0, unit = WeightUnit.KG, completedAtEpochMs = 3_000L)
        )
        val decision = SmartWeightProgression.resolveNextDefaultWeight(sets, WeightUnit.KG)
        assertNotNull(decision)
        assertEquals(40.0, decision!!.nextDefaultWeight, 0.001)
        assertEquals(WeightUnit.KG, decision.unit)
        assertTrue(decision.progressedMidSession)
    }

    @Test
    fun flexibleWeeklyScheduleMarksSwappedDaysAchieved() {
        val thursdayPlan = WeeklySchedule.forDay(DayOfWeek.THURSDAY) // Scheduled Upper B
        val fridayPlan = WeeklySchedule.forDay(DayOfWeek.FRIDAY)     // Scheduled Lower Body

        // Swapping Lower Body onto Thursday and Upper B onto Friday marks BOTH Achieved!
        assertTrue(WeeklySchedule.isPlanAchieved(thursdayPlan, setOf(WorkoutMode.LOWER_BODY)))
        assertTrue(WeeklySchedule.isPlanAchieved(fridayPlan, setOf(WorkoutMode.UPPER_BODY)))

        // Empty day is not achieved
        assertFalse(WeeklySchedule.isPlanAchieved(thursdayPlan, emptySet()))

        // Weekly quota tracks 2 Upper + 2 Lower + 1 Cardio/Swim = 5
        val quota = WeeklySchedule.computeWeeklyQuota(upperDays = 2, lowerDays = 2, cardioDedicatedDays = 1)
        assertEquals(5, quota.totalCompleted)
        assertTrue(quota.isWeeklyGoalMet)
    }

    @Test
    fun cleanWeightFormattingHidesNoisyConversionDecimals() {
        assertEquals("90 lbs", UnitFormatter.formatWeightClean(90.0, WeightUnit.LB))
        assertEquals("50 kg", UnitFormatter.formatWeightClean(50.0, WeightUnit.KG))
        assertEquals("12.5 kg", UnitFormatter.formatWeightClean(12.5, WeightUnit.KG))
        assertEquals("100 lbs", WeightUnit.LB.format(100.0))
        assertEquals("4.0 km/h (2.5 mph)", UnitFormatter.formatSpeedDual(4.0))
    }

    @Test
    fun inclineTreadmillAndActiveCalorieBmrExclusion() {
        val config = TreadmillConfig() // 2m + 30m + 3m = 35m
        val ropes = BattleRopesConfig(enabled = true, rounds = 6, workSeconds = 30, restSeconds = 30)
        val profile = UserProfile(weightKg = 97.0, heightCm = 178.0, ageYears = 25, isMale = true)

        val kcal = CalorieAndTimerEngine.estimateTreadmillTotalCalories(config, profile)
        assertTrue("Expected ~380-540 kcal for 35-min 15% incline burn, got $kcal", kcal in 380.0..540.0)

        val ropesKcal = CalorieAndTimerEngine.estimateBattleRopesCalories(ropes, profile)
        assertTrue("Expected realistic battle ropes burn, got $ropesKcal", ropesKcal in 50.0..120.0)

        val activeOnly = CalorieAndTimerEngine.subtractBmrFromTotalCalories(
            totalCaloriesKcal = 500.0,
            durationSeconds = 3600L,
            profile = profile
        )
        assertTrue("Expected BMR (~83 kcal/hr) excluded from 500 total -> ~410-425 active kcal, got $activeOnly", activeOnly in 400.0..430.0)

        val warmup = CalorieAndTimerEngine.evaluateTreadmillPhase(elapsedSeconds = 60, config = config)
        assertEquals(TreadmillPhase.WARMUP, warmup.phase)

        val main = CalorieAndTimerEngine.evaluateTreadmillPhase(elapsedSeconds = 125, config = config)
        assertEquals(TreadmillPhase.MAIN_INCLINE, main.phase)
        assertEquals(15, main.targetInclinePercent)

        val cooldown = CalorieAndTimerEngine.evaluateTreadmillPhase(elapsedSeconds = 32 * 60 + 10, config = config)
        assertEquals(TreadmillPhase.COOLDOWN, cooldown.phase)
    }

    @Test
    fun workoutPlanSerializationRoundTrip() {
        val plan = WorkoutPlanPayload(
            sessionId = "sess_001",
            mode = WorkoutMode.UPPER_BODY,
            splitTag = UpperBodySplit.UPPER_B.name,
            createdAtEpochMs = 1730000000000L,
            exercises = ExerciseSeedData.defaultPlannedExercises(WorkoutMode.UPPER_BODY, UpperBodySplit.UPPER_B),
            treadmillConfig = TreadmillConfig(enabled = true, mainSpeedKmh = 4.0)
        )
        val encoded = DataLayerContract.encodePlan(plan)
        val decoded = DataLayerContract.decodePlan(encoded)
        assertEquals(plan, decoded)
        assertEquals("8–12", decoded.exercises.first().repRangeLabel)
    }

    @Test
    fun anatomyCatalogCoversAll16ExercisesAndMatchesSplits() {
        // Every seeded exercise must have an explicit anatomy mapping
        ExerciseSeedData.specs.forEach { spec ->
            val info = ExerciseAnatomyCatalog.forExercise(spec.id)
            assertEquals(spec.id, info.exerciseId)
            assertTrue("Missing primary muscles for ${spec.id}", info.primaryMuscles.isNotEmpty())
        }

        // Seated Ab Crunch Machine targets Abs (Rectus Abdominis) primary + Obliques secondary
        val abCrunch = ExerciseAnatomyCatalog.forExercise(ExerciseSeedData.ID_SEATED_AB_CRUNCH)
        assertEquals(setOf(MuscleRegion.CORE), abCrunch.primaryMuscles)
        assertEquals(setOf(MuscleRegion.OBLIQUES), abCrunch.secondaryMuscles)

        // Pec Deck Fly targets Chest primary + Front Delts secondary (Isolation, NO Triceps)
        val pecDeck = ExerciseAnatomyCatalog.forExercise(ExerciseSeedData.ID_PEC_DECK_FLY)
        assertEquals(setOf(MuscleRegion.CHEST), pecDeck.primaryMuscles)
        assertEquals(setOf(MuscleRegion.FRONT_DELTS), pecDeck.secondaryMuscles)

        // Inner Thigh targets Adductors primary + Glutes secondary (NOT Quads)
        val innerThigh = ExerciseAnatomyCatalog.forExercise("lower_inner_thigh")
        assertEquals(setOf(MuscleRegion.ADDUCTORS), innerThigh.primaryMuscles)
        assertEquals(setOf(MuscleRegion.GLUTES), innerThigh.secondaryMuscles)

        // Upper B day keeps Chest primary & Front Delts secondary (no Triceps since Pec Deck Fly replaced pressing)
        val upperB = ExerciseAnatomyCatalog.forWorkoutDay(WorkoutMode.UPPER_BODY, UpperBodySplit.UPPER_B)
        assertTrue(MuscleRegion.CHEST in upperB.primaryMuscles)
        assertEquals(setOf(MuscleRegion.FRONT_DELTS), upperB.secondaryMuscles)

        // Lower Body + Core day includes Core in Primary and Obliques + Calves in Secondary
        val lower = ExerciseAnatomyCatalog.forWorkoutDay(WorkoutMode.LOWER_BODY)
        assertTrue(MuscleRegion.CORE in lower.primaryMuscles)
        assertEquals(setOf(MuscleRegion.OBLIQUES, MuscleRegion.CALVES), lower.secondaryMuscles)

        // Synthetic baseline seed progressions must be flagged so they never mark a rest/missed day as Achieved
        val seedProgs = ExerciseSeedData.buildSeedProgressions(nowEpochMs = 1730000000000L)
        assertTrue(seedProgs.isNotEmpty())
        assertTrue(seedProgs.all { ExerciseSeedData.isSeedProgression(it) })
        assertFalse(
            ExerciseSeedData.isSeedProgression(
                seedProgs.first().copy(note = "Session Logged")
            )
        )
    }

    @Test
    fun outOfPlanExerciseAddedToUpperBAppearsInActualMuscles() {
        // Scenario: Upper B session (without per-exercise Upper B set logs, e.g. Health Connect / Watch)
        // PLUS out-of-plan Seated Ab Crunch Machine (3x12) attached to that session!
        val upperBSession = WorkoutSessionEntity(
            sessionId = "sess_fri_upper_b",
            mode = WorkoutMode.UPPER_BODY,
            splitTag = UpperBodySplit.UPPER_B.name,
            startedAtEpochMs = 1730000000000L,
            finishedAtEpochMs = 1730003600000L,
            durationSeconds = 3600L,
            treadmillIncluded = true,
            source = SessionSource.HEALTH_CONNECT
        )
        val abSets = (1..3).map { setNum ->
            WorkoutSetLogEntity(
                sessionId = upperBSession.sessionId,
                exerciseId = ExerciseSeedData.ID_SEATED_AB_CRUNCH,
                exerciseName = "Seated Ab Crunch Machine",
                setNumber = setNum,
                targetReps = 12,
                actualReps = 12,
                weight = 50.0,
                unit = WeightUnit.KG,
                completedAtEpochMs = 1730003400000L + setNum * 60_000L
            )
        }
        val actual = ExerciseAnatomyCatalog.computeActualMusclesWorked(
            sessions = listOf(upperBSession),
            setLogs = abSets
        )
        // Must include Seated Ab Crunch (Core Primary + Obliques Secondary) AND preserve ALL Upper B + Treadmill muscles!
        assertTrue(MuscleRegion.CORE in actual.primaryMuscles)
        assertTrue(MuscleRegion.OBLIQUES in actual.secondaryMuscles)
        assertTrue(MuscleRegion.CHEST in actual.primaryMuscles)
        assertTrue(MuscleRegion.LATS in actual.primaryMuscles)
        assertTrue(MuscleRegion.BICEPS in actual.primaryMuscles)
        assertTrue(MuscleRegion.FRONT_DELTS in actual.secondaryMuscles)
        assertTrue(MuscleRegion.QUADS in actual.cardioMuscles)
    }
}
