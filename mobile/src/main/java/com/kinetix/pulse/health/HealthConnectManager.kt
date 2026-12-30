package com.kinetix.pulse.health

import android.content.Context
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseLap
import androidx.health.connect.client.records.ExerciseSegment
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Length
import com.kinetix.pulse.shared.data.ExerciseSeedData
import com.kinetix.pulse.shared.logic.CalorieAndTimerEngine
import com.kinetix.pulse.shared.model.CompletedSetPayload
import com.kinetix.pulse.shared.model.UnitFormatter
import com.kinetix.pulse.shared.model.WorkoutMode
import com.kinetix.pulse.shared.model.WorkoutSummaryPayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

data class HealthConnectDailySnapshot(
    val isAvailable: Boolean = false,
    val hasPermissions: Boolean = false,
    val todayCaloriesKcal: Int = 0,
    val todaySteps: Long = 0L
)

data class ExternalHealthSession(
    val externalId: String,
    val originPackage: String,
    val title: String,
    val notes: String,
    val mappedMode: WorkoutMode,
    val isGenericStrength: Boolean,
    val startedAtEpochMs: Long,
    val finishedAtEpochMs: Long,
    val durationSeconds: Long,
    val caloriesBurned: Double,
    val totalSteps: Int,
    val swimMeters: Int,
    val swimLaps: Int,
    val avgHeartRateBpm: Int,
    val maxHeartRateBpm: Int,
    val treadmillIncluded: Boolean
)

data class ExternalOverlapWindow(
    val mode: WorkoutMode,
    val isGenericStrength: Boolean,
    val startEpochMs: Long,
    val endEpochMs: Long
)

data class ExternalHealthScanResult(
    val validSessions: List<ExternalHealthSession> = emptyList(),
    val ignoredExternalIds: Set<String> = emptySet(),
    val overlapWindows: List<ExternalOverlapWindow> = emptyList(),
    val interruptedByBackground: Boolean = false
)

class HealthConnectManager(private val context: Context) {

    /** Core permissions needed for reading/writing workouts and ACTIVE biometrics (excludes resting BMR). */
    val requiredPermissions: Set<String> = setOf(
        HealthPermission.getReadPermission(ExerciseSessionRecord::class),
        HealthPermission.getWritePermission(ExerciseSessionRecord::class),
        HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
        HealthPermission.getWritePermission(ActiveCaloriesBurnedRecord::class),
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getWritePermission(StepsRecord::class),
        HealthPermission.getReadPermission(DistanceRecord::class),
        HealthPermission.getWritePermission(DistanceRecord::class),
        HealthPermission.getReadPermission(HeartRateRecord::class),
        HealthPermission.getWritePermission(HeartRateRecord::class)
    )

    /** Returns core permissions plus READ_HEALTH_DATA_HISTORY only when supported by the installed Health Connect provider. */
    fun getPermissionsToRequest(): Set<String> {
        val client = getClientOrNull() ?: return requiredPermissions
        val historyAvailable = runCatching {
            client.features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_HISTORY) ==
                HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
        }.getOrDefault(false)
        return if (historyAvailable) {
            requiredPermissions + HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY
        } else {
            requiredPermissions
        }
    }

    private fun getClientOrNull(): HealthConnectClient? {
        val status = HealthConnectClient.getSdkStatus(context)
        return if (status == HealthConnectClient.SDK_AVAILABLE) {
            HealthConnectClient.getOrCreate(context)
        } else {
            null
        }
    }

    suspend fun hasAllPermissions(): Boolean {
        val client = getClientOrNull() ?: return false
        return try {
            val granted = client.permissionController.getGrantedPermissions()
            granted.containsAll(requiredPermissions)
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to query Health Connect permissions", t)
            false
        }
    }

    suspend fun readTodaySnapshot(
        previousSnapshot: HealthConnectDailySnapshot? = null
    ): HealthConnectDailySnapshot = withContext(Dispatchers.IO) {
        val client = getClientOrNull() ?: return@withContext HealthConnectDailySnapshot(isAvailable = false)
        var permissionsGranted = false
        try {
            val granted = client.permissionController.getGrantedPermissions()
            permissionsGranted = granted.containsAll(requiredPermissions)
            if (!permissionsGranted) {
                return@withContext HealthConnectDailySnapshot(isAvailable = true, hasPermissions = false)
            }
            val zone = ZoneId.systemDefault()
            val startOfDay = LocalDate.now(zone).atStartOfDay(zone).toInstant()
            val now = Instant.now()
            val response = client.aggregate(
                AggregateRequest(
                    metrics = setOf(
                        ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL,
                        StepsRecord.COUNT_TOTAL
                    ),
                    timeRangeFilter = TimeRangeFilter.between(startOfDay, now)
                )
            )
            // Strictly Active Calories only (never includes resting BMR!)
            val kcal = response[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories?.roundToInt() ?: 0
            val steps = response[StepsRecord.COUNT_TOTAL] ?: 0L
            HealthConnectDailySnapshot(
                isAvailable = true,
                hasPermissions = true,
                todayCaloriesKcal = kcal,
                todaySteps = steps
            )
        } catch (se: SecurityException) {
            // Android Health Connect throws SecurityException when aggregate() is called while app is in background.
            // Preserve true permission status & previous values instead of falsely showing disconnected!
            Log.w(TAG, "Health Connect readTodaySnapshot skipped (foreground required): ${se.message}")
            if (permissionsGranted || previousSnapshot?.hasPermissions == true) {
                previousSnapshot?.copy(isAvailable = true, hasPermissions = true)
                    ?: HealthConnectDailySnapshot(isAvailable = true, hasPermissions = true)
            } else {
                HealthConnectDailySnapshot(isAvailable = true, hasPermissions = false)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to read today's Health Connect stats", t)
            if (permissionsGranted && previousSnapshot != null) {
                previousSnapshot.copy(isAvailable = true, hasPermissions = true)
            } else {
                HealthConnectDailySnapshot(isAvailable = true, hasPermissions = permissionsGranted)
            }
        }
    }

    /**
     * Reads historical workouts tracked in Google Health / Fitbit / other apps (excluding records
     * written by YSK Fitness itself) AND reports IDs of ignored non-gym sports (e.g. Cricket,
     * Football, Tennis, generic Sport) so previously mis-imported records are cleanly purged.
     *
     * Performance: Skips per-session `client.aggregate()` IPC calls for [skipAggregateExternalIds]
     * (older already-imported workouts with calories already saved, or user-deleted workouts) and
     * runs remaining aggregations in bounded parallel batches on Dispatchers.IO.
     */
    suspend fun readExternalHistoricalScan(
        daysBack: Long = 365L,
        skipAggregateExternalIds: Set<String> = emptySet(),
        skipAggregatePredicate: ((recordId: String, mode: WorkoutMode, isGenericStrength: Boolean, startMs: Long, endMs: Long) -> Boolean)? = null
    ): ExternalHealthScanResult = withContext(Dispatchers.IO) {
        val client = getClientOrNull() ?: return@withContext ExternalHealthScanResult()
        val startedMs = System.currentTimeMillis()
        try {
            val granted = client.permissionController.getGrantedPermissions()
            if (!granted.containsAll(requiredPermissions)) return@withContext ExternalHealthScanResult()

            val hasFullHistory = HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY in granted
            val effectiveDays = if (hasFullHistory) daysBack else daysBack.coerceAtMost(29L)
            val now = Instant.now()
            val start = now.minus(effectiveDays, ChronoUnit.DAYS)

            val externalRecords = mutableListOf<ExerciseSessionRecord>()
            var pageToken: String? = null
            do {
                val response = client.readRecords(
                    ReadRecordsRequest(
                        recordType = ExerciseSessionRecord::class,
                        timeRangeFilter = TimeRangeFilter.between(start, now),
                        pageToken = pageToken
                    )
                )
                response.records.forEach { record ->
                    // Layer 1 Dedup: Never re-import records written by YSK Fitness itself
                    if (record.metadata.dataOrigin.packageName != context.packageName) {
                        externalRecords += record
                    }
                }
                pageToken = response.pageToken
            } while (pageToken != null)

            val ignoredExternalIds = mutableSetOf<String>()
            val mappedCandidates = mutableListOf<Pair<ExerciseSessionRecord, Triple<WorkoutMode, Boolean, Boolean>>>()
            val overlapWindows = mutableListOf<ExternalOverlapWindow>()

            for (record in externalRecords) {
                val mapped = mapExternalExerciseType(record)
                if (mapped == null) {
                    ignoredExternalIds += record.metadata.id
                    continue
                }
                mappedCandidates += record to mapped
                overlapWindows += ExternalOverlapWindow(
                    mode = mapped.first,
                    isGenericStrength = mapped.second,
                    startEpochMs = record.startTime.toEpochMilli(),
                    endEpochMs = record.endTime.toEpochMilli()
                )
            }

            val canReadTotalFallback = HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class) in granted
            val metricsToAggregate = buildSet {
                add(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
                if (canReadTotalFallback) add(TotalCaloriesBurnedRecord.ENERGY_TOTAL)
                add(StepsRecord.COUNT_TOTAL)
                add(DistanceRecord.DISTANCE_TOTAL)
                add(HeartRateRecord.BPM_AVG)
                add(HeartRateRecord.BPM_MAX)
            }

            val validSessions = mutableListOf<ExternalHealthSession>()
            val needsAggregate = mutableListOf<Pair<ExerciseSessionRecord, Triple<WorkoutMode, Boolean, Boolean>>>()

            // Fast path: emit already-imported or already-merged old records immediately without redundant Health Connect aggregate IPCs
            for (candidate in mappedCandidates) {
                val (record, mapped) = candidate
                val (mappedMode, isGenericStrength, isTreadmillWalk) = mapped
                val startMs = record.startTime.toEpochMilli()
                val endMs = record.endTime.toEpochMilli()
                val skipAgg = record.metadata.id in skipAggregateExternalIds ||
                    (skipAggregatePredicate?.invoke(record.metadata.id, mappedMode, isGenericStrength, startMs, endMs) == true)
                if (skipAgg) {
                    val durationSec = ChronoUnit.SECONDS.between(record.startTime, record.endTime)
                        .coerceAtLeast(60L)
                    val recordLapCount = record.laps.size
                    val recordLapMeters = record.laps.sumOf { it.length?.inMeters ?: 0.0 }.roundToInt()
                    val swimMeters = if (mappedMode == WorkoutMode.CARDIO_SWIMMING) recordLapMeters else 0
                    val swimLaps = if (mappedMode == WorkoutMode.CARDIO_SWIMMING) {
                        when {
                            recordLapCount > 0 -> recordLapCount
                            swimMeters > 0 -> (swimMeters / 25.0).roundToInt()
                            else -> 0
                        }
                    } else 0
                    validSessions += ExternalHealthSession(
                        externalId = record.metadata.id,
                        originPackage = record.metadata.dataOrigin.packageName,
                        title = record.title.orEmpty(),
                        notes = record.notes.orEmpty(),
                        mappedMode = mappedMode,
                        isGenericStrength = isGenericStrength,
                        startedAtEpochMs = startMs,
                        finishedAtEpochMs = endMs,
                        durationSeconds = durationSec,
                        caloriesBurned = 0.0,
                        totalSteps = 0,
                        swimMeters = swimMeters,
                        swimLaps = swimLaps,
                        avgHeartRateBpm = 0,
                        maxHeartRateBpm = 0,
                        treadmillIncluded = isTreadmillWalk
                    )
                } else {
                    needsAggregate += candidate
                }
            }

            // Aggregate only new / recent / missing-calorie workouts in bounded parallel chunks (6 at a time)
            val backgroundBlocked = AtomicBoolean(false)
            for (batch in needsAggregate.chunked(6)) {
                if (backgroundBlocked.get()) break
                val batchSessions = coroutineScope {
                    batch.map { (record, mapped) ->
                        async(Dispatchers.IO) {
                            val (mappedMode, isGenericStrength, isTreadmillWalk) = mapped
                            val durationSec = ChronoUnit.SECONDS.between(record.startTime, record.endTime)
                                .coerceAtLeast(60L)
                            val agg = if (backgroundBlocked.get()) {
                                null
                            } else {
                                try {
                                    client.aggregate(
                                        AggregateRequest(
                                            metrics = metricsToAggregate,
                                            timeRangeFilter = TimeRangeFilter.between(record.startTime, record.endTime)
                                        )
                                    )
                                } catch (se: SecurityException) {
                                    backgroundBlocked.set(true)
                                    Log.w(TAG, "Stopping historical aggregate batch (app moved to background)")
                                    null
                                } catch (t: Throwable) {
                                    Log.w(TAG, "Aggregate failed for external session ${record.metadata.id}", t)
                                    null
                                }
                            }

                            val activeKcal = agg?.get(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)?.inKilocalories ?: 0.0
                            val totalKcalFallback = agg?.get(TotalCaloriesBurnedRecord.ENERGY_TOTAL)?.inKilocalories ?: 0.0
                            val calories = if (activeKcal > 0.0) {
                                activeKcal
                            } else if (totalKcalFallback > 0.0) {
                                CalorieAndTimerEngine.subtractBmrFromTotalCalories(totalKcalFallback, durationSec)
                            } else {
                                0.0
                            }
                            val steps = agg?.get(StepsRecord.COUNT_TOTAL)?.toInt() ?: 0
                            val distanceMeters = agg?.get(DistanceRecord.DISTANCE_TOTAL)?.inMeters?.roundToInt() ?: 0
                            val avgHr = agg?.get(HeartRateRecord.BPM_AVG)?.toInt() ?: 0
                            val maxHr = agg?.get(HeartRateRecord.BPM_MAX)?.toInt() ?: 0

                            val recordLapCount = record.laps.size
                            val recordLapMeters = record.laps.sumOf { it.length?.inMeters ?: 0.0 }.roundToInt()
                            val swimMeters = if (mappedMode == WorkoutMode.CARDIO_SWIMMING) {
                                maxOf(distanceMeters, recordLapMeters)
                            } else 0
                            val swimLaps = if (mappedMode == WorkoutMode.CARDIO_SWIMMING) {
                                when {
                                    recordLapCount > 0 -> recordLapCount
                                    swimMeters > 0 -> (swimMeters / 25.0).roundToInt()
                                    else -> 0
                                }
                            } else 0

                            ExternalHealthSession(
                                externalId = record.metadata.id,
                                originPackage = record.metadata.dataOrigin.packageName,
                                title = record.title.orEmpty(),
                                notes = record.notes.orEmpty(),
                                mappedMode = mappedMode,
                                isGenericStrength = isGenericStrength,
                                startedAtEpochMs = record.startTime.toEpochMilli(),
                                finishedAtEpochMs = record.endTime.toEpochMilli(),
                                durationSeconds = durationSec,
                                caloriesBurned = calories,
                                totalSteps = steps,
                                swimMeters = swimMeters,
                                swimLaps = swimLaps,
                                avgHeartRateBpm = avgHr,
                                maxHeartRateBpm = maxHr,
                                treadmillIncluded = isTreadmillWalk
                            )
                        }
                    }.awaitAll()
                }
                validSessions += batchSessions
            }

            val elapsedMs = System.currentTimeMillis() - startedMs
            Log.i(
                TAG,
                "Historical scan completed in ${elapsedMs}ms: ${externalRecords.size} raw, ${mappedCandidates.size} valid, " +
                    "${needsAggregate.size} aggregated, ${mappedCandidates.size - needsAggregate.size} cached/skipped, " +
                    "bgBlocked=${backgroundBlocked.get()}"
            )

            ExternalHealthScanResult(
                validSessions = validSessions,
                ignoredExternalIds = ignoredExternalIds,
                overlapWindows = overlapWindows,
                interruptedByBackground = backgroundBlocked.get()
            )
        } catch (se: SecurityException) {
            Log.w(TAG, "Historical Health Connect scan skipped (foreground required): ${se.message}")
            ExternalHealthScanResult(interruptedByBackground = true)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed reading historical Health Connect sessions", t)
            ExternalHealthScanResult()
        }
    }

    suspend fun readExternalHistoricalSessions(daysBack: Long = 365L): List<ExternalHealthSession> =
        readExternalHistoricalScan(daysBack).validSessions

    /**
     * Bidirectional write with overlap protection:
     * Checks if an external app (e.g. Google Health / Fitbit) already logged an overlapping
     * workout in Health Connect; if so, writes ONLY the detailed ExerciseSessionRecord (with
     * ExerciseSegments & weights) and skips calories/steps/HR/distance to prevent double-counting.
     */
    suspend fun writeWorkoutSummary(
        summary: WorkoutSummaryPayload,
        preloadedExternalWindows: List<ExternalOverlapWindow>? = null
    ): Boolean = withContext(Dispatchers.IO) {
        val client = getClientOrNull() ?: return@withContext false
        try {
            if (!hasAllPermissions()) return@withContext false

            val startInstant = Instant.ofEpochMilli(summary.startedAtEpochMs)
            val endInstant = Instant.ofEpochMilli(
                summary.finishedAtEpochMs.coerceAtLeast(summary.startedAtEpochMs + 1_000L)
            )
            val startMs = startInstant.toEpochMilli()
            val endMs = endInstant.toEpochMilli()

            // Guard against double-writing if an external app already logged an overlapping same-category session
            val existingExternalOverlap = if (preloadedExternalWindows != null) {
                preloadedExternalWindows.any { win ->
                    val sameCategory = isSameCategory(summary.mode, win.mode, win.isGenericStrength)
                    val overlapStart = maxOf(startMs, win.startEpochMs)
                    val overlapEnd = minOf(endMs, win.endEpochMs)
                    sameCategory && (overlapEnd - overlapStart) >= 5L * 60L * 1000L
                }
            } else {
                runCatching {
                    val existing = client.readRecords(
                        ReadRecordsRequest(
                            recordType = ExerciseSessionRecord::class,
                            timeRangeFilter = TimeRangeFilter.between(
                                startInstant.minus(5, ChronoUnit.MINUTES),
                                endInstant.plus(5, ChronoUnit.MINUTES)
                            )
                        )
                    )
                    existing.records.any { rec ->
                        if (rec.metadata.dataOrigin.packageName == context.packageName) return@any false
                        val mapped = mapExternalExerciseType(rec) ?: return@any false
                        val sameCategory = isSameCategory(summary.mode, mapped.first, mapped.second)
                        val overlapStart = maxOf(startMs, rec.startTime.toEpochMilli())
                        val overlapEnd = minOf(endMs, rec.endTime.toEpochMilli())
                        sameCategory && (overlapEnd - overlapStart) >= 5L * 60L * 1000L
                    }
                }.getOrDefault(false)
            }

            if (existingExternalOverlap && summary.completedSets.isEmpty()) {
                Log.i(TAG, "Skipping duplicate Health Connect write: overlapping same-category external session already present")
                return@withContext true
            }

            val zone = ZoneId.systemDefault()
            val startOffset = zone.rules.getOffset(startInstant)
            val endOffset = zone.rules.getOffset(endInstant)

            val watchDevice = Device(
                manufacturer = "Google",
                model = "Pixel Watch 4",
                type = Device.TYPE_WATCH
            )
            val recordVersion = System.currentTimeMillis()
            val baseMetadata = Metadata.activelyRecorded(
                device = watchDevice,
                clientRecordId = "ysk_${summary.sessionId}",
                clientRecordVersion = recordVersion
            )

            val exerciseType = when (summary.mode) {
                WorkoutMode.UPPER_BODY, WorkoutMode.LOWER_BODY ->
                    ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING
                WorkoutMode.ONLY_CARDIO ->
                    if (summary.battleRopesCompleted || summary.completedSets.isNotEmpty()) {
                        ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING
                    } else {
                        ExerciseSessionRecord.EXERCISE_TYPE_WALKING
                    }
                WorkoutMode.CARDIO_SWIMMING ->
                    ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL
            }

            val notes = buildDetailedExerciseNotes(summary)
            val segments = buildExerciseSegments(
                summary = summary,
                exerciseType = exerciseType,
                startInstant = startInstant,
                endInstant = endInstant
            )
            val laps = buildSwimLaps(
                summary = summary,
                startInstant = startInstant,
                endInstant = endInstant
            )

            val sessionTitle = buildString {
                append("YSK Fitness · ")
                when {
                    summary.mode == WorkoutMode.UPPER_BODY && summary.splitTag == "UPPER_A" -> append("Upper A")
                    summary.mode == WorkoutMode.UPPER_BODY && summary.splitTag == "UPPER_B" -> append("Upper B")
                    else -> append(summary.mode.displayName)
                }
            }

            val sessionRecord = runCatching {
                ExerciseSessionRecord(
                    startTime = startInstant,
                    startZoneOffset = startOffset,
                    endTime = endInstant,
                    endZoneOffset = endOffset,
                    metadata = baseMetadata,
                    exerciseType = exerciseType,
                    title = sessionTitle,
                    notes = notes,
                    segments = segments,
                    laps = laps
                )
            }.getOrElse { err ->
                Log.w(TAG, "Falling back to ExerciseSessionRecord without segments/laps", err)
                ExerciseSessionRecord(
                    startTime = startInstant,
                    startZoneOffset = startOffset,
                    endTime = endInstant,
                    endZoneOffset = endOffset,
                    metadata = baseMetadata,
                    exerciseType = exerciseType,
                    title = sessionTitle,
                    notes = notes
                )
            }

            val records = mutableListOf<Record>(sessionRecord)
            val grantedPerms = runCatching { client.permissionController.getGrantedPermissions() }.getOrDefault(emptySet())
            val canWriteTotalKcal = HealthPermission.getWritePermission(TotalCaloriesBurnedRecord::class) in grantedPerms

            // When an external app (e.g., Fitbit) already logged an overlapping session, write ONLY
            // the detailed ExerciseSessionRecord (with exercise segments & weight breakdown) and skip
            // calories/steps/HR/distance so Health Connect NEVER double-counts energy or steps!
            if (!existingExternalOverlap) {
                if (summary.totalCaloriesBurned > 0.0) {
                    records += ActiveCaloriesBurnedRecord(
                        startTime = startInstant,
                        startZoneOffset = startOffset,
                        endTime = endInstant,
                        endZoneOffset = endOffset,
                        energy = Energy.kilocalories(summary.totalCaloriesBurned),
                        metadata = Metadata.activelyRecorded(
                            device = watchDevice,
                            clientRecordId = "ysk_active_kcal_${summary.sessionId}",
                            clientRecordVersion = recordVersion
                        )
                    )
                    if (canWriteTotalKcal) {
                        val bmrForDuration = CalorieAndTimerEngine.bmrKcalPerMinute() *
                            (summary.durationSeconds.coerceAtLeast(60L) / 60.0)
                        records += TotalCaloriesBurnedRecord(
                            startTime = startInstant,
                            startZoneOffset = startOffset,
                            endTime = endInstant,
                            endZoneOffset = endOffset,
                            energy = Energy.kilocalories(summary.totalCaloriesBurned + bmrForDuration),
                            metadata = Metadata.activelyRecorded(
                                device = watchDevice,
                                clientRecordId = "ysk_kcal_${summary.sessionId}",
                                clientRecordVersion = recordVersion
                            )
                        )
                    }
                }

                if (summary.totalSteps > 0) {
                    records += StepsRecord(
                        startTime = startInstant,
                        startZoneOffset = startOffset,
                        endTime = endInstant,
                        endZoneOffset = endOffset,
                        count = summary.totalSteps.toLong(),
                        metadata = Metadata.activelyRecorded(
                            device = watchDevice,
                            clientRecordId = "ysk_steps_${summary.sessionId}",
                            clientRecordVersion = recordVersion
                        )
                    )
                }

                if (summary.swimMeters > 0) {
                    records += DistanceRecord(
                        startTime = startInstant,
                        startZoneOffset = startOffset,
                        endTime = endInstant,
                        endZoneOffset = endOffset,
                        distance = Length.meters(summary.swimMeters.toDouble()),
                        metadata = Metadata.activelyRecorded(
                            device = watchDevice,
                            clientRecordId = "ysk_swim_${summary.sessionId}",
                            clientRecordVersion = recordVersion
                        )
                    )
                }

                if (summary.avgHeartRateBpm > 30) {
                    val midpoint = startInstant.plusMillis((endInstant.toEpochMilli() - startInstant.toEpochMilli()) / 2L)
                    records += HeartRateRecord(
                        startTime = startInstant,
                        startZoneOffset = startOffset,
                        endTime = endInstant,
                        endZoneOffset = endOffset,
                        samples = listOf(
                            HeartRateRecord.Sample(
                                time = midpoint,
                                beatsPerMinute = summary.avgHeartRateBpm.toLong()
                            )
                        ),
                        metadata = Metadata.activelyRecorded(
                            device = watchDevice,
                            clientRecordId = "ysk_hr_${summary.sessionId}",
                            clientRecordVersion = recordVersion
                        )
                    )
                }
            }

            client.insertRecords(records)
            Log.i(
                TAG,
                "Synced YSK session ${summary.sessionId} to Health Connect (${segments.size} exercise segments, ${laps.size} laps, overlap=$existingExternalOverlap)"
            )
            true
        } catch (t: Throwable) {
            Log.e(TAG, "Failed writing workout summary to Health Connect", t)
            false
        }
    }

    /** Deletes records previously written by YSK Fitness for a deleted sessionId in parallel (safe no-op if absent). */
    suspend fun deleteWorkoutBySessionId(sessionId: String) {
        val client = getClientOrNull() ?: return
        if (!hasAllPermissions()) return
        coroutineScope {
            listOf(
                async {
                    runCatching {
                        client.deleteRecords(
                            recordType = ExerciseSessionRecord::class,
                            recordIdsList = emptyList(),
                            clientRecordIdsList = listOf("ysk_$sessionId")
                        )
                    }
                },
                async {
                    runCatching {
                        client.deleteRecords(
                            recordType = ActiveCaloriesBurnedRecord::class,
                            recordIdsList = emptyList(),
                            clientRecordIdsList = listOf("ysk_active_kcal_$sessionId")
                        )
                    }
                },
                async {
                    runCatching {
                        client.deleteRecords(
                            recordType = TotalCaloriesBurnedRecord::class,
                            recordIdsList = emptyList(),
                            clientRecordIdsList = listOf("ysk_kcal_$sessionId")
                        )
                    }
                },
                async {
                    runCatching {
                        client.deleteRecords(
                            recordType = StepsRecord::class,
                            recordIdsList = emptyList(),
                            clientRecordIdsList = listOf("ysk_steps_$sessionId")
                        )
                    }
                },
                async {
                    runCatching {
                        client.deleteRecords(
                            recordType = DistanceRecord::class,
                            recordIdsList = emptyList(),
                            clientRecordIdsList = listOf("ysk_swim_$sessionId")
                        )
                    }
                },
                async {
                    runCatching {
                        client.deleteRecords(
                            recordType = HeartRateRecord::class,
                            recordIdsList = emptyList(),
                            clientRecordIdsList = listOf("ysk_hr_$sessionId")
                        )
                    }
                }
            ).awaitAll()
        }
    }

    private fun segmentTypeForExerciseId(exerciseId: String): Int = when (exerciseId) {
        ExerciseSeedData.ID_CHEST_PRESS -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_BENCH_PRESS
        ExerciseSeedData.ID_PEC_DECK_FLY -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_WEIGHTLIFTING
        ExerciseSeedData.ID_LAT_PULLDOWN -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_LAT_PULL_DOWN
        ExerciseSeedData.ID_SEATED_ROW -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_DUMBBELL_ROW
        ExerciseSeedData.ID_SHOULDER_PRESS -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_SHOULDER_PRESS
        ExerciseSeedData.ID_REAR_DELT -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_LATERAL_RAISE
        ExerciseSeedData.ID_LATERAL_RAISE -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_DUMBBELL_LATERAL_RAISE
        ExerciseSeedData.ID_TRICEP_MACHINE -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_DOUBLE_ARM_TRICEPS_EXTENSION
        ExerciseSeedData.ID_BICEP_MACHINE,
        ExerciseSeedData.ID_DB_BICEP_CURL,
        ExerciseSeedData.ID_HAMMER_CURL -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_ARM_CURL
        "lower_leg_extension" -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_LEG_EXTENSION
        "lower_leg_curl" -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_LEG_CURL
        "lower_leg_press" -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_LEG_PRESS
        "lower_inner_thigh" -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_WEIGHTLIFTING
        ExerciseSeedData.ID_SEATED_AB_CRUNCH -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_CRUNCH
        else -> ExerciseSegment.EXERCISE_SEGMENT_TYPE_WEIGHTLIFTING
    }

    /**
     * Builds strictly non-overlapping, boundary-clamped Health Connect [ExerciseSegment]s with exact
     * exercise types and per-set repetition counts, guaranteed compatible with [exerciseType].
     */
    private fun buildExerciseSegments(
        summary: WorkoutSummaryPayload,
        exerciseType: Int,
        startInstant: Instant,
        endInstant: Instant
    ): List<ExerciseSegment> {
        val startMs = startInstant.toEpochMilli()
        val endMs = endInstant.toEpochMilli()
        if (endMs - startMs < 2_000L) return emptyList()

        // Swimming sessions: single pool swim segment matching SWIMMING_POOL
        if (exerciseType == ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL) {
            return listOf(
                ExerciseSegment(
                    startTime = startInstant,
                    endTime = endInstant,
                    segmentType = ExerciseSegment.EXERCISE_SEGMENT_TYPE_SWIMMING_POOL,
                    repetitions = summary.swimLaps.coerceAtLeast(0)
                )
            )
        }

        // Pure Walking cardio session (no ropes, no sets)
        if (exerciseType == ExerciseSessionRecord.EXERCISE_TYPE_WALKING) {
            return listOf(
                ExerciseSegment(
                    startTime = startInstant,
                    endTime = endInstant,
                    segmentType = ExerciseSegment.EXERCISE_SEGMENT_TYPE_WALKING,
                    repetitions = 0
                )
            )
        }

        val segments = mutableListOf<ExerciseSegment>()
        var cursorMs = startMs

        // For HIIT cardio sessions (Cardio + Battle Ropes + optional Core), emit treadmill + ropes segments first
        if (exerciseType == ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING) {
            val treadmillSec = (summary.treadmillWarmupSeconds + summary.treadmillMainSeconds).coerceAtLeast(0)
            if (summary.treadmillCompleted && treadmillSec > 0) {
                val treadEnd = (cursorMs + treadmillSec * 1_000L).coerceAtMost(endMs - 2_000L)
                if (treadEnd - cursorMs >= 1_000L) {
                    segments += ExerciseSegment(
                        startTime = Instant.ofEpochMilli(cursorMs),
                        endTime = Instant.ofEpochMilli(treadEnd),
                        segmentType = ExerciseSegment.EXERCISE_SEGMENT_TYPE_WALKING,
                        repetitions = 0
                    )
                    cursorMs = treadEnd
                }
            }
            if (summary.battleRopesCompleted) {
                val ropesEnd = if (summary.completedSets.isEmpty()) {
                    endMs
                } else {
                    val firstSetMs = summary.completedSets.minOf { it.completedAtEpochMs } - 35_000L
                    firstSetMs.coerceIn(cursorMs + 1_000L, endMs - 2_000L)
                }
                if (ropesEnd - cursorMs >= 1_000L) {
                    segments += ExerciseSegment(
                        startTime = Instant.ofEpochMilli(cursorMs),
                        endTime = Instant.ofEpochMilli(ropesEnd),
                        segmentType = ExerciseSegment.EXERCISE_SEGMENT_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING,
                        repetitions = summary.battleRopesRounds.coerceAtLeast(0)
                    )
                    cursorMs = ropesEnd
                }
            }
        }

        // Map every logged strength/core set into its native Health Connect ExerciseSegment with exact reps
        val sortedSets = summary.completedSets
            .sortedWith(compareBy<CompletedSetPayload> { it.completedAtEpochMs }.thenBy { it.setNumber })
        if (sortedSets.isNotEmpty() && endMs - cursorMs >= sortedSets.size * 1_000L) {
            val availableMs = endMs - cursorMs
            val minSetTs = sortedSets.minOf { it.completedAtEpochMs }
            val maxSetTs = sortedSets.maxOf { it.completedAtEpochMs }
            val isClusteredQuickLog = (maxSetTs - minSetTs) < (sortedSets.size * 5_000L) || maxSetTs > endMs

            if (isClusteredQuickLog) {
                // Distribute quick-logged or backfilled sets cleanly across the session window
                val slotMs = (availableMs / sortedSets.size).coerceAtLeast(1_000L)
                val activeMs = (slotMs * 2L / 3L).coerceIn(1_000L, 45_000L)
                sortedSets.forEachIndexed { idx, set ->
                    val segStart = cursorMs + (idx * slotMs)
                    val segEnd = (segStart + activeMs).coerceAtMost(endMs)
                    if (segEnd > segStart && segStart >= startMs && segEnd <= endMs) {
                        segments += ExerciseSegment(
                            startTime = Instant.ofEpochMilli(segStart),
                            endTime = Instant.ofEpochMilli(segEnd),
                            segmentType = segmentTypeForExerciseId(set.exerciseId),
                            repetitions = set.actualReps.coerceAtLeast(0)
                        )
                    }
                }
            } else {
                val defaultSliceMs = (availableMs / sortedSets.size.coerceAtLeast(1)).coerceIn(1_000L, 45_000L)
                sortedSets.forEachIndexed { idx, set ->
                    val remainingSets = sortedSets.size - idx
                    val maxAllowedEnd = endMs - ((remainingSets - 1) * 1_000L)
                    val targetEnd = set.completedAtEpochMs.coerceIn(cursorMs + 1_000L, maxAllowedEnd)
                    val segStart = (targetEnd - defaultSliceMs).coerceAtLeast(cursorMs)
                    val segEnd = targetEnd.coerceAtLeast(segStart + 1_000L).coerceAtMost(maxAllowedEnd)
                    if (segEnd > segStart && segStart >= startMs && segEnd <= endMs) {
                        segments += ExerciseSegment(
                            startTime = Instant.ofEpochMilli(segStart),
                            endTime = Instant.ofEpochMilli(segEnd),
                            segmentType = segmentTypeForExerciseId(set.exerciseId),
                            repetitions = set.actualReps.coerceAtLeast(0)
                        )
                        cursorMs = segEnd
                    }
                }
            }
        }

        return segments
    }

    private fun buildSwimLaps(
        summary: WorkoutSummaryPayload,
        startInstant: Instant,
        endInstant: Instant
    ): List<ExerciseLap> {
        if (summary.mode != WorkoutMode.CARDIO_SWIMMING || summary.swimLaps <= 0) return emptyList()
        val startMs = startInstant.toEpochMilli()
        val totalMs = endInstant.toEpochMilli() - startMs
        val lapCount = summary.swimLaps.coerceAtMost(400)
        if (totalMs < lapCount * 1_000L) return emptyList()
        val lapLen = Length.meters(summary.poolLengthMeters.coerceAtLeast(10).toDouble())
        val stepMs = totalMs / lapCount
        return (0 until lapCount).map { i ->
            val lStart = startMs + (i * stepMs)
            val lEnd = if (i == lapCount - 1) startMs + totalMs else startMs + ((i + 1) * stepMs)
            ExerciseLap(
                startTime = Instant.ofEpochMilli(lStart),
                endTime = Instant.ofEpochMilli(lEnd),
                length = lapLen
            )
        }
    }

    private fun buildDetailedExerciseNotes(summary: WorkoutSummaryPayload): String = buildString {
        append("YSK Fitness · ${summary.mode.displayName}")
        if (summary.splitTag.isNotBlank()) {
            append(" (${summary.splitTag.replace('_', ' ')})")
        }
        if (summary.completedSets.isNotEmpty()) {
            val grouped = linkedMapOf<String, MutableList<CompletedSetPayload>>()
            summary.completedSets.forEach { set ->
                grouped.getOrPut(set.exerciseName) { mutableListOf() }.add(set)
            }
            append("\nExercises:")
            grouped.forEach { (name, sets) ->
                val sameWeight = sets.map { it.weight }.distinct().size == 1
                val sameReps = sets.map { it.actualReps }.distinct().size == 1
                val unit = sets.first().unit
                val detail = if (sameWeight && sameReps) {
                    "${sets.size}×${sets.first().actualReps} @ ${unit.format(sets.first().weight)}"
                } else {
                    sets.joinToString(", ") { "${it.actualReps}@${it.unit.format(it.weight)}" }
                }
                append("\n• $name: $detail")
            }
        }
        if (summary.treadmillCompleted) {
            append("\n• Incline Treadmill: ${summary.treadmillInclinePercent}% @ ${UnitFormatter.formatSpeedDual(summary.treadmillSpeedKmh)}")
        }
        if (summary.battleRopesCompleted) {
            append("\n• Battle Ropes: ${summary.battleRopesRounds} rounds")
        }
        if (summary.swimMeters > 0) {
            append("\n• Pool Swim: ${summary.swimMeters}m (${summary.swimLaps} × ${summary.poolLengthMeters}m laps)")
        }
    }

    private fun isSameCategory(
        a: WorkoutMode,
        b: WorkoutMode,
        bIsGenericStrength: Boolean
    ): Boolean = when {
        a == b -> true
        bIsGenericStrength &&
            (a == WorkoutMode.UPPER_BODY || a == WorkoutMode.LOWER_BODY) &&
            (b == WorkoutMode.UPPER_BODY || b == WorkoutMode.LOWER_BODY) -> true
        else -> false
    }

    /**
     * Maps Google Health / Fitbit exercise types to YSK Fitness gym/cardio/swimming modes.
     * Deliberately IGNORES recreational & team sports (Cricket, Football, Soccer, Tennis,
     * Badminton, Basketball, Golf, Yoga, generic "Sport", etc.) so playing cricket on a rest
     * day is never counted as a gym workout.
     */
    private fun mapExternalExerciseType(
        record: ExerciseSessionRecord
    ): Triple<WorkoutMode, Boolean, Boolean>? {
        val label = "${record.title.orEmpty()} ${record.notes.orEmpty()}".lowercase()
        if (NON_GYM_SPORT_KEYWORDS.any { kw -> label.contains(kw) }) {
            return null
        }
        val mentionsTreadmill = label.contains("treadmill") || label.contains("incline")
        return when (record.exerciseType) {
            ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL,
            ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER ->
                Triple(WorkoutMode.CARDIO_SWIMMING, false, false)

            ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL ->
                Triple(WorkoutMode.ONLY_CARDIO, false, true)

            ExerciseSessionRecord.EXERCISE_TYPE_WALKING,
            ExerciseSessionRecord.EXERCISE_TYPE_RUNNING,
            ExerciseSessionRecord.EXERCISE_TYPE_BIKING,
            ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY,
            ExerciseSessionRecord.EXERCISE_TYPE_HIKING,
            ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE,
            ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL,
            ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING,
            ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING_MACHINE,
            ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING ->
                Triple(
                    WorkoutMode.ONLY_CARDIO,
                    false,
                    mentionsTreadmill || record.exerciseType == ExerciseSessionRecord.EXERCISE_TYPE_WALKING
                )

            ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING,
            ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING,
            ExerciseSessionRecord.EXERCISE_TYPE_CALISTHENICS -> {
                val isLower = label.contains("leg") || label.contains("lower") || label.contains("squat")
                val mode = if (isLower) WorkoutMode.LOWER_BODY else WorkoutMode.UPPER_BODY
                val isGeneric = !isLower && !label.contains("upper") && !label.contains("chest") && !label.contains("arm")
                Triple(mode, isGeneric, false)
            }

            ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT -> {
                // Only import "Other Workout" if the user/app explicitly labeled it as a gym/cardio/swim workout
                // (never import unlabeled Fitbit "Sport" / Cricket / Outdoor activities)
                when {
                    label.contains("swim") -> Triple(WorkoutMode.CARDIO_SWIMMING, false, false)
                    label.contains("treadmill") || label.contains("incline") || label.contains("cardio") ||
                        label.contains("rope") || label.contains("hiit") ->
                        Triple(WorkoutMode.ONLY_CARDIO, false, mentionsTreadmill)
                    label.contains("leg") || label.contains("lower") || label.contains("squat") ->
                        Triple(WorkoutMode.LOWER_BODY, false, false)
                    label.contains("upper") || label.contains("strength") || label.contains("weight") ||
                        label.contains("lift") || label.contains("gym") || label.contains("chest") ||
                        label.contains("back") || label.contains("arm") || label.contains("shoulder") ->
                        Triple(WorkoutMode.UPPER_BODY, false, false)
                    else -> null
                }
            }

            // Ignore Cricket (EXERCISE_TYPE_CRICKET), Football, Soccer, Tennis, Badminton,
            // Basketball, Volleyball, Golf, Martial Arts, Yoga, Dancing, etc.
            else -> null
        }
    }

    companion object {
        private const val TAG = "YskHealthConnect"

        private val NON_GYM_SPORT_KEYWORDS = listOf(
            "cricket", "football", "soccer", "tennis", "badminton", "basketball",
            "volleyball", "baseball", "softball", "rugby", "golf", "hockey",
            "squash", "racquetball", "pickleball", "table tennis", "ping pong",
            "handball", "frisbee", "martial art", "boxing", "kickboxing",
            "yoga", "pilates", "dance", "dancing", "stretch", "meditat",
            "breath", "sport"
        )
    }
}
