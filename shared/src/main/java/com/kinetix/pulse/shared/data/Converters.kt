package com.kinetix.pulse.shared.data

import androidx.room.TypeConverter
import com.kinetix.pulse.shared.model.WeightUnit
import com.kinetix.pulse.shared.model.WorkoutMode

class KinetixTypeConverters {
    @TypeConverter
    fun fromWorkoutMode(mode: WorkoutMode): String = mode.name

    @TypeConverter
    fun toWorkoutMode(raw: String): WorkoutMode = WorkoutMode.valueOf(raw)

    @TypeConverter
    fun fromWeightUnit(unit: WeightUnit): String = unit.name

    @TypeConverter
    fun toWeightUnit(raw: String): WeightUnit = WeightUnit.valueOf(raw)
}
