package com.kinetix.pulse

import com.kinetix.pulse.sensor.RepDetectionEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RepDetectionEngineTest {

    @Test
    fun detectsFiveRhythmicRepsAndAutoCompletesAfterIdle() {
        val engine = RepDetectionEngine()
        var reps = 0
        var autoCompleted = false
        var timeMs = 1_000L

        // Simulate 5 rhythmic upper-body lifting reps at 50 Hz (20 ms step)
        repeat(5) {
            // Concentric peak (~400 ms)
            repeat(20) {
                val out = engine.onLinearAccelerationSample(0f, 3.8f, 0.5f, timeMs)
                if (out.repDetected) reps++
                timeMs += 20L
            }
            // Eccentric valley (~500 ms)
            repeat(25) {
                val out = engine.onLinearAccelerationSample(0f, 0.1f, 0.05f, timeMs)
                if (out.repDetected) reps++
                timeMs += 20L
            }
        }

        assertEquals(5, reps)

        // Rest hands idle (< 0.42 m/s^2) for 4.0 seconds (200 samples @ 50 Hz) -> must trigger auto-complete after 3.5s
        repeat(200) {
            val out = engine.onLinearAccelerationSample(0.02f, 0.05f, 0.02f, timeMs)
            if (out.autoSetCompleted) autoCompleted = true
            timeMs += 20L
        }

        assertTrue("Expected auto-set completion after 3.5s idle following 5 reps", autoCompleted)
    }
}
