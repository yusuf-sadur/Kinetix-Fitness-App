package com.kinetix.pulse.shared.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@Database(
    entities = [
        ExerciseEntity::class,
        WeightProgressionEntity::class,
        WorkoutSessionEntity::class,
        WorkoutSetLogEntity::class,
        DeletedExternalWorkoutEntity::class
    ],
    version = 3,
    exportSchema = false
)
@TypeConverters(KinetixTypeConverters::class)
abstract class KinetixDatabase : RoomDatabase() {

    abstract fun kinetixDao(): KinetixDao

    companion object {
        private const val DB_NAME = "kinetix_pulse.db"

        @Volatile
        private var INSTANCE: KinetixDatabase? = null

        /** Non-destructive v1 -> v2 migration preserving all user workout sessions, sets, and weight logs. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE workout_sessions ADD COLUMN splitTag TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE workout_sessions ADD COLUMN battleRopesIncluded INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE workout_sessions ADD COLUMN battleRopesRounds INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE workout_sessions ADD COLUMN source TEXT NOT NULL DEFAULT 'YSK_APP'")
                db.execSQL("ALTER TABLE workout_sessions ADD COLUMN externalHealthConnectId TEXT")
            }
        }

        /** Non-destructive v2 -> v3 migration adding per-exercise hypertrophy rest timers + deleted Health Connect tombstones. */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE exercises ADD COLUMN defaultRestSeconds INTEGER NOT NULL DEFAULT 90")
                // Apply hypertrophy defaults: Compounds = 120s, Heavy Leg Press = 150s, Small Isolations = 75s, Isolations = 90s
                db.execSQL(
                    "UPDATE exercises SET defaultRestSeconds = 120 WHERE id IN " +
                        "('upper_chest_press', 'upper_lat_pulldown', 'upper_seated_row', 'upper_shoulder_press')"
                )
                db.execSQL("UPDATE exercises SET defaultRestSeconds = 150 WHERE id = 'lower_leg_press'")
                db.execSQL(
                    "UPDATE exercises SET defaultRestSeconds = 75 WHERE id IN " +
                        "('upper_lateral_raise', 'upper_hammer_curl')"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `deleted_external_ids` (" +
                        "`externalId` TEXT NOT NULL, " +
                        "`deletedAtEpochMs` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`externalId`))"
                )
            }
        }

        fun getInstance(context: Context): KinetixDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(appContext: Context): KinetixDatabase {
            val seedScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            lateinit var database: KinetixDatabase
            database = Room.databaseBuilder(appContext, KinetixDatabase::class.java, DB_NAME)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .addCallback(
                    object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            seedScope.launch {
                                database.kinetixDao().seedInitialDataIfNeeded()
                            }
                        }
                    }
                )
                .build()
            return database
        }
    }
}
