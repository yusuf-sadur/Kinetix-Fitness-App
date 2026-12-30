package com.kinetix.pulse.shared.model

import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.LocalDate

enum class ScheduleDayStatus {
    DONE,
    TODAY_PENDING,
    MISSED,
    UPCOMING,
    REST_DAY,
    BONUS_DONE
}

data class ScheduledDayPlan(
    val dayOfWeek: DayOfWeek,
    val shortDay: String,
    val fullDay: String,
    val title: String,
    val compactLabel: String,
    val detailSummary: String,
    val primaryMode: WorkoutMode? = null,
    val upperSplit: UpperBodySplit? = null,
    val secondaryMode: WorkoutMode? = null,
    val isRestDay: Boolean = false
)

data class WeeklyDayProgress(
    val date: LocalDate,
    val plan: ScheduledDayPlan,
    val status: ScheduleDayStatus,
    val caloriesLogged: Int = 0,
    val actualModes: Set<WorkoutMode> = emptySet()
)

/**
 * Tracks flexible weekly training quota completion:
 * 2 Upper Body + 2 Lower Body + 1 Cardio/Swim = 5 weekly sessions,
 * regardless of which days the user swaps them onto.
 */
data class WeeklyQuotaProgress(
    val upperCompleted: Int = 0,
    val upperTarget: Int = 2,
    val lowerCompleted: Int = 0,
    val lowerTarget: Int = 2,
    val cardioCompleted: Int = 0,
    val cardioTarget: Int = 1
) {
    val totalCompleted: Int
        get() = upperCompleted.coerceAtMost(upperTarget) +
            lowerCompleted.coerceAtMost(lowerTarget) +
            cardioCompleted.coerceAtMost(cardioTarget)

    val totalTarget: Int
        get() = upperTarget + lowerTarget + cardioTarget

    val isWeeklyGoalMet: Boolean
        get() = totalCompleted >= totalTarget

    fun compactSummary(): String =
        "${upperCompleted.coerceAtMost(upperTarget)}/$upperTarget Upper · " +
            "${lowerCompleted.coerceAtMost(lowerTarget)}/$lowerTarget Lower · " +
            "${cardioCompleted.coerceAtMost(cardioTarget)}/$cardioTarget Cardio"
}

@Serializable
data class ReminderNudgePayload(
    val title: String,
    val body: String,
    val mode: WorkoutMode? = null,
    val splitTag: String = "",
    val sentAtEpochMs: Long = System.currentTimeMillis()
)

/**
 * Fixed weekly training schedule for YSK Fitness:
 * - Monday:    Upper A (Push & Machines)
 * - Tuesday:   Lower Body
 * - Wednesday: Cardio + Battle Ropes OR Swimming
 * - Thursday:  Upper B (Pull & Free-Weight Arms)
 * - Friday:    Lower Body
 * - Sat / Sun: Rest & Active Recovery
 */
object WeeklySchedule {

    val allDays: List<ScheduledDayPlan> = listOf(
        ScheduledDayPlan(
            dayOfWeek = DayOfWeek.MONDAY,
            shortDay = "Mon",
            fullDay = "Monday",
            title = "Upper A",
            compactLabel = "Upper A",
            detailSummary = "Chest Press, Lat Pulldown, Shoulder Press, Lateral Raises, Tricep & Bicep Machine",
            primaryMode = WorkoutMode.UPPER_BODY,
            upperSplit = UpperBodySplit.UPPER_A
        ),
        ScheduledDayPlan(
            dayOfWeek = DayOfWeek.TUESDAY,
            shortDay = "Tue",
            fullDay = "Tuesday",
            title = "Lower Body",
            compactLabel = "Lower",
            detailSummary = "Leg Extension, Leg Curl, Leg Press, Inner Thigh & Seated Ab Crunch",
            primaryMode = WorkoutMode.LOWER_BODY
        ),
        ScheduledDayPlan(
            dayOfWeek = DayOfWeek.WEDNESDAY,
            shortDay = "Wed",
            fullDay = "Wednesday",
            title = "Cardio + Ropes / Swim",
            compactLabel = "Cardio",
            detailSummary = "35m Incline Treadmill + Battle Ropes (opt. Seated Ab Crunch), or 25m Swim",
            primaryMode = WorkoutMode.ONLY_CARDIO,
            secondaryMode = WorkoutMode.CARDIO_SWIMMING
        ),
        ScheduledDayPlan(
            dayOfWeek = DayOfWeek.THURSDAY,
            shortDay = "Thu",
            fullDay = "Thursday",
            title = "Upper B",
            compactLabel = "Upper B",
            detailSummary = "Seated Row, Incline DB Press, Rear Delt, Lateral Raises, DB Bicep & Hammer Curls",
            primaryMode = WorkoutMode.UPPER_BODY,
            upperSplit = UpperBodySplit.UPPER_B
        ),
        ScheduledDayPlan(
            dayOfWeek = DayOfWeek.FRIDAY,
            shortDay = "Fri",
            fullDay = "Friday",
            title = "Lower Body",
            compactLabel = "Lower",
            detailSummary = "Leg Extension, Leg Curl, Leg Press, Inner Thigh & Seated Ab Crunch",
            primaryMode = WorkoutMode.LOWER_BODY
        ),
        ScheduledDayPlan(
            dayOfWeek = DayOfWeek.SATURDAY,
            shortDay = "Sat",
            fullDay = "Saturday",
            title = "Active Recovery",
            compactLabel = "Rest",
            detailSummary = "Recovery day · Walk, stretch, or bonus cardio",
            isRestDay = true
        ),
        ScheduledDayPlan(
            dayOfWeek = DayOfWeek.SUNDAY,
            shortDay = "Sun",
            fullDay = "Sunday",
            title = "Active Recovery",
            compactLabel = "Rest",
            detailSummary = "Recovery day · Rest up for Monday Upper A",
            isRestDay = true
        )
    )

    val trainingDays: List<ScheduledDayPlan> = allDays.filter { !it.isRestDay }

    private val byDay: Map<DayOfWeek, ScheduledDayPlan> = allDays.associateBy { it.dayOfWeek }

    fun forDay(dayOfWeek: DayOfWeek): ScheduledDayPlan = byDay.getValue(dayOfWeek)

    fun forDate(date: LocalDate): ScheduledDayPlan = forDay(date.dayOfWeek)

    fun mondayOfWeek(date: LocalDate): LocalDate =
        date.minusDays((date.dayOfWeek.value - DayOfWeek.MONDAY.value).toLong())

    /**
     * Flexible rotation matching:
     * Marks any scheduled training day `Achieved` whenever ANY scheduled strength/cardio/swim workout
     * is completed on that date (e.g., swapping Lower Body to Thu and Upper B to Fri marks both Achieved
     * instead of Missed), while weekly balance is tracked via [WeeklyQuotaProgress] (2 Upper + 2 Lower + 1 Cardio/Swim).
     */
    fun isPlanAchieved(plan: ScheduledDayPlan, loggedModes: Set<WorkoutMode>): Boolean {
        if (loggedModes.isEmpty()) return false
        if (plan.isRestDay) return true
        return loggedModes.any { mode ->
            mode == WorkoutMode.UPPER_BODY ||
                mode == WorkoutMode.LOWER_BODY ||
                mode == WorkoutMode.ONLY_CARDIO ||
                mode == WorkoutMode.CARDIO_SWIMMING
        }
    }

    /**
     * Computes weekly quota progress (2 Upper + 2 Lower + 1 Cardio/Swim) across a Mon–Sun week.
     * Note: [cardioDedicatedDays] counts dedicated Cardio/Swim/Battle Ropes days (excluding strength-day treadmill warmups).
     */
    fun computeWeeklyQuota(
        upperDays: Int,
        lowerDays: Int,
        cardioDedicatedDays: Int
    ): WeeklyQuotaProgress = WeeklyQuotaProgress(
        upperCompleted = upperDays.coerceAtLeast(0),
        lowerCompleted = lowerDays.coerceAtLeast(0),
        cardioCompleted = cardioDedicatedDays.coerceAtLeast(0)
    )
}
