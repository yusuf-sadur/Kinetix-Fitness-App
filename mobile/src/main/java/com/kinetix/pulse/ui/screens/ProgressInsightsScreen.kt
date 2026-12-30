package com.kinetix.pulse.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kinetix.pulse.shared.data.ExerciseAnatomyCatalog
import com.kinetix.pulse.shared.data.SessionSource
import com.kinetix.pulse.shared.data.WorkoutSessionEntity
import com.kinetix.pulse.shared.data.WorkoutSetLogEntity
import com.kinetix.pulse.shared.logic.CalorieAndTimerEngine
import com.kinetix.pulse.shared.model.UnitFormatter
import com.kinetix.pulse.shared.model.WeightUnit
import com.kinetix.pulse.shared.model.WeeklySchedule
import com.kinetix.pulse.shared.model.WorkoutMode
import com.kinetix.pulse.ui.DayActivitySummary
import com.kinetix.pulse.ui.DayPlanVsActual
import com.kinetix.pulse.ui.ExpressiveModeColors
import com.kinetix.pulse.ui.KinetixMobileUiState
import com.kinetix.pulse.ui.ProgressCategoryFilter
import com.kinetix.pulse.ui.ProgressTimeRange
import com.kinetix.pulse.ui.rememberYskHaptics
import com.kinetix.pulse.ui.TodayPlanOutcome
import com.kinetix.pulse.ui.components.DynamicMuscleHeatmapCard
import com.kinetix.pulse.ui.components.PlanVsActualPanel
import java.text.SimpleDateFormat
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Progress & Training Insights Screen:
 * - Clickable category breakdown: All, Upper Body, Lower Body, Cardio (Treadmill + Battle Ropes), Swimming
 * - Timeframe selector: Day (interactive monthly grid), Week, Month, All Time
 * - Shows every individual training day with full session, set, weight kg (lbs), speed km/h (mph), and HR details
 * - Supports one-tap Health Connect historical sync (deduplicated) + re-tagging imported generic strength workouts
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgressInsightsScreen(
    uiState: KinetixMobileUiState,
    contentPadding: PaddingValues,
    onSelectCategory: (ProgressCategoryFilter) -> Unit,
    onSelectTimeRange: (ProgressTimeRange) -> Unit,
    onStepPeriod: (Long) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onChangeMonth: (Long) -> Unit,
    onJumpToToday: () -> Unit,
    onSyncHealthConnect: () -> Unit,
    onRequestHealthPermissions: () -> Unit,
    onReclassifySession: (String, WorkoutMode) -> Unit,
    onDeleteSession: (String) -> Unit,
    onEditSession: (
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
    ) -> Unit,
    onEditSetLog: (setLogId: Long, actualReps: Int, weight: Double) -> Unit,
    onDeleteSetLog: (setLogId: Long) -> Unit
) {
    val haptics = rememberYskHaptics()
    val category = uiState.progressCategory
    val timeRange = uiState.progressTimeRange
    val month = uiState.selectedCalendarMonth
    val selectedDate = uiState.selectedCalendarDate
    val today = remember { LocalDate.now() }
    val thisMonth = remember(today) { YearMonth.from(today) }
    val thisMonday = remember(today) { WeeklySchedule.mondayOfWeek(today) }
    val selectedWeekStart = remember(selectedDate) { WeeklySchedule.mondayOfWeek(selectedDate) }
    val selectedWeekEnd = remember(selectedWeekStart) { selectedWeekStart.plusDays(6) }
    val zone = remember { ZoneId.systemDefault() }

    var sessionPendingDelete by remember { mutableStateOf<WorkoutSessionEntity?>(null) }
    var selectedDetailDate by remember { mutableStateOf<LocalDate?>(null) }

    val monthFormatter = remember { DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()) }
    val shortMonthFormatter = remember { DateTimeFormatter.ofPattern("MMM", Locale.getDefault()) }
    val shortMonthYearFormatter = remember { DateTimeFormatter.ofPattern("MMM ''yy", Locale.getDefault()) }
    val fullDayFormatter = remember { DateTimeFormatter.ofPattern("EEEE, MMM d, yyyy", Locale.getDefault()) }
    val shortDayFormatter = remember { DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()) }
    val shortDayYearFormatter = remember { DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.getDefault()) }
    val monthDayFormatter = remember { DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()) }
    val weekdayShortFormatter = remember { DateTimeFormatter.ofPattern("EEE", Locale.getDefault()) }

    val exerciseNameById = remember(uiState.allExercises) {
        uiState.allExercises.associate { it.id to it.name }
    }
    val exerciseModeById = remember(uiState.allExercises) {
        uiState.allExercises.associate { it.id to it.mode }
    }

    // Filter activity days strictly for the active timeframe & selected period
    val matchingDaysInRange = remember(
        uiState.activityByDate,
        category,
        timeRange,
        selectedDate,
        selectedWeekStart,
        selectedWeekEnd,
        month
    ) {
        uiState.activityByDate.values
            .filter { day ->
                if (!day.matchesFilter(category)) return@filter false
                when (timeRange) {
                    ProgressTimeRange.DAY -> day.date == selectedDate
                    ProgressTimeRange.WEEK -> !day.date.isBefore(selectedWeekStart) && !day.date.isAfter(selectedWeekEnd)
                    ProgressTimeRange.MONTH -> YearMonth.from(day.date) == month
                    ProgressTimeRange.ALL_TIME -> true
                }
            }
            .sortedByDescending { it.date }
    }

    val rangeFilteredStats = remember(matchingDaysInRange, category, exerciseModeById) {
        var totalKcal = 0
        var totalDurationSec = 0L
        var totalSets = 0
        var totalSwimMeters = 0
        var totalSwimLaps = 0
        var totalRopesRounds = 0
        matchingDaysInRange.forEach { day ->
            val relevantSessions = filterSessionsForCategory(day, category)
            val relevantLogs = filterLogsForCategory(day, category, exerciseModeById)
            totalKcal += relevantSessions.sumOf { it.totalCaloriesBurned }.roundToInt()
            totalDurationSec += relevantSessions.sumOf { it.durationSeconds }
            totalSets += relevantLogs.size
            totalSwimMeters += relevantSessions.sumOf { it.swimMeters }
            totalSwimLaps += relevantSessions.sumOf { it.swimLaps }
            totalRopesRounds += relevantSessions.sumOf { it.battleRopesRounds }
        }
        RangeStats(
            daysCount = matchingDaysInRange.size,
            totalKcal = totalKcal,
            totalDurationSec = totalDurationSec,
            totalSets = totalSets,
            totalSwimMeters = totalSwimMeters,
            totalSwimLaps = totalSwimLaps,
            totalRopesRounds = totalRopesRounds
        )
    }

    val periodTitle = remember(timeRange, selectedDate, selectedWeekStart, selectedWeekEnd, month, today) {
        when (timeRange) {
            ProgressTimeRange.DAY -> when (selectedDate) {
                today -> "Today · ${selectedDate.format(shortDayFormatter)}"
                today.minusDays(1) -> "Yesterday · ${selectedDate.format(shortDayFormatter)}"
                else -> if (selectedDate.year == today.year) {
                    selectedDate.format(shortDayFormatter)
                } else {
                    selectedDate.format(shortDayYearFormatter)
                }
            }
            ProgressTimeRange.WEEK -> {
                val startText = selectedWeekStart.format(monthDayFormatter)
                val endText = if (selectedWeekStart.month == selectedWeekEnd.month) {
                    "${selectedWeekEnd.dayOfMonth}"
                } else {
                    selectedWeekEnd.format(monthDayFormatter)
                }
                if (selectedWeekEnd.year != today.year) {
                    "$startText – $endText, ${selectedWeekEnd.year}"
                } else {
                    "$startText – $endText"
                }
            }
            ProgressTimeRange.MONTH -> month.format(monthFormatter)
            ProgressTimeRange.ALL_TIME -> "All Time"
        }
    }

    val isCurrentPeriod = when (timeRange) {
        ProgressTimeRange.DAY -> selectedDate == today
        ProgressTimeRange.WEEK -> selectedWeekStart == thisMonday
        ProgressTimeRange.MONTH -> month == thisMonth
        ProgressTimeRange.ALL_TIME -> true
    }

    val canStepForward = when (timeRange) {
        ProgressTimeRange.DAY -> selectedDate.isBefore(today)
        ProgressTimeRange.WEEK -> selectedWeekStart.isBefore(thisMonday)
        ProgressTimeRange.MONTH -> month.isBefore(thisMonth)
        ProgressTimeRange.ALL_TIME -> false
    }

    val jumpResetLabel = when (timeRange) {
        ProgressTimeRange.DAY -> "Today"
        ProgressTimeRange.WEEK -> "This Week"
        ProgressTimeRange.MONTH -> "This Month"
        ProgressTimeRange.ALL_TIME -> ""
    }

    // Build accurate time-axis chart buckets for the active timeframe
    val chartData = remember(
        uiState.activityByDate,
        uiState.todayCaloriesLogged,
        category,
        timeRange,
        selectedDate,
        selectedWeekStart,
        selectedWeekEnd,
        month,
        today,
        thisMonth,
        zone
    ) {
        buildPeriodChartData(
            timeRange = timeRange,
            category = category,
            activityByDate = uiState.activityByDate,
            today = today,
            thisMonth = thisMonth,
            selectedDate = selectedDate,
            selectedWeekStart = selectedWeekStart,
            selectedMonth = month,
            todayCaloriesLogged = uiState.todayCaloriesLogged,
            zone = zone,
            weekdayFmt = weekdayShortFormatter,
            shortDayFmt = shortDayFormatter,
            monthDayFmt = monthDayFormatter,
            monthFmt = monthFormatter,
            shortMonthFmt = shortMonthFormatter,
            shortMonthYearFmt = shortMonthYearFormatter
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 12.dp,
                bottom = contentPadding.calculateBottomPadding() + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
        // Header + Health Connect Sync Pill
        item(key = "progress_header", contentType = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "ANALYTICS & HISTORY",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Progress",
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                AssistChip(
                    onClick = {
                        haptics.tap()
                        if (uiState.healthSnapshot.hasPermissions) onSyncHealthConnect()
                        else onRequestHealthPermissions()
                    },
                    shape = CircleShape,
                    leadingIcon = {
                        if (uiState.isSyncingHealthConnect) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(15.dp))
                        }
                    },
                    label = {
                        Text(if (uiState.healthSnapshot.hasPermissions) "Sync" else "Connect Health")
                    }
                )
            }
        }

        if (uiState.healthSyncStatusText != null) {
            item(key = "sync_status_banner") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Text(
                        text = uiState.healthSyncStatusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }

        // Clickable Category Filter Chips (All, Upper Body, Lower Body, Cardio, Swim)
        item(key = "category_chips") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(end = 16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(ProgressCategoryFilter.entries) { filter ->
                    FilterChip(
                        selected = filter == category,
                        onClick = {
                            haptics.tabSelect()
                            onSelectCategory(filter)
                        },
                        shape = CircleShape,
                        label = {
                            Text(
                                text = filter.label,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                }
            }
        }

        // Timeframe Selector: Day / Week / Month / All Time
        item(key = "timeframe_selector") {
            val ranges = ProgressTimeRange.entries
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                ranges.forEachIndexed { idx, range ->
                    SegmentedButton(
                        selected = range == timeRange,
                        onClick = {
                            haptics.tabSelect()
                            onSelectTimeRange(range)
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = ranges.size),
                        label = { Text(range.label) }
                    )
                }
            }
        }

        // Top Period Navigator (< Day / Week / Month >) right above the chart!
        if (timeRange != ProgressTimeRange.ALL_TIME) {
            item(key = "period_navigator") {
                PeriodNavigatorBar(
                    title = periodTitle,
                    subtitle = when {
                        timeRange == ProgressTimeRange.WEEK && isCurrentPeriod -> "This Week · Mon–Sun"
                        timeRange == ProgressTimeRange.WEEK -> "Mon–Sun"
                        timeRange == ProgressTimeRange.MONTH && isCurrentPeriod -> "This Month"
                        else -> null
                    },
                    showJumpButton = !isCurrentPeriod,
                    jumpLabel = jumpResetLabel,
                    canStepForward = canStepForward,
                    onPrevious = {
                        haptics.tick()
                        onStepPeriod(-1)
                    },
                    onNext = {
                        haptics.tick()
                        onStepPeriod(1)
                    },
                    onJumpToCurrent = {
                        haptics.tabSelect()
                        onJumpToToday()
                    }
                )
            }
        }

        // Unified Time-Scaled Calorie Burn & Range Chart Card
        item(key = "calorie_tracking_card", contentType = "calorie_card") {
            val todayInSelectedRange = when (timeRange) {
                ProgressTimeRange.DAY -> selectedDate == today
                ProgressTimeRange.WEEK -> !today.isBefore(selectedWeekStart) && !today.isAfter(selectedWeekEnd)
                ProgressTimeRange.MONTH -> month == thisMonth
                ProgressTimeRange.ALL_TIME -> true
            }
            val includeTodayEnergyFallback = category == ProgressCategoryFilter.ALL &&
                todayInSelectedRange &&
                uiState.todayCaloriesLogged > 0 &&
                matchingDaysInRange.none { it.date == today }

            val effectiveTotalKcal = when {
                timeRange == ProgressTimeRange.DAY && selectedDate == today && category == ProgressCategoryFilter.ALL ->
                    maxOf(rangeFilteredStats.totalKcal, uiState.todayCaloriesLogged)
                includeTodayEnergyFallback ->
                    rangeFilteredStats.totalKcal + uiState.todayCaloriesLogged
                else ->
                    rangeFilteredStats.totalKcal
            }

            val dayActiveGoal = remember(selectedDate, uiState.activityByDate, uiState.allExercises, uiState.userProfile) {
                uiState.planVsActualForDate(selectedDate).activeEnergyGoalKcal
            }

            val subtitleLine = when (timeRange) {
                ProgressTimeRange.DAY -> {
                    val goalPct = if (dayActiveGoal > 0) {
                        ((effectiveTotalKcal.toDouble() / dayActiveGoal.toDouble()) * 100.0).roundToInt()
                    } else 0
                    if (category == ProgressCategoryFilter.ALL) {
                        "Goal ${String.format(Locale.US, "%,d", dayActiveGoal)} kcal ($goalPct%)" +
                            if (rangeFilteredStats.totalDurationSec > 0L) {
                                " · ${CalorieAndTimerEngine.formatTimer(rangeFilteredStats.totalDurationSec)}"
                            } else ""
                    } else if (rangeFilteredStats.totalDurationSec > 0L) {
                        "Active workout time · ${CalorieAndTimerEngine.formatTimer(rangeFilteredStats.totalDurationSec)}"
                    } else {
                        "Hourly workout burn · 12a – 12a"
                    }
                }
                else -> {
                    val activeDays = rangeFilteredStats.daysCount + if (includeTodayEnergyFallback) 1 else 0
                    val avgPerDay = if (activeDays > 0) {
                        (effectiveTotalKcal.toDouble() / activeDays.toDouble()).roundToInt()
                    } else 0
                    if (avgPerDay > 0) "Avg $avgPerDay kcal / active day" else chartData.rangeCaption
                }
            }

            val firstMetricLabel = if (timeRange == ProgressTimeRange.DAY) "Duration" else "Workout Days"
            val firstMetricValue = if (timeRange == ProgressTimeRange.DAY) {
                if (rangeFilteredStats.totalDurationSec > 0L) {
                    CalorieAndTimerEngine.formatTimer(rangeFilteredStats.totalDurationSec)
                } else "0:00"
            } else {
                "${rangeFilteredStats.daysCount}"
            }

            val secondMetricLabel = when (category) {
                ProgressCategoryFilter.SWIMMING -> "Distance"
                ProgressCategoryFilter.CARDIO -> "Ropes Rds"
                else -> "Sets"
            }
            val secondMetricValue = when (category) {
                ProgressCategoryFilter.SWIMMING -> "${rangeFilteredStats.totalSwimMeters} m"
                ProgressCategoryFilter.CARDIO -> "${rangeFilteredStats.totalRopesRounds}"
                else -> "${rangeFilteredStats.totalSets}"
            }

            val thirdMetricLabel = when {
                category == ProgressCategoryFilter.SWIMMING -> "Laps"
                timeRange == ProgressTimeRange.DAY -> "Steps Today"
                else -> "Total Time"
            }
            val thirdMetricValue = when {
                category == ProgressCategoryFilter.SWIMMING -> "${rangeFilteredStats.totalSwimLaps}"
                timeRange == ProgressTimeRange.DAY -> if (selectedDate == today) {
                    String.format(Locale.US, "%,d", uiState.todayStepsLogged)
                } else {
                    val daySteps = uiState.activityByDate[selectedDate]?.sessions?.sumOf { it.totalSteps } ?: 0
                    String.format(Locale.US, "%,d", daySteps)
                }
                else -> CalorieAndTimerEngine.formatTimer(rangeFilteredStats.totalDurationSec)
            }

            CalorieBurnTrendCard(
                timeRange = timeRange,
                periodKey = "$timeRange|$periodTitle|$category",
                headerBadge = if (timeRange == ProgressTimeRange.ALL_TIME) {
                    chartData.rangeCaption
                } else {
                    "Week ${uiState.weeklyAchievedCount}/${uiState.weeklyTrainingTotal}"
                },
                totalKcal = effectiveTotalKcal,
                subtitleLine = subtitleLine,
                chartData = chartData,
                firstMetricLabel = firstMetricLabel,
                firstMetricValue = firstMetricValue,
                secondMetricLabel = secondMetricLabel,
                secondMetricValue = secondMetricValue,
                thirdMetricLabel = thirdMetricLabel,
                thirdMetricValue = thirdMetricValue
            )
        }

        // DAY MODE: Planned vs Actual for selected date + Workouts + Monthly Calendar Picker
        if (timeRange == ProgressTimeRange.DAY) {
            item(key = "selected_day_plan_vs_actual") {
                val selectedDayPlanVsActual = remember(selectedDate, uiState.activityByDate, uiState.allExercises, uiState.userProfile) {
                    uiState.planVsActualForDate(selectedDate)
                }
                val selectedDayAccent = selectedDayPlanVsActual.plan.primaryMode
                    ?.let { ExpressiveModeColors.forMode(it) }
                    ?: MaterialTheme.colorScheme.primary
                PlanVsActualPanel(
                    item = selectedDayPlanVsActual,
                    accent = selectedDayAccent,
                    today = today
                )
            }

            val selectedActivity = uiState.activityByDate[selectedDate]
                ?.takeIf { it.matchesFilter(category) }

            item(key = "selected_day_title") {
                Text(
                    text = selectedDate.format(fullDayFormatter),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            if (selectedActivity == null) {
                item(key = "empty_selected_day") {
                    EmptyActivityCard(
                        title = "Rest Day",
                        subtitle = "No ${category.label.lowercase()} workouts logged on this date."
                    )
                }
            } else {
                item(key = "selected_day_card") {
                    IndividualDayBreakdownCard(
                        day = selectedActivity,
                        dateLabel = selectedDate.format(shortDayFormatter),
                        category = category,
                        exerciseModeById = exerciseModeById,
                        onOpenDetails = {
                            haptics.tap()
                            selectedDetailDate = selectedActivity.date
                        }
                    )
                }
            }

            item(key = "day_grid") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(26.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    haptics.tick()
                                    onChangeMonth(-1)
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous month", modifier = Modifier.size(20.dp))
                            }
                            Text(
                                text = month.format(monthFormatter),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(
                                onClick = {
                                    haptics.tick()
                                    onChangeMonth(1)
                                },
                                enabled = month.isBefore(thisMonth),
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.ChevronRight, contentDescription = "Next month", modifier = Modifier.size(20.dp))
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth()) {
                            listOf("M", "T", "W", "T", "F", "S", "S").forEach { d ->
                                Text(
                                    text = d,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        val cells = remember(month) { buildMonthGridCells(month) }
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            cells.chunked(7).forEach { week ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    week.forEach { date ->
                                        if (date == null) {
                                            Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                                        } else {
                                            val daySummary = uiState.activityByDate[date]
                                                ?.takeIf { it.matchesFilter(category) }
                                            val isFuture = date.isAfter(today)
                                            DayCell(
                                                date = date,
                                                isToday = date == today,
                                                isSelected = date == selectedDate,
                                                isFuture = isFuture,
                                                activity = daySummary,
                                                modifier = Modifier.weight(1f),
                                                onClick = {
                                                    if (!isFuture) {
                                                        haptics.tick()
                                                        onSelectDate(date)
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            LegendItem("Upper", ExpressiveModeColors.UpperBody)
                            LegendItem("Lower", ExpressiveModeColors.LowerBody)
                            LegendItem("Cardio", ExpressiveModeColors.OnlyCardio)
                            LegendItem("Swim", ExpressiveModeColors.Swimming)
                        }
                    }
                }
            }
        } else {
            // WEEK MODE: Full 7-day Planned vs Actual Calories & Status Comparison!
            if (timeRange == ProgressTimeRange.WEEK) {
                item(key = "weekly_plan_vs_actual") {
                    val weekPlanItems = remember(selectedWeekStart, uiState.activityByDate, uiState.allExercises, uiState.userProfile) {
                        (0L..6L).map { offset ->
                            uiState.planVsActualForDate(selectedWeekStart.plusDays(offset))
                        }
                    }
                    WeeklyPlanVsActualCard(
                        weekItems = weekPlanItems,
                        today = today,
                        onInspectDay = { date ->
                            if (!date.isAfter(today)) {
                                haptics.tabSelect()
                                onSelectDate(date)
                                onSelectTimeRange(ProgressTimeRange.DAY)
                            }
                        }
                    )
                }
            }

            // WEEK / MONTH / ALL-TIME MODE: Individual Day-by-Day Breakdown for Selected Period & Category!
            item(key = "list_heading") {
                val heading = when (timeRange) {
                    ProgressTimeRange.WEEK -> "$periodTitle · ${category.label}"
                    ProgressTimeRange.MONTH -> "${month.format(monthFormatter)} · ${category.label}"
                    ProgressTimeRange.ALL_TIME -> "All-Time Days · ${category.label}"
                    ProgressTimeRange.DAY -> ""
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = heading,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = CalorieAndTimerEngine.formatTimer(rangeFilteredStats.totalDurationSec),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (matchingDaysInRange.isEmpty()) {
                item(key = "empty_range") {
                    EmptyActivityCard(
                        title = "No ${category.label} Workouts",
                        subtitle = "No ${category.label.lowercase()} sessions logged during $periodTitle."
                    )
                }
            } else {
                items(matchingDaysInRange, key = { it.date.toString() }) { daySummary ->
                    IndividualDayBreakdownCard(
                        day = daySummary,
                        dateLabel = daySummary.date.format(fullDayFormatter),
                        category = category,
                        exerciseModeById = exerciseModeById,
                        onOpenDetails = {
                            haptics.tap()
                            selectedDetailDate = daySummary.date
                        }
                    )
                }
            }
            }
        }

        // Solid top status-bar scrim so scrolling Progress content never overlaps Android status bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsTopHeight(WindowInsets.statusBars)
                .background(MaterialTheme.colorScheme.background)
                .align(Alignment.TopCenter)
        )
    }

    // Full Workout Day Details Popup when clicking any Progress card
    val detailDaySummary = selectedDetailDate?.let { d ->
        uiState.activityByDate[d]?.takeIf { it.matchesFilter(category) }
    }
    if (detailDaySummary != null) {
        WorkoutDayDetailsDialog(
            day = detailDaySummary,
            dateLabel = detailDaySummary.date.format(fullDayFormatter),
            category = category,
            exerciseNameById = exerciseNameById,
            exerciseModeById = exerciseModeById,
            deletingSessionIds = uiState.deletingSessionIds,
            onReclassifySession = onReclassifySession,
            onEditSession = onEditSession,
            onEditSetLog = onEditSetLog,
            onDeleteSetLog = onDeleteSetLog,
            onRequestDeleteSession = { sessionPendingDelete = it },
            onDismiss = { selectedDetailDate = null }
        )
    }

    sessionPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { sessionPendingDelete = null },
            title = { Text("Delete Workout?") },
            text = {
                Text(
                    "Remove ${target.mode.displayName} (${target.totalCaloriesBurned.roundToInt()} kcal) from YSK Fitness? This cannot be undone."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptics.destructive()
                        val id = target.sessionId
                        sessionPendingDelete = null
                        onDeleteSession(id)
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        haptics.tap()
                        sessionPendingDelete = null
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun IndividualDayBreakdownCard(
    day: DayActivitySummary,
    dateLabel: String,
    category: ProgressCategoryFilter,
    exerciseModeById: Map<String, WorkoutMode>,
    onOpenDetails: () -> Unit
) {
    val sessions = filterSessionsForCategory(day, category)
    val setLogs = filterLogsForCategory(day, category, exerciseModeById)
    val totalKcal = sessions.sumOf { it.totalCaloriesBurned }.roundToInt()
    val uniqueExercisesCount = setLogs.map { it.exerciseId }.distinct().size

    Card(
        onClick = onOpenDetails,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (totalKcal > 0) {
                        Text(
                            text = "$totalKcal kcal",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = "View details",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (sessions.isNotEmpty()) {
                sessions.forEach { session ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(ExpressiveModeColors.forMode(session.mode))
                            )
                            val splitText = when (session.splitTag) {
                                "UPPER_A" -> " · Upper A"
                                "UPPER_B" -> " · Upper B"
                                "CUSTOM" -> " · Custom"
                                else -> ""
                            }
                            Column {
                                Text(
                                    text = "${session.mode.displayName}$splitText",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val compactStats = buildList {
                                    add(CalorieAndTimerEngine.formatTimer(session.durationSeconds))
                                    if (session.treadmillIncluded) add("Incline")
                                    if (session.battleRopesIncluded) add("Ropes (${session.battleRopesRounds}r)")
                                    if (session.mode == WorkoutMode.CARDIO_SWIMMING || session.swimMeters > 0 || session.swimLaps > 0) {
                                        add("${session.swimMeters}m (${session.swimLaps} laps)")
                                        if (session.swimStrokes > 0) add("${session.swimStrokes} strokes")
                                    }
                                    if (session.avgHeartRateBpm > 0) add("${session.avgHeartRateBpm} bpm")
                                }.joinToString(" · ")
                                Text(
                                    text = compactStats,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                text = if (session.source == SessionSource.HEALTH_CONNECT) "Google Health" else "YSK",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            val footerSummary = buildString {
                if (setLogs.isNotEmpty()) {
                    append("$uniqueExercisesCount exercises · ${setLogs.size} sets logged · ")
                }
                append("Tap for full details")
            }
            Text(
                text = footerSummary,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun SwimDetailMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkoutDayDetailsDialog(
    day: DayActivitySummary,
    dateLabel: String,
    category: ProgressCategoryFilter,
    exerciseNameById: Map<String, String>,
    exerciseModeById: Map<String, WorkoutMode>,
    deletingSessionIds: Set<String>,
    onReclassifySession: (String, WorkoutMode) -> Unit,
    onEditSession: (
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
    ) -> Unit,
    onEditSetLog: (setLogId: Long, actualReps: Int, weight: Double) -> Unit,
    onDeleteSetLog: (setLogId: Long) -> Unit,
    onRequestDeleteSession: (WorkoutSessionEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val sessions = filterSessionsForCategory(day, category)
    val setLogs = filterLogsForCategory(day, category, exerciseModeById)
    val progressions = day.progressions.filter { p ->
        val mode = exerciseModeById[p.exerciseId]
        when (category) {
            ProgressCategoryFilter.ALL -> true
            ProgressCategoryFilter.UPPER_BODY -> mode == WorkoutMode.UPPER_BODY
            ProgressCategoryFilter.LOWER_BODY -> mode == WorkoutMode.LOWER_BODY
            else -> false
        }
    }
    val actualActivation = remember(sessions, setLogs, progressions) {
        ExerciseAnatomyCatalog.computeActualMusclesWorked(
            sessions = sessions,
            setLogs = setLogs,
            progressions = progressions
        )
    }
    val totalKcal = sessions.sumOf { it.totalCaloriesBurned }.roundToInt()
    val totalDurSec = sessions.sumOf { it.durationSeconds }
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    var editingSession by remember { mutableStateOf<WorkoutSessionEntity?>(null) }
    var editingSetLog by remember { mutableStateOf<WorkoutSetLogEntity?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                if (totalKcal > 0 || totalDurSec > 0L) {
                    Text(
                        text = buildList {
                            if (totalKcal > 0) add("$totalKcal kcal burned")
                            if (totalDurSec > 0L) add(CalorieAndTimerEngine.formatTimer(totalDurSec))
                            if (setLogs.isNotEmpty()) add("${setLogs.size} sets")
                        }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Dynamic 3D Anatomical Muscle Heatmap of ACTUAL muscles worked (exercises + cardio/walk/swim)
                Text(
                    text = "MUSCLES ACTUALLY WORKED",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                DynamicMuscleHeatmapCard(
                    activation = actualActivation,
                    emptyHint = "No logged exercises or cardio detected for this filter."
                )

                HorizontalDivider()

                // Full Session Breakdown
                sessions.forEach { session ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(ExpressiveModeColors.forMode(session.mode))
                                    )
                                    val splitText = when (session.splitTag) {
                                        "UPPER_A" -> " · Upper A"
                                        "UPPER_B" -> " · Upper B"
                                        "CUSTOM" -> " · Custom"
                                        else -> ""
                                    }
                                    Text(
                                        text = "${session.mode.displayName}$splitText",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surfaceContainer
                                    ) {
                                        Text(
                                            text = if (session.source == SessionSource.HEALTH_CONNECT) "Google Health" else "YSK",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { editingSession = session },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = "Edit workout",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    val isDeleting = session.sessionId in deletingSessionIds
                                    IconButton(
                                        onClick = { onRequestDeleteSession(session) },
                                        enabled = !isDeleting,
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        if (isDeleting) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(14.dp),
                                                strokeWidth = 2.dp,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = "Delete workout",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            val timeRangeText = "${timeFormat.format(Date(session.startedAtEpochMs))} – ${timeFormat.format(Date(session.finishedAtEpochMs))}"
                            Text(
                                text = "$timeRangeText · ${CalorieAndTimerEngine.formatTimer(session.durationSeconds)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            val metricsLine = buildList {
                                if (session.totalCaloriesBurned > 0) add("${session.totalCaloriesBurned.roundToInt()} kcal")
                                if (session.avgHeartRateBpm > 0) add("Avg ${session.avgHeartRateBpm} bpm")
                                if (session.maxHeartRateBpm > 0) add("Max ${session.maxHeartRateBpm} bpm")
                                if (session.totalSteps > 0) add("${session.totalSteps} steps")
                            }.joinToString(" · ")
                            if (metricsLine.isNotBlank()) {
                                Text(
                                    text = metricsLine,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            if (session.treadmillIncluded) {
                                val treadText = if (session.treadmillInclinePercent > 0 && session.treadmillSpeedKmh > 0.0) {
                                    "Treadmill: ${session.treadmillInclinePercent}% incline · ${UnitFormatter.formatSpeedDual(session.treadmillSpeedKmh)}"
                                } else {
                                    "Treadmill / Walk completed"
                                }
                                Text(
                                    text = treadText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (session.battleRopesIncluded) {
                                Text(
                                    text = "Battle Ropes: ${session.battleRopesRounds} HIIT rounds",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (session.mode == WorkoutMode.CARDIO_SWIMMING ||
                                session.swimMeters > 0 ||
                                session.swimLaps > 0 ||
                                session.swimStrokes > 0
                            ) {
                                val pacePer100m = if (session.swimMeters > 0 && session.durationSeconds > 0L) {
                                    val secPer100 = ((session.durationSeconds.toDouble() / session.swimMeters.toDouble()) * 100.0)
                                        .roundToInt()
                                        .coerceAtLeast(1)
                                    "${CalorieAndTimerEngine.formatTimer(secPer100.toLong())} /100m"
                                } else {
                                    "--"
                                }
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(
                                        1.dp,
                                        ExpressiveModeColors.Swimming.copy(alpha = 0.35f)
                                    )
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "SWIMMING BREAKDOWN · 25M POOL",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ExpressiveModeColors.Swimming
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            SwimDetailMetric("Distance", "${session.swimMeters} m", Modifier.weight(1f))
                                            SwimDetailMetric("Laps", "${session.swimLaps}", Modifier.weight(1f))
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            if (session.swimStrokes > 0) {
                                                SwimDetailMetric("Strokes", "${session.swimStrokes}", Modifier.weight(1f))
                                            } else {
                                                SwimDetailMetric("Pool Length", "25 m", Modifier.weight(1f))
                                            }
                                            SwimDetailMetric("Avg Pace", pacePer100m, Modifier.weight(1f))
                                        }
                                    }
                                }
                            }

                            // One-tap re-tag for imported generic Google Health strength workouts (Upper <-> Lower)
                            if (session.source == SessionSource.HEALTH_CONNECT &&
                                (session.mode == WorkoutMode.UPPER_BODY || session.mode == WorkoutMode.LOWER_BODY)
                            ) {
                                val altMode = if (session.mode == WorkoutMode.UPPER_BODY) {
                                    WorkoutMode.LOWER_BODY
                                } else {
                                    WorkoutMode.UPPER_BODY
                                }
                                TextButton(
                                    onClick = { onReclassifySession(session.sessionId, altMode) },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                ) {
                                    Text(
                                        text = "Re-tag as ${altMode.displayName}",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }
                }

                // Detailed Exercise-by-Exercise Set Breakdown (tap any set to edit or undo)
                val groupedSets = setLogs.groupBy { it.exerciseName }
                if (groupedSets.isNotEmpty()) {
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Exercises & Sets",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Tap a set to edit / undo",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        groupedSets.forEach { (exerciseName, logs) ->
                            val topWeight = logs.maxByOrNull { it.weight }
                            val avgReps = logs.map { it.actualReps }.average().roundToInt()
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = exerciseName,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        Text(
                                            text = "${logs.size}×$avgReps",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    topWeight?.let {
                                        Text(
                                            text = "Top weight: ${it.unit.format(it.weight)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        logs.sortedBy { it.setNumber }.forEach { log ->
                                            val weightCompact = if (log.weight > 0.0) {
                                                " · ${if (log.weight % 1.0 == 0.0) log.weight.toInt().toString() else log.weight.toString()}${log.unit.symbol}"
                                            } else ""
                                            Surface(
                                                onClick = { editingSetLog = log },
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                border = BorderStroke(
                                                    1.dp,
                                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                                )
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Text(
                                                        text = "S${log.setNumber}: ${log.actualReps}r$weightCompact",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Icon(
                                                        imageVector = Icons.Rounded.Edit,
                                                        contentDescription = "Edit set",
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else if (progressions.isNotEmpty()) {
                    HorizontalDivider()
                    Text(
                        text = "Weight Logs",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        progressions.forEach { entry ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = exerciseNameById[entry.exerciseId] ?: entry.exerciseId,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = "${entry.setsPerformed}×${entry.repsPerformed} · ${entry.unit.format(entry.weight)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Close")
            }
        }
    )

    editingSession?.let { target ->
        EditSavedWorkoutDialog(
            session = target,
            onSave = { mode, splitTag, durSec, kcal, tread, ropes, ropesRounds, swimM, swimLaps, swimStrokes ->
                onEditSession(
                    target.sessionId,
                    mode,
                    splitTag,
                    durSec,
                    kcal,
                    tread,
                    ropes,
                    ropesRounds,
                    swimM,
                    swimLaps,
                    swimStrokes
                )
                editingSession = null
            },
            onDismiss = { editingSession = null }
        )
    }

    editingSetLog?.let { targetSet ->
        EditSavedSetDialog(
            log = targetSet,
            onSave = { reps, weight ->
                onEditSetLog(targetSet.id, reps, weight)
                editingSetLog = null
            },
            onUndoDelete = {
                onDeleteSetLog(targetSet.id)
                editingSetLog = null
            },
            onDismiss = { editingSetLog = null }
        )
    }
}

@Composable
private fun EditSavedSetDialog(
    log: WorkoutSetLogEntity,
    onSave: (reps: Int, weight: Double) -> Unit,
    onUndoDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    var reps by remember(log.id) { mutableStateOf(log.actualReps.coerceAtLeast(1)) }
    var weight by remember(log.id) { mutableStateOf(log.weight.coerceAtLeast(0.0)) }
    val step = if (log.unit == WeightUnit.KG) 2.5 else 5.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Edit Set ${log.setNumber}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = log.exerciseName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ProgressStepperRow(
                    label = "Reps",
                    valueText = "$reps reps",
                    onDecrement = { reps = (reps - 1).coerceAtLeast(1) },
                    onIncrement = { reps = (reps + 1).coerceAtMost(100) }
                )
                ProgressStepperRow(
                    label = "Weight (${log.unit.symbol})",
                    valueText = log.unit.format(weight),
                    onDecrement = {
                        weight = ((weight - step).coerceAtLeast(0.0) * 2.0).roundToInt() / 2.0
                    },
                    onIncrement = {
                        weight = ((weight + step).coerceAtMost(500.0) * 2.0).roundToInt() / 2.0
                    }
                )
                OutlinedButton(
                    onClick = onUndoDelete,
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Undo,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Undo / Remove Set", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(reps, weight) }) {
                Text("Save Set")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditSavedWorkoutDialog(
    session: WorkoutSessionEntity,
    onSave: (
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
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var mode by remember(session.sessionId) { mutableStateOf(session.mode) }
    var splitTag by remember(session.sessionId) { mutableStateOf(session.splitTag) }
    var durationMin by remember(session.sessionId) {
        mutableStateOf((session.durationSeconds / 60L).toInt().coerceAtLeast(1))
    }
    var calories by remember(session.sessionId) {
        mutableStateOf(session.totalCaloriesBurned.roundToInt().coerceAtLeast(0))
    }
    var treadmillIncluded by remember(session.sessionId) { mutableStateOf(session.treadmillIncluded) }
    var battleRopesIncluded by remember(session.sessionId) { mutableStateOf(session.battleRopesIncluded) }
    var battleRopesRounds by remember(session.sessionId) {
        mutableStateOf(session.battleRopesRounds.coerceAtLeast(if (session.battleRopesIncluded) 1 else 0))
    }
    var swimMeters by remember(session.sessionId) { mutableStateOf(session.swimMeters.coerceAtLeast(0)) }
    var swimLaps by remember(session.sessionId) { mutableStateOf(session.swimLaps.coerceAtLeast(0)) }
    var swimStrokes by remember(session.sessionId) { mutableStateOf(session.swimStrokes.coerceAtLeast(0)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Edit Workout",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Workout Type",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        WorkoutMode.UPPER_BODY,
                        WorkoutMode.LOWER_BODY,
                        WorkoutMode.ONLY_CARDIO,
                        WorkoutMode.CARDIO_SWIMMING
                    ).forEach { candidate ->
                        FilterChip(
                            selected = mode == candidate,
                            onClick = {
                                mode = candidate
                                if (candidate != WorkoutMode.UPPER_BODY && splitTag in setOf("UPPER_A", "UPPER_B")) {
                                    splitTag = ""
                                }
                            },
                            label = { Text(candidate.displayName) }
                        )
                    }
                }

                if (mode == WorkoutMode.UPPER_BODY || splitTag == "CUSTOM") {
                    Text(
                        text = "Split / Tag",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            "" to "Standard",
                            "UPPER_A" to "Upper A",
                            "UPPER_B" to "Upper B",
                            "CUSTOM" to "Custom"
                        ).forEach { (tag, label) ->
                            FilterChip(
                                selected = splitTag == tag,
                                onClick = { splitTag = tag },
                                label = { Text(label) }
                            )
                        }
                    }
                }

                ProgressStepperRow(
                    label = "Duration",
                    valueText = "$durationMin min",
                    onDecrement = { durationMin = (durationMin - 5).coerceAtLeast(1) },
                    onIncrement = { durationMin = (durationMin + 5).coerceAtMost(300) },
                    fineDecrement = { durationMin = (durationMin - 1).coerceAtLeast(1) },
                    fineIncrement = { durationMin = (durationMin + 1).coerceAtMost(300) }
                )

                ProgressStepperRow(
                    label = "Active Energy",
                    valueText = "$calories kcal",
                    onDecrement = { calories = (calories - 25).coerceAtLeast(0) },
                    onIncrement = { calories = (calories + 25).coerceAtMost(5000) },
                    fineDecrement = { calories = (calories - 5).coerceAtLeast(0) },
                    fineIncrement = { calories = (calories + 5).coerceAtMost(5000) }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Treadmill / Incline Walk",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Switch(
                        checked = treadmillIncluded,
                        onCheckedChange = { treadmillIncluded = it }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Battle Ropes HIIT",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Switch(
                        checked = battleRopesIncluded,
                        onCheckedChange = { checked ->
                            battleRopesIncluded = checked
                            if (checked && battleRopesRounds == 0) battleRopesRounds = 6
                        }
                    )
                }

                if (battleRopesIncluded) {
                    ProgressStepperRow(
                        label = "Battle Ropes Rounds",
                        valueText = "$battleRopesRounds rounds",
                        onDecrement = { battleRopesRounds = (battleRopesRounds - 1).coerceAtLeast(1) },
                        onIncrement = { battleRopesRounds = (battleRopesRounds + 1).coerceAtMost(30) }
                    )
                }

                if (mode == WorkoutMode.CARDIO_SWIMMING || swimMeters > 0 || swimLaps > 0) {
                    HorizontalDivider()
                    Text(
                        text = "Swimming Stats",
                        style = MaterialTheme.typography.labelMedium,
                        color = ExpressiveModeColors.Swimming
                    )
                    ProgressStepperRow(
                        label = "Distance",
                        valueText = "$swimMeters m",
                        onDecrement = {
                            swimMeters = (swimMeters - 25).coerceAtLeast(0)
                            swimLaps = swimMeters / 25
                        },
                        onIncrement = {
                            swimMeters = (swimMeters + 25).coerceAtMost(10000)
                            swimLaps = swimMeters / 25
                        }
                    )
                    ProgressStepperRow(
                        label = "Laps (25m)",
                        valueText = "$swimLaps laps",
                        onDecrement = {
                            swimLaps = (swimLaps - 1).coerceAtLeast(0)
                            swimMeters = swimLaps * 25
                        },
                        onIncrement = {
                            swimLaps = (swimLaps + 1).coerceAtMost(400)
                            swimMeters = swimLaps * 25
                        }
                    )
                    ProgressStepperRow(
                        label = "Strokes",
                        valueText = "$swimStrokes",
                        onDecrement = { swimStrokes = (swimStrokes - 10).coerceAtLeast(0) },
                        onIncrement = { swimStrokes = (swimStrokes + 10).coerceAtMost(10000) }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        mode,
                        splitTag,
                        durationMin.toLong() * 60L,
                        calories.toDouble(),
                        treadmillIncluded,
                        battleRopesIncluded,
                        if (battleRopesIncluded) battleRopesRounds.coerceAtLeast(1) else 0,
                        swimMeters,
                        swimLaps,
                        swimStrokes
                    )
                }
            ) {
                Text("Save Changes")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun ProgressStepperRow(
    label: String,
    valueText: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    fineDecrement: (() -> Unit)? = null,
    fineIncrement: (() -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilledTonalIconButton(
                        onClick = onDecrement,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Decrease", modifier = Modifier.size(16.dp))
                    }
                    if (fineDecrement != null) {
                        TextButton(
                            onClick = fineDecrement,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                        ) {
                            Text("-1", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (fineIncrement != null) {
                        TextButton(
                            onClick = fineIncrement,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                        ) {
                            Text("+1", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    FilledTonalIconButton(
                        onClick = onIncrement,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Increase", modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

private data class RangeStats(
    val daysCount: Int,
    val totalKcal: Int,
    val totalDurationSec: Long,
    val totalSets: Int,
    val totalSwimMeters: Int,
    val totalSwimLaps: Int,
    val totalRopesRounds: Int
)

private data class ChartBucket(
    val xLabel: String,
    val value: Int,
    val detailTitle: String,
    val detailSubtitle: String,
    val isCurrent: Boolean = false
)

private data class PeriodChartData(
    val buckets: List<ChartBucket>,
    val xAxisTicks: List<Pair<Int, String>>,
    val verticalGuideIndices: List<Int>,
    val rangeCaption: String,
    val emptyMessage: String,
    val showBarValuesOnTop: Boolean
)

private fun formatHourLabel(hour: Int): String = when (hour) {
    0 -> "12 AM"
    in 1..11 -> "$hour AM"
    12 -> "12 PM"
    else -> "${hour - 12} PM"
}

private fun buildPeriodChartData(
    timeRange: ProgressTimeRange,
    category: ProgressCategoryFilter,
    activityByDate: Map<LocalDate, DayActivitySummary>,
    today: LocalDate,
    thisMonth: YearMonth,
    selectedDate: LocalDate,
    selectedWeekStart: LocalDate,
    selectedMonth: YearMonth,
    todayCaloriesLogged: Int,
    zone: ZoneId,
    weekdayFmt: DateTimeFormatter,
    shortDayFmt: DateTimeFormatter,
    monthDayFmt: DateTimeFormatter,
    monthFmt: DateTimeFormatter,
    shortMonthFmt: DateTimeFormatter,
    shortMonthYearFmt: DateTimeFormatter
): PeriodChartData {
    when (timeRange) {
        ProgressTimeRange.DAY -> {
            val hourlyKcal = DoubleArray(24)
            val hourlyModes = Array(24) { linkedSetOf<String>() }
            val daySummary = activityByDate[selectedDate]
            val daySessions = daySummary?.let { filterSessionsForCategory(it, category) }.orEmpty()
            val dayStartMs = selectedDate.atStartOfDay(zone).toInstant().toEpochMilli()
            val dayEndMs = selectedDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

            daySessions.forEach { session ->
                val rawStart = session.startedAtEpochMs.coerceIn(dayStartMs, dayEndMs - 1L)
                val rawEnd = session.finishedAtEpochMs.coerceIn(rawStart, dayEndMs)
                val totalSpanMs = (rawEnd - rawStart).coerceAtLeast(1L)
                val startHour = Instant.ofEpochMilli(rawStart).atZone(zone).hour.coerceIn(0, 23)
                val endInstantMs = (rawEnd - 1L).coerceAtLeast(rawStart)
                val endHour = Instant.ofEpochMilli(endInstantMs).atZone(zone).hour.coerceIn(startHour, 23)

                if (startHour == endHour) {
                    hourlyKcal[startHour] += session.totalCaloriesBurned
                    hourlyModes[startHour].add(session.mode.displayName)
                } else {
                    for (h in startHour..endHour) {
                        val slotStart = selectedDate.atTime(h, 0).atZone(zone).toInstant().toEpochMilli()
                        val slotEnd = if (h == 23) dayEndMs else selectedDate.atTime(h + 1, 0).atZone(zone).toInstant().toEpochMilli()
                        val overlap = (minOf(rawEnd, slotEnd) - maxOf(rawStart, slotStart)).coerceAtLeast(0L)
                        if (overlap > 0L) {
                            val share = overlap.toDouble() / totalSpanMs.toDouble()
                            hourlyKcal[h] += session.totalCaloriesBurned * share
                            hourlyModes[h].add(session.mode.displayName)
                        }
                    }
                }
            }

            val currentHour = if (selectedDate == today) java.time.LocalTime.now(zone).hour else -1
            val buckets = (0..23).map { h ->
                val kcal = hourlyKcal[h].roundToInt()
                val nextH = (h + 1) % 24
                val modeStr = hourlyModes[h].joinToString(" + ")
                val subtitle = when {
                    kcal > 0 && modeStr.isNotBlank() -> "$kcal kcal · $modeStr"
                    kcal > 0 -> "$kcal kcal"
                    else -> "No workout logged"
                }
                ChartBucket(
                    xLabel = when (h) {
                        0 -> "12a"
                        6 -> "6a"
                        12 -> "12p"
                        18 -> "6p"
                        23 -> "11p"
                        else -> ""
                    },
                    value = kcal,
                    detailTitle = "${formatHourLabel(h)} – ${formatHourLabel(nextH)}",
                    detailSubtitle = subtitle,
                    isCurrent = h == currentHour
                )
            }
            return PeriodChartData(
                buckets = buckets,
                xAxisTicks = listOf(0 to "12a", 6 to "6a", 12 to "12p", 18 to "6p", 23 to "11p"),
                verticalGuideIndices = listOf(6, 12, 18),
                rangeCaption = "Hourly timeline · 12a – 12a",
                emptyMessage = if (selectedDate == today && todayCaloriesLogged > 0 && category == ProgressCategoryFilter.ALL) {
                    "No timed workouts yet today"
                } else {
                    "No workouts logged on this day"
                },
                showBarValuesOnTop = false
            )
        }

        ProgressTimeRange.WEEK -> {
            val buckets = (0L..6L).map { offset ->
                val d = selectedWeekStart.plusDays(offset)
                val daySummary = activityByDate[d]
                val sessions = daySummary?.let { filterSessionsForCategory(it, category) }.orEmpty()
                val rawKcal = sessions.sumOf { it.totalCaloriesBurned }.roundToInt()
                val kcal = if (d == today && category == ProgressCategoryFilter.ALL) {
                    maxOf(rawKcal, todayCaloriesLogged)
                } else {
                    rawKcal
                }
                val modeStr = sessions.map { it.mode.displayName }.distinct().joinToString(" + ")
                val subtitle = when {
                    kcal > 0 && modeStr.isNotBlank() -> "$kcal kcal · $modeStr"
                    kcal > 0 -> "$kcal kcal"
                    else -> "Rest day · 0 kcal"
                }
                ChartBucket(
                    xLabel = d.format(weekdayFmt),
                    value = kcal,
                    detailTitle = d.format(shortDayFmt),
                    detailSubtitle = subtitle,
                    isCurrent = d == today
                )
            }
            return PeriodChartData(
                buckets = buckets,
                xAxisTicks = buckets.mapIndexed { idx, b -> idx to b.xLabel },
                verticalGuideIndices = emptyList(),
                rangeCaption = "7-day Mon–Sun overview",
                emptyMessage = "No workouts logged this week",
                showBarValuesOnTop = true
            )
        }

        ProgressTimeRange.MONTH -> {
            val totalDays = selectedMonth.lengthOfMonth()
            val buckets = (1..totalDays).map { dayNum ->
                val d = selectedMonth.atDay(dayNum)
                val daySummary = activityByDate[d]
                val sessions = daySummary?.let { filterSessionsForCategory(it, category) }.orEmpty()
                val rawKcal = sessions.sumOf { it.totalCaloriesBurned }.roundToInt()
                val kcal = if (d == today && category == ProgressCategoryFilter.ALL) {
                    maxOf(rawKcal, todayCaloriesLogged)
                } else {
                    rawKcal
                }
                val modeStr = sessions.map { it.mode.displayName }.distinct().joinToString(" + ")
                val subtitle = when {
                    kcal > 0 && modeStr.isNotBlank() -> "$kcal kcal · $modeStr"
                    kcal > 0 -> "$kcal kcal"
                    else -> "Rest day · 0 kcal"
                }
                ChartBucket(
                    xLabel = "$dayNum",
                    value = kcal,
                    detailTitle = d.format(monthDayFmt),
                    detailSubtitle = subtitle,
                    isCurrent = d == today
                )
            }
            val ticks = listOf(0, 7, 14, 21, totalDays - 1)
                .distinct()
                .map { idx -> idx to "${idx + 1}" }
            return PeriodChartData(
                buckets = buckets,
                xAxisTicks = ticks,
                verticalGuideIndices = listOf(7, 14, 21),
                rangeCaption = "${selectedMonth.format(monthFmt)} daily trend",
                emptyMessage = "No workouts logged in ${selectedMonth.format(monthFmt)}",
                showBarValuesOnTop = false
            )
        }

        ProgressTimeRange.ALL_TIME -> {
            val filteredDates = activityByDate.values
                .filter { it.matchesFilter(category) }
                .map { YearMonth.from(it.date) }
            val earliestActive = filteredDates.minOrNull()
            val defaultStart = thisMonth.minusMonths(5)
            val rawStart = if (earliestActive != null && earliestActive.isBefore(defaultStart)) {
                earliestActive
            } else {
                defaultStart
            }
            // Show up to the most recent 12 months so monthly bars stay crisp and readable
            val twelveMonthsAgo = thisMonth.minusMonths(11)
            val startMonth = if (rawStart.isBefore(twelveMonthsAgo)) twelveMonthsAgo else rawStart

            val months = buildList {
                var cursor = startMonth
                while (!cursor.isAfter(thisMonth)) {
                    add(cursor)
                    cursor = cursor.plusMonths(1)
                }
            }
            val spansMultipleYears = months.first().year != months.last().year
            val buckets = months.map { ym ->
                val daysInMonth = activityByDate.values.filter {
                    YearMonth.from(it.date) == ym && it.matchesFilter(category)
                }
                var monthKcal = daysInMonth.sumOf { day ->
                    filterSessionsForCategory(day, category).sumOf { it.totalCaloriesBurned }.roundToInt()
                }
                if (ym == thisMonth && category == ProgressCategoryFilter.ALL &&
                    daysInMonth.none { it.date == today } && todayCaloriesLogged > 0
                ) {
                    monthKcal += todayCaloriesLogged
                } else if (ym == thisMonth && category == ProgressCategoryFilter.ALL) {
                    val todaySessionKcal = activityByDate[today]
                        ?.let { filterSessionsForCategory(it, category).sumOf { s -> s.totalCaloriesBurned }.roundToInt() }
                        ?: 0
                    if (todayCaloriesLogged > todaySessionKcal) {
                        monthKcal += (todayCaloriesLogged - todaySessionKcal)
                    }
                }
                val label = if (spansMultipleYears && (ym == months.first() || ym.monthValue == 1)) {
                    ym.format(shortMonthYearFmt)
                } else {
                    ym.format(shortMonthFmt)
                }
                ChartBucket(
                    xLabel = label,
                    value = monthKcal,
                    detailTitle = ym.format(monthFmt),
                    detailSubtitle = if (monthKcal > 0) "$monthKcal kcal · ${daysInMonth.size} workout days" else "0 kcal",
                    isCurrent = ym == thisMonth
                )
            }
            val tickStep = if (buckets.size > 8) 2 else 1
            val ticks = buckets.mapIndexedNotNull { idx, b ->
                if (idx % tickStep == 0 || idx == buckets.lastIndex) idx to b.xLabel else null
            }
            val spanCaption = "${months.first().format(shortMonthYearFmt)} – ${months.last().format(shortMonthYearFmt)}"
            return PeriodChartData(
                buckets = buckets,
                xAxisTicks = ticks,
                verticalGuideIndices = emptyList(),
                rangeCaption = spanCaption,
                emptyMessage = "No workouts recorded yet",
                showBarValuesOnTop = buckets.size <= 6
            )
        }
    }
}

@Composable
private fun PeriodNavigatorBar(
    title: String,
    subtitle: String?,
    showJumpButton: Boolean,
    jumpLabel: String,
    canStepForward: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onJumpToCurrent: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalIconButton(
                onClick = onPrevious,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronLeft,
                    contentDescription = "Previous period",
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                if (showJumpButton && jumpLabel.isNotBlank()) {
                    Text(
                        text = "Back to $jumpLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onJumpToCurrent)
                            .padding(horizontal = 8.dp, vertical = 1.dp)
                    )
                } else if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            FilledTonalIconButton(
                onClick = onNext,
                enabled = canStepForward,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "Next period",
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

private fun filterSessionsForCategory(
    day: DayActivitySummary,
    category: ProgressCategoryFilter
) = day.sessions.filter { session ->
    when (category) {
        ProgressCategoryFilter.ALL -> true
        ProgressCategoryFilter.UPPER_BODY -> session.mode == WorkoutMode.UPPER_BODY
        ProgressCategoryFilter.LOWER_BODY -> session.mode == WorkoutMode.LOWER_BODY
        ProgressCategoryFilter.CARDIO ->
            session.mode == WorkoutMode.ONLY_CARDIO || session.treadmillIncluded || session.battleRopesIncluded
        ProgressCategoryFilter.SWIMMING ->
            session.mode == WorkoutMode.CARDIO_SWIMMING || session.swimMeters > 0
    }
}

private fun filterLogsForCategory(
    day: DayActivitySummary,
    category: ProgressCategoryFilter,
    exerciseModeById: Map<String, WorkoutMode>
): List<WorkoutSetLogEntity> {
    if (category == ProgressCategoryFilter.ALL) return day.setLogs
    val matchingSessionIds = filterSessionsForCategory(day, category).map { it.sessionId }.toSet()
    return day.setLogs.filter { log ->
        if (log.sessionId in matchingSessionIds) {
            true
        } else {
            val mode = exerciseModeById[log.exerciseId]
            when (category) {
                ProgressCategoryFilter.UPPER_BODY -> mode == WorkoutMode.UPPER_BODY
                ProgressCategoryFilter.LOWER_BODY -> mode == WorkoutMode.LOWER_BODY
                else -> false
            }
        }
    }
}

@Composable
private fun CalorieBurnTrendCard(
    timeRange: ProgressTimeRange,
    periodKey: String,
    headerBadge: String,
    totalKcal: Int,
    subtitleLine: String,
    chartData: PeriodChartData,
    firstMetricLabel: String,
    firstMetricValue: String,
    secondMetricLabel: String,
    secondMetricValue: String,
    thirdMetricLabel: String,
    thirdMetricValue: String
) {
    var selectedIndex by remember(periodKey) { mutableStateOf<Int?>(null) }
    val buckets = chartData.buckets
    val rawMax = buckets.maxOfOrNull { it.value } ?: 0
    val hasChartData = rawMax > 0
    // Round Y-axis ceiling to a clean readable tick (e.g. 100, 200, 400, 500, 1000, 2500...)
    val yAxisMax = remember(rawMax) {
        when {
            rawMax <= 0 -> 200
            rawMax <= 100 -> 100
            rawMax <= 500 -> (ceil(rawMax / 50.0).toInt() * 50)
            rawMax <= 2000 -> (ceil(rawMax / 200.0).toInt() * 200)
            else -> (ceil(rawMax / 500.0).toInt() * 500)
        }
    }
    val yAxisMid = yAxisMax / 2
    val activeBucket = selectedIndex?.let { buckets.getOrNull(it) }

    val primaryColor = MaterialTheme.colorScheme.primary
    val primaryGlow = primaryColor.copy(alpha = 0.22f)
    val dimBarColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f)
    val gridLineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
    val selectedBarColor = ExpressiveModeColors.OnlyCardio

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocalFireDepartment,
                        contentDescription = null,
                        tint = ExpressiveModeColors.OnlyCardio,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = when (timeRange) {
                            ProgressTimeRange.DAY -> "Daily Burn"
                            ProgressTimeRange.WEEK -> "Weekly Burn"
                            ProgressTimeRange.MONTH -> "Monthly Burn"
                            ProgressTimeRange.ALL_TIME -> "All-Time Burn"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = headerBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                        maxLines = 1
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$totalKcal kcal",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = subtitleLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (activeBucket != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                text = activeBucket.detailTitle,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = activeBucket.detailSubtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = primaryColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Proper Time-Axis Interactive Chart (Hourly for Day, Mon–Sun for Week, 1..31 for Month, Monthly for All Time)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (chartData.showBarValuesOnTop && hasChartData) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 36.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        buckets.forEachIndexed { idx, bucket ->
                            Text(
                                text = if (bucket.value > 0) "${bucket.value}" else "",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = if (selectedIndex == idx) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (selectedIndex == idx) FontWeight.Bold else FontWeight.Normal,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(126.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(buckets, periodKey) {
                                    detectTapGestures { offset ->
                                        if (buckets.isEmpty() || size.width <= 0) return@detectTapGestures
                                        val slotW = size.width.toFloat() / buckets.size.toFloat()
                                        val rawIdx = (offset.x / slotW).toInt().coerceIn(0, buckets.lastIndex)
                                        // Snap to adjacent non-zero bar if user tapped near a slim hourly/daily bar
                                        val snappedIdx = if (buckets[rawIdx].value > 0) {
                                            rawIdx
                                        } else {
                                            listOf(rawIdx - 1, rawIdx + 1)
                                                .firstOrNull { it in buckets.indices && buckets[it].value > 0 }
                                                ?: rawIdx
                                        }
                                        selectedIndex = if (selectedIndex == snappedIdx) null else snappedIdx
                                    }
                                }
                        ) {
                            val chartW = size.width
                            val chartH = size.height
                            val count = buckets.size.coerceAtLeast(1)
                            val slotW = chartW / count.toFloat()
                            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

                            // Horizontal guide lines (top, mid, baseline)
                            drawLine(
                                color = gridLineColor,
                                start = Offset(0f, 1f),
                                end = Offset(chartW, 1f),
                                strokeWidth = 1f,
                                pathEffect = dashEffect
                            )
                            drawLine(
                                color = gridLineColor,
                                start = Offset(0f, chartH * 0.5f),
                                end = Offset(chartW, chartH * 0.5f),
                                strokeWidth = 1f,
                                pathEffect = dashEffect
                            )
                            drawLine(
                                color = gridLineColor.copy(alpha = 0.65f),
                                start = Offset(0f, chartH - 1f),
                                end = Offset(chartW, chartH - 1f),
                                strokeWidth = 1.5f
                            )

                            // Vertical time guides (e.g. 6a / 12p / 6p in Day view, weeks in Month view)
                            chartData.verticalGuideIndices.forEach { guideIdx ->
                                if (guideIdx in 1 until count) {
                                    val x = guideIdx * slotW
                                    drawLine(
                                        color = gridLineColor.copy(alpha = 0.35f),
                                        start = Offset(x, 0f),
                                        end = Offset(x, chartH),
                                        strokeWidth = 1f,
                                        pathEffect = dashEffect
                                    )
                                }
                            }

                            // Bars with subtle baseline pills for zero slots & crisp gradient for active slots
                            val widthRatio = when {
                                count <= 7 -> 0.56f
                                count <= 12 -> 0.60f
                                count <= 24 -> 0.66f
                                else -> 0.68f
                            }
                            val barW = (slotW * widthRatio).coerceIn(4f, 44f)
                            val radius = CornerRadius((barW * 0.35f).coerceAtMost(10f), (barW * 0.35f).coerceAtMost(10f))

                            buckets.forEachIndexed { idx, bucket ->
                                val left = idx * slotW + (slotW - barW) / 2f
                                val isSel = selectedIndex == idx
                                if (bucket.value > 0) {
                                    val frac = (bucket.value.toFloat() / yAxisMax.toFloat()).coerceIn(0.06f, 1f)
                                    val barH = (chartH - 4f) * frac
                                    val top = (chartH - barH).coerceAtLeast(2f)

                                    if (isSel) {
                                        drawRoundRect(
                                            color = primaryGlow,
                                            topLeft = Offset(idx * slotW + 1f, 0f),
                                            size = Size((slotW - 2f).coerceAtLeast(2f), chartH),
                                            cornerRadius = CornerRadius(6f, 6f)
                                        )
                                    }

                                    val topColor = if (isSel) selectedBarColor else primaryColor
                                    val bottomColor = if (isSel) primaryColor else primaryColor.copy(alpha = 0.68f)
                                    drawRoundRect(
                                        brush = Brush.verticalGradient(
                                            colors = listOf(topColor, bottomColor),
                                            startY = top,
                                            endY = chartH
                                        ),
                                        topLeft = Offset(left, top),
                                        size = Size(barW, barH),
                                        cornerRadius = radius
                                    )
                                } else {
                                    val stubH = if (bucket.isCurrent || isSel) 5f else 3f
                                    drawRoundRect(
                                        color = if (isSel) primaryColor.copy(alpha = 0.55f) else dimBarColor,
                                        topLeft = Offset(left, chartH - stubH),
                                        size = Size(barW, stubH),
                                        cornerRadius = CornerRadius(2f, 2f)
                                    )
                                }
                            }
                        }

                        if (!hasChartData) {
                            Surface(
                                modifier = Modifier.align(Alignment.Center),
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f)
                            ) {
                                Text(
                                    text = chartData.emptyMessage,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    // Crisp Right Y-Axis Scale Labels
                    Column(
                        modifier = Modifier
                            .width(36.dp)
                            .fillMaxHeight()
                            .padding(start = 6.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            text = formatCompactKcal(yAxisMax),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                        Text(
                            text = formatCompactKcal(yAxisMid),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                        Text(
                            text = "0",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }

                // X-Axis Time/Date Labels aligned underneath chart area
                val useCenteredSlots = timeRange == ProgressTimeRange.WEEK ||
                    (timeRange == ProgressTimeRange.ALL_TIME && buckets.size <= 8)
                if (useCenteredSlots) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 36.dp)
                    ) {
                        buckets.forEachIndexed { idx, bucket ->
                            Text(
                                text = bucket.xLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = when {
                                    selectedIndex == idx -> primaryColor
                                    bucket.isCurrent -> primaryColor
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                fontWeight = if (bucket.isCurrent || selectedIndex == idx) FontWeight.Bold else FontWeight.Normal,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 36.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        chartData.xAxisTicks.forEach { (idx, tickLabel) ->
                            val isSelectedTick = selectedIndex == idx
                            Text(
                                text = tickLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = if (isSelectedTick) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (isSelectedTick) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                InlineMetricStat(label = firstMetricLabel, value = firstMetricValue)
                InlineMetricStat(label = secondMetricLabel, value = secondMetricValue)
                InlineMetricStat(label = thirdMetricLabel, value = thirdMetricValue)
            }
        }
    }
}

private fun formatCompactKcal(value: Int): String = when {
    value >= 10_000 -> "${value / 1000}k"
    value >= 1_000 -> String.format(Locale.US, "%.1fk", value / 1000.0).removeSuffix(".0k").let {
        if (it.endsWith("k")) it else "${it}k"
    }
    else -> "$value"
}

@Composable
private fun WeeklyPlanVsActualCard(
    weekItems: List<DayPlanVsActual>,
    today: LocalDate,
    onInspectDay: (LocalDate) -> Unit
) {
    val totalPlannedKcal = weekItems.sumOf { it.plannedCalories }
    val totalActualKcal = weekItems.sumOf { it.actualCalories }
    val achievedTrainingDays = weekItems.count { !it.plan.isRestDay && it.outcome == TodayPlanOutcome.ACHIEVED }
    val totalTrainingDays = weekItems.count { !it.plan.isRestDay }.coerceAtLeast(1)
    val calProgress = if (totalPlannedKcal > 0) {
        (totalActualKcal.toFloat() / totalPlannedKcal.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val calPct = if (totalPlannedKcal > 0) {
        ((totalActualKcal.toDouble() / totalPlannedKcal.toDouble()) * 100.0).roundToInt()
    } else 0

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = "WEEKLY PLANNED VS ACTUAL",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "$totalActualKcal / $totalPlannedKcal kcal ($calPct%)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = if (achievedTrainingDays >= totalTrainingDays) Color(0xFF133A27) else MaterialTheme.colorScheme.surfaceContainerHighest
                ) {
                    Text(
                        text = "$achievedTrainingDays/$totalTrainingDays achieved",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (achievedTrainingDays >= totalTrainingDays) Color(0xFF5EE89D) else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            LinearProgressIndicator(
                progress = { calProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(CircleShape),
                strokeCap = StrokeCap.Round,
                color = if (totalActualKcal >= totalPlannedKcal && totalPlannedKcal > 0) Color(0xFF5EE89D) else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )

            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                weekItems.forEach { dayItem ->
                    val isFuture = dayItem.date.isAfter(today)
                    val isAchieved = dayItem.outcome == TodayPlanOutcome.ACHIEVED || dayItem.outcome == TodayPlanOutcome.BONUS_ACHIEVED
                    val isNegative = dayItem.outcome == TodayPlanOutcome.MISSED || dayItem.outcome == TodayPlanOutcome.NOT_ACHIEVED
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = !isFuture) { onInspectDay(dayItem.date) }
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            when {
                                isAchieved -> Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Achieved",
                                    tint = Color(0xFF5EE89D),
                                    modifier = Modifier.size(15.dp)
                                )
                                isNegative -> Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = dayItem.statusLabel,
                                    tint = Color(0xFFFF8A80),
                                    modifier = Modifier.size(15.dp)
                                )
                                else -> Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.outlineVariant)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${dayItem.plan.shortDay} · ${dayItem.plannedTitle}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (dayItem.date == today) FontWeight.Bold else FontWeight.SemiBold,
                                    color = if (isFuture) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Actual: ${dayItem.actualTitle}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isAchieved) Color(0xFF5EE89D) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = if (dayItem.plannedCalories > 0) {
                                    "${dayItem.actualCalories} / ${dayItem.plannedCalories} kcal"
                                } else {
                                    if (dayItem.actualCalories > 0) "${dayItem.actualCalories} kcal" else "Rest"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    isAchieved -> Color(0xFF5EE89D)
                                    dayItem.actualCalories > 0 -> MaterialTheme.colorScheme.onSurface
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            Text(
                                text = dayItem.statusLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = when {
                                    isAchieved -> Color(0xFF5EE89D)
                                    isNegative -> Color(0xFFFF8A80)
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineMetricStat(
    label: String,
    value: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun EmptyActivityCard(title: String, subtitle: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.EventAvailable,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    isToday: Boolean,
    isSelected: Boolean,
    isFuture: Boolean = false,
    activity: DayActivitySummary?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val hasActivity = activity?.hasActivity == true
    val bgColor = when {
        isSelected -> MaterialTheme.colorScheme.primary
        hasActivity -> MaterialTheme.colorScheme.surfaceContainerHighest
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val textColor = when {
        isSelected -> MaterialTheme.colorScheme.onPrimary
        isFuture -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
        isToday -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }
    val border = if (isToday && !isSelected) {
        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
    } else null

    Surface(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = !isFuture, onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = border
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "${date.dayOfMonth}",
                style = MaterialTheme.typography.labelLarge,
                color = textColor,
                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium
            )
            if (hasActivity) {
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    activity.modes.take(3).forEach { mode ->
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.onPrimary
                                    else ExpressiveModeColors.forMode(mode)
                                )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendItem(label: String, color: androidx.compose.ui.graphics.Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun buildMonthGridCells(month: YearMonth): List<LocalDate?> {
    val firstDay = month.atDay(1)
    val leadingBlanks = (firstDay.dayOfWeek.value - DayOfWeek.MONDAY.value).coerceAtLeast(0)
    val days = (1..month.lengthOfMonth()).map { month.atDay(it) }
    val raw = List(leadingBlanks) { null } + days
    val remainder = raw.size % 7
    return if (remainder == 0) raw else raw + List(7 - remainder) { null }
}
