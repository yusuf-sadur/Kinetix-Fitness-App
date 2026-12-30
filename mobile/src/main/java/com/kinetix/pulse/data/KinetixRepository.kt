package com.kinetix.pulse.data

import com.kinetix.pulse.health.ExternalOverlapWindow
import com.kinetix.pulse.health.HealthConnectManager
import com.kinetix.pulse.shared.data.ExerciseEntity
import com.kinetix.pulse.shared.data.KinetixDao
import com.kinetix.pulse.shared.data.SessionSource
import com.kinetix.pulse.shared.data.WeightProgressionEntity
import com.kinetix.pulse.shared.data.WorkoutSessionEntity
import com.kinetix.pulse.shared.data.WorkoutSetLogEntity
import com.kinetix.pulse.shared.logic.CalorieAndTimerEngine
import com.kinetix.pulse.shared.model.BattleRopesConfig
import com.kinetix.pulse.shared.model.PlannedExercise
import com.kinetix.pulse.shared.model.UserProfile
import com.kinetix.pulse.shared.model.WorkoutMode
import com.kinetix.pulse.shared.model.WorkoutSummaryPayload
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class HealthSyncReport(
    val importedCount: Int = 0,
    val mergedOrSkippedDuplicates: Int = 0,
    val totalExternalFound: Int = 0,
    val externalOverlapWindows: List<ExternalOverlapWindow> = emptyList(),
    val interruptedByBackground: Boolean = false
)

class KinetixRepository(
    private val dao: KinetixDao
) {
    suspend fun ensureSeeded() {
        dao.seedInitialDataIfNeeded()
    }

    /**
     * One-time backfill requested by user: logs 3 sets x 12 reps of Seated Ab Crunch Machine (50 kg)
     * onto Thursday Dec 10 (Lower Body) and Friday Dec 11 (Upper B) without duplicating existing logs.
     */
    suspend fun backfillSeatedAbCrunchDec10And11() {
        val zone = ZoneId.systemDefault()
        val exercise = dao.getExerciseById(com.kinetix.pulse.shared.data.ExerciseSeedData.ID_SEATED_AB_CRUNCH)
        val weight = exercise?.currentWeight ?: 50.0
        val unit = exercise?.unit ?: com.kinetix.pulse.shared.model.WeightUnit.KG

        val thuDate = LocalDate.of(2026, 12, 10)
        val thuStart = thuDate.atStartOfDay(zone).toInstant().toEpochMilli()
        val thuEnd = thuDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        dao.attachExerciseSetsToDaySession(
            startOfDayMs = thuStart,
            endOfDayMs = thuEnd,
            preferredMode = WorkoutMode.LOWER_BODY,
            preferredSplitTag = "",
            exerciseId = com.kinetix.pulse.shared.data.ExerciseSeedData.ID_SEATED_AB_CRUNCH,
            exerciseName = "Seated Ab Crunch Machine",
            sets = 3,
            reps = 12,
            weight = weight,
            unit = unit,
            fallbackSessionId = "daily_2026-12-10_LOWER_BODY",
            fallbackTimestampMs = thuDate.atTime(18, 0).atZone(zone).toInstant().toEpochMilli()
        )

        val friDate = LocalDate.of(2026, 12, 11)
        val friStart = friDate.atStartOfDay(zone).toInstant().toEpochMilli()
        val friEnd = friDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        dao.attachExerciseSetsToDaySession(
            startOfDayMs = friStart,
            endOfDayMs = friEnd,
            preferredMode = WorkoutMode.UPPER_BODY,
            preferredSplitTag = com.kinetix.pulse.shared.model.UpperBodySplit.UPPER_B.name,
            exerciseId = com.kinetix.pulse.shared.data.ExerciseSeedData.ID_SEATED_AB_CRUNCH,
            exerciseName = "Seated Ab Crunch Machine",
            sets = 3,
            reps = 12,
            weight = weight,
            unit = unit,
            fallbackSessionId = "daily_2026-12-11_UPPER_BODY",
            fallbackTimestampMs = friDate.atTime(14, 30).atZone(zone).toInstant().toEpochMilli()
        )
    }

    fun observeExercises(mode: WorkoutMode): Flow<List<ExerciseEntity>> =
        dao.observeExercisesForMode(mode)

    fun observeAllExercises(): Flow<List<ExerciseEntity>> =
        dao.observeAllExercises()

    fun observeProgression(exerciseId: String): Flow<List<WeightProgressionEntity>> =
        dao.observeProgressionForExercise(exerciseId)

    fun observeAllProgressions(): Flow<List<WeightProgressionEntity>> =
        dao.observeAllProgressions()

    fun observeRecentSessions(limit: Int = 20): Flow<List<WorkoutSessionEntity>> =
        dao.observeRecentSessions(limit)

    fun observeAllSessions(): Flow<List<WorkoutSessionEntity>> =
        dao.observeAllSessions()

    fun observeAllSetLogs(): Flow<List<WorkoutSetLogEntity>> =
        dao.observeAllSetLogs()

    fun observeSetLogsSince(sinceEpochMs: Long): Flow<List<WorkoutSetLogEntity>> =
        dao.observeSetLogsSince(sinceEpochMs)

    suspend fun saveExercisePreWorkoutEdits(
        exerciseId: String,
        weight: Double,
        unit: com.kinetix.pulse.shared.model.WeightUnit,
        sets: Int,
        reps: Int,
        restSeconds: Int
    ) {
        dao.updateExerciseDefaults(
            exerciseId = exerciseId,
            weight = weight,
            unit = unit,
            sets = sets,
            reps = reps,
            restSeconds = restSeconds
        )
    }

    suspend fun updateExerciseRestSeconds(exerciseId: String, restSeconds: Int) {
        dao.updateExerciseRestSeconds(exerciseId, restSeconds)
    }

    suspend fun deleteWorkoutSession(
        sessionId: String,
        healthConnectManager: HealthConnectManager
    ) {
        val existing = dao.getSessionById(sessionId)
        if (existing != null && existing.source == SessionSource.YSK_APP && existing.syncedToHealthConnect) {
            healthConnectManager.deleteWorkoutBySessionId(sessionId)
        }
        dao.deleteWorkoutSessionCompletely(sessionId)
    }

    suspend fun logQuickSetsForToday(
        exercise: PlannedExercise,
        setsToAdd: Int,
        splitTag: String = "",
        profile: UserProfile = UserProfile()
    ): String {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val startOfDayMs = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val dailySessionId = "daily_${today}_${exercise.mode.name}"
        val kcalAdded = CalorieAndTimerEngine.estimateStrengthSessionCalories(
            totalSets = setsToAdd,
            profile = profile
        )
        dao.updateExerciseDefaults(
            exerciseId = exercise.exerciseId,
            weight = exercise.weight,
            unit = exercise.unit,
            sets = exercise.targetSets,
            reps = exercise.targetReps,
            restSeconds = exercise.restSeconds
        )
        dao.logQuickExerciseSetsForToday(
            dailySessionId = dailySessionId,
            mode = exercise.mode,
            splitTag = splitTag,
            exerciseId = exercise.exerciseId,
            exerciseName = exercise.name,
            setsToAdd = setsToAdd,
            repsPerSet = exercise.targetReps,
            weight = exercise.weight,
            unit = exercise.unit,
            estimatedKcalAdded = kcalAdded,
            startOfDayMs = startOfDayMs,
            nowMs = System.currentTimeMillis()
        )
        return dailySessionId
    }

    suspend fun logBattleRopesCompletedToday(
        config: BattleRopesConfig,
        profile: UserProfile = UserProfile()
    ): String {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val dailySessionId = "daily_${today}_${WorkoutMode.ONLY_CARDIO.name}"
        val kcal = CalorieAndTimerEngine.estimateBattleRopesCalories(config, profile)
        dao.logBattleRopesForToday(
            dailySessionId = dailySessionId,
            rounds = config.rounds,
            durationSeconds = config.totalSeconds.toLong().coerceAtLeast(60L),
            estimatedKcal = kcal,
            nowMs = System.currentTimeMillis()
        )
        return dailySessionId
    }

    suspend fun resetExerciseCompletedToday(
        exerciseId: String,
        mode: WorkoutMode,
        profile: UserProfile = UserProfile()
    ): String {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val startOfDayMs = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val dailySessionId = "daily_${today}_${mode.name}"
        val kcalPerSet = CalorieAndTimerEngine.estimateStrengthSessionCalories(
            totalSets = 1,
            profile = profile
        )
        dao.resetExerciseSetsForToday(
            dailySessionId = dailySessionId,
            exerciseId = exerciseId,
            kcalPerSet = kcalPerSet,
            startOfDayMs = startOfDayMs
        )
        return dailySessionId
    }

    suspend fun reclassifySessionMode(sessionId: String, newMode: WorkoutMode) {
        dao.updateSessionMode(sessionId, newMode)
    }

    suspend fun updateSetLog(setLogId: Long, actualReps: Int, weight: Double): String? {
        val sessionId = dao.getSetLogById(setLogId)?.sessionId
        dao.updateSetLogValues(setLogId, actualReps, weight)
        return sessionId
    }

    suspend fun deleteSetLog(setLogId: Long, profile: UserProfile = UserProfile()): String? {
        val sessionId = dao.getSetLogById(setLogId)?.sessionId
        val kcalPerSet = CalorieAndTimerEngine.estimateStrengthSessionCalories(
            totalSets = 1,
            profile = profile
        )
        dao.deleteSetLogAndCleanup(setLogId, kcalPerSet)
        return sessionId
    }

    /**
     * Auto-logs or updates a saved YSK Fitness session (including EVERY logged exercise's native
     * Health Connect ExerciseSegment, reps, weights, and swim laps) to Google Health Connect.
     */
    suspend fun syncSessionToHealthConnect(
        sessionId: String,
        healthConnectManager: HealthConnectManager,
        preloadedExternalWindows: List<ExternalOverlapWindow>? = null
    ): Boolean {
        val session = dao.getSessionById(sessionId) ?: run {
            // Session was deleted after its last set was undone -> clean up Health Connect record too
            healthConnectManager.deleteWorkoutBySessionId(sessionId)
            return false
        }
        val logs = dao.getSetLogsForSession(sessionId)
        // Skip pushing external Fitbit records unless they have YSK-logged exercises to publish
        if (session.source != SessionSource.YSK_APP && logs.isEmpty()) return false
        val summary = WorkoutSummaryPayload(
            sessionId = session.sessionId,
            mode = session.mode,
            splitTag = session.splitTag,
            startedAtEpochMs = session.startedAtEpochMs,
            finishedAtEpochMs = session.finishedAtEpochMs.coerceAtLeast(session.startedAtEpochMs + 60_000L),
            durationSeconds = session.durationSeconds.coerceAtLeast(60L),
            completedSets = logs.map { log ->
                com.kinetix.pulse.shared.model.CompletedSetPayload(
                    exerciseId = log.exerciseId,
                    exerciseName = log.exerciseName,
                    setNumber = log.setNumber,
                    targetReps = log.targetReps,
                    actualReps = log.actualReps,
                    weight = log.weight,
                    unit = log.unit,
                    completedAtEpochMs = log.completedAtEpochMs,
                    autoDetected = log.autoDetected
                )
            },
            treadmillCompleted = session.treadmillIncluded,
            treadmillInclinePercent = session.treadmillInclinePercent,
            treadmillSpeedKmh = session.treadmillSpeedKmh,
            battleRopesCompleted = session.battleRopesIncluded,
            battleRopesRounds = session.battleRopesRounds,
            swimLaps = session.swimLaps,
            swimMeters = session.swimMeters,
            swimStrokes = session.swimStrokes,
            poolLengthMeters = 25,
            totalSteps = session.totalSteps,
            avgHeartRateBpm = session.avgHeartRateBpm,
            maxHeartRateBpm = session.maxHeartRateBpm,
            totalCaloriesBurned = session.totalCaloriesBurned
        )
        val ok = healthConnectManager.writeWorkoutSummary(
            summary = summary,
            preloadedExternalWindows = preloadedExternalWindows
        )
        if (ok && session.source == SessionSource.YSK_APP) {
            dao.markSessionSyncedToHealthConnect(session.sessionId)
        }
        return ok
    }

    /**
     * Pushes unsynced YSK sessions (and, on one-time backfill, recent sessions with logged sets)
     * up to Google Health Connect using preloaded overlap windows (zero redundant readRecords IPCs!).
     */
    suspend fun pushRecentExerciseLogsToHealthConnect(
        healthConnectManager: HealthConnectManager,
        daysBack: Long = 30L,
        forceRepushDetailed: Boolean = false,
        preloadedExternalWindows: List<ExternalOverlapWindow>? = null
    ): Int {
        if (!healthConnectManager.hasAllPermissions()) return 0
        val cutoff = System.currentTimeMillis() - (daysBack * 24L * 3600L * 1000L)
        val recentSessions = dao.getSessionsSinceSnapshot(cutoff)
        var pushed = 0
        recentSessions.forEach { session ->
            val shouldPush = if (session.source == SessionSource.YSK_APP && !session.syncedToHealthConnect) {
                true
            } else if (forceRepushDetailed) {
                dao.getSetLogCountForSession(session.sessionId) > 0
            } else {
                false
            }
            if (shouldPush && syncSessionToHealthConnect(session.sessionId, healthConnectManager, preloadedExternalWindows)) {
                pushed++
            }
        }
        return pushed
    }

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
        dao.updateSessionDetails(
            sessionId = sessionId,
            mode = mode,
            splitTag = splitTag,
            durationSeconds = durationSeconds,
            totalCaloriesBurned = totalCaloriesBurned,
            treadmillIncluded = treadmillIncluded,
            battleRopesIncluded = battleRopesIncluded,
            battleRopesRounds = battleRopesRounds,
            swimMeters = swimMeters,
            swimLaps = swimLaps,
            swimStrokes = swimStrokes
        )
    }

    /**
     * Imports historical workouts from Google Health / Fitbit / Watch native apps with strict
     * 3-layer zero-double-counting deduplication:
     * 1. Records written by YSK Fitness are already excluded at Health Connect query level.
     * 2. Records already imported by `externalHealthConnectId` are skipped/preserved (retaining any user re-tag!).
     * 3. Any external workout that overlaps an existing YSK_APP session within ±20 min OR matches the
     *    same category on the same local date is merged/skipped (enriching missing HR/steps on the YSK
     *    session without ever adding a duplicate workout or doubling calories!).
     */
    suspend fun syncHistoricalFromHealthConnect(
        healthConnectManager: HealthConnectManager
    ): HealthSyncReport {
        val zone = ZoneId.systemDefault()
        val deletedExternalIds = dao.getAllDeletedExternalIds().toSet()
        val allExisting = dao.getAllSessionsSnapshot()

        // Skip redundant Health Connect per-workout aggregate() IPCs for workouts deleted by user,
        // already imported > 7 days ago, or already merged with an existing > 7-day-old YSK session.
        val recentRefreshCutoffMs = System.currentTimeMillis() - (7L * 24L * 3600L * 1000L)
        val skipAggregateExternalIds = buildSet {
            addAll(deletedExternalIds)
            allExisting.forEach { existing ->
                val extId = existing.externalHealthConnectId
                if (existing.source == SessionSource.HEALTH_CONNECT &&
                    extId != null &&
                    existing.finishedAtEpochMs < recentRefreshCutoffMs
                ) {
                    add(extId)
                }
            }
        }
        val oldYskSessions = allExisting.filter {
            it.source == SessionSource.YSK_APP && it.finishedAtEpochMs < recentRefreshCutoffMs
        }

        val scan = healthConnectManager.readExternalHistoricalScan(
            daysBack = 365L,
            skipAggregateExternalIds = skipAggregateExternalIds,
            skipAggregatePredicate = { _, extMode, extIsGenericStrength, extStartMs, extEndMs ->
                if (extEndMs >= recentRefreshCutoffMs) {
                    false
                } else {
                    val extDate = Instant.ofEpochMilli(extEndMs).atZone(zone).toLocalDate()
                    oldYskSessions.any { ysk ->
                        val sameCat = when (extMode) {
                            WorkoutMode.CARDIO_SWIMMING -> ysk.mode == WorkoutMode.CARDIO_SWIMMING
                            WorkoutMode.ONLY_CARDIO -> ysk.mode == WorkoutMode.ONLY_CARDIO || ysk.treadmillIncluded
                            WorkoutMode.UPPER_BODY, WorkoutMode.LOWER_BODY ->
                                ysk.mode == extMode ||
                                    (extIsGenericStrength && (ysk.mode == WorkoutMode.UPPER_BODY || ysk.mode == WorkoutMode.LOWER_BODY))
                        }
                        if (!sameCat) return@any false
                        val yskDate = Instant.ofEpochMilli(ysk.finishedAtEpochMs).atZone(zone).toLocalDate()
                        val overlapMs = minOf(ysk.finishedAtEpochMs, extEndMs) - maxOf(ysk.startedAtEpochMs, extStartMs)
                        overlapMs >= 5L * 60L * 1000L || yskDate == extDate
                    }
                }
            }
        )
        val externalSessions = scan.validSessions

        // Auto-clean any previously mis-imported non-gym sports (e.g. Cricket, Football, generic Sport)
        if (scan.ignoredExternalIds.isNotEmpty()) {
            allExisting.forEach { existing ->
                if (existing.source == SessionSource.HEALTH_CONNECT &&
                    existing.externalHealthConnectId != null &&
                    existing.externalHealthConnectId in scan.ignoredExternalIds
                ) {
                    dao.deleteSessionById(existing.sessionId)
                }
            }
        }

        if (externalSessions.isEmpty()) {
            return HealthSyncReport(
                externalOverlapWindows = scan.overlapWindows,
                interruptedByBackground = scan.interruptedByBackground
            )
        }

        val existingSessions = dao.getAllSessionsSnapshot()
        val yskById = existingSessions
            .filter { it.source == SessionSource.YSK_APP }
            .associateBy { it.sessionId }
            .toMutableMap()
        val externalById = existingSessions
            .filter { it.source == SessionSource.HEALTH_CONNECT }
            .associateBy { it.sessionId }
            .toMutableMap()

        var imported = 0
        var skippedOrMerged = 0

        fun matchesCategory(
            existingMode: WorkoutMode,
            existingTreadmill: Boolean,
            extMode: WorkoutMode,
            extIsGenericStrength: Boolean
        ): Boolean = when (extMode) {
            WorkoutMode.CARDIO_SWIMMING -> existingMode == WorkoutMode.CARDIO_SWIMMING
            WorkoutMode.ONLY_CARDIO -> existingMode == WorkoutMode.ONLY_CARDIO || existingTreadmill
            WorkoutMode.UPPER_BODY, WorkoutMode.LOWER_BODY ->
                existingMode == extMode ||
                    (extIsGenericStrength && (existingMode == WorkoutMode.UPPER_BODY || existingMode == WorkoutMode.LOWER_BODY))
        }

        fun hasTrueOverlap(aStart: Long, aEnd: Long, bStart: Long, bEnd: Long): Boolean {
            val overlapMs = minOf(aEnd, bEnd) - maxOf(aStart, bStart)
            return overlapMs >= 5L * 60L * 1000L
        }

        for (ext in externalSessions) {
            if (ext.externalId in deletedExternalIds) {
                skippedOrMerged++
                continue
            }
            val extDate = Instant.ofEpochMilli(ext.finishedAtEpochMs).atZone(zone).toLocalDate()
            val alreadyImported = dao.getSessionByExternalHealthConnectId(ext.externalId)

            // Check against ALL YSK_APP sessions FIRST (handles both normal AND reverse-order logging!)
            val matchingYsk = yskById.values.firstOrNull { ysk ->
                val sameCat = matchesCategory(ysk.mode, ysk.treadmillIncluded, ext.mappedMode, ext.isGenericStrength)
                if (!sameCat) return@firstOrNull false
                val yskDate = Instant.ofEpochMilli(ysk.finishedAtEpochMs).atZone(zone).toLocalDate()
                hasTrueOverlap(ysk.startedAtEpochMs, ysk.finishedAtEpochMs, ext.startedAtEpochMs, ext.finishedAtEpochMs) ||
                    yskDate == extDate
            }

            if (matchingYsk != null) {
                val merged = matchingYsk.copy(
                    avgHeartRateBpm = if (matchingYsk.avgHeartRateBpm > 0) matchingYsk.avgHeartRateBpm else ext.avgHeartRateBpm,
                    maxHeartRateBpm = maxOf(matchingYsk.maxHeartRateBpm, ext.maxHeartRateBpm),
                    totalSteps = maxOf(matchingYsk.totalSteps, ext.totalSteps),
                    swimMeters = if (matchingYsk.mode == WorkoutMode.CARDIO_SWIMMING) maxOf(matchingYsk.swimMeters, ext.swimMeters) else matchingYsk.swimMeters,
                    swimLaps = if (matchingYsk.mode == WorkoutMode.CARDIO_SWIMMING) maxOf(matchingYsk.swimLaps, ext.swimLaps) else matchingYsk.swimLaps,
                    syncedToHealthConnect = true
                )
                if (merged != matchingYsk) {
                    dao.updateSession(merged)
                    yskById[merged.sessionId] = merged
                }
                // Reverse-order dedup: if this external session was previously imported before YSK logged it, remove the duplicate row!
                if (alreadyImported != null) {
                    dao.deleteSessionById(alreadyImported.sessionId)
                    externalById.remove(alreadyImported.sessionId)
                }
                skippedOrMerged++
                continue
            }

            // Already imported previously and still no YSK collision -> keep user's mode classification & refresh active calories
            if (alreadyImported != null) {
                val enriched = alreadyImported.copy(
                    totalCaloriesBurned = if (ext.caloriesBurned > 0.0) ext.caloriesBurned else alreadyImported.totalCaloriesBurned,
                    totalSteps = maxOf(alreadyImported.totalSteps, ext.totalSteps),
                    avgHeartRateBpm = if (alreadyImported.avgHeartRateBpm > 0) alreadyImported.avgHeartRateBpm else ext.avgHeartRateBpm,
                    maxHeartRateBpm = maxOf(alreadyImported.maxHeartRateBpm, ext.maxHeartRateBpm),
                    swimMeters = maxOf(alreadyImported.swimMeters, ext.swimMeters),
                    swimLaps = maxOf(alreadyImported.swimLaps, ext.swimLaps)
                )
                if (enriched != alreadyImported) {
                    dao.updateSession(enriched)
                    externalById[enriched.sessionId] = enriched
                }
                skippedOrMerged++
                continue
            }

            // Multi-app external dedup (e.g., both Fitbit & Google Fit wrote the same overlapping workout!)
            val overlappingExternal = externalById.values.firstOrNull { existingExt ->
                matchesCategory(existingExt.mode, existingExt.treadmillIncluded, ext.mappedMode, ext.isGenericStrength) &&
                    hasTrueOverlap(existingExt.startedAtEpochMs, existingExt.finishedAtEpochMs, ext.startedAtEpochMs, ext.finishedAtEpochMs)
            }
            if (overlappingExternal != null) {
                skippedOrMerged++
                continue
            }

            // Genuine external historical session -> insert cleanly (0 incline/speed so walks don't display fake 15% incline)
            val newSession = WorkoutSessionEntity(
                sessionId = "hc_${ext.externalId}",
                mode = ext.mappedMode,
                startedAtEpochMs = ext.startedAtEpochMs,
                finishedAtEpochMs = ext.finishedAtEpochMs,
                durationSeconds = ext.durationSeconds,
                treadmillIncluded = ext.treadmillIncluded,
                treadmillInclinePercent = 0,
                treadmillSpeedKmh = 0.0,
                swimLaps = ext.swimLaps,
                swimMeters = ext.swimMeters,
                totalSteps = ext.totalSteps,
                avgHeartRateBpm = ext.avgHeartRateBpm,
                maxHeartRateBpm = ext.maxHeartRateBpm,
                totalCaloriesBurned = ext.caloriesBurned,
                syncedToHealthConnect = true,
                splitTag = if (ext.isGenericStrength) "GOOGLE_HEALTH" else "",
                source = SessionSource.HEALTH_CONNECT,
                externalHealthConnectId = ext.externalId
            )
            dao.upsertSession(newSession)
            externalById[newSession.sessionId] = newSession
            imported++
        }

        return HealthSyncReport(
            importedCount = imported,
            mergedOrSkippedDuplicates = skippedOrMerged,
            totalExternalFound = externalSessions.size,
            externalOverlapWindows = scan.overlapWindows,
            interruptedByBackground = scan.interruptedByBackground
        )
    }

    suspend fun saveCompletedSummary(
        summary: WorkoutSummaryPayload,
        healthConnectManager: HealthConnectManager? = null
    ): WorkoutSessionEntity {
        val session = WorkoutSessionEntity(
            sessionId = summary.sessionId,
            mode = summary.mode,
            splitTag = summary.splitTag,
            startedAtEpochMs = summary.startedAtEpochMs,
            finishedAtEpochMs = summary.finishedAtEpochMs,
            durationSeconds = summary.durationSeconds,
            treadmillIncluded = summary.treadmillCompleted,
            treadmillInclinePercent = summary.treadmillInclinePercent,
            treadmillSpeedKmh = summary.treadmillSpeedKmh,
            battleRopesIncluded = summary.battleRopesCompleted,
            battleRopesRounds = summary.battleRopesRounds,
            swimLaps = summary.swimLaps,
            swimMeters = summary.swimMeters,
            swimStrokes = summary.swimStrokes,
            totalSteps = summary.totalSteps,
            avgHeartRateBpm = summary.avgHeartRateBpm,
            maxHeartRateBpm = summary.maxHeartRateBpm,
            totalCaloriesBurned = summary.totalCaloriesBurned,
            syncedToHealthConnect = false,
            source = SessionSource.YSK_APP
        )
        val setLogs = summary.completedSets.map { completed ->
            WorkoutSetLogEntity(
                sessionId = summary.sessionId,
                exerciseId = completed.exerciseId,
                exerciseName = completed.exerciseName,
                setNumber = completed.setNumber,
                targetReps = completed.targetReps,
                actualReps = completed.actualReps,
                weight = completed.weight,
                unit = completed.unit,
                autoDetected = completed.autoDetected,
                completedAtEpochMs = completed.completedAtEpochMs
            )
        }
        dao.persistCompletedWorkout(session, setLogs)
        // Remove any uncompleted `daily_` checkbox draft for the same date & mode locally AND in Health Connect
        if (!summary.sessionId.startsWith("daily_")) {
            val sessionDate = Instant.ofEpochMilli(summary.finishedAtEpochMs)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
            val draftId = "daily_${sessionDate}_${summary.mode.name}"
            val draft = dao.getSessionById(draftId)
            if (draft != null) {
                if (draft.syncedToHealthConnect) {
                    healthConnectManager?.deleteWorkoutBySessionId(draftId)
                }
                dao.deleteSessionById(draftId)
            }
        }
        return session
    }

    suspend fun markSyncedToHealthConnect(sessionId: String) {
        dao.markSessionSyncedToHealthConnect(sessionId)
    }
}
