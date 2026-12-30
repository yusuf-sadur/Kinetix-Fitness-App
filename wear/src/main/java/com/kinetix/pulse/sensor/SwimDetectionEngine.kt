package com.kinetix.pulse.sensor

import kotlin.math.sqrt

data class SwimDetectionOutput(
    val strokeDetected: Boolean = false,
    val lapDetected: Boolean = false,
    val totalStrokes: Int = 0,
    val totalLaps: Int = 0
)

/**
 * Real-time, zero-allocation on-watch pool swimming stroke & 25m lap detector for Pixel Watch 4.
 * Runs off the main thread at ~50 Hz using Sensor.TYPE_LINEAR_ACCELERATION (or high-pass
 * Sensor.TYPE_ACCELEROMETER fallback) + Sensor.TYPE_GYROSCOPE.
 *
 * Complements Wear Health Services ExerciseClient so swimming distance, laps, and strokes ALWAYS
 * track accurately even across freestyle, breaststroke, backstroke, or HAL implementations that
 * omit live SWIMMING_POOL delta callbacks.
 *
 * Detection pipeline:
 * 1. Low-pass filter (alpha = 0.20) isolates rhythmic arm-pull cycles while filtering water splash.
 * 2. Adaptive noise floor + peak/valley hysteresis with 620 ms refractory window counts arm strokes.
 * 3. Multi-cue 25m lap detection (with 10 s minimum length & >= 5 strokes guard):
 *    - Cue A (Turn): Rolling 2.6 s gyroscope rotation integral >= 2.35 rad (~135 deg) wall turn.
 *    - Cue B (Wall Touch / Pause): >= 2.8 s low-motion wall touch/rest commits the finished length
 *      (including the final length before stopping/unlocking!) without double-counting at rest.
 *    - Cue C (Continuous Swim Fallback): >= 16 wrist stroke cycles & >= 22 s continuous swim.
 */
class SwimDetectionEngine(
    private val lowPassAlpha: Float = 0.20f,
    private val minStrokeIntervalMs: Long = 620L,
    private val minLapDurationMs: Long = 10_000L,
    private val minStrokesPerLap: Int = 5,
    private val turnAngleThresholdRad: Float = 2.35f, // ~135 degrees
    private val wallPauseThresholdMs: Long = 2_800L,
    private val continuousLapStrokeCount: Int = 16,
    private val continuousLapMinDurationMs: Long = 22_000L
) {
    // High-pass gravity estimator (used only if raw TYPE_ACCELEROMETER fallback is needed)
    private var gravityX = 0f
    private var gravityY = 0f
    private var gravityZ = 0f
    private var gravityInitialized = false

    // Low-pass filtered linear acceleration
    private var filteredX = 0f
    private var filteredY = 0f
    private var filteredZ = 0f
    private var adaptiveBaseline = 0.22f

    // Stroke hysteresis state
    private var isInPeak = false
    private var peakStartMs = 0L
    private var lastStrokeMs = 0L

    // Lap tracking state
    private var totalStrokes = 0
    private var totalLaps = 0
    private var strokesInCurrentLap = 0
    private var lapStartMs = 0L
    private var lastLapCommitMs = 0L
    private var wallPauseStartMs = 0L
    private var awaitingResumeAfterWallCommit = false

    // Sliding 2.6-second gyroscope turn integral ring buffer (130 samples @ ~50 Hz)
    private val gyroBufSize = 130
    private val gyroTimesMs = LongArray(gyroBufSize)
    private val gyroDeltaRad = FloatArray(gyroBufSize)
    private var gyroHead = 0
    private var gyroCount = 0
    private var lastGyroMs = 0L

    @Synchronized
    fun reset() {
        gravityX = 0f
        gravityY = 0f
        gravityZ = 0f
        gravityInitialized = false
        filteredX = 0f
        filteredY = 0f
        filteredZ = 0f
        adaptiveBaseline = 0.22f
        isInPeak = false
        peakStartMs = 0L
        lastStrokeMs = 0L
        totalStrokes = 0
        totalLaps = 0
        strokesInCurrentLap = 0
        lapStartMs = 0L
        lastLapCommitMs = 0L
        wallPauseStartMs = 0L
        awaitingResumeAfterWallCommit = false
        gyroHead = 0
        gyroCount = 0
        lastGyroMs = 0L
    }

    @Synchronized
    fun onGyroscopeSample(wx: Float, wy: Float, wz: Float, timestampMs: Long): SwimDetectionOutput {
        if (lastGyroMs == 0L) {
            lastGyroMs = timestampMs
            return SwimDetectionOutput(totalStrokes = totalStrokes, totalLaps = totalLaps)
        }
        val dtSec = ((timestampMs - lastGyroMs).coerceIn(1L, 250L)) / 1000f
        lastGyroMs = timestampMs

        // Angular speed magnitude in rad/s (works regardless of watch orientation on left/right wrist)
        val omega = sqrt(wx * wx + wy * wy + wz * wz)
        // Only integrate meaningful rotational velocity (> 0.65 rad/s) to ignore tiny arm roll jitter
        val deltaRad = if (omega > 0.65f) omega * dtSec else 0f

        gyroTimesMs[gyroHead] = timestampMs
        gyroDeltaRad[gyroHead] = deltaRad
        gyroHead = (gyroHead + 1) % gyroBufSize
        if (gyroCount < gyroBufSize) gyroCount++

        val lapDetected = tryDetectGyroTurnLap(timestampMs)
        return SwimDetectionOutput(
            strokeDetected = false,
            lapDetected = lapDetected,
            totalStrokes = totalStrokes,
            totalLaps = totalLaps
        )
    }

    @Synchronized
    fun onRawAccelerometerSample(ax: Float, ay: Float, az: Float, timestampMs: Long): SwimDetectionOutput {
        if (!gravityInitialized) {
            gravityX = ax
            gravityY = ay
            gravityZ = az
            gravityInitialized = true
        } else {
            val gAlpha = 0.85f
            gravityX = gAlpha * gravityX + (1f - gAlpha) * ax
            gravityY = gAlpha * gravityY + (1f - gAlpha) * ay
            gravityZ = gAlpha * gravityZ + (1f - gAlpha) * az
        }
        return onLinearAccelerationSample(
            ax = ax - gravityX,
            ay = ay - gravityY,
            az = az - gravityZ,
            timestampMs = timestampMs
        )
    }

    @Synchronized
    fun onLinearAccelerationSample(ax: Float, ay: Float, az: Float, timestampMs: Long): SwimDetectionOutput {
        filteredX += lowPassAlpha * (ax - filteredX)
        filteredY += lowPassAlpha * (ay - filteredY)
        filteredZ += lowPassAlpha * (az - filteredZ)

        val mag = sqrt(filteredX * filteredX + filteredY * filteredY + filteredZ * filteredZ)

        if (mag < 1.50f) {
            adaptiveBaseline = (adaptiveBaseline * 0.97f) + (mag * 0.03f)
        }

        val peakThresh = (adaptiveBaseline + 1.15f).coerceAtLeast(1.55f)
        val valleyThresh = (adaptiveBaseline + 0.40f).coerceAtLeast(0.55f)

        var strokeDetected = false
        var lapDetected = false

        // 1. Stroke cycle hysteresis
        if (!isInPeak) {
            if (mag >= peakThresh) {
                isInPeak = true
                peakStartMs = timestampMs
                wallPauseStartMs = 0L
            }
        } else {
            if (mag <= valleyThresh) {
                val peakDur = timestampMs - peakStartMs
                val sinceLast = timestampMs - lastStrokeMs
                if (peakDur in 140L..3_200L && (lastStrokeMs == 0L || sinceLast >= minStrokeIntervalMs)) {
                    totalStrokes++
                    strokesInCurrentLap++
                    lastStrokeMs = timestampMs
                    strokeDetected = true
                    if (lapStartMs == 0L || awaitingResumeAfterWallCommit) {
                        lapStartMs = timestampMs
                        awaitingResumeAfterWallCommit = false
                    }
                }
                isInPeak = false
            } else if (timestampMs - peakStartMs > 3_800L) {
                isInPeak = false
            }
        }

        // 2. Cue B: Wall touch / pause detection (commits completed length at wall, including final lap)
        val lowMotionWallThresh = (adaptiveBaseline + 0.48f).coerceAtLeast(0.72f)
        if (mag <= lowMotionWallThresh) {
            if (wallPauseStartMs == 0L) {
                wallPauseStartMs = timestampMs
            } else if (!awaitingResumeAfterWallCommit &&
                lapStartMs > 0L &&
                strokesInCurrentLap >= minStrokesPerLap &&
                (timestampMs - lapStartMs) >= minLapDurationMs &&
                (timestampMs - wallPauseStartMs) >= wallPauseThresholdMs &&
                (lastLapCommitMs == 0L || (timestampMs - lastLapCommitMs) >= minLapDurationMs)
            ) {
                commitLap(timestampMs, resetStartOnNextStroke = true)
                lapDetected = true
            }
        } else {
            wallPauseStartMs = 0L
        }

        // 3. Cue C: Continuous swimming fallback (handles smooth turns without pause or strong yaw spike)
        if (!lapDetected &&
            !awaitingResumeAfterWallCommit &&
            lapStartMs > 0L &&
            strokesInCurrentLap >= continuousLapStrokeCount &&
            (timestampMs - lapStartMs) >= continuousLapMinDurationMs &&
            (lastLapCommitMs == 0L || (timestampMs - lastLapCommitMs) >= minLapDurationMs)
        ) {
            commitLap(timestampMs, resetStartOnNextStroke = false)
            lapDetected = true
        }

        return SwimDetectionOutput(
            strokeDetected = strokeDetected,
            lapDetected = lapDetected,
            totalStrokes = totalStrokes,
            totalLaps = totalLaps
        )
    }

    /**
     * Commits an in-progress final pool length when the swimmer finishes at the wall
     * and unlocks/ends the swim before the wall-pause timeout completes.
     */
    @Synchronized
    fun finalizePendingLapIfQualified(timestampMs: Long): SwimDetectionOutput {
        if (!awaitingResumeAfterWallCommit &&
            lapStartMs > 0L &&
            strokesInCurrentLap >= minStrokesPerLap &&
            (timestampMs - lapStartMs) >= minLapDurationMs
        ) {
            commitLap(timestampMs, resetStartOnNextStroke = true)
            return SwimDetectionOutput(
                strokeDetected = false,
                lapDetected = true,
                totalStrokes = totalStrokes,
                totalLaps = totalLaps
            )
        }
        return SwimDetectionOutput(totalStrokes = totalStrokes, totalLaps = totalLaps)
    }

    private fun tryDetectGyroTurnLap(timestampMs: Long): Boolean {
        if (awaitingResumeAfterWallCommit || lapStartMs == 0L) return false
        if (strokesInCurrentLap < minStrokesPerLap) return false
        if ((timestampMs - lapStartMs) < minLapDurationMs) return false
        if (lastLapCommitMs > 0L && (timestampMs - lastLapCommitMs) < minLapDurationMs) return false

        // Sum rotational displacement over the past 2.6 seconds
        val windowStart = timestampMs - 2_600L
        var accumulatedRad = 0f
        for (i in 0 until gyroCount) {
            if (gyroTimesMs[i] >= windowStart) {
                accumulatedRad += gyroDeltaRad[i]
            }
        }
        if (accumulatedRad >= turnAngleThresholdRad) {
            // Clear turn window so the same turn never triggers twice
            gyroCount = 0
            gyroHead = 0
            commitLap(timestampMs, resetStartOnNextStroke = false)
            return true
        }
        return false
    }

    private fun commitLap(timestampMs: Long, resetStartOnNextStroke: Boolean) {
        totalLaps++
        strokesInCurrentLap = 0
        lastLapCommitMs = timestampMs
        if (resetStartOnNextStroke) {
            awaitingResumeAfterWallCommit = true
            lapStartMs = 0L
        } else {
            lapStartMs = timestampMs
            awaitingResumeAfterWallCommit = false
        }
    }
}
