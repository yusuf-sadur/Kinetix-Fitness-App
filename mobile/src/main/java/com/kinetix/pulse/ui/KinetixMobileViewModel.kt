package com.kinetix.pulse.ui

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kinetix.pulse.data.KinetixRepository
import com.kinetix.pulse.health.HealthConnectDailySnapshot
import com.kinetix.pulse.health.HealthConnectManager
import com.kinetix.pulse.reminder.ReminderPreferences
import com.kinetix.pulse.reminder.WorkoutReminderScheduler
import com.kinetix.pulse.shared.data.ExerciseEntity
import com.kinetix.pulse.shared.data.ExerciseSeedData
import com.kinetix.pulse.shared.data.WeightProgressionEntity
import com.kinetix.pulse.shared.data.WorkoutSessionEntity
import com.kinetix.pulse.shared.data.WorkoutSetLogEntity
import com.kinetix.pulse.shared.logic.CalorieAndTimerEngine
import com.kinetix.pulse.shared.model.BattleRopesConfig
import com.kinetix.pulse.shared.model.CompletedSetPayload
import com.kinetix.pulse.shared.model.EditActiveSetCommand
import com.kinetix.pulse.shared.model.LiveWorkoutTelemetry
import com.kinetix.pulse.shared.model.PlannedExercise
import com.kinetix.pulse.shared.model.ScheduleDayStatus
import com.kinetix.pulse.shared.model.ScheduledDayPlan
import com.kinetix.pulse.shared.model.SwimConfig
import com.kinetix.pulse.shared.model.TreadmillConfig
import com.kinetix.pulse.shared.model.UnitFormatter
import com.kinetix.pulse.shared.model.UpperBodySplit
import com.kinetix.pulse.shared.model.UserProfile
import com.kinetix.pulse.shared.model.WeeklyDayProgress
import com.kinetix.pulse.shared.model.WeeklyQuotaProgress
import com.kinetix.pulse.shared.model.WeeklySchedule
import com.kinetix.pulse.shared.model.WeightUnit
import com.kinetix.pulse.shared.model.WorkoutMode
import com.kinetix.pulse.shared.model.WorkoutPlanPayload
import com.kinetix.pulse.shared.model.WorkoutSummaryPayload
import com.kinetix.pulse.wear.MobileSessionBus
import com.kinetix.pulse.wear.WearableBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.UUID
import kotlin.math.roundToInt

enum class MobileTab {
    HOME,
    WORKOUTS,
    PROGRESS,
    SETTINGS
}

enum class MobileScreen {
    MAIN_TABS,
    WORKOUT_SETUP,
    ACTIVE_WORKOUT,
    WORKOUT_SUMMARY
}

enum class LocalActivePhase {
    TREADMILL,
    TRANSITION_REST,
    ACTIVITY_PICKER,
    BATTLE_ROPES,
    STRENGTH,
    SWIMMING
}

enum class ProgressCategoryFilter(val label: String) {
    ALL("All"),
    UPPER_BODY("Upper Body"),
    LOWER_BODY("Lower Body"),
    CARDIO("Cardio"),
    SWIMMING("Swim")
}

enum class ProgressTimeRange(val label: String) {
    DAY("Day"),
    WEEK("Week"),
    MONTH("Month"),
    ALL_TIME("All Time")
}

enum class TodayPlanOutcome {
    ACHIEVED,
    BONUS_ACHIEVED,
    IN_PROGRESS,
    MISSED,
    UPCOMING,
    REST_DAY,
    NOT_ACHIEVED
}

@Immutable
data class TodayActualSummary(
    val actualTitle: String = "Nothing yet",
    val actualDetail: String = "0 workouts logged today",
    val outcome: TodayPlanOutcome = TodayPlanOutcome.NOT_ACHIEVED,
    val statusLabel: String = "Not Achieved",
    val hasAnyActivity: Boolean = false
)

@Immutable
data class DayPlanVsActual(
    val date: LocalDate,
    val plan: ScheduledDayPlan,
    val plannedTitle: String,
    val plannedSubtitle: String,
    val plannedCalories: Int,
    val activeEnergyGoalKcal: Int = 600,
    val actualTitle: String,
    val actualDetail: String,
    val actualCalories: Int,
    val outcome: TodayPlanOutcome,
    val statusLabel: String,
    val hasAnyActivity: Boolean
)

@Immutable
data class DayActivitySummary(
    val date: LocalDate,
    val modes: Set<WorkoutMode> = emptySet(),
    val sessions: List<WorkoutSessionEntity> = emptyList(),
    val setLogs: List<WorkoutSetLogEntity> = emptyList(),
    val progressions: List<WeightProgressionEntity> = emptyList()
) {
    val hasActivity: Boolean
        get() = sessions.isNotEmpty() || setLogs.isNotEmpty() || progressions.isNotEmpty()

    val totalCalories: Int
        get() = sessions.sumOf { it.totalCaloriesBurned }.roundToInt()

    val totalDurationSeconds: Long
        get() = sessions.sumOf { it.durationSeconds }

    val totalSets: Int
        get() = setLogs.size

    val totalSwimMeters: Int
        get() = sessions.sumOf { it.swimMeters }

    val totalBattleRopesRounds: Int
        get() = sessions.sumOf { it.battleRopesRounds }

    fun matchesFilter(filter: ProgressCategoryFilter): Boolean = when (filter) {
        ProgressCategoryFilter.ALL -> hasActivity
        ProgressCategoryFilter.UPPER_BODY ->
            WorkoutMode.UPPER_BODY in modes || sessions.any { it.mode == WorkoutMode.UPPER_BODY }
        ProgressCategoryFilter.LOWER_BODY ->
            WorkoutMode.LOWER_BODY in modes || sessions.any { it.mode == WorkoutMode.LOWER_BODY }
        ProgressCategoryFilter.CARDIO ->
            WorkoutMode.ONLY_CARDIO in modes || sessions.any {
                it.mode == WorkoutMode.ONLY_CARDIO || it.treadmillIncluded || it.battleRopesIncluded
            }
        ProgressCategoryFilter.SWIMMING ->
            WorkoutMode.CARDIO_SWIMMING in modes || sessions.any { it.mode == WorkoutMode.CARDIO_SWIMMING || it.swimMeters > 0 }
    }
}

@Immutable
data class KinetixMobileUiState(
    val currentScreen: MobileScreen = MobileScreen.MAIN_TABS,
    val selectedTab: MobileTab = MobileTab.HOME,
    val userProfile: UserProfile = UserProfile(weightKg = 97.0, heightCm = 178.0, ageYears = 25, isMale = true),
    val selectedMode: WorkoutMode = WorkoutMode.UPPER_BODY,
    val isCustomSetupMode: Boolean = false,
    val selectedUpperSplit: UpperBodySplit = UpperBodySplit.UPPER_A,
    val recommendedUpperSplit: UpperBodySplit = UpperBodySplit.UPPER_A,
    val recommendedRotationText: String = "Upper A → Lower → Cardio + Ropes → Upper B → Lower",
    val allExercises: List<ExerciseEntity> = emptyList(),
    val progressionsByExercise: Map<String, List<WeightProgressionEntity>> = emptyMap(),
    val editableExercises: List<PlannedExercise> = emptyList(),
    val includeTreadmillAddon: Boolean = true,
    val treadmillConfig: TreadmillConfig = TreadmillConfig(),
    val battleRopesConfig: BattleRopesConfig = BattleRopesConfig(enabled = true),
    val includeCardioCoreFinisher: Boolean = true,
    val battleRopesCompletedToday: Boolean = false,
    val historySheetExerciseId: String? = null,
    // Daily completion & Progress Analytics
    val allSessions: List<WorkoutSessionEntity> = emptyList(),
    val allSetLogs: List<WorkoutSetLogEntity> = emptyList(),
    val completedSetsToday: Map<String, Int> = emptyMap(),
    val completedModesToday: Set<WorkoutMode> = emptySet(),
    val activityByDate: Map<LocalDate, DayActivitySummary> = emptyMap(),
    val selectedCalendarMonth: YearMonth = YearMonth.now(),
    val selectedCalendarDate: LocalDate = LocalDate.now(),
    val progressCategory: ProgressCategoryFilter = ProgressCategoryFilter.ALL,
    val progressTimeRange: ProgressTimeRange = ProgressTimeRange.DAY,
    // Health Connect two-way sync
    val healthSnapshot: HealthConnectDailySnapshot = HealthConnectDailySnapshot(),
    val isSyncingHealthConnect: Boolean = false,
    val healthSyncStatusText: String? = null,
    val lastHealthSyncEpochMs: Long = 0L,
    val deletingSessionIds: Set<String> = emptySet(),
    // Flexible Weekly Schedule & Quota Tracking (2 Upper + 2 Lower + 1 Cardio/Swim)
    val weeklyScheduleProgress: List<WeeklyDayProgress> = emptyList(),
    val weeklyPlanVsActual: List<DayPlanVsActual> = emptyList(),
    val weeklyQuota: WeeklyQuotaProgress = WeeklyQuotaProgress(),
    val todaySchedulePlan: ScheduledDayPlan = WeeklySchedule.forDate(LocalDate.now()),
    val todayActualSummary: TodayActualSummary = TodayActualSummary(),
    val isTodayScheduledAchieved: Boolean = false,
    val showScheduledLaunchPrompt: Boolean = false,
    val remindersEnabled: Boolean = true,
    val reminderStatusText: String? = null,
    // Watch & Live workout state
    val connectedWatchName: String? = null,
    val watchLaunchBanner: String? = null,
    val isLaunchingWorkout: Boolean = false,
    val activePlan: WorkoutPlanPayload? = null,
    val liveTelemetry: LiveWorkoutTelemetry? = null,
    val completedSummary: WorkoutSummaryPayload? = null,
    val localActivePhase: LocalActivePhase = LocalActivePhase.STRENGTH,
    val isActiveWorkoutPaused: Boolean = false,
    val localSelectedExerciseId: String? = null,
    val localFallbackElapsedSeconds: Long = 0L,
    val localTreadmillElapsedSeconds: Int = 0,
    val localTransitionRestSeconds: Int = 0,
    val localBattleRopesRound: Int = 1,
    val localBattleRopesWorking: Boolean = true,
    val localBattleRopesRemainingSeconds: Int = 30,
    val localCompletedSets: List<CompletedSetPayload> = emptyList()
) {
    val todayCaloriesLogged: Int
        get() {
            val today = LocalDate.now()
            val localToday = activityByDate[today]?.totalCalories ?: 0
            return maxOf(localToday, healthSnapshot.todayCaloriesKcal)
        }

    val todayActiveEnergyGoalKcal: Int
        get() = planVsActualForDate(LocalDate.now()).activeEnergyGoalKcal

    val todayStepsLogged: Long
        get() {
            val today = LocalDate.now()
            val localSteps = activityByDate[today]?.sessions?.sumOf { it.totalSteps.toLong() } ?: 0L
            return maxOf(localSteps, healthSnapshot.todaySteps)
        }

    val weeklyAchievedCount: Int
        get() = maxOf(
            weeklyQuota.totalCompleted,
            weeklyScheduleProgress.count { !it.plan.isRestDay && it.status == ScheduleDayStatus.DONE }
        ).coerceAtMost(weeklyTrainingTotal)

    val weeklyTrainingTotal: Int
        get() = weeklyQuota.totalTarget

    /** Computes Planned vs Actual workout, planned vs actual calories, and achievement status for ANY date. */
    fun planVsActualForDate(date: LocalDate): DayPlanVsActual {
        weeklyPlanVsActual.firstOrNull { it.date == date }?.let { return it }
        return buildDayPlanVsActual(
            date = date,
            today = LocalDate.now(),
            daySummary = activityByDate[date],
            allExercises = allExercises,
            userProfile = userProfile
        )
    }

    fun isExerciseCompletedToday(exerciseId: String, targetSets: Int): Boolean =
        (completedSetsToday[exerciseId] ?: 0) >= targetSets

    fun completedExerciseCountForModeToday(mode: WorkoutMode): Pair<Int, Int> {
        val modeExercises = when (mode) {
            WorkoutMode.UPPER_BODY -> {
                val upper = allExercises.filter { it.mode == WorkoutMode.UPPER_BODY }
                ExerciseSeedData.filterForUpperSplit(upper, recommendedUpperSplit)
            }
            WorkoutMode.LOWER_BODY -> allExercises.filter { it.mode == WorkoutMode.LOWER_BODY }
            else -> emptyList()
        }
        if (modeExercises.isEmpty()) return 0 to 0
        val done = modeExercises.count { (completedSetsToday[it.id] ?: 0) >= it.defaultSets }
        return done to modeExercises.size
    }

    val estimatedCalories: Int
        get() {
            val totalSets = editableExercises.sumOf { it.targetSets }
            val treadmill = when {
                isCustomSetupMode -> if (includeTreadmillAddon) treadmillConfig.copy(enabled = true) else null
                selectedMode == WorkoutMode.UPPER_BODY || selectedMode == WorkoutMode.LOWER_BODY ->
                    if (includeTreadmillAddon) treadmillConfig.copy(enabled = true) else null
                selectedMode == WorkoutMode.ONLY_CARDIO ->
                    treadmillConfig.copy(enabled = includeTreadmillAddon)
                else -> null
            }
            val ropes = if ((selectedMode == WorkoutMode.ONLY_CARDIO || isCustomSetupMode) && battleRopesConfig.enabled) {
                battleRopesConfig
            } else null
            return if (isCustomSetupMode) {
                val strengthKcal = CalorieAndTimerEngine.estimateStrengthSessionCalories(totalSets, profile = userProfile)
                val treadKcal = treadmill?.let { CalorieAndTimerEngine.estimateTreadmillTotalCalories(it, userProfile) } ?: 0.0
                val ropesKcal = ropes?.let { CalorieAndTimerEngine.estimateBattleRopesCalories(it, userProfile) } ?: 0.0
                (strengthKcal + treadKcal + ropesKcal).roundToInt()
            } else {
                CalorieAndTimerEngine.estimateFullPlanCalories(
                    mode = selectedMode,
                    totalPlannedSets = totalSets,
                    treadmillConfig = treadmill,
                    battleRopesConfig = ropes,
                    profile = userProfile
                )
            }
        }

    val estimatedTreadmillOnlyCalories: Int
        get() = CalorieAndTimerEngine.estimateTreadmillTotalCalories(
            config = treadmillConfig.copy(enabled = true),
            profile = userProfile
        ).roundToInt()

    val estimatedBattleRopesCalories: Int
        get() = CalorieAndTimerEngine.estimateBattleRopesCalories(
            config = battleRopesConfig,
            profile = userProfile
        ).roundToInt()
}

class KinetixMobileViewModel(
    private val appContext: Context,
    private val repository: KinetixRepository,
    private val healthConnectManager: HealthConnectManager,
    private val wearableBridge: WearableBridge
) : ViewModel() {

    private val syncPrefs by lazy {
        appContext.getSharedPreferences(PREFS_SYNC, Context.MODE_PRIVATE)
    }

    private val _uiState = MutableStateFlow(
        run {
            val prefs = appContext.getSharedPreferences(PREFS_SYNC, Context.MODE_PRIVATE)
            KinetixMobileUiState(
                userProfile = UserProfile(
                    weightKg = prefs.getFloat(KEY_PROFILE_WEIGHT_KG, 97.0f).toDouble(),
                    heightCm = prefs.getFloat(KEY_PROFILE_HEIGHT_CM, 178.0f).toDouble(),
                    ageYears = prefs.getInt(KEY_PROFILE_AGE_YEARS, 25),
                    isMale = prefs.getBoolean(KEY_PROFILE_IS_MALE, true)
                ),
                remindersEnabled = ReminderPreferences.isEnabled(appContext),
                lastHealthSyncEpochMs = prefs.getLong(KEY_LAST_HEALTH_SYNC_MS, 0L)
            )
        }
    )
    val uiState: StateFlow<KinetixMobileUiState> = _uiState.asStateFlow()

    private var localTimerJob: Job? = null
    private var activeSessionStartedMs: Long = 0L
    private var latestAllProgressions: List<WeightProgressionEntity> = emptyList()
    private var hasAutoSyncedHealthThisLaunch = false
    private var hasLoadedSessionsOnce = false
    private var hasLoadedSetLogsOnce = false
    private var hasEvaluatedLaunchPrompt = false
    private var lastObservedLocalDate: LocalDate = LocalDate.now()

    init {
        viewModelScope.launch {
            repository.ensureSeeded()
            runOneTimeSeatedAbCrunchBackfillIfNeeded()
            refreshEnvironmentStatus(autoSyncHistory = true)
        }
        observeDatabase()
        observeWatchBus()
    }

    private suspend fun runOneTimeSeatedAbCrunchBackfillIfNeeded() {
        if (syncPrefs.getBoolean(KEY_BACKFILLED_AB_CRUNCH_2026_12_10_11, false)) return
        repository.backfillSeatedAbCrunchDec10And11()
        syncPrefs.edit().putBoolean(KEY_BACKFILLED_AB_CRUNCH_2026_12_10_11, true).apply()
    }

    private fun observeDatabase() {
        viewModelScope.launch {
            repository.observeAllExercises().collect { exercises ->
                _uiState.update { state ->
                    val refreshedEditable = if (state.currentScreen == MobileScreen.WORKOUT_SETUP &&
                        !state.isCustomSetupMode &&
                        state.editableExercises.isEmpty()
                    ) {
                        buildEditableList(
                            allExercises = exercises,
                            mode = state.selectedMode,
                            upperSplit = state.selectedUpperSplit,
                            includeCardioCore = state.includeCardioCoreFinisher
                        )
                    } else {
                        state.editableExercises
                    }
                    recomputeDerivedHistory(
                        state.copy(
                            allExercises = exercises,
                            editableExercises = refreshedEditable
                        )
                    )
                }
            }
        }
        viewModelScope.launch {
            repository.observeAllProgressions().collect { all ->
                latestAllProgressions = all
                _uiState.update { state ->
                    recomputeDerivedHistory(
                        state.copy(progressionsByExercise = all.groupBy { p -> p.exerciseId })
                    )
                }
            }
        }
        viewModelScope.launch {
            repository.observeAllSessions().collect { sessions ->
                hasLoadedSessionsOnce = true
                _uiState.update { state ->
                    recomputeDerivedHistory(state.copy(allSessions = sessions))
                }
                evaluateScheduledLaunchPromptIfReady()
            }
        }
        viewModelScope.launch {
            repository.observeAllSetLogs().collect { logs ->
                hasLoadedSetLogsOnce = true
                _uiState.update { state ->
                    recomputeDerivedHistory(state.copy(allSetLogs = logs))
                }
                evaluateScheduledLaunchPromptIfReady()
            }
        }
    }

    private fun evaluateScheduledLaunchPromptIfReady() {
        if (hasEvaluatedLaunchPrompt || !hasLoadedSessionsOnce || !hasLoadedSetLogsOnce) return
        hasEvaluatedLaunchPrompt = true
        val state = _uiState.value
        val shouldPrompt = !state.todaySchedulePlan.isRestDay &&
            !state.isTodayScheduledAchieved &&
            state.activePlan == null &&
            state.liveTelemetry == null &&
            state.currentScreen == MobileScreen.MAIN_TABS
        if (shouldPrompt) {
            _uiState.update { it.copy(showScheduledLaunchPrompt = true) }
        }
    }

    private fun recomputeDerivedHistory(state: KinetixMobileUiState): KinetixMobileUiState {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        lastObservedLocalDate = today
        val exerciseModeLookup = state.allExercises.associate { it.id to it.mode }

        val sessionsByDate = state.allSessions.groupBy {
            Instant.ofEpochMilli(it.finishedAtEpochMs).atZone(zone).toLocalDate()
        }
        val logsByDate = state.allSetLogs.groupBy {
            Instant.ofEpochMilli(it.completedAtEpochMs).atZone(zone).toLocalDate()
        }
        // Exclude synthetic baseline seed rows so newly added exercises never fabricate workout history on past dates
        val progressionsByDate = latestAllProgressions
            .filterNot { ExerciseSeedData.isSeedProgression(it) }
            .groupBy {
                Instant.ofEpochMilli(it.recordedAtEpochMs).atZone(zone).toLocalDate()
            }

        val allDates = (sessionsByDate.keys + logsByDate.keys + progressionsByDate.keys)
        val activityMap = buildMap<LocalDate, DayActivitySummary> {
            allDates.forEach { date ->
                val daySessions = sessionsByDate[date].orEmpty()
                val dayLogs = logsByDate[date].orEmpty()
                val dayProgs = progressionsByDate[date].orEmpty()
                val modes = buildSet {
                    daySessions.forEach { s ->
                        add(s.mode)
                        if (s.treadmillIncluded || s.battleRopesIncluded) add(WorkoutMode.ONLY_CARDIO)
                    }
                    dayLogs.forEach { log ->
                        exerciseModeLookup[log.exerciseId]?.let { add(it) }
                    }
                }
                put(
                    date,
                    DayActivitySummary(
                        date = date,
                        modes = modes,
                        sessions = daySessions,
                        setLogs = dayLogs,
                        progressions = dayProgs
                    )
                )
            }
        }

        val todayLogs = logsByDate[today].orEmpty()
        val completedSetsToday = todayLogs.groupingBy { it.exerciseId }.eachCount()
        val todaySessions = sessionsByDate[today].orEmpty()
        val battleRopesDoneToday = todaySessions.any { it.battleRopesIncluded }

        // Determine recommended Upper Body split (respects fixed schedule: Mon = Upper A, Thu = Upper B)
        val todayPlan = WeeklySchedule.forDate(today)
        val lastUpperSession = state.allSessions.firstOrNull {
            it.mode == WorkoutMode.UPPER_BODY &&
                (it.splitTag == UpperBodySplit.UPPER_A.name || it.splitTag == UpperBodySplit.UPPER_B.name)
        }
        val lastUpperDate = lastUpperSession?.let {
            Instant.ofEpochMilli(it.finishedAtEpochMs).atZone(zone).toLocalDate()
        }
        val scheduledUpperSplit = todayPlan.upperSplit
        val recommendedUpper = when {
            scheduledUpperSplit != null -> scheduledUpperSplit
            lastUpperSession == null -> UpperBodySplit.UPPER_A
            lastUpperDate == today -> UpperBodySplit.valueOf(lastUpperSession.splitTag)
            lastUpperSession.splitTag == UpperBodySplit.UPPER_A.name -> UpperBodySplit.UPPER_B
            else -> UpperBodySplit.UPPER_A
        }

        val upperExercises = state.allExercises.filter { it.mode == WorkoutMode.UPPER_BODY }
        val upperAExercises = ExerciseSeedData.filterForUpperSplit(upperExercises, UpperBodySplit.UPPER_A)
        val upperBExercises = ExerciseSeedData.filterForUpperSplit(upperExercises, UpperBodySplit.UPPER_B)
        val upperADoneCount = upperAExercises.count { (completedSetsToday[it.id] ?: 0) >= it.defaultSets }
        val upperBDoneCount = upperBExercises.count { (completedSetsToday[it.id] ?: 0) >= it.defaultSets }
        val upperAAnySets = upperAExercises.any { (completedSetsToday[it.id] ?: 0) > 0 }
        val upperBAnySets = upperBExercises.any { (completedSetsToday[it.id] ?: 0) > 0 }
        val upperADone = upperAExercises.isNotEmpty() && upperADoneCount == upperAExercises.size
        val upperBDone = upperBExercises.isNotEmpty() && upperBDoneCount == upperBExercises.size

        val lowerExercises = state.allExercises.filter { it.mode == WorkoutMode.LOWER_BODY }
        val lowerDoneCount = lowerExercises.count { (completedSetsToday[it.id] ?: 0) >= it.defaultSets }
        val lowerAnySets = lowerExercises.any { (completedSetsToday[it.id] ?: 0) > 0 }
        val lowerDone = lowerExercises.isNotEmpty() && lowerDoneCount == lowerExercises.size

        val hasCompletedUpperSessionToday = todaySessions.any {
            it.mode == WorkoutMode.UPPER_BODY && !it.sessionId.startsWith("daily_")
        }
        val hasCompletedLowerSessionToday = todaySessions.any {
            it.mode == WorkoutMode.LOWER_BODY && !it.sessionId.startsWith("daily_")
        }

        val completedModesToday = buildSet {
            if (upperADone || upperBDone || hasCompletedUpperSessionToday) {
                add(WorkoutMode.UPPER_BODY)
            }
            if (lowerDone || hasCompletedLowerSessionToday) {
                add(WorkoutMode.LOWER_BODY)
            }
            todaySessions.forEach { session ->
                if (session.mode == WorkoutMode.ONLY_CARDIO || session.treadmillIncluded || session.battleRopesIncluded) {
                    add(WorkoutMode.ONLY_CARDIO)
                }
                if (session.mode == WorkoutMode.CARDIO_SWIMMING) {
                    add(WorkoutMode.CARDIO_SWIMMING)
                }
            }
        }

        // Compute current week (Mon -> Sun) flexible quota & Planned vs Actual breakdown for ALL 7 days
        val monday = WeeklySchedule.mondayOfWeek(today)
        val weekPlanVsActual = (0L..6L).map { offset ->
            val date = monday.plusDays(offset)
            buildDayPlanVsActual(
                date = date,
                today = today,
                daySummary = activityMap[date],
                allExercises = state.allExercises,
                userProfile = state.userProfile
            )
        }
        val weekProgress = weekPlanVsActual.map { item ->
            val daySummary = activityMap[item.date]
            val modesOnDay = if (item.date == today) completedModesToday else daySummary?.modes.orEmpty()
            val status = when (item.outcome) {
                TodayPlanOutcome.BONUS_ACHIEVED -> ScheduleDayStatus.BONUS_DONE
                TodayPlanOutcome.REST_DAY -> ScheduleDayStatus.REST_DAY
                TodayPlanOutcome.ACHIEVED -> ScheduleDayStatus.DONE
                TodayPlanOutcome.IN_PROGRESS, TodayPlanOutcome.NOT_ACHIEVED -> ScheduleDayStatus.TODAY_PENDING
                TodayPlanOutcome.MISSED -> ScheduleDayStatus.MISSED
                TodayPlanOutcome.UPCOMING -> ScheduleDayStatus.UPCOMING
            }
            WeeklyDayProgress(
                date = item.date,
                plan = item.plan,
                status = status,
                caloriesLogged = item.actualCalories,
                actualModes = modesOnDay
            )
        }

        // Track flexible weekly quota: 2 Upper + 2 Lower + 1 Dedicated Cardio/Swim
        var upperQuotaDays = 0
        var lowerQuotaDays = 0
        var cardioQuotaDays = 0
        (0L..6L).forEach { offset ->
            val d = monday.plusDays(offset)
            val summary = activityMap[d] ?: return@forEach
            val fullSessions = summary.sessions.filter { !it.sessionId.startsWith("daily_") }
            val setsOnDay = summary.setLogs.groupingBy { it.exerciseId }.eachCount()
            val fullUpperDay = fullSessions.any { it.mode == WorkoutMode.UPPER_BODY } ||
                (upperAExercises.isNotEmpty() && upperAExercises.all { (setsOnDay[it.id] ?: 0) >= it.defaultSets }) ||
                (upperBExercises.isNotEmpty() && upperBExercises.all { (setsOnDay[it.id] ?: 0) >= it.defaultSets })
            val fullLowerDay = fullSessions.any { it.mode == WorkoutMode.LOWER_BODY } ||
                (lowerExercises.isNotEmpty() && lowerExercises.all { (setsOnDay[it.id] ?: 0) >= it.defaultSets })
            val dedicatedCardioDay = summary.sessions.any {
                it.mode == WorkoutMode.ONLY_CARDIO ||
                    it.mode == WorkoutMode.CARDIO_SWIMMING ||
                    it.battleRopesIncluded
            }
            if (fullUpperDay) upperQuotaDays++
            if (fullLowerDay) lowerQuotaDays++
            if (dedicatedCardioDay) cardioQuotaDays++
        }
        val weeklyQuota = WeeklySchedule.computeWeeklyQuota(
            upperDays = upperQuotaDays,
            lowerDays = lowerQuotaDays,
            cardioDedicatedDays = cardioQuotaDays
        )

        val todayPlanItem = weekPlanVsActual.first { it.date == today }
        val isTodayAchieved = todayPlanItem.outcome == TodayPlanOutcome.ACHIEVED ||
            todayPlanItem.outcome == TodayPlanOutcome.BONUS_ACHIEVED

        val todayActualSummary = TodayActualSummary(
            actualTitle = todayPlanItem.actualTitle,
            actualDetail = todayPlanItem.actualDetail,
            outcome = todayPlanItem.outcome,
            statusLabel = todayPlanItem.statusLabel,
            hasAnyActivity = todayPlanItem.hasAnyActivity
        )

        val nextSuggestion = when {
            weeklyQuota.isWeeklyGoalMet -> "Weekly goal met · ${weeklyQuota.compactSummary()}"
            todayPlan.isRestDay -> "Weekend Recovery · ${weeklyQuota.compactSummary()}"
            isTodayAchieved -> "${todayPlan.fullDay} achieved ✓ · ${weeklyQuota.compactSummary()}"
            else -> "Today's Plan: ${todayPlan.title}"
        }

        return state.copy(
            completedSetsToday = completedSetsToday,
            completedModesToday = completedModesToday,
            battleRopesCompletedToday = battleRopesDoneToday,
            recommendedUpperSplit = recommendedUpper,
            recommendedRotationText = nextSuggestion,
            weeklyScheduleProgress = weekProgress,
            weeklyPlanVsActual = weekPlanVsActual,
            weeklyQuota = weeklyQuota,
            todaySchedulePlan = todayPlan,
            todayActualSummary = todayActualSummary,
            isTodayScheduledAchieved = isTodayAchieved,
            activityByDate = activityMap
        )
    }

    private fun observeWatchBus() {
        viewModelScope.launch {
            MobileSessionBus.liveTelemetry.collect { telemetry ->
                if (telemetry != null) {
                    _uiState.update {
                        it.copy(
                            liveTelemetry = telemetry,
                            isActiveWorkoutPaused = telemetry.isPaused,
                            currentScreen = if (it.currentScreen == MobileScreen.WORKOUT_SETUP ||
                                it.currentScreen == MobileScreen.ACTIVE_WORKOUT
                            ) {
                                MobileScreen.ACTIVE_WORKOUT
                            } else {
                                it.currentScreen
                            }
                        )
                    }
                }
            }
        }
        viewModelScope.launch {
            MobileSessionBus.latestSummary.collect { summary ->
                if (summary != null) {
                    stopLocalFallbackTimer()
                    _uiState.update {
                        it.copy(
                            completedSummary = summary,
                            activePlan = null,
                            currentScreen = MobileScreen.WORKOUT_SUMMARY,
                            liveTelemetry = null
                        )
                    }
                    refreshEnvironmentStatus(autoSyncHistory = false)
                }
            }
        }
        viewModelScope.launch {
            MobileSessionBus.discardedSessionId.collect { discardedId ->
                if (discardedId != null) {
                    MobileSessionBus.consumeDiscarded()
                    stopLocalFallbackTimer()
                    _uiState.update { state ->
                        val nextScreen = if (state.currentScreen == MobileScreen.ACTIVE_WORKOUT) {
                            MobileScreen.MAIN_TABS
                        } else {
                            state.currentScreen
                        }
                        state.copy(
                            activePlan = null,
                            liveTelemetry = null,
                            localFallbackElapsedSeconds = 0L,
                            localCompletedSets = emptyList(),
                            watchLaunchBanner = null,
                            currentScreen = nextScreen
                        )
                    }
                }
            }
        }
    }

    /** Resets all "Completed today" checkmarks & weekly status cleanly when crossing midnight. */
    fun refreshForCurrentDateIfNeeded() {
        val nowDate = LocalDate.now()
        if (nowDate != lastObservedLocalDate) {
            _uiState.update { state ->
                recomputeDerivedHistory(
                    state.copy(
                        selectedCalendarDate = nowDate,
                        selectedCalendarMonth = YearMonth.from(nowDate)
                    )
                )
            }
        }
    }

    fun refreshEnvironmentStatus(autoSyncHistory: Boolean = false) {
        refreshForCurrentDateIfNeeded()
        viewModelScope.launch {
            val health = healthConnectManager.readTodaySnapshot(
                previousSnapshot = _uiState.value.healthSnapshot
            )
            val watchNodes = wearableBridge.findConnectedWatchNodes()
            val primaryWatch = watchNodes.firstOrNull { it.isNearby } ?: watchNodes.firstOrNull()
            _uiState.update {
                it.copy(
                    healthSnapshot = health,
                    connectedWatchName = primaryWatch?.displayName
                )
            }
            if (autoSyncHistory && health.hasPermissions && !hasAutoSyncedHealthThisLaunch) {
                hasAutoSyncedHealthThisLaunch = true
                syncHealthConnectHistory()
            }
        }
    }

    fun syncHealthConnectHistory() {
        if (_uiState.value.isSyncingHealthConnect) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingHealthConnect = true) }
            try {
                val previousHealth = _uiState.value.healthSnapshot
                val needOneTimeSegmentBackfill = !syncPrefs.getBoolean(KEY_BACKFILLED_HC_ACTIVE_V2, false)
                val (report, pushedExercisesCount, health) = withTimeout(25_000L) {
                    withContext(Dispatchers.IO) {
                        val rep = repository.syncHistoricalFromHealthConnect(healthConnectManager)
                        val pushed = if (!rep.interruptedByBackground) {
                            repository.pushRecentExerciseLogsToHealthConnect(
                                healthConnectManager = healthConnectManager,
                                forceRepushDetailed = needOneTimeSegmentBackfill,
                                preloadedExternalWindows = rep.externalOverlapWindows
                            ).also {
                                if (needOneTimeSegmentBackfill && it > 0) {
                                    syncPrefs.edit().putBoolean(KEY_BACKFILLED_HC_ACTIVE_V2, true).apply()
                                }
                            }
                        } else {
                            0
                        }
                        val snap = healthConnectManager.readTodaySnapshot(previousSnapshot = previousHealth)
                        Triple(rep, pushed, snap)
                    }
                }
                val statusMsg = when {
                    !health.hasPermissions -> "Grant Health Connect permission to sync workouts"
                    report.interruptedByBackground -> "Keep app open briefly to finish Google Health sync"
                    report.importedCount > 0 && pushedExercisesCount > 0 ->
                        "Imported ${report.importedCount} · Auto-logged $pushedExercisesCount to Google Health"
                    report.importedCount > 0 ->
                        "Imported ${report.importedCount} workouts · ${report.mergedOrSkippedDuplicates} duplicates prevented"
                    pushedExercisesCount > 0 ->
                        "Synced · $pushedExercisesCount exercise logs updated in Google Health"
                    report.totalExternalFound > 0 ->
                        "Up to date · ${report.mergedOrSkippedDuplicates} already synced (0 duplicates)"
                    else -> "Health Connect synced · Up to date"
                }
                val syncedAtMs = if (health.hasPermissions && !report.interruptedByBackground) {
                    System.currentTimeMillis().also { ts ->
                        syncPrefs.edit().putLong(KEY_LAST_HEALTH_SYNC_MS, ts).apply()
                    }
                } else {
                    _uiState.value.lastHealthSyncEpochMs
                }
                _uiState.update {
                    it.copy(
                        healthSnapshot = health,
                        healthSyncStatusText = statusMsg,
                        lastHealthSyncEpochMs = syncedAtMs
                    )
                }
            } catch (_: TimeoutCancellationException) {
                _uiState.update {
                    it.copy(healthSyncStatusText = "Google Health sync timed out — tap Sync to retry")
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(healthSyncStatusText = "Sync paused — tap Sync while app is open")
                }
            } finally {
                _uiState.update { it.copy(isSyncingHealthConnect = false) }
            }
        }
    }

    fun selectTab(tab: MobileTab) {
        refreshForCurrentDateIfNeeded()
        _uiState.update { it.copy(selectedTab = tab, currentScreen = MobileScreen.MAIN_TABS) }
    }

    fun updateUserProfile(profile: UserProfile) {
        val sanitized = UserProfile(
            weightKg = profile.weightKg.coerceIn(35.0, 220.0),
            heightCm = profile.heightCm.coerceIn(120.0, 230.0),
            ageYears = profile.ageYears.coerceIn(14, 95),
            isMale = profile.isMale
        )
        syncPrefs.edit()
            .putFloat(KEY_PROFILE_WEIGHT_KG, sanitized.weightKg.toFloat())
            .putFloat(KEY_PROFILE_HEIGHT_CM, sanitized.heightCm.toFloat())
            .putInt(KEY_PROFILE_AGE_YEARS, sanitized.ageYears)
            .putBoolean(KEY_PROFILE_IS_MALE, sanitized.isMale)
            .apply()
        _uiState.update { state ->
            recomputeDerivedHistory(state.copy(userProfile = sanitized))
        }
    }

    fun selectProgressCategory(filter: ProgressCategoryFilter) {
        _uiState.update { it.copy(progressCategory = filter) }
    }

    fun selectProgressTimeRange(range: ProgressTimeRange) {
        val today = LocalDate.now()
        _uiState.update { state ->
            val clampedDate = state.selectedCalendarDate.coerceAtMost(today)
            val clampedMonth = if (state.selectedCalendarMonth.isAfter(YearMonth.from(today))) {
                YearMonth.from(today)
            } else {
                state.selectedCalendarMonth
            }
            state.copy(
                progressTimeRange = range,
                selectedCalendarDate = clampedDate,
                selectedCalendarMonth = if (range == ProgressTimeRange.DAY || range == ProgressTimeRange.WEEK) {
                    YearMonth.from(clampedDate)
                } else {
                    clampedMonth
                }
            )
        }
    }

    fun selectCalendarDate(date: LocalDate) {
        val today = LocalDate.now()
        val clamped = date.coerceAtMost(today)
        _uiState.update {
            it.copy(
                selectedCalendarDate = clamped,
                selectedCalendarMonth = YearMonth.from(clamped)
            )
        }
    }

    /** Steps backward (-1) or forward (+1) by Day, Week, or Month according to the active Progress timeframe. */
    fun stepProgressPeriod(delta: Long) {
        val today = LocalDate.now()
        val thisMonth = YearMonth.from(today)
        val thisMonday = WeeklySchedule.mondayOfWeek(today)
        _uiState.update { state ->
            when (state.progressTimeRange) {
                ProgressTimeRange.DAY -> {
                    val nextDate = state.selectedCalendarDate.plusDays(delta).coerceAtMost(today)
                    state.copy(
                        selectedCalendarDate = nextDate,
                        selectedCalendarMonth = YearMonth.from(nextDate)
                    )
                }
                ProgressTimeRange.WEEK -> {
                    val currentMonday = WeeklySchedule.mondayOfWeek(state.selectedCalendarDate)
                    val nextMonday = currentMonday.plusWeeks(delta).coerceAtMost(thisMonday)
                    val targetDate = if (nextMonday == thisMonday) today else nextMonday
                    state.copy(
                        selectedCalendarDate = targetDate,
                        selectedCalendarMonth = YearMonth.from(targetDate)
                    )
                }
                ProgressTimeRange.MONTH -> {
                    val nextMonth = state.selectedCalendarMonth.plusMonths(delta)
                    val clampedMonth = if (nextMonth.isAfter(thisMonth)) thisMonth else nextMonth
                    val targetDate = if (clampedMonth == thisMonth) {
                        today
                    } else {
                        clampedMonth.atDay(
                            state.selectedCalendarDate.dayOfMonth.coerceAtMost(clampedMonth.lengthOfMonth())
                        )
                    }
                    state.copy(
                        selectedCalendarMonth = clampedMonth,
                        selectedCalendarDate = targetDate
                    )
                }
                ProgressTimeRange.ALL_TIME -> state
            }
        }
    }

    fun changeCalendarMonth(deltaMonths: Long) {
        val today = LocalDate.now()
        val thisMonth = YearMonth.from(today)
        _uiState.update { state ->
            val nextMonth = state.selectedCalendarMonth.plusMonths(deltaMonths)
            val clampedMonth = if (nextMonth.isAfter(thisMonth)) thisMonth else nextMonth
            val targetDate = if (clampedMonth == thisMonth) {
                state.selectedCalendarDate.coerceAtMost(today)
            } else {
                clampedMonth.atDay(
                    state.selectedCalendarDate.dayOfMonth.coerceAtMost(clampedMonth.lengthOfMonth())
                )
            }
            state.copy(
                selectedCalendarMonth = clampedMonth,
                selectedCalendarDate = targetDate
            )
        }
    }

    fun jumpCalendarToToday() {
        val today = LocalDate.now()
        _uiState.update {
            it.copy(
                selectedCalendarDate = today,
                selectedCalendarMonth = YearMonth.from(today)
            )
        }
    }

    fun reclassifyImportedSession(sessionId: String, newMode: WorkoutMode) {
        viewModelScope.launch {
            repository.reclassifySessionMode(sessionId, newMode)
            repository.syncSessionToHealthConnect(sessionId, healthConnectManager)
        }
    }

    fun deleteWorkoutSession(sessionId: String) {
        if (sessionId in _uiState.value.deletingSessionIds) return
        _uiState.update { it.copy(deletingSessionIds = it.deletingSessionIds + sessionId) }
        viewModelScope.launch {
            try {
                repository.deleteWorkoutSession(sessionId, healthConnectManager)
                refreshEnvironmentStatus(autoSyncHistory = false)
            } finally {
                _uiState.update { it.copy(deletingSessionIds = it.deletingSessionIds - sessionId) }
            }
        }
    }

    fun editSavedSetLog(setLogId: Long, actualReps: Int, weight: Double) {
        viewModelScope.launch {
            val sessionId = repository.updateSetLog(setLogId, actualReps, weight)
            if (sessionId != null) {
                repository.syncSessionToHealthConnect(sessionId, healthConnectManager)
            }
        }
    }

    fun deleteSavedSetLog(setLogId: Long) {
        viewModelScope.launch {
            val sessionId = repository.deleteSetLog(setLogId, _uiState.value.userProfile)
            if (sessionId != null) {
                repository.syncSessionToHealthConnect(sessionId, healthConnectManager)
            }
        }
    }

    fun editSavedWorkoutSession(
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
        viewModelScope.launch {
            repository.updateSessionDetails(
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
            repository.syncSessionToHealthConnect(sessionId, healthConnectManager)
        }
    }

    fun openWorkoutMode(mode: WorkoutMode, explicitUpperSplit: UpperBodySplit? = null) {
        refreshForCurrentDateIfNeeded()
        val state = _uiState.value
        val splitToOpen = explicitUpperSplit ?: state.recommendedUpperSplit
        val includeCoreInCardio = mode == WorkoutMode.ONLY_CARDIO
        val planned = buildEditableList(
            allExercises = state.allExercises,
            mode = mode,
            upperSplit = splitToOpen,
            includeCardioCore = includeCoreInCardio
        )

        _uiState.update {
            it.copy(
                selectedMode = mode,
                isCustomSetupMode = false,
                selectedUpperSplit = splitToOpen,
                editableExercises = planned,
                includeTreadmillAddon = mode.supportsTreadmillAddon,
                treadmillConfig = TreadmillConfig(enabled = mode.supportsTreadmillAddon),
                battleRopesConfig = BattleRopesConfig(enabled = mode == WorkoutMode.ONLY_CARDIO),
                includeCardioCoreFinisher = includeCoreInCardio,
                historySheetExerciseId = null,
                showScheduledLaunchPrompt = false,
                watchLaunchBanner = null,
                currentScreen = MobileScreen.WORKOUT_SETUP
            )
        }
    }

    /** Toggles the optional Seated Ab Crunch Machine core finisher on Cardio + Battle Ropes day. */
    fun setIncludeCardioCoreFinisher(enabled: Boolean) {
        _uiState.update { state ->
            if (state.selectedMode != WorkoutMode.ONLY_CARDIO || state.isCustomSetupMode) return@update state
            val updatedList = if (enabled) {
                val existingAb = state.editableExercises.firstOrNull { it.exerciseId == ExerciseSeedData.ID_SEATED_AB_CRUNCH }
                if (existingAb != null) {
                    state.editableExercises
                } else {
                    val abEntity = state.allExercises.firstOrNull { it.id == ExerciseSeedData.ID_SEATED_AB_CRUNCH }
                    val abPlanned = abEntity?.toPlanned(0) ?: ExerciseSeedData.defaultCardioCoreExercise()
                    listOf(abPlanned)
                }
            } else {
                state.editableExercises.filterNot { it.exerciseId == ExerciseSeedData.ID_SEATED_AB_CRUNCH }
            }
            state.copy(
                includeCardioCoreFinisher = enabled,
                editableExercises = updatedList
            )
        }
    }

    /** Opens a Custom / Freestyle workout builder where user can add ANY exercises/cardio or pick on the fly. */
    fun openCustomWorkoutSetup() {
        _uiState.update {
            it.copy(
                selectedMode = WorkoutMode.UPPER_BODY,
                isCustomSetupMode = true,
                selectedUpperSplit = UpperBodySplit.ALL,
                editableExercises = emptyList(),
                includeTreadmillAddon = false,
                treadmillConfig = TreadmillConfig(enabled = false),
                battleRopesConfig = BattleRopesConfig(enabled = false),
                historySheetExerciseId = null,
                showScheduledLaunchPrompt = false,
                watchLaunchBanner = null,
                currentScreen = MobileScreen.WORKOUT_SETUP
            )
        }
    }

    fun addExerciseToSetup(exerciseId: String) {
        _uiState.update { state ->
            if (state.editableExercises.any { it.exerciseId == exerciseId }) return@update state
            val entity = state.allExercises.firstOrNull { it.id == exerciseId } ?: return@update state
            val planned = entity.toPlanned(state.editableExercises.size)
            state.copy(editableExercises = state.editableExercises + planned)
        }
    }

    fun removeExerciseFromSetup(exerciseId: String) {
        _uiState.update { state ->
            state.copy(editableExercises = state.editableExercises.filterNot { it.exerciseId == exerciseId })
        }
    }

    fun dismissScheduledLaunchPrompt() {
        _uiState.update { it.copy(showScheduledLaunchPrompt = false) }
    }

    fun toggleSmartReminders() {
        val next = !_uiState.value.remindersEnabled
        ReminderPreferences.setEnabled(appContext, next)
        WorkoutReminderScheduler.ensureScheduled(appContext)
        _uiState.update {
            it.copy(
                remindersEnabled = next,
                reminderStatusText = if (next) {
                    "Smart phone & watch reminders on"
                } else {
                    "Smart reminders paused"
                }
            )
        }
    }

    fun selectUpperBodySplit(split: UpperBodySplit) {
        _uiState.update { state ->
            val planned = buildEditableList(state.allExercises, WorkoutMode.UPPER_BODY, split)
            state.copy(
                selectedUpperSplit = split,
                editableExercises = planned
            )
        }
    }

    fun navigateBackToDashboard() {
        MobileSessionBus.consumeSummary()
        _uiState.update {
            val wasSummary = it.currentScreen == MobileScreen.WORKOUT_SUMMARY
            it.copy(
                currentScreen = MobileScreen.MAIN_TABS,
                historySheetExerciseId = null,
                watchLaunchBanner = null,
                completedSummary = if (wasSummary) null else it.completedSummary,
                activePlan = if (wasSummary) null else it.activePlan
            )
        }
        refreshEnvironmentStatus(autoSyncHistory = false)
    }

    /** Returns to the active workout screen if a workout is currently running in the background. */
    fun resumeActiveWorkoutScreen() {
        val state = _uiState.value
        if (state.activePlan != null || state.liveTelemetry != null) {
            _uiState.update { it.copy(currentScreen = MobileScreen.ACTIVE_WORKOUT) }
        }
    }

    /** Handles system back / predictive swipe-back cleanly across every mobile screen & tab. */
    fun handleSystemBack(): Boolean {
        val state = _uiState.value
        return when {
            state.showScheduledLaunchPrompt -> {
                dismissScheduledLaunchPrompt()
                true
            }
            state.historySheetExerciseId != null -> {
                dismissExerciseHistorySheet()
                true
            }
            state.currentScreen == MobileScreen.WORKOUT_SETUP -> {
                navigateBackToDashboard()
                true
            }
            state.currentScreen == MobileScreen.WORKOUT_SUMMARY -> {
                stopLocalFallbackTimer()
                MobileSessionBus.consumeSummary()
                _uiState.update {
                    it.copy(
                        currentScreen = MobileScreen.MAIN_TABS,
                        selectedTab = MobileTab.HOME,
                        activePlan = null,
                        completedSummary = null
                    )
                }
                true
            }
            state.currentScreen == MobileScreen.ACTIVE_WORKOUT -> {
                // Keep live session running and return to current tab (shows "Workout Active · Resume" banner)
                _uiState.update { it.copy(currentScreen = MobileScreen.MAIN_TABS) }
                true
            }
            state.currentScreen == MobileScreen.MAIN_TABS && state.selectedTab != MobileTab.HOME -> {
                selectTab(MobileTab.HOME)
                true
            }
            else -> false
        }
    }

    fun setIncludeTreadmill(enabled: Boolean) {
        _uiState.update { state ->
            if (!state.isCustomSetupMode && !state.selectedMode.supportsTreadmillAddon) state
            else state.copy(
                includeTreadmillAddon = enabled,
                treadmillConfig = state.treadmillConfig.copy(enabled = enabled)
            )
        }
    }

    fun updateTreadmillSpeed(speedKmh: Double) {
        val snapped = (speedKmh * 10.0).roundToInt() / 10.0
        val clamped = snapped.coerceIn(TreadmillConfig.MIN_SPEED_KMH, TreadmillConfig.MAX_SPEED_KMH)
        _uiState.update { it.copy(treadmillConfig = it.treadmillConfig.copy(mainSpeedKmh = clamped)) }
    }

    fun adjustTreadmillWarmupMinutes(delta: Int) {
        _uiState.update {
            val next = (it.treadmillConfig.warmupMinutes + delta).coerceIn(0, 15)
            it.copy(treadmillConfig = it.treadmillConfig.copy(warmupMinutes = next))
        }
    }

    fun adjustTreadmillMainMinutes(delta: Int) {
        _uiState.update {
            val next = (it.treadmillConfig.mainBlockMinutes + delta).coerceIn(5, 90)
            it.copy(treadmillConfig = it.treadmillConfig.copy(mainBlockMinutes = next))
        }
    }

    fun adjustTreadmillCooldownMinutes(delta: Int) {
        _uiState.update {
            val next = (it.treadmillConfig.cooldownMinutes + delta).coerceIn(0, 15)
            it.copy(treadmillConfig = it.treadmillConfig.copy(cooldownMinutes = next))
        }
    }

    fun adjustTreadmillInclinePercent(delta: Int) {
        _uiState.update {
            val next = (it.treadmillConfig.mainInclinePercent + delta).coerceIn(0, 20)
            it.copy(treadmillConfig = it.treadmillConfig.copy(mainInclinePercent = next))
        }
    }

    fun setBattleRopesEnabled(enabled: Boolean) {
        _uiState.update { it.copy(battleRopesConfig = it.battleRopesConfig.copy(enabled = enabled)) }
    }

    fun adjustBattleRopesRounds(delta: Int) {
        _uiState.update {
            val next = (it.battleRopesConfig.rounds + delta).coerceIn(2, 15)
            it.copy(battleRopesConfig = it.battleRopesConfig.copy(rounds = next))
        }
    }

    fun adjustBattleRopesWorkSec(delta: Int) {
        _uiState.update {
            val next = (it.battleRopesConfig.workSeconds + delta).coerceIn(15, 60)
            it.copy(battleRopesConfig = it.battleRopesConfig.copy(workSeconds = next))
        }
    }

    fun adjustBattleRopesRestSec(delta: Int) {
        _uiState.update {
            val next = (it.battleRopesConfig.restSeconds + delta).coerceIn(15, 60)
            it.copy(battleRopesConfig = it.battleRopesConfig.copy(restSeconds = next))
        }
    }

    fun markBattleRopesCompletedToday() {
        val state = _uiState.value
        if (state.battleRopesCompletedToday) return
        viewModelScope.launch {
            val dailySessionId = repository.logBattleRopesCompletedToday(
                config = state.battleRopesConfig,
                profile = state.userProfile
            )
            repository.syncSessionToHealthConnect(dailySessionId, healthConnectManager)
        }
    }

    fun adjustExerciseSets(exerciseId: String, delta: Int) {
        var updatedEx: PlannedExercise? = null
        _uiState.update { state ->
            state.copy(
                editableExercises = state.editableExercises.map { ex ->
                    if (ex.exerciseId == exerciseId) {
                        val next = ex.copy(targetSets = (ex.targetSets + delta).coerceIn(1, 8))
                        updatedEx = next
                        next
                    } else ex
                }
            )
        }
        updatedEx?.let { persistExerciseEdits(it) }
    }

    fun adjustExerciseReps(exerciseId: String, delta: Int) {
        var updatedEx: PlannedExercise? = null
        _uiState.update { state ->
            state.copy(
                editableExercises = state.editableExercises.map { ex ->
                    if (ex.exerciseId == exerciseId) {
                        val next = ex.copy(targetReps = (ex.targetReps + delta).coerceIn(1, 30))
                        updatedEx = next
                        next
                    } else ex
                }
            )
        }
        updatedEx?.let { persistExerciseEdits(it) }
    }

    fun adjustExerciseWeight(exerciseId: String, delta: Double) {
        var updatedEx: PlannedExercise? = null
        _uiState.update { state ->
            state.copy(
                editableExercises = state.editableExercises.map { ex ->
                    if (ex.exerciseId == exerciseId) {
                        val updated = (ex.weight + delta).coerceIn(0.0, 500.0)
                        val rounded = (updated * 2.0).roundToInt() / 2.0
                        val next = ex.copy(weight = rounded)
                        updatedEx = next
                        next
                    } else ex
                }
            )
        }
        updatedEx?.let { persistExerciseEdits(it) }
    }

    /** Switches exercise input unit between KG and LB while cleanly rounding without noisy conversion decimals. */
    fun setExerciseWeightUnit(exerciseId: String, newUnit: WeightUnit) {
        var updatedEx: PlannedExercise? = null
        _uiState.update { state ->
            state.copy(
                editableExercises = state.editableExercises.map { ex ->
                    if (ex.exerciseId == exerciseId && ex.unit != newUnit) {
                        val converted = when (newUnit) {
                            WeightUnit.KG -> UnitFormatter.toKg(ex.weight, ex.unit)
                            WeightUnit.LB -> UnitFormatter.toLbs(ex.weight, ex.unit)
                        }
                        val rounded = if (converted < 20.0) {
                            (converted * 2.0).roundToInt() / 2.0
                        } else {
                            converted.roundToInt().toDouble()
                        }
                        val next = ex.copy(weight = rounded.coerceIn(0.0, 500.0), unit = newUnit)
                        updatedEx = next
                        next
                    } else ex
                }
            )
        }
        updatedEx?.let { persistExerciseEdits(it) }
    }

    fun setExerciseRestSeconds(exerciseId: String, seconds: Int) {
        val clamped = seconds.coerceIn(30, 300)
        var updatedEx: PlannedExercise? = null
        _uiState.update { state ->
            state.copy(
                editableExercises = state.editableExercises.map { ex ->
                    if (ex.exerciseId == exerciseId) {
                        val next = ex.copy(restSeconds = clamped)
                        updatedEx = next
                        next
                    } else ex
                }
            )
        }
        updatedEx?.let { persistExerciseEdits(it) }
    }

    fun adjustExerciseRestSeconds(exerciseId: String, deltaSeconds: Int) {
        var updatedEx: PlannedExercise? = null
        _uiState.update { state ->
            state.copy(
                editableExercises = state.editableExercises.map { ex ->
                    if (ex.exerciseId == exerciseId) {
                        val next = ex.copy(restSeconds = (ex.restSeconds + deltaSeconds).coerceIn(30, 300))
                        updatedEx = next
                        next
                    } else ex
                }
            )
        }
        updatedEx?.let { persistExerciseEdits(it) }
    }

    private fun persistExerciseEdits(ex: PlannedExercise) {
        viewModelScope.launch {
            repository.saveExercisePreWorkoutEdits(
                exerciseId = ex.exerciseId,
                weight = ex.weight,
                unit = ex.unit,
                sets = ex.targetSets,
                reps = ex.targetReps,
                restSeconds = ex.restSeconds
            )
        }
    }

    fun logSingleSetToday(exercise: PlannedExercise) {
        val state = _uiState.value
        val splitTag = if (exercise.mode == WorkoutMode.UPPER_BODY && state.selectedUpperSplit != UpperBodySplit.ALL) {
            state.selectedUpperSplit.name
        } else ""
        viewModelScope.launch {
            val dailySessionId = repository.logQuickSetsForToday(
                exercise = exercise,
                setsToAdd = 1,
                splitTag = splitTag,
                profile = state.userProfile
            )
            repository.syncSessionToHealthConnect(dailySessionId, healthConnectManager)
        }
    }

    fun completeExerciseToday(exercise: PlannedExercise) {
        val state = _uiState.value
        val splitTag = if (exercise.mode == WorkoutMode.UPPER_BODY && state.selectedUpperSplit != UpperBodySplit.ALL) {
            state.selectedUpperSplit.name
        } else ""
        viewModelScope.launch {
            val doneSoFar = _uiState.value.completedSetsToday[exercise.exerciseId] ?: 0
            if (doneSoFar >= exercise.targetSets) return@launch
            val remaining = exercise.targetSets - doneSoFar
            val dailySessionId = repository.logQuickSetsForToday(
                exercise = exercise,
                setsToAdd = remaining,
                splitTag = splitTag,
                profile = state.userProfile
            )
            repository.syncSessionToHealthConnect(dailySessionId, healthConnectManager)
        }
    }

    fun undoExerciseCompletedToday(exerciseId: String, mode: WorkoutMode) {
        viewModelScope.launch {
            val dailySessionId = repository.resetExerciseCompletedToday(
                exerciseId = exerciseId,
                mode = mode,
                profile = _uiState.value.userProfile
            )
            repository.syncSessionToHealthConnect(dailySessionId, healthConnectManager)
        }
    }

    fun openExerciseHistorySheet(exerciseId: String) {
        _uiState.update { it.copy(historySheetExerciseId = exerciseId) }
    }

    fun dismissExerciseHistorySheet() {
        _uiState.update { it.copy(historySheetExerciseId = null) }
    }

    fun startWorkout() {
        val state = _uiState.value
        if (state.isLaunchingWorkout) return

        val now = System.currentTimeMillis()
        activeSessionStartedMs = now

        val treadmillConfig = when {
            state.isCustomSetupMode ->
                if (state.includeTreadmillAddon) state.treadmillConfig.copy(enabled = true) else null
            state.selectedMode == WorkoutMode.UPPER_BODY ||
                state.selectedMode == WorkoutMode.LOWER_BODY ||
                state.selectedMode == WorkoutMode.ONLY_CARDIO ->
                if (state.includeTreadmillAddon) state.treadmillConfig.copy(enabled = true) else null
            else -> null
        }

        val battleRopes = if ((state.selectedMode == WorkoutMode.ONLY_CARDIO || state.isCustomSetupMode) &&
            state.battleRopesConfig.enabled
        ) {
            state.battleRopesConfig
        } else null

        val swimConfig = if (!state.isCustomSetupMode && state.selectedMode == WorkoutMode.CARDIO_SWIMMING) {
            SwimConfig(poolLengthMeters = 25, autoWaterLock = true)
        } else null

        val uncompleted = state.editableExercises.filter { ex ->
            !state.isExerciseCompletedToday(ex.exerciseId, ex.targetSets)
        }
        val exercisesForPlan = if (state.isCustomSetupMode) {
            state.editableExercises
        } else {
            uncompleted.ifEmpty { state.editableExercises }
        }
        val resolvedMode = when {
            !state.isCustomSetupMode -> state.selectedMode
            exercisesForPlan.isNotEmpty() -> exercisesForPlan.first().mode
            treadmillConfig != null || battleRopes != null -> WorkoutMode.ONLY_CARDIO
            else -> WorkoutMode.UPPER_BODY
        }
        val splitTag = when {
            state.isCustomSetupMode -> "CUSTOM"
            state.selectedMode == WorkoutMode.UPPER_BODY && state.selectedUpperSplit != UpperBodySplit.ALL ->
                state.selectedUpperSplit.name
            else -> ""
        }

        val plan = WorkoutPlanPayload(
            sessionId = UUID.randomUUID().toString(),
            mode = resolvedMode,
            splitTag = splitTag,
            isCustomWorkout = state.isCustomSetupMode,
            createdAtEpochMs = now,
            userProfile = state.userProfile,
            exercises = exercisesForPlan,
            treadmillConfig = treadmillConfig,
            battleRopesConfig = battleRopes,
            swimConfig = swimConfig,
            restDurationSeconds = exercisesForPlan.firstOrNull()?.restSeconds ?: 90
        )

        val initialLocalPhase = when {
            treadmillConfig?.enabled == true -> LocalActivePhase.TREADMILL
            plan.mode == WorkoutMode.CARDIO_SWIMMING -> LocalActivePhase.SWIMMING
            else -> LocalActivePhase.ACTIVITY_PICKER
        }

        _uiState.update {
            it.copy(
                isLaunchingWorkout = true,
                activePlan = plan,
                isActiveWorkoutPaused = false,
                localActivePhase = initialLocalPhase,
                localSelectedExerciseId = null,
                localFallbackElapsedSeconds = 0L,
                localTreadmillElapsedSeconds = 0,
                localTransitionRestSeconds = 0,
                localBattleRopesRound = 1,
                localBattleRopesWorking = true,
                localBattleRopesRemainingSeconds = battleRopes?.workSeconds ?: 30,
                localCompletedSets = emptyList(),
                liveTelemetry = null
            )
        }

        viewModelScope.launch {
            state.editableExercises.forEach { ex ->
                repository.saveExercisePreWorkoutEdits(
                    exerciseId = ex.exerciseId,
                    weight = ex.weight,
                    unit = ex.unit,
                    sets = ex.targetSets,
                    reps = ex.targetReps,
                    restSeconds = ex.restSeconds
                )
            }

            val launchResult = wearableBridge.sendPlanAndLaunchWatch(plan)
            startLocalFallbackTimer()

            _uiState.update {
                it.copy(
                    isLaunchingWorkout = false,
                    connectedWatchName = launchResult.connectedWatchName ?: it.connectedWatchName,
                    watchLaunchBanner = launchResult.statusMessage,
                    currentScreen = MobileScreen.ACTIVE_WORKOUT
                )
            }
        }
    }

    fun advanceActiveWorkoutPhase() {
        val state = _uiState.value
        val plan = state.activePlan
        val sessionId = plan?.sessionId ?: state.liveTelemetry?.sessionId.orEmpty()

        // Forward phase transition to Pixel Watch 4 (Treadmill -> Transition Rest -> Ropes/Lifts)
        if (sessionId.isNotBlank()) {
            viewModelScope.launch {
                wearableBridge.sendAdvancePhase(sessionId)
            }
        }

        // Also advance phone local fallback state immediately
        if (plan != null) {
            _uiState.update { current ->
                when (current.localActivePhase) {
                    LocalActivePhase.TREADMILL -> {
                        val hasStrength = plan.isCustomWorkout ||
                            ((plan.mode == WorkoutMode.UPPER_BODY || plan.mode == WorkoutMode.LOWER_BODY) &&
                                plan.exercises.isNotEmpty())
                        val hasRopes = plan.battleRopesConfig?.enabled == true
                        when {
                            hasStrength -> current.copy(
                                localActivePhase = LocalActivePhase.ACTIVITY_PICKER,
                                localSelectedExerciseId = null,
                                localTransitionRestSeconds = 0
                            )
                            hasRopes -> current.copy(
                                localActivePhase = LocalActivePhase.TRANSITION_REST,
                                localTransitionRestSeconds = 0
                            )
                            else -> current
                        }
                    }
                    LocalActivePhase.TRANSITION_REST -> {
                        if (plan.mode == WorkoutMode.ONLY_CARDIO && plan.battleRopesConfig?.enabled == true) {
                            current.copy(
                                localActivePhase = LocalActivePhase.BATTLE_ROPES,
                                localBattleRopesRound = 1,
                                localBattleRopesWorking = true,
                                localBattleRopesRemainingSeconds = plan.battleRopesConfig?.workSeconds ?: 30
                            )
                        } else {
                            current.copy(
                                localActivePhase = LocalActivePhase.ACTIVITY_PICKER,
                                localSelectedExerciseId = null
                            )
                        }
                    }
                    else -> current
                }
            }
        }
    }

    fun toggleActiveWorkoutPause() {
        val nextPaused = !_uiState.value.isActiveWorkoutPaused
        _uiState.update { it.copy(isActiveWorkoutPaused = nextPaused) }
        viewModelScope.launch {
            wearableBridge.sendPauseWorkout(nextPaused)
        }
    }

    fun undoLastActiveSet() {
        _uiState.update { state ->
            if (state.localCompletedSets.isEmpty()) state
            else state.copy(localCompletedSets = state.localCompletedSets.dropLast(1))
        }
        viewModelScope.launch {
            wearableBridge.sendUndoLastSet()
        }
    }

    /** Per-set active weight manual override during an active workout (syncs live to Pixel Watch 4). */
    fun adjustActiveExerciseWeight(exerciseId: String, delta: Double) {
        _uiState.update { state ->
            val plan = state.activePlan ?: return@update state
            val updatedExercises = plan.exercises.map { ex ->
                if (ex.exerciseId == exerciseId) {
                    val nextWeight = (((ex.weight + delta).coerceIn(0.0, 500.0)) * 2.0).roundToInt() / 2.0
                    ex.copy(weight = nextWeight)
                } else ex
            }
            state.copy(activePlan = plan.copy(exercises = updatedExercises))
        }
        viewModelScope.launch {
            wearableBridge.sendAdjustActiveWeight(delta)
        }
    }

    fun editActiveSet(
        completedAtEpochMs: Long,
        actualReps: Int,
        weight: Double,
        delete: Boolean = false
    ) {
        _uiState.update { state ->
            val updated = if (delete) {
                state.localCompletedSets.filterNot { it.completedAtEpochMs == completedAtEpochMs }
            } else {
                state.localCompletedSets.map { log ->
                    if (log.completedAtEpochMs == completedAtEpochMs) {
                        log.copy(
                            actualReps = actualReps.coerceIn(1, 100),
                            weight = weight.coerceAtLeast(0.0)
                        )
                    } else log
                }
            }
            state.copy(localCompletedSets = updated)
        }
        viewModelScope.launch {
            wearableBridge.sendEditActiveSet(
                EditActiveSetCommand(
                    completedAtEpochMs = completedAtEpochMs,
                    actualReps = actualReps,
                    weight = weight,
                    delete = delete
                )
            )
        }
    }

    /** Selects the next activity (any planned or out-of-plan exercise, Treadmill, or Battle Ropes) and syncs to Pixel Watch 4. */
    fun selectActiveWorkoutActivity(activityId: String) {
        if (activityId.isBlank()) return
        val state = _uiState.value
        val plan = state.activePlan
        if (activityId == com.kinetix.pulse.shared.datalayer.DataLayerContract.ACTIVITY_ID_BATTLE_ROPES) {
            viewModelScope.launch { wearableBridge.sendSelectActivity(activityId) }
            if (plan == null) return
            val ropes = plan.battleRopesConfig ?: BattleRopesConfig(enabled = true)
            _uiState.update { current ->
                current.copy(
                    activePlan = plan.copy(battleRopesConfig = ropes),
                    isActiveWorkoutPaused = false,
                    localActivePhase = LocalActivePhase.BATTLE_ROPES,
                    localBattleRopesRound = 1,
                    localBattleRopesWorking = true,
                    localBattleRopesRemainingSeconds = ropes.workSeconds
                )
            }
            return
        }
        if (activityId == com.kinetix.pulse.shared.datalayer.DataLayerContract.ACTIVITY_ID_TREADMILL) {
            viewModelScope.launch { wearableBridge.sendSelectActivity(activityId) }
            if (plan == null) return
            val tread = plan.treadmillConfig ?: state.treadmillConfig.copy(enabled = true)
            _uiState.update { current ->
                current.copy(
                    activePlan = plan.copy(treadmillConfig = tread),
                    isActiveWorkoutPaused = false,
                    localActivePhase = LocalActivePhase.TREADMILL
                )
            }
            return
        }

        // Check if exercise is already in active plan; if outside plan, dynamically add it!
        val alreadyInPlan = plan?.exercises?.any { it.exerciseId == activityId } == true
        if (alreadyInPlan || plan == null) {
            viewModelScope.launch { wearableBridge.sendSelectActivity(activityId) }
            _uiState.update { current ->
                current.copy(
                    isActiveWorkoutPaused = false,
                    localActivePhase = LocalActivePhase.STRENGTH,
                    localSelectedExerciseId = activityId
                )
            }
        } else {
            val entity = state.allExercises.firstOrNull { it.id == activityId } ?: return
            val added = entity.toPlanned(plan.exercises.size)
            viewModelScope.launch { wearableBridge.sendAddAndSelectExercise(added) }
            _uiState.update { current ->
                current.copy(
                    activePlan = plan.copy(exercises = plan.exercises + added),
                    isActiveWorkoutPaused = false,
                    localActivePhase = LocalActivePhase.STRENGTH,
                    localSelectedExerciseId = added.exerciseId
                )
            }
        }
    }

    fun logLocalFallbackSet(exercise: PlannedExercise) {
        val currentLogs = _uiState.value.localCompletedSets
        val completedForExercise = currentLogs.count { it.exerciseId == exercise.exerciseId }
        if (completedForExercise >= exercise.targetSets) return
        val newLog = CompletedSetPayload(
            exerciseId = exercise.exerciseId,
            exerciseName = exercise.name,
            setNumber = completedForExercise + 1,
            targetReps = exercise.targetReps,
            actualReps = exercise.targetReps,
            weight = exercise.weight,
            unit = exercise.unit,
            completedAtEpochMs = System.currentTimeMillis(),
            autoDetected = false
        )
        val finishedThisExercise = (completedForExercise + 1) >= exercise.targetSets
        _uiState.update {
            it.copy(
                localCompletedSets = it.localCompletedSets + newLog,
                localActivePhase = if (finishedThisExercise) LocalActivePhase.ACTIVITY_PICKER else it.localActivePhase,
                localSelectedExerciseId = if (finishedThisExercise) null else exercise.exerciseId,
                localTransitionRestSeconds = if (finishedThisExercise) 0 else it.localTransitionRestSeconds
            )
        }
    }

    fun discardActiveWorkoutFromPhone() {
        val state = _uiState.value
        val sessionId = state.activePlan?.sessionId ?: state.liveTelemetry?.sessionId.orEmpty()
        stopLocalFallbackTimer()
        MobileSessionBus.clearTelemetry()
        MobileSessionBus.consumeSummary()
        _uiState.update {
            it.copy(
                activePlan = null,
                liveTelemetry = null,
                completedSummary = null,
                localFallbackElapsedSeconds = 0L,
                localCompletedSets = emptyList(),
                watchLaunchBanner = null,
                isLaunchingWorkout = false,
                currentScreen = MobileScreen.MAIN_TABS,
                selectedTab = MobileTab.HOME
            )
        }
        viewModelScope.launch {
            wearableBridge.sendDiscardWorkout(sessionId)
        }
    }

    fun finishActiveWorkoutFromPhone() {
        val state = _uiState.value
        val plan = state.activePlan
        val telemetry = state.liveTelemetry

        if (plan == null) {
            if (telemetry != null) {
                viewModelScope.launch { wearableBridge.sendStopWorkout(telemetry.sessionId) }
            }
            MobileSessionBus.clearTelemetry()
            _uiState.update { it.copy(liveTelemetry = null) }
            navigateBackToDashboard()
            return
        }
        stopLocalFallbackTimer()

        viewModelScope.launch {
            wearableBridge.sendStopWorkout(plan.sessionId)

            val finishedMs = System.currentTimeMillis()
            val durationSec = telemetry?.elapsedSeconds
                ?: state.localFallbackElapsedSeconds.coerceAtLeast(1L)

            val calories = telemetry?.activeCalories?.takeIf { it > 0.0 }
                ?: run {
                    val minutes = durationSec / 60.0
                    val grossPerMin = when (plan.mode) {
                        WorkoutMode.ONLY_CARDIO ->
                            CalorieAndTimerEngine.treadmillKcalPerMinute(
                                speedKmh = plan.treadmillConfig?.mainSpeedKmh ?: 4.0,
                                inclinePercent = (plan.treadmillConfig?.mainInclinePercent ?: 15).toDouble(),
                                profile = plan.userProfile
                            )
                        WorkoutMode.CARDIO_SWIMMING ->
                            CalorieAndTimerEngine.metKcalPerMinute(7.8, plan.userProfile)
                        else ->
                            CalorieAndTimerEngine.metKcalPerMinute(5.4, plan.userProfile)
                    }
                    CalorieAndTimerEngine.netActiveKcalPerMinute(grossPerMin, plan.userProfile) * minutes
                }

            val totalTreadmillSecs = maxOf(
                telemetry?.treadmillElapsedSeconds ?: 0,
                state.localTreadmillElapsedSeconds
            )
            val treadmillWarmupSecs = totalTreadmillSecs.coerceAtMost(plan.treadmillConfig?.warmupSeconds ?: 120)
            val treadmillMainSecs = (totalTreadmillSecs - (plan.treadmillConfig?.warmupSeconds ?: 120)).coerceAtLeast(0)
            val transitionRestSecs = maxOf(
                telemetry?.transitionRestSeconds ?: 0,
                state.localTransitionRestSeconds
            )
            val treadmillActuallyRan = totalTreadmillSecs > 0 ||
                (plan.mode == WorkoutMode.ONLY_CARDIO && plan.treadmillConfig?.enabled == true) ||
                (telemetry?.isTreadmillActive == true)
            val ropesRan = (plan.battleRopesConfig?.enabled == true) &&
                ((telemetry != null && telemetry.battleRopesRound > 0) ||
                    state.localActivePhase == LocalActivePhase.BATTLE_ROPES ||
                    plan.treadmillConfig?.enabled != true)

            val summarySets = telemetry?.completedSets?.takeIf { it.isNotEmpty() } ?: state.localCompletedSets
            val summary = WorkoutSummaryPayload(
                sessionId = plan.sessionId,
                mode = plan.mode,
                splitTag = plan.splitTag,
                startedAtEpochMs = activeSessionStartedMs,
                finishedAtEpochMs = finishedMs,
                durationSeconds = durationSec,
                completedSets = summarySets,
                treadmillCompleted = treadmillActuallyRan,
                treadmillWarmupSeconds = treadmillWarmupSecs,
                treadmillMainSeconds = treadmillMainSecs,
                treadmillInclinePercent = plan.treadmillConfig?.mainInclinePercent ?: 15,
                treadmillSpeedKmh = plan.treadmillConfig?.mainSpeedKmh ?: 4.0,
                transitionRestSeconds = transitionRestSecs,
                battleRopesCompleted = ropesRan,
                battleRopesRounds = if (ropesRan) {
                    maxOf(
                        telemetry?.battleRopesRound ?: 0,
                        if (state.localActivePhase == LocalActivePhase.BATTLE_ROPES) state.localBattleRopesRound else 0
                    ).coerceAtLeast(plan.battleRopesConfig?.rounds ?: 0)
                } else 0,
                swimLaps = telemetry?.swimLaps ?: 0,
                swimMeters = telemetry?.swimMeters ?: 0,
                swimStrokes = telemetry?.swimStrokes ?: 0,
                poolLengthMeters = plan.swimConfig?.poolLengthMeters ?: 25,
                totalSteps = telemetry?.steps ?: 0,
                avgHeartRateBpm = telemetry?.heartRateBpm ?: 0,
                maxHeartRateBpm = telemetry?.heartRateBpm ?: 0,
                totalCaloriesBurned = calories
            )

            repository.saveCompletedSummary(summary, healthConnectManager)
            val hcSynced = healthConnectManager.writeWorkoutSummary(summary)
            if (hcSynced) {
                repository.markSyncedToHealthConnect(summary.sessionId)
            }

            _uiState.update {
                it.copy(
                    completedSummary = summary,
                    activePlan = null,
                    liveTelemetry = null,
                    currentScreen = MobileScreen.WORKOUT_SUMMARY
                )
            }
            refreshEnvironmentStatus(autoSyncHistory = false)
        }
    }

    private fun buildEditableList(
        allExercises: List<ExerciseEntity>,
        mode: WorkoutMode,
        upperSplit: UpperBodySplit,
        includeCardioCore: Boolean = false
    ): List<PlannedExercise> {
        val filtered = when (mode) {
            WorkoutMode.UPPER_BODY -> {
                val upper = allExercises.filter { it.mode == WorkoutMode.UPPER_BODY }
                ExerciseSeedData.filterForUpperSplit(upper, upperSplit)
            }
            WorkoutMode.LOWER_BODY -> allExercises.filter { it.mode == WorkoutMode.LOWER_BODY }.sortedBy { it.sortOrder }
            WorkoutMode.ONLY_CARDIO -> if (includeCardioCore) {
                listOfNotNull(allExercises.firstOrNull { it.id == ExerciseSeedData.ID_SEATED_AB_CRUNCH })
            } else {
                emptyList()
            }
            else -> emptyList()
        }
        return filtered.mapIndexed { idx, ex -> ex.toPlanned(idx) }
    }

    private fun startLocalFallbackTimer() {
        localTimerJob?.cancel()
        localTimerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                _uiState.update { state ->
                    if (state.isActiveWorkoutPaused) return@update state
                    val plan = state.activePlan
                    val nextElapsed = state.localFallbackElapsedSeconds + 1L
                    when (state.localActivePhase) {
                        LocalActivePhase.TREADMILL -> {
                            val nextTread = state.localTreadmillElapsedSeconds + 1
                            val targetSec = plan?.treadmillConfig?.totalSeconds ?: (35 * 60)
                            val hasNext = plan != null && (
                                (plan.mode == WorkoutMode.ONLY_CARDIO && plan.battleRopesConfig?.enabled == true) ||
                                    ((plan.mode == WorkoutMode.UPPER_BODY || plan.mode == WorkoutMode.LOWER_BODY) && plan.exercises.isNotEmpty())
                                )
                            if (nextTread >= targetSec && hasNext) {
                                val nextPhase = if ((plan.mode == WorkoutMode.UPPER_BODY || plan.mode == WorkoutMode.LOWER_BODY) && plan.exercises.isNotEmpty()) {
                                    LocalActivePhase.ACTIVITY_PICKER
                                } else {
                                    LocalActivePhase.TRANSITION_REST
                                }
                                state.copy(
                                    localFallbackElapsedSeconds = nextElapsed,
                                    localTreadmillElapsedSeconds = nextTread,
                                    localActivePhase = nextPhase,
                                    localSelectedExerciseId = null,
                                    localTransitionRestSeconds = 0
                                )
                            } else {
                                state.copy(
                                    localFallbackElapsedSeconds = nextElapsed,
                                    localTreadmillElapsedSeconds = nextTread
                                )
                            }
                        }
                        LocalActivePhase.TRANSITION_REST, LocalActivePhase.ACTIVITY_PICKER -> {
                            state.copy(
                                localFallbackElapsedSeconds = nextElapsed,
                                localTransitionRestSeconds = state.localTransitionRestSeconds + 1
                            )
                        }
                        LocalActivePhase.BATTLE_ROPES -> {
                            val cfg = plan?.battleRopesConfig
                            val totalRounds = cfg?.rounds ?: 6
                            val nextRem = (state.localBattleRopesRemainingSeconds - 1).coerceAtLeast(0)
                            if (nextRem > 0) {
                                state.copy(
                                    localFallbackElapsedSeconds = nextElapsed,
                                    localBattleRopesRemainingSeconds = nextRem
                                )
                            } else if (state.localBattleRopesWorking && state.localBattleRopesRound < totalRounds) {
                                state.copy(
                                    localFallbackElapsedSeconds = nextElapsed,
                                    localBattleRopesWorking = false,
                                    localBattleRopesRemainingSeconds = cfg?.restSeconds ?: 30
                                )
                            } else if (!state.localBattleRopesWorking) {
                                state.copy(
                                    localFallbackElapsedSeconds = nextElapsed,
                                    localBattleRopesWorking = true,
                                    localBattleRopesRound = (state.localBattleRopesRound + 1).coerceAtMost(totalRounds),
                                    localBattleRopesRemainingSeconds = cfg?.workSeconds ?: 30
                                )
                            } else {
                                state.copy(
                                    localFallbackElapsedSeconds = nextElapsed,
                                    localBattleRopesRemainingSeconds = 0
                                )
                            }
                        }
                        else -> state.copy(localFallbackElapsedSeconds = nextElapsed)
                    }
                }
            }
        }
    }

    private fun stopLocalFallbackTimer() {
        localTimerJob?.cancel()
        localTimerJob = null
    }

    private fun ExerciseEntity.toPlanned(index: Int): PlannedExercise {
        val (minR, maxR) = ExerciseSeedData.repRangeFor(id)
        return PlannedExercise(
            exerciseId = id,
            name = name,
            mode = mode,
            targetSets = defaultSets,
            targetReps = defaultReps,
            minReps = minR,
            maxReps = maxR,
            weight = currentWeight,
            unit = unit,
            restSeconds = defaultRestSeconds,
            sortOrder = index
        )
    }

    companion object {
        private const val PREFS_SYNC = "ysk_health_sync_prefs"
        private const val KEY_LAST_HEALTH_SYNC_MS = "last_health_sync_ms"
        private const val KEY_BACKFILLED_AB_CRUNCH_2026_12_10_11 = "backfilled_ab_crunch_2026_12_10_11"
        private const val KEY_BACKFILLED_HC_ACTIVE_V2 = "backfilled_hc_active_v2"
        private const val KEY_PROFILE_WEIGHT_KG = "profile_weight_kg"
        private const val KEY_PROFILE_HEIGHT_CM = "profile_height_cm"
        private const val KEY_PROFILE_AGE_YEARS = "profile_age_years"
        private const val KEY_PROFILE_IS_MALE = "profile_is_male"

        fun factory(
            appContext: Context,
            repository: KinetixRepository,
            healthConnectManager: HealthConnectManager,
            wearableBridge: WearableBridge
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return KinetixMobileViewModel(
                    appContext = appContext.applicationContext,
                    repository = repository,
                    healthConnectManager = healthConnectManager,
                    wearableBridge = wearableBridge
                ) as T
            }
        }
    }
}

/**
 * Pure helper computing Planned vs Actual workout, planned vs actual calories, and achievement
 * outcome for ANY LocalDate (used by Home 7-day strip and Progress Day/Week history).
 */
fun buildDayPlanVsActual(
    date: LocalDate,
    today: LocalDate,
    daySummary: DayActivitySummary?,
    allExercises: List<ExerciseEntity>,
    userProfile: UserProfile
): DayPlanVsActual {
    val plan = WeeklySchedule.forDate(date)
    val primaryMode = plan.primaryMode
    val plannedUpperSplit = plan.upperSplit

    val upperAll = allExercises.filter { it.mode == WorkoutMode.UPPER_BODY }
    val upperAEx = ExerciseSeedData.filterForUpperSplit(upperAll, UpperBodySplit.UPPER_A)
    val upperBEx = ExerciseSeedData.filterForUpperSplit(upperAll, UpperBodySplit.UPPER_B)
    val lowerEx = allExercises.filter { it.mode == WorkoutMode.LOWER_BODY }

    // Planned calories using the exact same ACSM/MET/strength model as Workout Setup
    val plannedCalories = if (plan.isRestDay || primaryMode == null) {
        0
    } else {
        when (primaryMode) {
            WorkoutMode.UPPER_BODY -> {
                val targetExercises = when (plannedUpperSplit) {
                    UpperBodySplit.UPPER_B -> upperBEx
                    else -> upperAEx
                }
                val totalSets = targetExercises.sumOf { it.defaultSets }.takeIf { it > 0 } ?: 18
                CalorieAndTimerEngine.estimateFullPlanCalories(
                    mode = WorkoutMode.UPPER_BODY,
                    totalPlannedSets = totalSets,
                    treadmillConfig = TreadmillConfig(enabled = true),
                    battleRopesConfig = null,
                    profile = userProfile
                )
            }
            WorkoutMode.LOWER_BODY -> {
                val totalSets = lowerEx.sumOf { it.defaultSets }.takeIf { it > 0 } ?: 12
                CalorieAndTimerEngine.estimateFullPlanCalories(
                    mode = WorkoutMode.LOWER_BODY,
                    totalPlannedSets = totalSets,
                    treadmillConfig = TreadmillConfig(enabled = true),
                    battleRopesConfig = null,
                    profile = userProfile
                )
            }
            WorkoutMode.ONLY_CARDIO -> {
                CalorieAndTimerEngine.estimateFullPlanCalories(
                    mode = WorkoutMode.ONLY_CARDIO,
                    totalPlannedSets = 0,
                    treadmillConfig = TreadmillConfig(enabled = true),
                    battleRopesConfig = BattleRopesConfig(enabled = true),
                    profile = userProfile
                )
            }
            WorkoutMode.CARDIO_SWIMMING -> {
                CalorieAndTimerEngine.estimateFullPlanCalories(
                    mode = WorkoutMode.CARDIO_SWIMMING,
                    totalPlannedSets = 0,
                    treadmillConfig = null,
                    battleRopesConfig = null,
                    profile = userProfile
                )
            }
        }
    }

    val daySessions = daySummary?.sessions.orEmpty()
    val fullSessions = daySessions.filter { !it.sessionId.startsWith("daily_") }
    val hasAnyFullSession = fullSessions.isNotEmpty()
    val dayLogs = daySummary?.setLogs.orEmpty()
    // When a full session is logged, never let uncompleted `daily_` checkbox drafts leak into ACTUAL TODAY!
    val fullSessionIds = fullSessions.map { it.sessionId }.toSet()
    val effectiveLogsForCompletion = if (hasAnyFullSession) {
        dayLogs.filter { it.sessionId in fullSessionIds }
    } else {
        dayLogs
    }
    val setsByEx = effectiveLogsForCompletion.groupingBy { it.exerciseId }.eachCount()

    val upperADoneCount = upperAEx.count { (setsByEx[it.id] ?: 0) >= it.defaultSets }
    val upperBDoneCount = upperBEx.count { (setsByEx[it.id] ?: 0) >= it.defaultSets }
    val lowerDoneCount = lowerEx.count { (setsByEx[it.id] ?: 0) >= it.defaultSets }
    val upperAAnySets = upperAEx.any { (setsByEx[it.id] ?: 0) > 0 }
    val upperBAnySets = upperBEx.any { (setsByEx[it.id] ?: 0) > 0 }
    val lowerAnySets = lowerEx.any { (setsByEx[it.id] ?: 0) > 0 }
    val upperADone = upperAEx.isNotEmpty() && upperADoneCount == upperAEx.size
    val upperBDone = upperBEx.isNotEmpty() && upperBDoneCount == upperBEx.size
    val lowerDone = lowerEx.isNotEmpty() && lowerDoneCount == lowerEx.size

    val hasFullUpperSession = fullSessions.any { it.mode == WorkoutMode.UPPER_BODY }
    val hasFullLowerSession = fullSessions.any { it.mode == WorkoutMode.LOWER_BODY }

    val completedModesOnDay = buildSet {
        if (upperADone || upperBDone || hasFullUpperSession) add(WorkoutMode.UPPER_BODY)
        if (lowerDone || hasFullLowerSession) add(WorkoutMode.LOWER_BODY)
        daySessions.forEach { s ->
            if (s.mode == WorkoutMode.ONLY_CARDIO || s.treadmillIncluded || s.battleRopesIncluded) {
                add(WorkoutMode.ONLY_CARDIO)
            }
            if (s.mode == WorkoutMode.CARDIO_SWIMMING) {
                add(WorkoutMode.CARDIO_SWIMMING)
            }
        }
    }

    val achieved = WeeklySchedule.isPlanAchieved(plan, completedModesOnDay)
    val actualWorkouts = buildList {
        val upperASession = fullSessions.any {
            it.mode == WorkoutMode.UPPER_BODY && it.splitTag == UpperBodySplit.UPPER_A.name
        }
        val upperBSession = fullSessions.any {
            it.mode == WorkoutMode.UPPER_BODY && it.splitTag == UpperBodySplit.UPPER_B.name
        }
        val genericUpperSession = fullSessions.any {
            it.mode == WorkoutMode.UPPER_BODY &&
                it.splitTag != UpperBodySplit.UPPER_A.name &&
                it.splitTag != UpperBodySplit.UPPER_B.name
        }

        val upperAResolved = upperADone || upperASession
        val upperBResolved = upperBDone || upperBSession

        when {
            upperAResolved -> add("Upper A")
            !hasAnyFullSession && !upperBResolved && upperAAnySets -> add("Upper A ($upperADoneCount/${upperAEx.size})")
        }
        when {
            upperBResolved -> add("Upper B")
            !hasAnyFullSession && !upperAResolved && upperBAnySets -> add("Upper B ($upperBDoneCount/${upperBEx.size})")
        }
        if (genericUpperSession && !upperAResolved && !upperBResolved) {
            add("Upper Body")
        }
        when {
            lowerDone || hasFullLowerSession -> add("Lower Body")
            !hasAnyFullSession && lowerAnySets -> add("Lower Body ($lowerDoneCount/${lowerEx.size})")
        }
        // Surface Seated Ab Crunch Machine when added as an out-of-plan finisher (e.g. on Upper B or Cardio)
        val abCrunchSets = setsByEx[ExerciseSeedData.ID_SEATED_AB_CRUNCH] ?: 0
        if (abCrunchSets > 0 && !lowerDone && !hasFullLowerSession) {
            add("Ab Crunch")
        }
        if (daySessions.any { it.mode == WorkoutMode.CARDIO_SWIMMING }) {
            add("Swimming")
        }
        val cardioSessions = daySessions.filter { it.mode == WorkoutMode.ONLY_CARDIO }
        if (cardioSessions.isNotEmpty()) {
            val withRopes = cardioSessions.any { it.battleRopesIncluded }
            add(if (withRopes) "Cardio + Ropes" else "Cardio")
        } else if (daySessions.any { it.battleRopesIncluded }) {
            add("Battle Ropes")
        }
    }

    val swimMeters = daySessions.sumOf { it.swimMeters }
    val swimLaps = daySessions.sumOf { it.swimLaps }
    val durationSec = daySessions.sumOf { it.durationSeconds }
    val actualCalories = daySessions.sumOf { it.totalCaloriesBurned }.roundToInt()
    val hasAnyActivity = actualWorkouts.isNotEmpty() || fullSessions.isNotEmpty() || effectiveLogsForCompletion.isNotEmpty()

    val isPlannedInProgress = !plan.isRestDay && !achieved && date == today && (
        upperAAnySets || upperBAnySets || lowerAnySets
        )

    val outcome = when {
        plan.isRestDay && achieved -> TodayPlanOutcome.BONUS_ACHIEVED
        plan.isRestDay -> TodayPlanOutcome.REST_DAY
        achieved -> TodayPlanOutcome.ACHIEVED
        date.isAfter(today) -> TodayPlanOutcome.UPCOMING
        date.isBefore(today) -> TodayPlanOutcome.MISSED
        isPlannedInProgress -> TodayPlanOutcome.IN_PROGRESS
        else -> TodayPlanOutcome.NOT_ACHIEVED
    }

    val statusLabel = when (outcome) {
        TodayPlanOutcome.ACHIEVED -> "Achieved"
        TodayPlanOutcome.BONUS_ACHIEVED -> "Bonus Done"
        TodayPlanOutcome.IN_PROGRESS -> "In Progress"
        TodayPlanOutcome.MISSED -> "Missed"
        TodayPlanOutcome.UPCOMING -> "Upcoming"
        TodayPlanOutcome.REST_DAY -> "Rest Day"
        TodayPlanOutcome.NOT_ACHIEVED -> "Not Achieved"
    }

    val actualTitle = when {
        actualWorkouts.isNotEmpty() -> actualWorkouts.joinToString(" + ")
        plan.isRestDay -> "Resting"
        date.isAfter(today) -> "Scheduled"
        date.isBefore(today) -> "No workout"
        else -> "Nothing yet"
    }

    val actualDetail = when {
        daySessions.any { it.mode == WorkoutMode.CARDIO_SWIMMING } -> {
            buildList {
                add("${swimMeters}m ($swimLaps laps)")
                if (durationSec > 0L) add(CalorieAndTimerEngine.formatTimer(durationSec))
                if (dayLogs.isNotEmpty()) add("${dayLogs.size} sets")
            }.joinToString(" · ")
        }
        dayLogs.isNotEmpty() -> {
            buildList {
                add("${dayLogs.size} sets logged")
                if (durationSec > 0L) add(CalorieAndTimerEngine.formatTimer(durationSec))
            }.joinToString(" · ")
        }
        daySessions.isNotEmpty() -> {
            if (durationSec > 0L) CalorieAndTimerEngine.formatTimer(durationSec) else "${daySessions.size} session"
        }
        plan.isRestDay -> "Active recovery"
        date.isAfter(today) -> "Coming up"
        date.isBefore(today) -> "Rest / missed day"
        else -> "0 workouts logged"
    }

    // Daily Active Energy Goal = scheduled workout target + body-weight-scaled daily NEAT movement (or recovery walking target on rest days)
    val rawActiveEnergyGoal = if (plan.isRestDay || plannedCalories <= 0) {
        CalorieAndTimerEngine.metKcalPerMinute(3.3, userProfile) * 65.0
    } else {
        plannedCalories.toDouble() + (CalorieAndTimerEngine.metKcalPerMinute(3.2, userProfile) * 45.0)
    }
    val activeEnergyGoalKcal = ((rawActiveEnergyGoal / 10.0).roundToInt() * 10).coerceAtLeast(300)

    return DayPlanVsActual(
        date = date,
        plan = plan,
        plannedTitle = if (plan.isRestDay) "Active Recovery" else plan.title,
        plannedSubtitle = if (plan.isRestDay) "Rest & recharge" else plan.detailSummary,
        plannedCalories = plannedCalories,
        activeEnergyGoalKcal = activeEnergyGoalKcal,
        actualTitle = actualTitle,
        actualDetail = actualDetail,
        actualCalories = actualCalories,
        outcome = outcome,
        statusLabel = statusLabel,
        hasAnyActivity = hasAnyActivity
    )
}
