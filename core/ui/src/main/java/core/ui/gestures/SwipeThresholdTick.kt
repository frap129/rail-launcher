package core.ui.gestures

import androidx.compose.ui.hapticfeedback.HapticFeedback
import core.ui.util.performSegmentTickHaptic

/**
 * Plays a swipe's tick once each time its directional distance crosses the gesture's threshold,
 * and arms again when the finger returns below it.
 */
internal class SwipeThresholdTick(private val hapticFeedback: HapticFeedback, private val thresholdPx: Float) {
    private var wasPastThreshold: Boolean = false

    /** Records a drag's [distancePx] toward its direction and ticks when it first passes the threshold. */
    fun onDistance(distancePx: Float) {
        val isPastThreshold: Boolean = distancePx >= thresholdPx
        if (isPastThreshold != wasPastThreshold) {
            if (isPastThreshold) {
                hapticFeedback.performSegmentTickHaptic()
            }
            wasPastThreshold = isPastThreshold
        }
    }
}
