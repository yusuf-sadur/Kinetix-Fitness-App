package com.kinetix.pulse.shared.datalayer

import com.kinetix.pulse.shared.model.EditActiveSetCommand
import com.kinetix.pulse.shared.model.LiveWorkoutTelemetry
import com.kinetix.pulse.shared.model.PlannedExercise
import com.kinetix.pulse.shared.model.ReminderNudgePayload
import com.kinetix.pulse.shared.model.WorkoutPlanPayload
import com.kinetix.pulse.shared.model.WorkoutSummaryPayload
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object DataLayerContract {
    const val APPLICATION_ID = "com.kinetix.pulse"

    // Capability names declared in mobile/res/values/wear.xml and wear/res/values/wear.xml
    const val CAPABILITY_WEAR_COMPANION = "kinetix_wear_companion"
    const val CAPABILITY_MOBILE_HOST = "kinetix_mobile_host"

    // DataClient & MessageClient paths
    const val PATH_WORKOUT_PLAN = "/kinetix/workout_plan"
    const val PATH_START_WORKOUT = "/kinetix/start_workout"
    const val PATH_LIVE_TELEMETRY = "/kinetix/live_telemetry"
    const val PATH_WORKOUT_SUMMARY = "/kinetix/workout_summary"
    const val PATH_STOP_WORKOUT = "/kinetix/stop_workout"
    const val PATH_DISCARD_WORKOUT = "/kinetix/discard_workout"
    const val PATH_ADVANCE_PHASE = "/kinetix/advance_phase"
    const val PATH_SELECT_ACTIVITY = "/kinetix/select_activity"
    const val PATH_PAUSE_WORKOUT = "/kinetix/pause_workout"
    const val PATH_UNDO_LAST_SET = "/kinetix/undo_last_set"
    const val PATH_ADD_AND_SELECT_EXERCISE = "/kinetix/add_and_select_exercise"
    const val PATH_EDIT_ACTIVE_SET = "/kinetix/edit_active_set"
    const val PATH_ADJUST_ACTIVE_WEIGHT = "/kinetix/adjust_active_weight"
    const val PATH_REMINDER_NUDGE = "/kinetix/reminder_nudge"

    const val ACTIVITY_ID_BATTLE_ROPES = "__battle_ropes__"
    const val ACTIVITY_ID_TREADMILL = "__treadmill__"

    // DataMap keys
    const val KEY_PAYLOAD_JSON = "payload_json"
    const val KEY_SESSION_ID = "session_id"
    const val KEY_TIMESTAMP_MS = "timestamp_ms"

    // RemoteActivityHelper deep link URI & action for auto-launching Pixel Watch 4
    const val REMOTE_WORKOUT_URI = "kinetix://workout/active"
    const val ACTION_START_WORKOUT = "com.kinetix.pulse.ACTION_START_WORKOUT"
    const val EXTRA_WORKOUT_PLAN_JSON = "extra_workout_plan_json"

    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    fun encodePlan(plan: WorkoutPlanPayload): String = json.encodeToString(plan)
    fun decodePlan(raw: String): WorkoutPlanPayload = json.decodeFromString(raw)

    fun encodeTelemetry(telemetry: LiveWorkoutTelemetry): String = json.encodeToString(telemetry)
    fun decodeTelemetry(raw: String): LiveWorkoutTelemetry = json.decodeFromString(raw)

    fun encodeSummary(summary: WorkoutSummaryPayload): String = json.encodeToString(summary)
    fun decodeSummary(raw: String): WorkoutSummaryPayload = json.decodeFromString(raw)

    fun encodeReminder(nudge: ReminderNudgePayload): String = json.encodeToString(nudge)
    fun decodeReminder(raw: String): ReminderNudgePayload = json.decodeFromString(raw)

    fun encodePlannedExercise(ex: PlannedExercise): String = json.encodeToString(ex)
    fun decodePlannedExercise(raw: String): PlannedExercise = json.decodeFromString(raw)

    fun encodeEditActiveSet(cmd: EditActiveSetCommand): String = json.encodeToString(cmd)
    fun decodeEditActiveSet(raw: String): EditActiveSetCommand = json.decodeFromString(raw)
}
