package core.ui.composables.scrollrail

import androidx.compose.ui.geometry.Offset

/**
 * Pairs the taps of one Rail input surface into double taps and drops a pending tap once its
 * touch becomes a scrub. Each surface has its own tracker, so a tap on one never pairs with a tap
 * on another, and only two taps that press and release on the same mark pair. A touch held for
 * the long-press timeout is not a tap. While [isArmed] is false, no taps pair.
 *
 * @param doubleTapWindowMillis how long after a tap a second touch still completes a double tap,
 * measured from the tap's release to the second touch's press; the Rail passes the platform
 * double-tap timeout.
 * @param longPressTimeoutMillis how long a touch may be held and still be a tap; the Rail passes
 * the platform long-press timeout.
 * @param touchSlop how far a touch may move before it is a scrub instead of a tap.
 * @param isArmed whether Double-tap to sleep can lock the screen now, read at each touch so a
 * toggle takes effect mid-gesture.
 */
internal class RailTapTracker(
    private val doubleTapWindowMillis: Long,
    private val longPressTimeoutMillis: Long,
    private val touchSlop: Float,
    private val isArmed: () -> Boolean
) {
    // When the last tap released and the mark it released on, while a second touch can still pair with it.
    private var lastTapReleasedMillis: Long? = null
    private var lastTapMarkIndex: Int? = null
    private var tapDownPosition: Offset = Offset.Zero
    private var tapDownMillis: Long = 0L
    private var isTapTouch: Boolean = false
    private var isDoubleTapCandidate: Boolean = false

    /**
     * Records a touch that pressed on [markIndex] at [position] at [nowMillis] and returns whether
     * it can complete a double tap, in which case its Rail preview waits for the touch to resolve.
     */
    fun pressCanCompleteDoubleTap(markIndex: Int, position: Offset, nowMillis: Long): Boolean {
        tapDownPosition = position
        tapDownMillis = nowMillis
        isTapTouch = true
        val isArmedNow: Boolean = isArmed()
        val lastReleasedMillis: Long? = lastTapReleasedMillis
        isDoubleTapCandidate = isArmedNow &&
            lastReleasedMillis != null &&
            nowMillis - lastReleasedMillis <= doubleTapWindowMillis &&
            markIndex == lastTapMarkIndex
        if (!isArmedNow) {
            clearPendingTap()
        }
        return isDoubleTapCandidate
    }

    /**
     * Records the touch moving to [position] over [markIndex] and returns whether it just cancelled
     * a held double tap. Moving further than the touch slop makes the touch a scrub, which never
     * completes one; moving onto another mark within the slop keeps it a tap, but of that mark.
     */
    fun moveCancelsDoubleTap(markIndex: Int, position: Offset): Boolean {
        if (isTapTouch && (position - tapDownPosition).getDistance() > touchSlop) {
            isTapTouch = false
            clearPendingTap()
        }
        if (!isDoubleTapCandidate || (isTapTouch && markIndex == lastTapMarkIndex)) {
            return false
        }
        isDoubleTapCandidate = false
        clearPendingTap()
        return true
    }

    /**
     * Records the touch ending on [markIndex] at [nowMillis] and returns whether it completed a
     * double tap. A tap that did not complete one becomes the tap the next touch pairs with.
     */
    fun releaseCompletesDoubleTap(markIndex: Int, nowMillis: Long): Boolean {
        val isArmedNow: Boolean = isArmed()
        val isTap: Boolean = isTapTouch && nowMillis - tapDownMillis < longPressTimeoutMillis
        val isDoubleTap: Boolean = isArmedNow && isTap && isDoubleTapCandidate && markIndex == lastTapMarkIndex
        if (isTap) {
            if (isArmedNow && !isDoubleTap) {
                lastTapReleasedMillis = nowMillis
                lastTapMarkIndex = markIndex
            } else {
                clearPendingTap()
            }
        }
        isTapTouch = false
        isDoubleTapCandidate = false
        return isDoubleTap
    }

    private fun clearPendingTap() {
        lastTapReleasedMillis = null
        lastTapMarkIndex = null
    }
}
