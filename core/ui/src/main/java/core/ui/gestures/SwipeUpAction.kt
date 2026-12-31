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
 * time the drag crosses the threshold. Every drag past touch slop owns the touch: its pressed
 * moves are consumed once past slop, and its release is consumed, so it never scrolls, swipes
 * its surroundings, counts as a tap or long press. With no [onSwipeUp] it plays no tick and runs
 * nothing, and a gesture that reaches the long-press timeout before passing touch slop never
 * runs [onSwipeUp].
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
            var hasPassedSlop: Boolean = false
            val thresholdTick: SwipeThresholdTick? = currentOnSwipeUp?.let {
                SwipeThresholdTick(hapticFeedback = hapticFeedback, thresholdPx = thresholdPx)
            }
            trackClaimingDrag(
                down = down,
                pass = PointerEventPass.Initial,
                onEvent = { change ->
                    if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                        hasPassedSlop = true
                    }
                },
                classify = { change, totalDx, totalDy ->
                    when {
                        change.uptimeMillis - down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis -> SwipeClaim.Rejected
                        !hasPassedSlop -> SwipeClaim.Pending
                        isHorizontalDominant(dx = totalDx, dy = totalDy) -> SwipeClaim.Rejected
                        else -> SwipeClaim.Claimed
                    }
                },
                isBlocked = { false },
                onDrag = { change, _, totalDy, isClaimed ->
                    if (change.pressed) {
                        if (hasPassedSlop && !isClaimed) {
                            change.consume()
                        }
                        if (isClaimed) {
                            thresholdTick?.onDistance(distancePx = maxOf(0f, -totalDy))
                        }
                    }
                },
                onEnd = { end, claim ->
                    if (end is DragEnd.Released) {
                        if (hasPassedSlop) {
                            end.change.consume()
                        }
                        val callback: (() -> Unit)? = currentOnSwipeUp
                        if (claim == SwipeClaim.Claimed && callback != null) {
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
                }
            )
        }
    }
}
