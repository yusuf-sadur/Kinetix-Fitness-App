package com.kinetix.pulse.sensor

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

class WearHapticEngine(context: Context) {

    private val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
        manager.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }

    fun vibrateRepTick() {
        vibrateEffect(VibrationEffect.createOneShot(28L, 120))
    }

    /** Crisp haptic double-pulse triggered when a strength set auto-completes or finishes. */
    fun vibrateSetCompleteDoublePulse() {
        val timings = longArrayOf(0L, 75L, 85L, 130L)
        val amplitudes = intArrayOf(0, 210, 0, 255)
        vibrateEffect(VibrationEffect.createWaveform(timings, amplitudes, -1))
    }

    /** Energetic ascending triple-pulse when 60-second rest countdown concludes. */
    fun vibrateRestComplete() {
        val timings = longArrayOf(0L, 60L, 60L, 90L, 60L, 150L)
        val amplitudes = intArrayOf(0, 140, 0, 200, 0, 255)
        vibrateEffect(VibrationEffect.createWaveform(timings, amplitudes, -1))
    }

    /** Distinct intense alert pattern when transitioning from 2-min Warm-up to 15% Incline Main Block. */
    fun vibrateTreadmillPhaseTransition() {
        val timings = longArrayOf(0L, 180L, 80L, 180L, 80L, 320L)
        val amplitudes = intArrayOf(0, 240, 0, 240, 0, 255)
        vibrateEffect(VibrationEffect.createWaveform(timings, amplitudes, -1))
    }

    fun vibrateWaterLockToggle() {
        val timings = longArrayOf(0L, 60L, 50L, 90L)
        val amplitudes = intArrayOf(0, 180, 0, 230)
        vibrateEffect(VibrationEffect.createWaveform(timings, amplitudes, -1))
    }

    fun vibrateWorkoutFinished() {
        val timings = longArrayOf(0L, 100L, 70L, 100L, 70L, 260L)
        val amplitudes = intArrayOf(0, 200, 0, 230, 0, 255)
        vibrateEffect(VibrationEffect.createWaveform(timings, amplitudes, -1))
    }

    private fun vibrateEffect(effect: VibrationEffect) {
        if (vibrator.hasVibrator()) {
            runCatching { vibrator.vibrate(effect) }
        }
    }
}
