package com.kinetix.pulse.wear

import com.kinetix.pulse.shared.model.LiveWorkoutTelemetry
import com.kinetix.pulse.shared.model.WorkoutSummaryPayload
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * In-process reactive bus connecting [MobileWearListenerService] to the Compose UI ViewModel.
 */
object MobileSessionBus {
    private val _liveTelemetry = MutableStateFlow<LiveWorkoutTelemetry?>(null)
    val liveTelemetry: StateFlow<LiveWorkoutTelemetry?> = _liveTelemetry.asStateFlow()

    private val _latestSummary = MutableStateFlow<WorkoutSummaryPayload?>(null)
    val latestSummary: StateFlow<WorkoutSummaryPayload?> = _latestSummary.asStateFlow()

    private val _discardedSessionId = MutableStateFlow<String?>(null)
    val discardedSessionId: StateFlow<String?> = _discardedSessionId.asStateFlow()

    fun emitTelemetry(telemetry: LiveWorkoutTelemetry) {
        _liveTelemetry.value = telemetry
    }

    fun emitSummary(summary: WorkoutSummaryPayload) {
        _liveTelemetry.value = null
        _latestSummary.value = summary
    }

    fun emitDiscarded(sessionId: String) {
        _liveTelemetry.value = null
        _discardedSessionId.value = sessionId.ifBlank { System.currentTimeMillis().toString() }
    }

    fun clearTelemetry() {
        _liveTelemetry.value = null
    }

    fun consumeSummary() {
        _latestSummary.value = null
    }

    fun consumeDiscarded() {
        _discardedSessionId.value = null
    }
}
