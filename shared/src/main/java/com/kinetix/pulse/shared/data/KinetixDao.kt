package com.kinetix.pulse.shared.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import com.kinetix.pulse.shared.logic.SmartWeightProgression
import com.kinetix.pulse.shared.model.WeightUnit
import com.kinetix.pulse.shared.model.WorkoutMode
import kotlinx.coroutines.flow.Flow

@Dao
interface KinetixDao {

    @Query("SELECT COUNT(*) FROM exercises")
    suspend fun getExerciseCount(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertExercises(exercises: List<ExerciseEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertExercise(exercise: ExerciseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProgressions(progressions: List<WeightProgressionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProgression(progression: WeightProgressionEntity)

    @Query("SELECT * FROM exercises WHERE mode = :mode ORDER BY sortOrder ASC")
    fun observeExercisesForMode(mode: WorkoutMode): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM exercises ORDER BY mode ASC, sortOrder ASC")
    fun observeAllExercises(): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM exercises WHERE id = :exerciseId LIMIT 1")
    suspend fun getExerciseById(exerciseId: String): ExerciseEntity?

    @Query("UPDATE exercises SET name = :name, sortOrder = :sortOrder WHERE id = :exerciseId")
    suspend fun updateExerciseMetadata(exerciseId: String, name: String, sortOrder: Int)

    @Query("UPDATE exercises SET currentWeight = :weight, unit = :unit, defaultSets = :sets, defaultReps = :reps, defaultRestSeconds = :restSeconds WHERE id = :exerciseId")
    suspend fun updateExerciseDefaults(
        exerciseId: String,
        weight: Double,
        unit: WeightUnit,
        sets: Int,
        reps: Int,
        restSeconds: Int
    )

    @Query("UPDATE exercises SET defaultRestSeconds = :restSeconds WHERE id = :exerciseId")
    suspend fun updateExerciseRestSeconds(exerciseId: String, restSeconds: Int)

    @Query("UPDATE exercises SET currentWeight = :weight WHERE id = :exerciseId")
    suspend fun updateExerciseCurrentWeight(exerciseId: String, weight: Double)

    @Query("SELECT * FROM weight_progressions WHERE exerciseId = :exerciseId ORDER BY recordedAtEpochMs ASC")
    fun observeProgressionForExercise(exerciseId: String): Flow<List<WeightProgressionEntity>>

    @Query("SELECT * FROM weight_progressions WHERE exerciseId = :exerciseId ORDER BY recordedAtEpochMs DESC LIMIT 1")
    suspend fun getLatestProgression(exerciseId: String): WeightProgressionEntity?

    @Query("SELECT * FROM weight_progressions ORDER BY recordedAtEpochMs ASC")
    fun observeAllProgressions(): Flow<List<WeightProgressionEntity>>

    @Query("DELETE FROM weight_progressions WHERE exerciseId = :exerciseId AND recordedAtEpochMs >= :sinceEpochMs")
    suspend fun deleteProgressionsSince(exerciseId: String, sinceEpochMs: Long)

    // Use @Upsert / @Update (NEVER REPLACE) so updating a session does NOT trigger ON DELETE CASCADE on workout_set_logs!
    @Upsert
    suspend fun upsertSession(session: WorkoutSessionEntity)

    @Update
    suspend fun updateSession(session: WorkoutSessionEntity)

    @Query("DELETE FROM workout_sessions WHERE sessionId = :sessionId")
    suspend fun deleteSessionById(sessionId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDeletedExternalId(entity: DeletedExternalWorkoutEntity)

    @Query("SELECT externalId FROM deleted_external_ids")
    suspend fun getAllDeletedExternalIds(): List<String>

    @Transaction
    suspend fun deleteWorkoutSessionCompletely(sessionId: String) {
        val existing = getSessionById(sessionId) ?: return
        existing.externalHealthConnectId?.let { extId ->
            insertDeletedExternalId(DeletedExternalWorkoutEntity(externalId = extId))
        }
        // ForeignKey CASCADE automatically deletes all workout_set_logs linked to this sessionId
        deleteSessionById(sessionId)
    }

    @Query("SELECT * FROM workout_sessions WHERE externalHealthConnectId = :externalId LIMIT 1")
    suspend fun getSessionByExternalHealthConnectId(externalId: String): WorkoutSessionEntity?

    @Query("SELECT * FROM workout_sessions ORDER BY finishedAtEpochMs DESC")
    suspend fun getAllSessionsSnapshot(): List<WorkoutSessionEntity>

    @Query("SELECT * FROM workout_sessions WHERE finishedAtEpochMs >= :sinceEpochMs ORDER BY finishedAtEpochMs DESC")
    suspend fun getSessionsSinceSnapshot(sinceEpochMs: Long): List<WorkoutSessionEntity>

    @Query("SELECT * FROM workout_sessions WHERE finishedAtEpochMs >= :startMs AND finishedAtEpochMs < :endMs ORDER BY finishedAtEpochMs DESC")
    suspend fun getSessionsInRange(startMs: Long, endMs: Long): List<WorkoutSessionEntity>

    @Query("SELECT * FROM workout_set_logs WHERE completedAtEpochMs >= :sinceEpochMs")
    suspend fun getSetLogsSinceSnapshot(sinceEpochMs: Long): List<WorkoutSetLogEntity>

    @Query("SELECT * FROM workout_set_logs WHERE exerciseId = :exerciseId AND completedAtEpochMs >= :startMs AND completedAtEpochMs < :endMs")
    suspend fun getExerciseSetLogsInRange(exerciseId: String, startMs: Long, endMs: Long): List<WorkoutSetLogEntity>

    @Query("SELECT * FROM exercises")
    suspend fun getAllExercisesSnapshot(): List<ExerciseEntity>

    @Query("UPDATE workout_sessions SET mode = :newMode WHERE sessionId = :sessionId")
    suspend fun updateSessionMode(sessionId: String, newMode: WorkoutMode)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSetLogs(logs: List<WorkoutSetLogEntity>)

    @Query("DELETE FROM workout_set_logs WHERE sessionId = :sessionId")
    suspend fun deleteSetLogsForSession(sessionId: String)

    @Query("SELECT COUNT(*) FROM workout_set_logs WHERE sessionId = :sessionId")
    suspend fun getSetLogCountForSession(sessionId: String): Int

    @Query("SELECT * FROM workout_sessions ORDER BY finishedAtEpochMs DESC LIMIT :limit")
    fun observeRecentSessions(limit: Int = 20): Flow<List<WorkoutSessionEntity>>

    @Query("SELECT * FROM workout_sessions ORDER BY finishedAtEpochMs DESC")
    fun observeAllSessions(): Flow<List<WorkoutSessionEntity>>

    @Query("SELECT * FROM workout_sessions WHERE finishedAtEpochMs >= :sinceEpochMs ORDER BY finishedAtEpochMs DESC")
    fun observeSessionsSince(sinceEpochMs: Long): Flow<List<WorkoutSessionEntity>>

    @Query("SELECT * FROM workout_set_logs ORDER BY completedAtEpochMs DESC")
    fun observeAllSetLogs(): Flow<List<WorkoutSetLogEntity>>

    @Query("SELECT * FROM workout_set_logs WHERE completedAtEpochMs >= :sinceEpochMs ORDER BY completedAtEpochMs ASC")
    fun observeSetLogsSince(sinceEpochMs: Long): Flow<List<WorkoutSetLogEntity>>

    @Query("SELECT * FROM workout_set_logs WHERE sessionId = :sessionId ORDER BY id ASC")
    suspend fun getSetLogsForSession(sessionId: String): List<WorkoutSetLogEntity>

    @Query("SELECT * FROM workout_set_logs WHERE id = :setLogId LIMIT 1")
    suspend fun getSetLogById(setLogId: Long): WorkoutSetLogEntity?

    @Update
    suspend fun updateSetLog(log: WorkoutSetLogEntity)

    @Query("DELETE FROM workout_set_logs WHERE id = :setLogId")
    suspend fun deleteSetLogById(setLogId: Long)

    @Query("SELECT * FROM workout_set_logs WHERE exerciseId = :exerciseId AND completedAtEpochMs >= :sinceEpochMs ORDER BY setNumber ASC, completedAtEpochMs ASC")
    suspend fun getExerciseSetLogsSince(exerciseId: String, sinceEpochMs: Long): List<WorkoutSetLogEntity>

    @Transaction
    suspend fun updateSetLogValues(setLogId: Long, actualReps: Int, weight: Double) {
        val existing = getSetLogById(setLogId) ?: return
        val updated = existing.copy(
            actualReps = actualReps.coerceIn(1, 100),
            weight = weight.coerceAtLeast(0.0)
        )
        updateSetLog(updated)
        val exercise = getExerciseById(existing.exerciseId) ?: return
        val sessionLogs = getSetLogsForSession(existing.sessionId)
            .filter { it.exerciseId == existing.exerciseId }
        val decision = SmartWeightProgression.resolveNextDefaultWeightFromLogs(sessionLogs, exercise.unit)
        if (decision != null && decision.nextDefaultWeight > 0.0) {
            updateExerciseCurrentWeight(existing.exerciseId, decision.nextDefaultWeight)
        }
    }

    @Transaction
    suspend fun deleteSetLogAndCleanup(setLogId: Long, kcalPerSet: Double) {
        val existing = getSetLogById(setLogId) ?: return
        deleteSetLogById(setLogId)
        val session = getSessionById(existing.sessionId) ?: return
        val remaining = getSetLogCountForSession(existing.sessionId)
        if (remaining == 0 &&
            session.sessionId.startsWith("daily_") &&
            !session.treadmillIncluded &&
            !session.battleRopesIncluded &&
            session.swimMeters == 0
        ) {
            deleteSessionById(existing.sessionId)
        } else if (session.sessionId.startsWith("daily_")) {
            updateSession(
                session.copy(
                    durationSeconds = (remaining * 90L).coerceAtLeast(60L),
                    totalCaloriesBurned = (session.totalCaloriesBurned - kcalPerSet).coerceAtLeast(0.0)
                )
            )
        }
    }

    @Transaction
    suspend fun updateSessionDetails(
        sessionId: String,
        mode: WorkoutMode,
        splitTag: String,
        durationSeconds: Long,
        totalCaloriesBurned: Double,
        treadmillIncluded: Boolean,
        battleRopesIncluded: Boolean,
        battleRopesRounds: Int,
        swimMeters: Int,
        swimLaps: Int,
        swimStrokes: Int
    ) {
        val existing = getSessionById(sessionId) ?: return
        val safeDur = durationSeconds.coerceAtLeast(60L)
        updateSession(
            existing.copy(
                mode = mode,
                splitTag = splitTag,
                durationSeconds = safeDur,
                startedAtEpochMs = (existing.finishedAtEpochMs - safeDur * 1000L).coerceAtLeast(0L),
                totalCaloriesBurned = totalCaloriesBurned.coerceAtLeast(0.0),
                treadmillIncluded = treadmillIncluded,
                battleRopesIncluded = battleRopesIncluded,
                battleRopesRounds = battleRopesRounds.coerceAtLeast(0),
                swimMeters = swimMeters.coerceAtLeast(0),
                swimLaps = swimLaps.coerceAtLeast(0),
                swimStrokes = swimStrokes.coerceAtLeast(0)
            )
        )
    }

    @Query("SELECT COUNT(*) FROM workout_set_logs WHERE exerciseId = :exerciseId AND completedAtEpochMs >= :sinceEpochMs")
    suspend fun getCompletedSetCountSince(exerciseId: String, sinceEpochMs: Long): Int

    @Query("DELETE FROM workout_set_logs WHERE exerciseId = :exerciseId AND completedAtEpochMs >= :sinceEpochMs")
    suspend fun deleteExerciseSetLogsSince(exerciseId: String, sinceEpochMs: Long)

    @Query("SELECT * FROM workout_sessions WHERE sessionId = :sessionId LIMIT 1")
    suspend fun getSessionById(sessionId: String): WorkoutSessionEntity?

    @Query("UPDATE workout_sessions SET syncedToHealthConnect = 1 WHERE sessionId = :sessionId")
    suspend fun markSessionSyncedToHealthConnect(sessionId: String)

    @Query("DELETE FROM exercises WHERE id = :exerciseId")
    suspend fun deleteExerciseById(exerciseId: String)

    /**
     * Idempotently seeds all exercises on fresh install AND non-destructively migrates catalog updates
     * (including retiring legacy Incline Dumbbell Press -> Pec Deck Fly) without touching workout history!
     */
    @Transaction
    suspend fun seedInitialDataIfNeeded(nowEpochMs: Long = System.currentTimeMillis()) {
        // Retire legacy Incline Dumbbell Press replaced by Pec Deck Fly in Upper B
        deleteExerciseById(ExerciseSeedData.LEGACY_ID_INCLINE_DB_PRESS)

        ExerciseSeedData.specs.forEach { spec ->
            val existing = getExerciseById(spec.id)
            if (existing == null) {
                insertExercise(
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
                )
                insertProgressions(ExerciseSeedData.buildSeedProgressionsForSpec(spec, nowEpochMs))
            } else {
                if (existing.name != spec.name || existing.sortOrder != spec.sortOrder) {
                    updateExerciseMetadata(spec.id, spec.name, spec.sortOrder)
                }
                // Non-destructively align Leg Press default rest (150s -> 120s compound standard) if still at old seed default
                if (spec.id == "lower_leg_press" && existing.defaultRestSeconds == 150) {
                    updateExerciseRestSeconds(spec.id, spec.defaultRestSeconds)
                }
            }
        }
    }

    /**
     * Idempotently persists a completed workout session & its sets (safe against dual DataClient + MessageClient delivery).
     * Applies [SmartWeightProgression]: inspects sets in order (`Set 1` -> `Set N`) and saves the highest
     * completed working weight in the session as the new default weight for the next workout.
     */
    @Transaction
    suspend fun persistCompletedWorkout(
        session: WorkoutSessionEntity,
        setLogs: List<WorkoutSetLogEntity>
    ) {
        val existing = getSessionById(session.sessionId)
        val mergedSession = if (existing != null) {
            session.copy(syncedToHealthConnect = existing.syncedToHealthConnect || session.syncedToHealthConnect)
        } else {
            session
        }
        upsertSession(mergedSession)

        if (setLogs.isNotEmpty()) {
            deleteSetLogsForSession(session.sessionId)
            insertSetLogs(setLogs)
            val groupedByExercise = setLogs.groupBy { it.exerciseId }
            groupedByExercise.forEach { (exerciseId, logs) ->
                val exercise = getExerciseById(exerciseId)
                val preferredUnit = exercise?.unit ?: logs.last().unit
                val decision = SmartWeightProgression.resolveNextDefaultWeightFromLogs(logs, preferredUnit)
                    ?: return@forEach
                recordWeightAndProgression(
                    exerciseId = exerciseId,
                    weight = decision.nextDefaultWeight,
                    unit = decision.unit,
                    setsPerformed = logs.size,
                    repsPerformed = logs.map { it.actualReps }.average().toInt().coerceAtLeast(1),
                    timestampMs = session.finishedAtEpochMs,
                    progressedMidSession = decision.progressedMidSession
                )
            }
        }
    }

    @Transaction
    suspend fun logQuickExerciseSetsForToday(
        dailySessionId: String,
        mode: WorkoutMode,
        splitTag: String,
        exerciseId: String,
        exerciseName: String,
        setsToAdd: Int,
        repsPerSet: Int,
        weight: Double,
        unit: WeightUnit,
        estimatedKcalAdded: Double,
        startOfDayMs: Long,
        nowMs: Long
    ) {
        if (setsToAdd <= 0) return
        val existingCount = getCompletedSetCountSince(exerciseId, startOfDayMs)
        val existingSession = getSessionById(dailySessionId)
        if (existingSession == null) {
            upsertSession(
                WorkoutSessionEntity(
                    sessionId = dailySessionId,
                    mode = mode,
                    splitTag = splitTag,
                    startedAtEpochMs = nowMs - (setsToAdd * 90_000L),
                    finishedAtEpochMs = nowMs,
                    durationSeconds = setsToAdd * 90L,
                    totalCaloriesBurned = estimatedKcalAdded,
                    source = SessionSource.YSK_APP
                )
            )
        } else {
            updateSession(
                existingSession.copy(
                    splitTag = splitTag.ifBlank { existingSession.splitTag },
                    finishedAtEpochMs = nowMs,
                    durationSeconds = existingSession.durationSeconds + (setsToAdd * 90L),
                    totalCaloriesBurned = existingSession.totalCaloriesBurned + estimatedKcalAdded
                )
            )
        }

        val newLogs = (1..setsToAdd).map { offset ->
            WorkoutSetLogEntity(
                sessionId = dailySessionId,
                exerciseId = exerciseId,
                exerciseName = exerciseName,
                setNumber = existingCount + offset,
                targetReps = repsPerSet,
                actualReps = repsPerSet,
                weight = weight,
                unit = unit,
                autoDetected = false,
                completedAtEpochMs = nowMs + offset
            )
        }
        insertSetLogs(newLogs)

        val todaysLogs = getExerciseSetLogsSince(exerciseId, startOfDayMs)
        val decision = SmartWeightProgression.resolveNextDefaultWeightFromLogs(todaysLogs, unit)
        val resolvedWeight = decision?.nextDefaultWeight ?: weight
        val progressedMidSession = decision?.progressedMidSession == true

        recordWeightAndProgression(
            exerciseId = exerciseId,
            weight = resolvedWeight,
            unit = unit,
            setsPerformed = existingCount + setsToAdd,
            repsPerformed = repsPerSet,
            timestampMs = nowMs,
            progressedMidSession = progressedMidSession
        )
    }

    @Transaction
    suspend fun logBattleRopesForToday(
        dailySessionId: String,
        rounds: Int,
        durationSeconds: Long,
        estimatedKcal: Double,
        nowMs: Long
    ) {
        val existing = getSessionById(dailySessionId)
        if (existing == null) {
            upsertSession(
                WorkoutSessionEntity(
                    sessionId = dailySessionId,
                    mode = WorkoutMode.ONLY_CARDIO,
                    startedAtEpochMs = nowMs - (durationSeconds * 1000L),
                    finishedAtEpochMs = nowMs,
                    durationSeconds = durationSeconds,
                    battleRopesIncluded = true,
                    battleRopesRounds = rounds,
                    totalCaloriesBurned = estimatedKcal,
                    source = SessionSource.YSK_APP
                )
            )
        } else if (!existing.battleRopesIncluded) {
            updateSession(
                existing.copy(
                    finishedAtEpochMs = nowMs,
                    durationSeconds = existing.durationSeconds + durationSeconds,
                    battleRopesIncluded = true,
                    battleRopesRounds = rounds,
                    totalCaloriesBurned = existing.totalCaloriesBurned + estimatedKcal
                )
            )
        }
    }

    @Transaction
    suspend fun resetExerciseSetsForToday(
        dailySessionId: String,
        exerciseId: String,
        kcalPerSet: Double,
        startOfDayMs: Long
    ) {
        val removedCount = getCompletedSetCountSince(exerciseId, startOfDayMs)
        deleteExerciseSetLogsSince(exerciseId, startOfDayMs)
        deleteProgressionsSince(exerciseId, startOfDayMs)

        val existingSession = getSessionById(dailySessionId) ?: return
        val remainingSets = getSetLogCountForSession(dailySessionId)
        if (remainingSets == 0 && !existingSession.treadmillIncluded && !existingSession.battleRopesIncluded && existingSession.swimMeters == 0) {
            deleteSessionById(dailySessionId)
        } else if (removedCount > 0) {
            updateSession(
                existingSession.copy(
                    durationSeconds = (remainingSets * 90L).coerceAtLeast(60L),
                    totalCaloriesBurned = (remainingSets * kcalPerSet).coerceAtLeast(0.0)
                )
            )
        }
    }

    /**
     * Idempotently attaches [sets] x [reps] of [exerciseId] to an existing workout session on a
     * given day ([startOfDayMs]..[endOfDayMs]), preferring a real completed session matching
     * [preferredMode] / [preferredSplitTag]. Safe against duplicate runs.
     */
    @Transaction
    suspend fun attachExerciseSetsToDaySession(
        startOfDayMs: Long,
        endOfDayMs: Long,
        preferredMode: WorkoutMode,
        preferredSplitTag: String,
        exerciseId: String,
        exerciseName: String,
        sets: Int,
        reps: Int,
        weight: Double,
        unit: WeightUnit,
        fallbackSessionId: String,
        fallbackTimestampMs: Long
    ): Boolean {
        val existingLogs = getExerciseSetLogsInRange(exerciseId, startOfDayMs, endOfDayMs)
        if (existingLogs.isNotEmpty()) return false

        val daySessions = getSessionsInRange(startOfDayMs, endOfDayMs)
        val nonDaily = daySessions.filter { !it.sessionId.startsWith("daily_") }
        val chosen = nonDaily.firstOrNull {
            it.mode == preferredMode && (preferredSplitTag.isEmpty() || it.splitTag == preferredSplitTag)
        } ?: nonDaily.firstOrNull { it.mode == preferredMode }
            ?: nonDaily.firstOrNull()
            ?: daySessions.firstOrNull { it.mode == preferredMode }

        val targetSession = if (chosen != null) {
            if (chosen.mode == WorkoutMode.UPPER_BODY &&
                chosen.splitTag.isBlank() &&
                preferredSplitTag.isNotEmpty()
            ) {
                val tagged = chosen.copy(splitTag = preferredSplitTag)
                updateSession(tagged)
                tagged
            } else {
                chosen
            }
        } else {
            val created = WorkoutSessionEntity(
                sessionId = fallbackSessionId,
                mode = preferredMode,
                splitTag = preferredSplitTag,
                startedAtEpochMs = fallbackTimestampMs - (sets * 90_000L),
                finishedAtEpochMs = fallbackTimestampMs,
                durationSeconds = (sets * 90L),
                totalCaloriesBurned = sets * 8.5,
                source = SessionSource.YSK_APP
            )
            upsertSession(created)
            created
        }

        val endTs = targetSession.finishedAtEpochMs.coerceIn(startOfDayMs + 300_000L, endOfDayMs - 1_000L)
        val logs = (1..sets).map { setNum ->
            val offsetMs = ((sets - setNum) * 90_000L)
            WorkoutSetLogEntity(
                sessionId = targetSession.sessionId,
                exerciseId = exerciseId,
                exerciseName = exerciseName,
                setNumber = setNum,
                targetReps = reps,
                actualReps = reps,
                weight = weight,
                unit = unit,
                autoDetected = false,
                completedAtEpochMs = (endTs - offsetMs).coerceAtLeast(startOfDayMs + 1_000L)
            )
        }
        insertSetLogs(logs)
        recordWeightAndProgression(
            exerciseId = exerciseId,
            weight = weight,
            unit = unit,
            setsPerformed = sets,
            repsPerformed = reps,
            timestampMs = endTs,
            progressedMidSession = false
        )
        return true
    }

    private suspend fun recordWeightAndProgression(
        exerciseId: String,
        weight: Double,
        unit: WeightUnit,
        setsPerformed: Int,
        repsPerformed: Int,
        timestampMs: Long,
        progressedMidSession: Boolean = false
    ) {
        if (getExerciseById(exerciseId) == null) return
        updateExerciseCurrentWeight(exerciseId, weight)
        val latestEntry = getLatestProgression(exerciseId)
        val shouldRecordNewPoint = latestEntry == null ||
            latestEntry.weight != weight ||
            (timestampMs - latestEntry.recordedAtEpochMs) > 12 * 3600 * 1000L
        if (shouldRecordNewPoint) {
            val note = when {
                latestEntry == null -> "Session Logged"
                progressedMidSession && weight > latestEntry.weight -> "Progressed Late Sets · New PR"
                weight > latestEntry.weight -> "New Personal Record"
                else -> "Session Confirmed"
            }
            insertProgression(
                WeightProgressionEntity(
                    exerciseId = exerciseId,
                    weight = weight,
                    unit = unit,
                    recordedAtEpochMs = timestampMs,
                    setsPerformed = setsPerformed,
                    repsPerformed = repsPerformed,
                    note = note
                )
            )
        }
    }
}
