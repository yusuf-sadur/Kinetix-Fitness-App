package com.kinetix.pulse.sensor

import kotlin.math.sqrt

data class RepDetectionOutput(
    val repDetected: Boolean = false,
    val autoSetCompleted: Boolean = false,
    val smoothedMagnitude: Float = 0f,
    val idleElapsedMs: Long = 0L
)

/**
 * Real-time hands-free upper-body rep & set detector designed for Sensor.TYPE_LINEAR_ACCELERATION
 * sampled at SENSOR_DELAY_GAME (~50 Hz) on Google Pixel Watch 4.
 *
 * Signal processing pipeline:
 * 1. Exponential low-pass filter (alpha = 0.22) removes high-frequency vibration & hand tremor.
 * 2. Adaptive moving baseline tracks steady-state resting noise floor.
 * 3. Hysteresis peak-valley state machine detects rhythmic concentric/eccentric lifting cycles
 *    with a 650 ms refractory lockout to eliminate double-counting.
 * 4. Auto-Set Completion: once at least 4 reps have been counted and smoothed linear acceleration
 *    stays below the idle threshold (0.42 m/s^2) continuously for 3.5 seconds, signals auto-set end.
 */
class RepDetectionEngine(
    private val lowPassAlpha: Float = 0.22f,
    private val peakThreshold: Float = 1.45f,
    private val valleyThreshold: Float = 0.55f,
    private val idleThreshold: Float = 0.42f,
    private val minRepIntervalMs: Long = 650L,
    private val minRepsForAutoComplete: Int = 4,
    private val idleAutoCompleteDurationMs: Long = 3_500L
) {
    private var filteredX = 0f
    private var filteredY = 0f
    private var filteredZ = 0f
    private var adaptiveBaseline = 0.15f
    private var isInPeakPhase = false
    private var peakStartedMs = 0L
    private var lastRepTimestampMs = 0L
    private var idleStartTimestampMs = 0L
    private var autoCompletedThisSet = false
    private var detectedReps = 0

    @Synchronized
    fun resetForNewSet() {
        filteredX = 0f
        filteredY = 0f
        filteredZ = 0f
        adaptiveBaseline = 0.15f
        isInPeakPhase = false
        peakStartedMs = 0L
        lastRepTimestampMs = 0L
        idleStartTimestampMs = 0L
        autoCompletedThisSet = false
        detectedReps = 0
    }

    @Synchronized
    fun syncManualRepCount(newCount: Int) {
        detectedReps = newCount.coerceAtLeast(0)
        if (detectedReps < minRepsForAutoComplete) {
            idleStartTimestampMs = 0L
            autoCompletedThisSet = false
        }
    }

    @Synchronized
    fun onLinearAccelerationSample(
        ax: Float,
        ay: Float,
        az: Float,
        timestampMs: Long
    ): RepDetectionOutput {
        // 1. Exponential low-pass filter per axis
        filteredX += lowPassAlpha * (ax - filteredX)
        filteredY += lowPassAlpha * (ay - filteredY)
        filteredZ += lowPassAlpha * (az - filteredZ)

        val magnitude = sqrt(
            (filteredX * filteredX) + (filteredY * filteredY) + (filteredZ * filteredZ)
        )

        // 2. Slow-adapting noise baseline when movement is low
        if (magnitude < peakThreshold) {
            adaptiveBaseline = (adaptiveBaseline * 0.96f) + (magnitude * 0.04f)
        }
        val dynamicPeakThreshold = (adaptiveBaseline + peakThreshold).coerceAtLeast(1.35f)
        val dynamicValleyThreshold = (adaptiveBaseline + valleyThreshold).coerceAtLeast(0.45f)

        var repDetected = false

        // 3. Dynamic peak-valley hysteresis cycle detection
        if (!isInPeakPhase) {
            if (magnitude >= dynamicPeakThreshold) {
                isInPeakPhase = true
                peakStartedMs = timestampMs
                idleStartTimestampMs = 0L
            }
        } else {
            if (magnitude <= dynamicValleyThreshold) {
                val sinceLastRep = timestampMs - lastRepTimestampMs
                val peakDuration = timestampMs - peakStartedMs
                if ((lastRepTimestampMs == 0L || sinceLastRep >= minRepIntervalMs) &&
                    peakDuration in 120L..6500L
                ) {
                    detectedReps++
                    lastRepTimestampMs = timestampMs
                    repDetected = true
                }
                isInPeakPhase = false
            } else if (timestampMs - peakStartedMs > 7000L) {
                // Reset stale sustained movement
                isInPeakPhase = false
            }
        }

        // 4. Auto-Set Completion after >= 4 reps and 3.5 seconds below idle threshold
        var autoSetCompleted = false
        var idleElapsed = 0L
        if (magnitude <= idleThreshold) {
            if (idleStartTimestampMs == 0L) {
                idleStartTimestampMs = timestampMs
            }
            idleElapsed = timestampMs - idleStartTimestampMs
            if (!autoCompletedThisSet &&
                detectedReps >= minRepsForAutoComplete &&
                idleElapsed >= idleAutoCompleteDurationMs
            ) {
                autoCompletedThisSet = true
                autoSetCompleted = true
            }
        } else {
            idleStartTimestampMs = 0L
        }

        return RepDetectionOutput(
            repDetected = repDetected,
            autoSetCompleted = autoSetCompleted,
            smoothedMagnitude = magnitude,
            idleElapsedMs = idleElapsed
        )
    }
}
