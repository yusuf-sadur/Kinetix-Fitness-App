package com.kinetix.pulse.reminder

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.kinetix.pulse.KinetixMobileApp
import com.kinetix.pulse.MainActivity
import com.kinetix.pulse.R
import com.kinetix.pulse.shared.model.ReminderNudgePayload
import com.kinetix.pulse.shared.model.WeeklySchedule
import com.kinetix.pulse.shared.model.WorkoutMode
import com.kinetix.pulse.wear.WearableBridge
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import kotlin.random.Random

object ReminderPreferences {
    private const val PREFS_NAME = "ysk_reminders_prefs"
    private const val KEY_ENABLED = "reminders_enabled"
    private const val KEY_LAST_MORNING_DATE = "last_morning_date"
    private const val KEY_LAST_SLACK_DATE = "last_slack_date"
    private const val KEY_LAST_RANDOM_DATE = "last_random_date"

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, enabled)
            .apply()
    }

    fun hasSentSlot(context: Context, slot: String, date: LocalDate): Boolean {
        val key = slotKey(slot)
        val stored = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(key, null)
        return stored == date.toString()
    }

    fun markSlotSent(context: Context, slot: String, date: LocalDate) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(slotKey(slot), date.toString())
            .apply()
    }

    private fun slotKey(slot: String): String = when (slot) {
        "MORNING" -> KEY_LAST_MORNING_DATE
        "SLACK" -> KEY_LAST_SLACK_DATE
        else -> KEY_LAST_RANDOM_DATE
    }
}

object WorkoutReminderScheduler {
    private const val UNIQUE_WORK_NAME = "ysk_smart_workout_reminders"

    fun ensureScheduled(context: Context) {
        val workManager = WorkManager.getInstance(context.applicationContext)
        if (!ReminderPreferences.isEnabled(context)) {
            workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<WorkoutReminderWorker>(
            repeatInterval = 2,
            repeatIntervalTimeUnit = TimeUnit.HOURS,
            flexTimeInterval = 30,
            flexTimeIntervalUnit = TimeUnit.MINUTES
        ).build()

        workManager.enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    suspend fun sendTestReminderNow(context: Context, wearableBridge: WearableBridge): Boolean {
        val todayPlan = WeeklySchedule.forDate(LocalDate.now())
        val title = if (todayPlan.isRestDay) {
            "YSK Fitness · Active Recovery"
        } else {
            "Time for ${todayPlan.title}"
        }
        val body = if (todayPlan.isRestDay) {
            "Keep your steps moving & hydrate today — rest up for Monday Upper A!"
        } else {
            "${todayPlan.fullDay}'s plan: ${todayPlan.detailSummary}"
        }
        val payload = ReminderNudgePayload(
            title = title,
            body = body,
            mode = todayPlan.primaryMode,
            splitTag = todayPlan.upperSplit?.name.orEmpty()
        )
        val sentToWatch = wearableBridge.sendReminderNudge(payload)
        WorkoutReminderNotifier.showPhoneNotification(
            context = context,
            payload = payload,
            alreadyDeliveredToWatch = sentToWatch
        )
        return sentToWatch
    }
}

object WorkoutReminderNotifier {
    const val CHANNEL_ID = "ysk_workout_reminders"
    const val EXTRA_REMINDER_MODE = "extra_reminder_mode"
    const val EXTRA_REMINDER_SPLIT = "extra_reminder_split"
    private const val NOTIFICATION_ID = 5201

    fun showPhoneNotification(
        context: Context,
        payload: ReminderNudgePayload,
        alreadyDeliveredToWatch: Boolean
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "YSK Workout Reminders",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Scheduled workout prompts, slacking nudges, and daily motivation."
        }
        manager.createNotificationChannel(channel)

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            payload.mode?.let { putExtra(EXTRA_REMINDER_MODE, it.name) }
            if (payload.splitTag.isNotBlank()) {
                putExtra(EXTRA_REMINDER_SPLIT, payload.splitTag)
            }
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(payload.title)
            .setContentText(payload.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(payload.body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            // Avoid double watch alerts when WearMessageListenerService already delivered a native watch notification
            .setLocalOnly(alreadyDeliveredToWatch)

        if (payload.mode != null) {
            builder.addAction(0, "Start Now", pendingIntent)
        }

        manager.notify(NOTIFICATION_ID, builder.build())
    }
}

class WorkoutReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        if (!ReminderPreferences.isEnabled(applicationContext)) return Result.success()

        val nowTime = LocalTime.now()
        // Respect quiet hours (only fire between 07:00 and 21:00)
        if (nowTime.hour < 7 || nowTime.hour >= 21) return Result.success()

        val app = applicationContext as? KinetixMobileApp ?: return Result.success()
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val yesterday = today.minusDays(1)
        val sinceYesterdayMs = yesterday.atStartOfDay(zone).toInstant().toEpochMilli()

        val dao = app.database.kinetixDao()
        val recentSessions = dao.getSessionsSinceSnapshot(sinceYesterdayMs)
        val recentLogs = dao.getSetLogsSinceSnapshot(sinceYesterdayMs)
        val exerciseModeById = dao.getAllExercisesSnapshot().associate { it.id to it.mode }

        fun modesForDate(date: LocalDate): Set<WorkoutMode> = buildSet {
            recentSessions.forEach { s ->
                val d = Instant.ofEpochMilli(s.finishedAtEpochMs).atZone(zone).toLocalDate()
                if (d == date) {
                    add(s.mode)
                    if (s.treadmillIncluded || s.battleRopesIncluded) add(WorkoutMode.ONLY_CARDIO)
                }
            }
            recentLogs.forEach { log ->
                val d = Instant.ofEpochMilli(log.completedAtEpochMs).atZone(zone).toLocalDate()
                if (d == date) {
                    exerciseModeById[log.exerciseId]?.let { add(it) }
                }
            }
        }

        val todayPlan = WeeklySchedule.forDate(today)
        val yesterdayPlan = WeeklySchedule.forDate(yesterday)
        val todayDone = WeeklySchedule.isPlanAchieved(todayPlan, modesForDate(today))
        val yesterdayMissed = !yesterdayPlan.isRestDay &&
            !WeeklySchedule.isPlanAchieved(yesterdayPlan, modesForDate(yesterday))

        val hour = nowTime.hour
        val decision: Pair<String, ReminderNudgePayload>? = when {
            // 1. Morning Kickoff (07:00–11:59) on scheduled training days if not done yet
            !todayPlan.isRestDay && !todayDone && hour in 7..11 &&
                !ReminderPreferences.hasSentSlot(applicationContext, "MORNING", today) -> {
                val morningBody = if (yesterdayMissed) {
                    "Yesterday's ${yesterdayPlan.title} slipped — lock in today's ${todayPlan.title} and keep the week alive!"
                } else {
                    "${todayPlan.fullDay}'s plan: ${todayPlan.detailSummary}"
                }
                "MORNING" to ReminderNudgePayload(
                    title = "Ready for ${todayPlan.title}?",
                    body = morningBody,
                    mode = todayPlan.primaryMode,
                    splitTag = todayPlan.upperSplit?.name.orEmpty()
                )
            }

            // 2. Afternoon/Evening Slacking Nudge (16:30–20:59) if today's scheduled workout is STILL pending
            !todayPlan.isRestDay && !todayDone && (hour > 16 || (hour == 16 && nowTime.minute >= 30)) &&
                !ReminderPreferences.hasSentSlot(applicationContext, "SLACK", today) -> {
                val slackingMessages = listOf(
                    "Still haven't hit ${todayPlan.title} today — don't break your weekly streak!",
                    "${todayPlan.fullDay}'s ${todayPlan.title} is waiting. Even a quick session beats zero!",
                    "No slacking today — knock out ${todayPlan.title} and close out ${todayPlan.fullDay} strong!",
                    "Your ${todayPlan.title} plan is still unchecked. Strap on the Pixel Watch and get moving!"
                )
                val body = if (yesterdayMissed) {
                    "Two days in a row? Don't let it happen — get ${todayPlan.title} done tonight!"
                } else {
                    slackingMessages[Random.nextInt(slackingMessages.size)]
                }
                "SLACK" to ReminderNudgePayload(
                    title = "Don't skip ${todayPlan.title}!",
                    body = body,
                    mode = todayPlan.primaryMode,
                    splitTag = todayPlan.upperSplit?.name.orEmpty()
                )
            }

            // 3. Random Mid-Day Motivation / Hydration / Step Check-in (12:00–16:29, max 1/day, ~45% probability)
            hour in 12..15 &&
                !ReminderPreferences.hasSentSlot(applicationContext, "RANDOM", today) &&
                Random.nextFloat() < 0.45f -> {
                val randomPool = if (!todayPlan.isRestDay && !todayDone) {
                    listOf(
                        "Step & Hydration Check" to "Keep your steps climbing and hydrate before today's ${todayPlan.title} session!",
                        "Hypertrophy Focus" to "Reminder for ${todayPlan.title}: 2 min rest on compounds, 90s on isolations — full reps every set.",
                        "Stay Locked In" to "You've got ${todayPlan.title} on today's schedule. Carve out time and crush it!",
                        "Energy Check-in" to "Get some movement in now and prep for ${todayPlan.title} later today."
                    )
                } else {
                    listOf(
                        "Step Check-in" to "Great consistency this week! Keep your daily steps moving and stay hydrated.",
                        "Recovery Counts Too" to "Good work staying on top of your schedule — hydrate, stretch, and recover strong!",
                        "Momentum Builder" to "Every step adds up to today's energy burn. Keep moving!"
                    )
                }
                val (title, body) = randomPool[Random.nextInt(randomPool.size)]
                "RANDOM" to ReminderNudgePayload(
                    title = title,
                    body = body,
                    mode = if (!todayPlan.isRestDay && !todayDone) todayPlan.primaryMode else null,
                    splitTag = if (!todayPlan.isRestDay && !todayDone) todayPlan.upperSplit?.name.orEmpty() else ""
                )
            }

            else -> null
        }

        if (decision != null) {
            val (slot, payload) = decision
            val sentToWatch = app.wearableBridge.sendReminderNudge(payload)
            WorkoutReminderNotifier.showPhoneNotification(
                context = applicationContext,
                payload = payload,
                alreadyDeliveredToWatch = sentToWatch
            )
            ReminderPreferences.markSlotSent(applicationContext, slot, today)
        }

        return Result.success()
    }
}
