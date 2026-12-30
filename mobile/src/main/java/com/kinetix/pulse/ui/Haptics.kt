package com.kinetix.pulse.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

/**
 * Pixel-tuned tactile haptic feedback helper for YSK Fitness.
 * Uses Android's native View haptic constants so every tab switch, button,
 * stepper, toggle, and destructive confirmation feels crisp and responsive
 * while respecting system haptic settings.
 */
class YskHaptics(private val view: View) {

    /** Crisp tick for bottom nav tab changes, filter chips, segmented controls, and day pills. */
    fun tabSelect() {
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            HapticFeedbackConstants.SEGMENT_TICK
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        perform(constant)
    }

    /** Light mechanical detent for +/- steppers, rest presets, and date/period arrows. */
    fun tick() {
        perform(HapticFeedbackConstants.CLOCK_TICK)
    }

    /** Standard crisp click for buttons, cards, icon buttons, and dialogs. */
    fun tap() {
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            HapticFeedbackConstants.CONTEXT_CLICK
        } else {
            HapticFeedbackConstants.VIRTUAL_KEY
        }
        perform(constant)
    }

    /** Satisfying confirmation cue for logging sets, starting/finishing workouts, saving, and toggles. */
    fun confirm() {
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.KEYBOARD_TAP
        }
        perform(constant)
    }

    /** Distinct firm feedback for undo, discard, and delete actions. */
    fun destructive() {
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.REJECT
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
        perform(constant)
    }

    private fun perform(constant: Int) {
        runCatching { view.performHapticFeedback(constant) }
    }
}

@Composable
fun rememberYskHaptics(): YskHaptics {
    val view = LocalView.current
    return remember(view) { YskHaptics(view) }
}
