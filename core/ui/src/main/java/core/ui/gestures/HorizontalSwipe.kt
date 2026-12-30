package core.ui.gestures

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback

/**
 * Lets content follow a horizontal swipe, ticking at the swipe's threshold and returning to rest
 * when the gesture ends. The modifier owns what the horizontal swipes share: the swipe thresholds,
 * the offset state and its return to rest, and the drag loop that claims only what [behavior]
 * accepts. [behavior] supplies how a drag is classified and moved, its per-gesture state and what
 * the gesture's end does. A new [behavior] instance cancels the gesture in progress, so callers
 * remember it with the keys their own gesture restarted on.
 */
@Composable
internal fun <T> Modifier.horizontalSwipe(enabled: Boolean, isBlocked: () -> Boolean, behavior: HorizontalSwipeBehavior<T>): Modifier {
    val density: Float = LocalDensity.current.density
    val hapticFeedback: HapticFeedback = LocalHapticFeedback.current
    val currentIsBlocked: () -> Boolean by rememberUpdatedState(isBlocked)
    val thresholdPx: Float = SwipeToOpen.thresholdPx(density = density)
    val velocityThresholdPx: Float = SwipeToOpen.velocityThresholdPx(density = density)
    val swipeOffsetState: SwipeOffsetState = rememberSwipeOffsetState()
    LaunchedEffect(enabled) {
        if (!enabled) {
            swipeOffsetState.reset()
        }
    }
    return this
        .pointerInput(enabled, density, thresholdPx, velocityThresholdPx, behavior) {
            if (!enabled) {
                return@pointerInput
            }
            awaitEachGesture {
                val down: PointerInputChange = awaitFirstDown(requireUnconsumed = false)
                val thresholdTick: SwipeThresholdTick = SwipeThresholdTick(hapticFeedback = hapticFeedback, thresholdPx = thresholdPx)
                val gesture: T = behavior.beginGesture(down)
                swipeOffsetState.beginDrag()
                trackClaimingDrag(
                    down = down,
                    classify = { _, totalDx, totalDy -> behavior.classify(totalDx, totalDy, viewConfiguration.touchSlop) },
                    isBlocked = { currentIsBlocked() },
                    onDrag = { change, totalDx, _, isClaimed ->
                        behavior.onDrag(gesture, change, totalDx)
                        if (change.pressed && isClaimed) {
                            swipeOffsetState.dragTo(behavior.offsetPx(totalDx, density))
                            thresholdTick.onDistance(behavior.thresholdDistancePx(totalDx))
                        }
                    },
                    onEnd = { end, claim ->
                        when (end) {
                            DragEnd.Canceled -> swipeOffsetState.animateToRest()

                            DragEnd.Lost -> Unit

                            is DragEnd.Released -> {
                                if (claim == SwipeClaim.Claimed) {
                                    swipeOffsetState.animateToRest()
                                }
                                behavior.onEnd(
                                    gesture,
                                    HorizontalSwipeEnd(
                                        change = end.change,
                                        totalDx = end.totalDx,
                                        totalDy = end.totalDy,
                                        velocityX = end.velocityX,
                                        claim = claim,
                                        thresholdPx = thresholdPx,
                                        velocityThresholdPx = velocityThresholdPx
                                    )
                                )
                            }
                        }
                    }
                )
            }
        }
        .graphicsLayer { translationX = swipeOffsetState.offsetPx }
}

/**
 * What a caller supplies to [horizontalSwipe] beyond its shared drag handling: how a drag is
 * classified, the offset and tick distance a drag shows, the state [beginGesture] starts for each
 * gesture, and what the gesture's end does.
 */
internal class HorizontalSwipeBehavior<T>(
    val classify: (totalDx: Float, totalDy: Float, slopPx: Float) -> SwipeClaim,
    val offsetPx: (dx: Float, density: Float) -> Float,
    val thresholdDistancePx: (dx: Float) -> Float,
    val beginGesture: (down: PointerInputChange) -> T,
    val onDrag: (gesture: T, change: PointerInputChange, totalDx: Float) -> Unit = { _, _, _ -> },
    val onEnd: (gesture: T, end: HorizontalSwipeEnd) -> Unit
)

/** The end of a horizontal swipe, with the claim it ended on and the thresholds it was measured against. */
internal data class HorizontalSwipeEnd(
    val change: PointerInputChange,
    val totalDx: Float,
    val totalDy: Float,
    val velocityX: Float,
    val claim: SwipeClaim,
    val thresholdPx: Float,
    val velocityThresholdPx: Float
)
