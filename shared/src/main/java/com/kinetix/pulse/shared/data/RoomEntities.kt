package com.kinetix.pulse.shared.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.kinetix.pulse.shared.model.WeightUnit
import com.kinetix.pulse.shared.model.WorkoutMode

object SessionSource {
    const val YSK_APP = "YSK_APP"
    const val HEALTH_CONNECT = "HEALTH_CONNECT"
}

@Entity(tableName = "exercises")
data class ExerciseEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val mode: WorkoutMode,
    val defaultSets: Int = 3,
    val defaultReps: Int = 12,
    val unit: WeightUnit,
    val currentWeight: Double,
    val sortOrder: Int,
    @ColumnInfo(defaultValue = "90")
    val defaultRestSeconds: Int = 90
)

@Entity(
    tableName = "weight_progressions",
    foreignKeys = [
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["exerciseId", "recordedAtEpochMs"])]
)
data class WeightProgressionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val exerciseId: String,
    val weight: Double,
    val unit: WeightUnit,
    val recordedAtEpochMs: Long,
    val setsPerformed: Int = 3,
    val repsPerformed: Int = 12,
    val note: String = ""
)

@Entity(tableName = "workout_sessions")
data class WorkoutSessionEntity(
    @PrimaryKey
    val sessionId: String,
    val mode: WorkoutMode,
    val startedAtEpochMs: Long,
    val finishedAtEpochMs: Long,
    val durationSeconds: Long,
    val treadmillIncluded: Boolean = false,
    val treadmillInclinePercent: Int = 15,
    val treadmillSpeedKmh: Double = 4.0,
    val swimLaps: Int = 0,
    val swimMeters: Int = 0,
    val swimStrokes: Int = 0,
    val totalSteps: Int = 0,
    val avgHeartRateBpm: Int = 0,
    val maxHeartRateBpm: Int = 0,
    val totalCaloriesBurned: Double = 0.0,
    val syncedToHealthConnect: Boolean = false,
    // Added in DB v2 (clean non-destructive migration matching MIGRATION_1_2 DEFAULTs)
    @ColumnInfo(defaultValue = "''")
    val splitTag: String = "",
    @ColumnInfo(defaultValue = "0")
    val battleRopesIncluded: Boolean = false,
    @ColumnInfo(defaultValue = "0")
    val battleRopesRounds: Int = 0,
    @ColumnInfo(defaultValue = "'YSK_APP'")
    val source: String = SessionSource.YSK_APP,
    val externalHealthConnectId: String? = null
)

@Entity(
    tableName = "workout_set_logs",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutSessionEntity::class,
            parentColumns = ["sessionId"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["sessionId"]), Index(value = ["exerciseId"])]
)
data class WorkoutSetLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val sessionId: String,
    val exerciseId: String,
    val exerciseName: String,
    val setNumber: Int,
    val targetReps: Int,
    val actualReps: Int,
    val weight: Double,
    val unit: WeightUnit,
    val autoDetected: Boolean = false,
    val completedAtEpochMs: Long
)

/**
 * Tracks imported Google Health Connect session IDs intentionally deleted by the user
 * so subsequent Health Connect syncs never resurrect deleted workouts.
 */
@Entity(tableName = "deleted_external_ids")
data class DeletedExternalWorkoutEntity(
    @PrimaryKey
    val externalId: String,
    val deletedAtEpochMs: Long = System.currentTimeMillis()
)
