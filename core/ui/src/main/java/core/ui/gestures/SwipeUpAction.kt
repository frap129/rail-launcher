package core.ui.gestures

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback

/**
 * Lets content run [onSwipeUp] on an upward swipe past the shared swipe threshold, ticking each
 * time the drag crosses the threshold. Every vertical drag past touch slop before the long-press
 * timeout is still claimed, so it never scrolls or swipes its surroundings; with no [onSwipeUp],
 * it plays no tick and runs nothing. A gesture that reaches the long-press timeout never runs
 * [onSwipeUp], and a swipe never counts as a tap or long press.
 */
@Composable
fun Modifier.swipeUpAction(onSwipeUp: (() -> Unit)?): Modifier {
    val hapticFeedback: HapticFeedback = LocalHapticFeedback.current
    val density: Float = LocalDensity.current.density
    val currentOnSwipeUp: (() -> Unit)? by rememberUpdatedState(onSwipeUp)
    val thresholdPx: Float = SwipeToOpen.thresholdPx(density = density)
    val velocityThresholdPx: Float = SwipeToOpen.velocityThresholdPx(density = density)
    return pointerInput(density, thresholdPx, velocityThresholdPx, hapticFeedback) {
        awaitEachGesture {
            val down: PointerInputChange = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val thresholdTick: SwipeThresholdTick? = currentOnSwipeUp?.let {
                SwipeThresholdTick(hapticFeedback = hapticFeedback, thresholdPx = thresholdPx)
            }
            trackClaimingDrag(
                down = down,
                pass = PointerEventPass.Initial,
                classify = { change, totalDx, totalDy ->
                    val isPastSlop: Boolean = isPastSlop(distance = totalDx, slopPx = viewConfiguration.touchSlop) ||
                        isPastSlop(distance = totalDy, slopPx = viewConfiguration.touchSlop)
                    when {
                        change.uptimeMillis - down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis -> SwipeClaim.Rejected
                        !isPastSlop -> SwipeClaim.Pending
                        isHorizontalDominant(dx = totalDx, dy = totalDy) -> SwipeClaim.Rejected
                        else -> SwipeClaim.Claimed
                    }
                },
                isBlocked = { false },
                onDrag = { change, _, totalDy, isClaimed ->
                    if (isClaimed && change.pressed) {
                        thresholdTick?.onDistance(distancePx = maxOf(0f, -totalDy))
                    }
                },
                onEnd = { end, claim ->
                    val callback: (() -> Unit)? = currentOnSwipeUp
                    if (end is DragEnd.Released && claim == SwipeClaim.Claimed && callback != null) {
                        val distancePx: Float = maxOf(0f, -end.totalDy)
                        val velocityPx: Float = maxOf(0f, -end.velocityY)
                        if (isPastSwipeThreshold(
                                distancePx = distancePx,
                                velocityPx = velocityPx,
                                thresholdPx = thresholdPx,
                                velocityThresholdPx = velocityThresholdPx
                            )
                        ) {
                            callback()
                        }
                    }
                }
            )
        }
    }
}
