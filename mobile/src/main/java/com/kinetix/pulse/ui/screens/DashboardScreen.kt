package com.kinetix.pulse.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kinetix.pulse.shared.data.ExerciseAnatomyCatalog
import com.kinetix.pulse.shared.data.SessionSource
import com.kinetix.pulse.shared.data.WorkoutSessionEntity
import com.kinetix.pulse.shared.logic.CalorieAndTimerEngine
import com.kinetix.pulse.shared.model.ScheduleDayStatus
import com.kinetix.pulse.shared.model.ScheduledDayPlan
import com.kinetix.pulse.shared.model.UpperBodySplit
import com.kinetix.pulse.shared.model.WeeklyDayProgress
import com.kinetix.pulse.shared.model.WorkoutMode
import com.kinetix.pulse.ui.ExpressiveModeColors
import com.kinetix.pulse.ui.KinetixMobileUiState
import com.kinetix.pulse.ui.TodayActualSummary
import com.kinetix.pulse.ui.TodayPlanOutcome
import com.kinetix.pulse.ui.rememberYskHaptics
import com.kinetix.pulse.ui.components.HomeDayMusclesDialog
import com.kinetix.pulse.ui.components.PlanVsActualPanel
import com.kinetix.pulse.ui.components.studioDrawableForPlannedDay
import java.text.SimpleDateFormat
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val HOME_DATE_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault())
private val SYNC_TIME_TODAY_FMT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
private val SYNC_TIME_DATE_FMT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d · h:mm a", Locale.getDefault())

// Dedicated vivid semantic emerald & crimson tones for Weekly Schedule pills (unaffected by neutral wallpapers)
private val CompletedDayBg = Color(0xFF133A27)
private val CompletedDayBorder = Color(0xFF39B97A)
private val CompletedDayText = Color(0xFFD6FDE6)
private val CompletedDayCheck = Color(0xFF5EE89D)

private val MissedDayBg = Color(0xFF3D191B)
private val MissedDayBorder = Color(0xFFE57373)
private val MissedDayText = Color(0xFFFFDAD6)
private val MissedDayIcon = Color(0xFFFF8A80)

/**
 * Modern, Zero-Clutter Home Screen:
 * 1. Minimal header (`YSK Fitness` + paired Watch status pill)
 * 2. Top Google Health Sync bar with persisted Last Synced timestamp
 * 3. Personal greeting for Yusuf + day-specific coaching summary (training plan or rest day)
 * 4. Unified "Today's Plan + Weekly Rhythm" hero card (emerald green achieved days, crimson missed days)
 * 5. Balanced 2-column Bento metrics (Active Energy & Steps Today)
 * 6. Grouped Recent Activity surface
 */
@Composable
fun DashboardScreen(
    uiState: KinetixMobileUiState,
    contentPadding: PaddingValues,
    onSelectMode: (WorkoutMode, UpperBodySplit?) -> Unit,
    onBrowseWorkouts: () -> Unit,
    onViewAllProgress: () -> Unit,
    onResumeActiveWorkout: () -> Unit,
    onRequestHealthPermissions: () -> Unit,
    onSyncHealthConnect: () -> Unit,
    onRefreshWatch: () -> Unit,
    onToggleReminders: () -> Unit,
    onDeleteSession: (String) -> Unit
) {
    val haptics = rememberYskHaptics()
    val todayLabel = remember {
        LocalDate.now().format(HOME_DATE_FORMATTER).uppercase(Locale.getDefault())
    }
    var sessionPendingDelete by remember { mutableStateOf<WorkoutSessionEntity?>(null) }
    var musclesDialogDate by remember { mutableStateOf<LocalDate?>(null) }
    val recentSessions = remember(uiState.allSessions) {
        uiState.allSessions.take(4)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 14.dp,
                bottom = contentPadding.calculateBottomPadding() + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
        // 1. Minimal Editorial Header
        item(key = "home_header", contentType = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = todayLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "YSK Fitness",
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                WatchStatusPill(
                    watchName = uiState.connectedWatchName,
                    onClick = {
                        haptics.tap()
                        onRefreshWatch()
                    }
                )
            }
        }

        // 2. Top Google Health Sync Bar with Last Synced Time
        item(key = "top_health_sync", contentType = "sync_bar") {
            HealthSyncTopBar(
                hasPermissions = uiState.healthSnapshot.hasPermissions,
                isSyncing = uiState.isSyncingHealthConnect,
                lastSyncEpochMs = uiState.lastHealthSyncEpochMs,
                onClick = {
                    haptics.tap()
                    if (uiState.healthSnapshot.hasPermissions) onSyncHealthConnect()
                    else onRequestHealthPermissions()
                }
            )
        }

        // 3. Personal Greeting for Yusuf + Day Guidance
        item(key = "yusuf_greeting", contentType = "greeting") {
            YusufDailyGreeting(
                todayPlan = uiState.todaySchedulePlan,
                todayActual = uiState.todayActualSummary,
                isTodayAchieved = uiState.isTodayScheduledAchieved,
                weeklyAchieved = uiState.weeklyAchievedCount,
                weeklyTotal = uiState.weeklyTrainingTotal
            )
        }

        // 4. Live Workout Resume Banner (only visible when a session is active)
        if (uiState.activePlan != null || uiState.liveTelemetry != null) {
            item(key = "active_resume", contentType = "banner") {
                ActiveWorkoutResumeBanner(
                    modeName = (uiState.activePlan?.mode ?: uiState.liveTelemetry?.mode)?.displayName.orEmpty(),
                    onResume = onResumeActiveWorkout
                )
            }
        }

        // 5. Hero Today's Focus + Weekly Schedule Card (Emerald Green Achieved Days)
        item(key = "today_focus_hero", contentType = "hero") {
            TodayFocusHeroCard(
                uiState = uiState,
                onSelectMode = onSelectMode,
                onBrowseWorkouts = onBrowseWorkouts,
                onToggleReminders = onToggleReminders,
                onOpenDayMuscles = { date -> musclesDialogDate = date }
            )
        }

        // 6. Bento Daily Metrics (Calories + Steps)
        item(key = "daily_bento", contentType = "bento") {
            val activeEnergyGoal = uiState.todayActiveEnergyGoalKcal.coerceAtLeast(1)
            val isEnergyGoalMet = uiState.todayCaloriesLogged >= activeEnergyGoal
            val isStepGoalMet = uiState.todayStepsLogged >= 10_000L

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val calGoalProgress by animateFloatAsState(
                    targetValue = (uiState.todayCaloriesLogged.toFloat() / activeEnergyGoal.toFloat()).coerceIn(0.04f, 1f),
                    animationSpec = tween(420),
                    label = "kcal_progress"
                )
                BentoMetricCard(
                    label = "ACTIVE ENERGY",
                    value = String.format(Locale.US, "%,d", uiState.todayCaloriesLogged),
                    unit = "kcal",
                    caption = if (isEnergyGoalMet) {
                        "Goal met ✓ (${String.format(Locale.US, "%,d", activeEnergyGoal)})"
                    } else {
                        "of ${String.format(Locale.US, "%,d", activeEnergyGoal)} goal"
                    },
                    progress = calGoalProgress,
                    icon = Icons.Rounded.LocalFireDepartment,
                    accent = if (isEnergyGoalMet) CompletedDayCheck else ExpressiveModeColors.OnlyCardio,
                    modifier = Modifier.weight(1f)
                )

                val stepProgress by animateFloatAsState(
                    targetValue = (uiState.todayStepsLogged / 10_000f).coerceIn(0.04f, 1f),
                    animationSpec = tween(420),
                    label = "step_progress"
                )
                BentoMetricCard(
                    label = "STEPS TODAY",
                    value = String.format(Locale.US, "%,d", uiState.todayStepsLogged),
                    unit = null,
                    caption = if (isStepGoalMet) "Goal met ✓ (10,000)" else "of 10,000 goal",
                    progress = stepProgress,
                    icon = Icons.AutoMirrored.Rounded.DirectionsRun,
                    accent = if (isStepGoalMet) CompletedDayCheck else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 7. Recent Activity (Clean Grouped Surface Container)
        if (recentSessions.isNotEmpty()) {
            item(key = "recent_activity_section", contentType = "recent_group") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Recent Activity",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        TextButton(
                            onClick = {
                                haptics.tap()
                                onViewAllProgress()
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("See all", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                    ) {
                        val dateFormat = remember { SimpleDateFormat("EEE, MMM d · HH:mm", Locale.getDefault()) }
                        Column(modifier = Modifier.fillMaxWidth()) {
                            recentSessions.forEachIndexed { index, session ->
                                RecentSessionRow(
                                    session = session,
                                    dateFormat = dateFormat,
                                    isDeleting = session.sessionId in uiState.deletingSessionIds,
                                    onDeleteClick = { sessionPendingDelete = session }
                                )
                                if (index < recentSessions.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        thickness = 0.5.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }
        }

        // Solid top status-bar scrim so scrolling Home content never collides with Android clock/battery icons
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsTopHeight(WindowInsets.statusBars)
                .background(MaterialTheme.colorScheme.background)
                .align(Alignment.TopCenter)
        )
    }

    musclesDialogDate?.let { targetDate ->
        val dayItem = uiState.planVsActualForDate(targetDate)
        val daySummary = uiState.activityByDate[targetDate]
        val plannedActivation = remember(dayItem) {
            ExerciseAnatomyCatalog.computePlannedMusclesForDay(
                mode = dayItem.plan.primaryMode,
                upperSplit = dayItem.plan.upperSplit ?: uiState.recommendedUpperSplit,
                includeCardioProtocol = true
            )
        }
        val actualActivation = remember(daySummary) {
            ExerciseAnatomyCatalog.computeActualMusclesWorked(
                sessions = daySummary?.sessions.orEmpty(),
                setLogs = daySummary?.setLogs.orEmpty(),
                progressions = daySummary?.progressions.orEmpty()
            )
        }
        val plannedStudioRes = remember(dayItem, uiState.recommendedUpperSplit) {
            studioDrawableForPlannedDay(
                mode = dayItem.plan.primaryMode,
                upperSplit = dayItem.plan.upperSplit ?: uiState.recommendedUpperSplit,
                includeCardioProtocol = true
            )
        }
        HomeDayMusclesDialog(
            dayHeading = dayItem.plan.fullDay,
            planTitle = dayItem.plannedTitle,
            plannedActivation = plannedActivation,
            actualActivation = actualActivation,
            plannedStudioDrawableRes = plannedStudioRes,
            onDismiss = { musclesDialogDate = null }
        )
    }

    sessionPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { sessionPendingDelete = null },
            title = { Text("Delete Workout?") },
            text = {
                Text(
                    "Remove ${target.mode.displayName} (${target.totalCaloriesBurned.roundToInt()} kcal) and its logged sets? This cannot be undone."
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
private fun HealthSyncTopBar(
    hasPermissions: Boolean,
    isSyncing: Boolean,
    lastSyncEpochMs: Long,
    onClick: () -> Unit
) {
    val lastSyncLabel = remember(lastSyncEpochMs, hasPermissions) {
        formatLastSyncTimestamp(lastSyncEpochMs, hasPermissions)
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(15.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Sync,
                        contentDescription = null,
                        tint = if (hasPermissions) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = if (isSyncing) "Syncing Google Health..." else lastSyncLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (hasPermissions) "Sync" else "Connect",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun YusufDailyGreeting(
    todayPlan: ScheduledDayPlan,
    todayActual: TodayActualSummary,
    isTodayAchieved: Boolean,
    weeklyAchieved: Int,
    weeklyTotal: Int
) {
    val greetingTitle = remember {
        val hour = LocalTime.now().hour
        when (hour) {
            in 5..11 -> "Good morning, Yusuf"
            in 12..16 -> "Good afternoon, Yusuf"
            in 17..21 -> "Good evening, Yusuf"
            else -> "Hey Yusuf"
        }
    }

    val dayMessage = remember(todayPlan, todayActual, isTodayAchieved, weeklyAchieved, weeklyTotal) {
        when {
            todayPlan.isRestDay && isTodayAchieved ->
                "Bonus ${todayActual.actualTitle} logged on ${todayPlan.fullDay}! Enjoy your recovery and recharge for Monday."
            todayPlan.isRestDay ->
                "It's ${todayPlan.fullDay} — Rest & Active Recovery day. Let your muscles rebuild and get ready for Monday's Upper A."
            isTodayAchieved ->
                "${todayPlan.title} is achieved for ${todayPlan.fullDay}. Great consistency — $weeklyAchieved of $weeklyTotal workouts locked in this week."
            todayActual.outcome == TodayPlanOutcome.IN_PROGRESS ->
                "You're underway with ${todayActual.actualTitle}. Finish the remaining sets to mark ${todayPlan.fullDay} achieved."
            todayActual.hasAnyActivity ->
                "Nice ${todayActual.actualTitle} session today! ${todayPlan.fullDay}'s planned ${todayPlan.title} is still on deck when you're ready."
            else -> when (todayPlan.dayOfWeek) {
                DayOfWeek.MONDAY ->
                    "Monday is Upper A day — 6 push & machine lifts on deck. Kick off the week strong."
                DayOfWeek.TUESDAY ->
                    "Tuesday is Lower Body day — 4 leg machine lifts ready to build strength and power."
                DayOfWeek.WEDNESDAY ->
                    "Wednesday is conditioning day — hit 42m 15% incline + Battle Ropes or dive in for 25m pool laps."
                DayOfWeek.THURSDAY ->
                    "Thursday is Upper B day — mid-back thickness, rear delts & dumbbell arms on the schedule."
                DayOfWeek.FRIDAY ->
                    "Friday is Lower Body day — close out your Mon–Fri training week strong with 4 leg lifts."
                else ->
                    "Enjoy your active recovery day and stay hydrated."
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = greetingTitle,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = dayMessage,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun formatLastSyncTimestamp(epochMs: Long, hasPermissions: Boolean): String {
    if (!hasPermissions) return "Google Health not connected"
    if (epochMs <= 0L) return "Google Health · Not synced yet"
    val nowMs = System.currentTimeMillis()
    val diffSec = ((nowMs - epochMs) / 1000L).coerceAtLeast(0L)
    if (diffSec < 60L) return "Last synced just now"
    val zone = ZoneId.systemDefault()
    val syncedDt = Instant.ofEpochMilli(epochMs).atZone(zone)
    val today = LocalDate.now(zone)
    return when (syncedDt.toLocalDate()) {
        today -> "Last synced at ${syncedDt.format(SYNC_TIME_TODAY_FMT)}"
        today.minusDays(1) -> "Last synced Yesterday · ${syncedDt.format(SYNC_TIME_TODAY_FMT)}"
        else -> "Last synced ${syncedDt.format(SYNC_TIME_DATE_FMT)}"
    }
}

@Composable
private fun WatchStatusPill(
    watchName: String?,
    onClick: () -> Unit
) {
    val isConnected = watchName != null
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (isConnected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (isConnected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
            }
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(
                        if (isConnected) ExpressiveModeColors.Completed
                        else MaterialTheme.colorScheme.outline
                    )
            )
            Icon(
                imageVector = Icons.Rounded.Watch,
                contentDescription = "Watch status",
                tint = if (isConnected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = watchName?.take(12) ?: "Watch",
                style = MaterialTheme.typography.labelMedium,
                color = if (isConnected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TodayFocusHeroCard(
    uiState: KinetixMobileUiState,
    onSelectMode: (WorkoutMode, UpperBodySplit?) -> Unit,
    onBrowseWorkouts: () -> Unit,
    onToggleReminders: () -> Unit,
    onOpenDayMuscles: (LocalDate) -> Unit
) {
    val haptics = rememberYskHaptics()
    val today = remember { LocalDate.now() }
    var inspectedDate by remember(today) { mutableStateOf(today) }

    val allWeekDays = uiState.weeklyScheduleProgress
    val inspectedPlanVsActual = remember(inspectedDate, uiState.weeklyPlanVsActual, uiState.allSessions, uiState.allSetLogs, uiState.allExercises) {
        uiState.planVsActualForDate(inspectedDate)
    }
    val inspectedPlan = inspectedPlanVsActual.plan
    val inspectedPrimaryMode = inspectedPlan.primaryMode
    val inspectedSecondaryMode = inspectedPlan.secondaryMode
    val isInspectedAchieved = inspectedPlanVsActual.outcome == TodayPlanOutcome.ACHIEVED ||
        inspectedPlanVsActual.outcome == TodayPlanOutcome.BONUS_ACHIEVED

    val achieved = uiState.weeklyAchievedCount
    val total = uiState.weeklyTrainingTotal.coerceAtLeast(1)
    val accent = inspectedPrimaryMode?.let { ExpressiveModeColors.forMode(it) } ?: MaterialTheme.colorScheme.primary

    val weekProgressAnim by animateFloatAsState(
        targetValue = (achieved.toFloat() / total.toFloat()).coerceIn(0f, 1f),
        animationSpec = tween(420),
        label = "week_progress"
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.13f),
                            Color.Transparent
                        )
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = when {
                                inspectedPlan.isRestDay -> "RECOVERY DAY"
                                inspectedDate == today -> "TODAY'S PLAN"
                                else -> "${inspectedPlan.fullDay.uppercase(Locale.getDefault())}'S PLAN"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = accent
                        )
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.85f)
                        ) {
                            Text(
                                text = "$achieved/$total week",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(
                            onClick = {
                                haptics.tap()
                                onOpenDayMuscles(inspectedDate)
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = "Planned vs Actual muscles worked",
                                tint = accent,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                haptics.confirm()
                                onToggleReminders()
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = if (uiState.remindersEnabled) {
                                    Icons.Rounded.NotificationsActive
                                } else {
                                    Icons.Rounded.NotificationsOff
                                },
                                contentDescription = if (uiState.remindersEnabled) "Reminders On" else "Reminders Off",
                                tint = if (uiState.remindersEnabled) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }

                // Planned vs Actual + Planned vs Actual Calories + Achieved Status Panel (updates for ANY tapped day!)
                PlanVsActualPanel(
                    item = inspectedPlanVsActual,
                    accent = accent,
                    today = today,
                    overrideActualDetail = if (inspectedDate == today) uiState.reminderStatusText else null,
                    showJumpToToday = inspectedDate != today,
                    onJumpToToday = { inspectedDate = today }
                )

                if (!inspectedPlan.isRestDay && !isInspectedAchieved) {
                    if (inspectedSecondaryMode != null && inspectedPrimaryMode != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    haptics.confirm()
                                    onSelectMode(inspectedPrimaryMode, null)
                                },
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Cardio + Ropes", maxLines = 1)
                            }
                            FilledTonalButton(
                                onClick = {
                                    haptics.confirm()
                                    onSelectMode(inspectedSecondaryMode, null)
                                },
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                            ) {
                                Text("Swimming", maxLines = 1)
                            }
                        }
                    } else if (inspectedPrimaryMode != null) {
                        Button(
                            onClick = {
                                haptics.confirm()
                                onSelectMode(inspectedPrimaryMode, inspectedPlan.upperSplit)
                            },
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(19.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Start ${inspectedPlan.title}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                } else {
                    FilledTonalButton(
                        onClick = {
                            haptics.tap()
                            onBrowseWorkouts()
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                    ) {
                        Text(
                            text = if (isInspectedAchieved) "View All Workouts" else "Explore Workouts",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LinearProgressIndicator(
                        progress = { weekProgressAnim },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(CircleShape),
                        strokeCap = StrokeCap.Round,
                        color = accent,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )

                    if (allWeekDays.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            allWeekDays.forEach { dayProgress ->
                                ScheduleDayPill(
                                    item = dayProgress,
                                    isSelected = dayProgress.date == inspectedDate,
                                    isToday = dayProgress.date == today,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        haptics.tabSelect()
                                        inspectedDate = dayProgress.date
                                    }
                                )
                            }
                        }
                        Text(
                            text = "${uiState.weeklyQuota.compactSummary()} · Tap any day (Mon–Sun) to compare",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BentoMetricCard(
    label: String,
    value: String,
    unit: String?,
    caption: String,
    progress: Float,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }

            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                if (unit != null) {
                    Text(
                        text = unit,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape),
                    strokeCap = StrokeCap.Round,
                    color = accent,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
                Text(
                    text = caption,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ScheduleDayPill(
    item: WeeklyDayProgress,
    isSelected: Boolean,
    isToday: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bgColor = when (item.status) {
        ScheduleDayStatus.DONE, ScheduleDayStatus.BONUS_DONE -> CompletedDayBg
        ScheduleDayStatus.TODAY_PENDING -> MaterialTheme.colorScheme.surfaceContainerHighest
        ScheduleDayStatus.MISSED -> MissedDayBg
        ScheduleDayStatus.UPCOMING, ScheduleDayStatus.REST_DAY ->
            if (isSelected) MaterialTheme.colorScheme.surfaceContainerHighest
            else MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f)
    }
    val contentColor = when (item.status) {
        ScheduleDayStatus.DONE, ScheduleDayStatus.BONUS_DONE -> CompletedDayText
        ScheduleDayStatus.TODAY_PENDING -> MaterialTheme.colorScheme.onSurface
        ScheduleDayStatus.MISSED -> MissedDayText
        ScheduleDayStatus.UPCOMING, ScheduleDayStatus.REST_DAY ->
            if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    }
    val border = when {
        isSelected -> BorderStroke(1.8.dp, MaterialTheme.colorScheme.primary)
        item.status == ScheduleDayStatus.DONE || item.status == ScheduleDayStatus.BONUS_DONE ->
            BorderStroke(1.dp, CompletedDayBorder.copy(alpha = 0.65f))
        item.status == ScheduleDayStatus.MISSED ->
            BorderStroke(1.dp, MissedDayBorder.copy(alpha = 0.5f))
        isToday ->
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
        else -> null
    }
    val shortTag = when (item.plan.dayOfWeek) {
        DayOfWeek.MONDAY -> "Up A"
        DayOfWeek.TUESDAY -> "Low"
        DayOfWeek.WEDNESDAY -> "Card"
        DayOfWeek.THURSDAY -> "Up B"
        DayOfWeek.FRIDAY -> "Low"
        else -> "Rest"
    }

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(13.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(13.dp),
        color = bgColor,
        contentColor = contentColor,
        border = border
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = item.plan.shortDay,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                fontWeight = if (isSelected || isToday || item.status == ScheduleDayStatus.DONE) {
                    FontWeight.Bold
                } else {
                    FontWeight.Medium
                },
                maxLines = 1
            )
            when (item.status) {
                ScheduleDayStatus.DONE, ScheduleDayStatus.BONUS_DONE -> {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Achieved",
                        tint = CompletedDayCheck,
                        modifier = Modifier.size(14.dp)
                    )
                }
                ScheduleDayStatus.MISSED -> {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Missed",
                        tint = MissedDayIcon,
                        modifier = Modifier.size(14.dp)
                    )
                }
                ScheduleDayStatus.TODAY_PENDING -> {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
                else -> {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.outlineVariant)
                    )
                }
            }
            Text(
                text = shortTag,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun RecentSessionRow(
    session: WorkoutSessionEntity,
    dateFormat: SimpleDateFormat,
    isDeleting: Boolean,
    onDeleteClick: () -> Unit
) {
    val accent = ExpressiveModeColors.forMode(session.mode)
    val splitLabel = when (session.splitTag) {
        "UPPER_A" -> " · Upper A"
        "UPPER_B" -> " · Upper B"
        else -> ""
    }
    val subtitle = buildString {
        append(dateFormat.format(Date(session.finishedAtEpochMs)))
        append(" · ")
        append(CalorieAndTimerEngine.formatTimer(session.durationSeconds))
        if (session.battleRopesIncluded) append(" · Ropes")
        if (session.mode == WorkoutMode.CARDIO_SWIMMING || session.swimMeters > 0 || session.swimLaps > 0) {
            append(" · ${session.swimMeters}m (${session.swimLaps} laps)")
        }
        if (session.source == SessionSource.HEALTH_CONNECT) append(" · Health")
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = "${session.mode.displayName}$splitLabel",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "${session.totalCaloriesBurned.roundToInt()} kcal",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            IconButton(
                onClick = onDeleteClick,
                enabled = !isDeleting,
                modifier = Modifier.size(34.dp)
            ) {
                if (isDeleting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(15.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete workout",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}
