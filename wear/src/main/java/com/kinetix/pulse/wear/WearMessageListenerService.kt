package com.kinetix.pulse.wear

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import com.kinetix.pulse.MainActivity
import com.kinetix.pulse.R
import com.kinetix.pulse.sensor.WearHapticEngine
import com.kinetix.pulse.service.WearSessionHolder
import com.kinetix.pulse.service.WearStage
import com.kinetix.pulse.service.WearWorkoutService
import com.kinetix.pulse.shared.datalayer.DataLayerContract
import com.kinetix.pulse.shared.model.ReminderNudgePayload

/**
 * Receives workout plans pushed by Pixel 9 Pro XL via MessageClient (`/kinetix/start_workout`)
 * and DataClient (`/kinetix/workout_plan`), immediately starting the Foreground Health Service
 * and bringing the Wear OS UI into the active workout screen.
 */
class WearMessageListenerService : WearableListenerService() {

    override fun onMessageReceived(messageEvent: MessageEvent) {
        super.onMessageReceived(messageEvent)
        val raw = messageEvent.data.toString(Charsets.UTF_8)
        when (messageEvent.path) {
            DataLayerContract.PATH_START_WORKOUT -> {
                handleIncomingWorkoutPlan(raw)
            }
            DataLayerContract.PATH_STOP_WORKOUT -> {
                if (WearSessionHolder.state.value.stage != WearStage.IDLE) {
                    runCatching {
                        WearWorkoutService.sendAction(this, WearWorkoutService.ACTION_FINISH_WORKOUT)
                    }.onFailure { Log.w(TAG, "Deferred stop_workout while watch backgrounded", it) }
                }
            }
            DataLayerContract.PATH_DISCARD_WORKOUT -> {
                val controller = WearSessionHolder.controller
                if (controller != null) {
                    controller.discardWorkout(notifyPhone = false)
                } else if (WearSessionHolder.state.value.stage != WearStage.IDLE) {
                    runCatching {
                        WearWorkoutService.sendAction(this, WearWorkoutService.ACTION_DISCARD_WORKOUT) {
                            putExtra(WearWorkoutService.EXTRA_NOTIFY_PHONE, false)
                        }
                    }.onFailure { Log.w(TAG, "Deferred discard_workout while watch backgrounded", it) }
                }
            }
            DataLayerContract.PATH_ADVANCE_PHASE -> {
                val controller = WearSessionHolder.controller
                val currentStage = WearSessionHolder.state.value.stage
                if (controller != null) {
                    when (currentStage) {
                        WearStage.TREADMILL_ACTIVE -> controller.finishTreadmillToRest()
                        WearStage.TRANSITION_REST -> controller.startNextPhaseAfterTransition()
                        else -> Unit
                    }
                } else if (currentStage == WearStage.TREADMILL_ACTIVE || currentStage == WearStage.TRANSITION_REST) {
                    runCatching {
                        WearWorkoutService.sendAction(this, WearWorkoutService.ACTION_ADVANCE_PHASE)
                    }.onFailure { Log.w(TAG, "Deferred advance_phase while watch backgrounded", it) }
                }
            }
            DataLayerContract.PATH_SELECT_ACTIVITY -> {
                val activityId = raw.trim()
                if (activityId.isNotBlank()) {
                    val controller = WearSessionHolder.controller
                    if (controller != null) {
                        controller.selectActivity(activityId)
                    } else if (WearSessionHolder.state.value.stage != WearStage.IDLE) {
                        runCatching {
                            WearWorkoutService.sendAction(this, WearWorkoutService.ACTION_SELECT_ACTIVITY) {
                                putExtra(WearWorkoutService.EXTRA_ACTIVITY_ID, activityId)
                            }
                        }.onFailure { Log.w(TAG, "Deferred select_activity while watch backgrounded", it) }
                    }
                }
            }
            DataLayerContract.PATH_PAUSE_WORKOUT -> {
                val paused = raw.trim().equals("true", ignoreCase = true)
                val controller = WearSessionHolder.controller
                if (controller != null) {
                    controller.setPaused(paused)
                } else if (WearSessionHolder.state.value.stage != WearStage.IDLE) {
                    runCatching {
                        WearWorkoutService.sendAction(this, WearWorkoutService.ACTION_SET_PAUSED) {
                            putExtra(WearWorkoutService.EXTRA_PAUSED, paused)
                        }
                    }.onFailure { Log.w(TAG, "Deferred set_paused while watch backgrounded", it) }
                }
            }
            DataLayerContract.PATH_UNDO_LAST_SET -> {
                val controller = WearSessionHolder.controller
                if (controller != null) {
                    controller.undoLastSet()
                } else if (WearSessionHolder.state.value.stage != WearStage.IDLE) {
                    runCatching {
                        WearWorkoutService.sendAction(this, WearWorkoutService.ACTION_UNDO_LAST_SET)
                    }.onFailure { Log.w(TAG, "Deferred undo_last_set while watch backgrounded", it) }
                }
            }
            DataLayerContract.PATH_ADD_AND_SELECT_EXERCISE -> {
                runCatching { DataLayerContract.decodePlannedExercise(raw) }
                    .onSuccess { planned ->
                        val controller = WearSessionHolder.controller
                        if (controller != null) {
                            controller.addAndSelectExercise(planned)
                        } else if (WearSessionHolder.state.value.stage != WearStage.IDLE) {
                            runCatching {
                                WearWorkoutService.sendAction(this, WearWorkoutService.ACTION_ADD_AND_SELECT_EXERCISE) {
                                    putExtra(WearWorkoutService.EXTRA_PLANNED_EXERCISE_JSON, raw)
                                }
                            }.onFailure { Log.w(TAG, "Deferred add_and_select while watch backgrounded", it) }
                        }
                    }
                    .onFailure { Log.w(TAG, "Invalid add_and_select exercise payload", it) }
            }
            DataLayerContract.PATH_EDIT_ACTIVE_SET -> {
                runCatching { DataLayerContract.decodeEditActiveSet(raw) }
                    .onSuccess { cmd ->
                        val controller = WearSessionHolder.controller
                        if (controller != null) {
                            controller.editActiveSet(cmd)
                        } else if (WearSessionHolder.state.value.stage != WearStage.IDLE) {
                            runCatching {
                                WearWorkoutService.sendAction(this, WearWorkoutService.ACTION_EDIT_ACTIVE_SET) {
                                    putExtra(WearWorkoutService.EXTRA_EDIT_SET_JSON, raw)
                                }
                            }.onFailure { Log.w(TAG, "Deferred edit_active_set while watch backgrounded", it) }
                        }
                    }
                    .onFailure { Log.w(TAG, "Invalid edit_active_set payload", it) }
            }
            DataLayerContract.PATH_ADJUST_ACTIVE_WEIGHT -> {
                val delta = raw.trim().toDoubleOrNull()
                if (delta != null && delta != 0.0) {
                    val controller = WearSessionHolder.controller
                    if (controller != null) {
                        controller.adjustWeight(delta)
                    } else if (WearSessionHolder.state.value.stage != WearStage.IDLE) {
                        runCatching {
                            WearWorkoutService.sendAction(this, WearWorkoutService.ACTION_ADJUST_WEIGHT) {
                                putExtra(WearWorkoutService.EXTRA_WEIGHT_DELTA, delta)
                            }
                        }.onFailure { Log.w(TAG, "Deferred adjust_weight while watch backgrounded", it) }
                    }
                }
            }
            DataLayerContract.PATH_REMINDER_NUDGE -> {
                runCatching { DataLayerContract.decodeReminder(raw) }
                    .onSuccess { showWatchReminderNotification(it) }
                    .onFailure { Log.w(TAG, "Invalid reminder nudge payload", it) }
            }
        }
    }

    private fun showWatchReminderNotification(nudge: ReminderNudgePayload) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            REMINDER_CHANNEL_ID,
            "YSK Workout Reminders",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Scheduled workout prompts and motivation nudges on Pixel Watch."
        }
        manager.createNotificationChannel(channel)

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            REMINDER_NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, REMINDER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_kinetix_ongoing)
            .setContentTitle(nudge.title)
            .setContentText(nudge.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(nudge.body))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(0, "Open YSK", pendingIntent)
            .build()

        manager.notify(REMINDER_NOTIFICATION_ID, notification)

        // Crisp haptic nudge only if a workout isn't already running
        if (WearSessionHolder.state.value.stage == WearStage.IDLE) {
            runCatching { WearHapticEngine(this).vibrateRestComplete() }
        }
    }

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        super.onDataChanged(dataEvents)
        dataEvents.forEach { event ->
            if (event.type == DataEvent.TYPE_CHANGED &&
                event.dataItem.uri.path == DataLayerContract.PATH_WORKOUT_PLAN
            ) {
                val dataMap = DataMapItem.fromDataItem(event.dataItem).dataMap
                val raw = dataMap.getString(DataLayerContract.KEY_PAYLOAD_JSON)
                if (!raw.isNullOrBlank()) {
                    handleIncomingWorkoutPlan(raw)
                }
            }
        }
    }

    private fun handleIncomingWorkoutPlan(rawJson: String) {
        val plan = runCatching { DataLayerContract.decodePlan(rawJson) }
            .onFailure { Log.e(TAG, "Unable to decode WorkoutPlanPayload on watch", it) }
            .getOrNull() ?: return

        runCatching {
            WearWorkoutService.startWorkout(this, plan)
        }.onFailure {
            Log.w(TAG, "Foreground service start deferred until RemoteActivityHelper opens MainActivity", it)
        }

        val launchUiIntent = Intent(this, MainActivity::class.java).apply {
            action = DataLayerContract.ACTION_START_WORKOUT
            putExtra(DataLayerContract.EXTRA_WORKOUT_PLAN_JSON, rawJson)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        runCatching { startActivity(launchUiIntent) }
            .onFailure { Log.w(TAG, "Background launch deferred to RemoteActivityHelper", it) }
    }

    companion object {
        private const val TAG = "KinetixWearListener"
        private const val REMINDER_CHANNEL_ID = "ysk_wear_reminders"
        private const val REMINDER_NOTIFICATION_ID = 5202
    }
}
