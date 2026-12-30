package com.kinetix.pulse.health

import android.content.Context
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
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
import com.kinetix.pulse.shared.logic.CalorieAndTimerEngine
import com.kinetix.pulse.shared.model.UnitFormatter
import com.kinetix.pulse.shared.model.WorkoutMode
import com.kinetix.pulse.shared.model.WorkoutSummaryPayload
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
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

data class ExternalHealthScanResult(
    val validSessions: List<ExternalHealthSession> = emptyList(),
    val ignoredExternalIds: Set<String> = emptySet()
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

    suspend fun readTodaySnapshot(): HealthConnectDailySnapshot {
        val client = getClientOrNull() ?: return HealthConnectDailySnapshot(isAvailable = false)
        return try {
            val granted = client.permissionController.getGrantedPermissions()
            if (!granted.containsAll(requiredPermissions)) {
                return HealthConnectDailySnapshot(isAvailable = true, hasPermissions = false)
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
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to read today's Health Connect stats", t)
            HealthConnectDailySnapshot(isAvailable = true, hasPermissions = false)
        }
    }

    /**
     * Reads historical workouts tracked in Google Health / Fitbit / other apps (excluding records
     * written by YSK Fitness itself) AND reports IDs of ignored non-gym sports (e.g. Cricket,
     * Football, Tennis, generic Sport) so previously mis-imported records are cleanly purged.
     */
    suspend fun readExternalHistoricalScan(daysBack: Long = 365L): ExternalHealthScanResult {
        val client = getClientOrNull() ?: return ExternalHealthScanResult()
        return try {
            val granted = client.permissionController.getGrantedPermissions()
            if (!granted.containsAll(requiredPermissions)) return ExternalHealthScanResult()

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

            val validSessions = mutableListOf<ExternalHealthSession>()
            val ignoredExternalIds = mutableSetOf<String>()

            for (record in externalRecords) {
                val mapped = mapExternalExerciseType(record)
                if (mapped == null) {
                    ignoredExternalIds += record.metadata.id
                    continue
                }
                val (mappedMode, isGenericStrength, isTreadmillWalk) = mapped
                val durationSec = ChronoUnit.SECONDS.between(record.startTime, record.endTime)
                    .coerceAtLeast(60L)

                val canReadTotalFallback = HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class) in granted
                val metricsToAggregate = buildSet {
                    add(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
                    if (canReadTotalFallback) add(TotalCaloriesBurnedRecord.ENERGY_TOTAL)
                    add(StepsRecord.COUNT_TOTAL)
                    add(DistanceRecord.DISTANCE_TOTAL)
                    add(HeartRateRecord.BPM_AVG)
                    add(HeartRateRecord.BPM_MAX)
                }
                val agg = runCatching {
                    client.aggregate(
                        AggregateRequest(
                            metrics = metricsToAggregate,
                            timeRangeFilter = TimeRangeFilter.between(record.startTime, record.endTime)
                        )
                    )
                }.getOrNull()

                val activeKcal = agg?.get(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)?.inKilocalories ?: 0.0
                val totalKcalFallback = agg?.get(TotalCaloriesBurnedRecord.ENERGY_TOTAL)?.inKilocalories ?: 0.0
                // Prefer strictly ActiveCaloriesBurnedRecord; only if absent, subtract BMR from TotalCalories over workout duration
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

                validSessions += ExternalHealthSession(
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
            ExternalHealthScanResult(
                validSessions = validSessions,
                ignoredExternalIds = ignoredExternalIds
            )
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
     * workout in Health Connect; if so, skips writing a duplicate record back to Health Connect.
     */
    suspend fun writeWorkoutSummary(summary: WorkoutSummaryPayload): Boolean {
        val client = getClientOrNull() ?: return false
        return try {
            if (!hasAllPermissions()) return false

            val startInstant = Instant.ofEpochMilli(summary.startedAtEpochMs)
            val endInstant = Instant.ofEpochMilli(
                summary.finishedAtEpochMs.coerceAtLeast(summary.startedAtEpochMs + 1_000L)
            )

            // Guard against double-writing if an external app already logged an overlapping same-category session
            val existingExternalOverlap = runCatching {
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
                    val overlapStart = maxOf(startInstant.toEpochMilli(), rec.startTime.toEpochMilli())
                    val overlapEnd = minOf(endInstant.toEpochMilli(), rec.endTime.toEpochMilli())
                    sameCategory && (overlapEnd - overlapStart) >= 5L * 60L * 1000L
                }
            }.getOrDefault(false)

            if (existingExternalOverlap) {
                Log.i(TAG, "Skipping duplicate Health Connect write: overlapping same-category external session already present")
                return true
            }

            val zone = ZoneId.systemDefault()
            val startOffset = zone.rules.getOffset(startInstant)
            val endOffset = zone.rules.getOffset(endInstant)

            val watchDevice = Device(
                manufacturer = "Google",
                model = "Pixel Watch 4",
                type = Device.TYPE_WATCH
            )
            val baseMetadata = Metadata.autoRecorded(
                device = watchDevice,
                clientRecordId = "ysk_${summary.sessionId}"
            )

            val exerciseType = when (summary.mode) {
                WorkoutMode.UPPER_BODY, WorkoutMode.LOWER_BODY ->
                    ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING
                WorkoutMode.ONLY_CARDIO ->
                    ExerciseSessionRecord.EXERCISE_TYPE_WALKING
                WorkoutMode.CARDIO_SWIMMING ->
                    ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL
            }

            val notes = buildString {
                append("YSK Fitness ${summary.mode.displayName}")
                if (summary.splitTag.isNotBlank()) {
                    append(" (${summary.splitTag.replace('_', ' ')})")
                }
                if (summary.completedSets.isNotEmpty()) {
                    append(" · ${summary.completedSets.size} sets logged")
                }
                if (summary.treadmillCompleted) {
                    append(" · Incline ${summary.treadmillInclinePercent}% @ ${UnitFormatter.formatSpeedDual(summary.treadmillSpeedKmh)}")
                }
                if (summary.battleRopesCompleted) {
                    append(" · Battle Ropes (${summary.battleRopesRounds} rounds)")
                }
                if (summary.swimMeters > 0) {
                    append(" · ${summary.swimMeters}m (${summary.swimLaps} x ${summary.poolLengthMeters}m laps)")
                }
            }

            val records = mutableListOf<Record>(
                ExerciseSessionRecord(
                    startTime = startInstant,
                    startZoneOffset = startOffset,
                    endTime = endInstant,
                    endZoneOffset = endOffset,
                    exerciseType = exerciseType,
                    title = "YSK Fitness · ${summary.mode.displayName}",
                    notes = notes,
                    metadata = baseMetadata
                )
            )

            if (summary.totalCaloriesBurned > 0.0) {
                records += ActiveCaloriesBurnedRecord(
                    startTime = startInstant,
                    startZoneOffset = startOffset,
                    endTime = endInstant,
                    endZoneOffset = endOffset,
                    energy = Energy.kilocalories(summary.totalCaloriesBurned),
                    metadata = Metadata.autoRecorded(
                        device = watchDevice,
                        clientRecordId = "ysk_active_kcal_${summary.sessionId}"
                    )
                )
            }

            if (summary.totalSteps > 0) {
                records += StepsRecord(
                    startTime = startInstant,
                    startZoneOffset = startOffset,
                    endTime = endInstant,
                    endZoneOffset = endOffset,
                    count = summary.totalSteps.toLong(),
                    metadata = Metadata.autoRecorded(
                        device = watchDevice,
                        clientRecordId = "ysk_steps_${summary.sessionId}"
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
                    metadata = Metadata.autoRecorded(
                        device = watchDevice,
                        clientRecordId = "ysk_swim_${summary.sessionId}"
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
                    metadata = Metadata.autoRecorded(
                        device = watchDevice,
                        clientRecordId = "ysk_hr_${summary.sessionId}"
                    )
                )
            }

            client.insertRecords(records)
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
