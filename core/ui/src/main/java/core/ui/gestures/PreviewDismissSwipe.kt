package core.ui.gestures

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import kotlin.math.abs
import kotlin.math.sign

/**
 * Lets a Notification preview be swiped sideways, in either direction, to dismiss its Notification.
 * The preview follows the finger, a tick plays at the dismiss threshold and the preview returns to
 * rest when the gesture ends. The drag is claimed only once it is horizontal-dominant, so a
 * vertical drag still scrolls Home, and claiming it stops the row's Pop-up swipe from opening a
 * Pop-up. A null [onDismiss] leaves the preview without the gesture, so a non-clearable
 * Notification cannot be dismissed. The gesture is blocked while [isBlocked] reports true, as the
 * row's long-press menu blocks the Pop-up swipe.
 */
@Composable
fun Modifier.previewDismissSwipe(onDismiss: (() -> Unit)?, isBlocked: () -> Boolean): Modifier {
    if (onDismiss == null) {
        return this
    }
    val currentOnDismiss: () -> Unit by rememberUpdatedState(onDismiss)
    val behavior: HorizontalSwipeBehavior<Unit> = remember {
        HorizontalSwipeBehavior(
            classify = PreviewSwipe::onDrag,
            offsetPx = PreviewSwipe::offsetFor,
            thresholdDistancePx = { dx -> abs(dx) },
            beginGesture = {},
            onEnd = { _, end ->
                if (end.claim == SwipeClaim.Claimed) {
                    end.change.consume()
                    if (PreviewSwipe.onRelease(end = end)) {
                        currentOnDismiss()
                    }
                }
            }
        )
    }
    return this.horizontalSwipe(
        enabled = true,
        isBlocked = isBlocked,
        behavior = behavior
    )
}

/** The pure gestures behind the Notification preview swipe, which dismisses in either direction. */
internal object PreviewSwipe {
    /** The offset a Notification preview shows while it is dragged [dxPx] in either direction. */
    fun offsetFor(dxPx: Float, density: Float): Float = sign(dxPx) * SwipeToOpen.offsetFor(dxPx = abs(dxPx), density = density)

    /**
     * Classifies a cumulative drag on a Notification preview. A preview has no Pop-up, so a
     * horizontal-dominant drag in either direction is claimable.
     */
    fun onDrag(dx: Float, dy: Float, slopPx: Float): SwipeClaim {
        if (!isPastSlop(distance = dx, slopPx = slopPx)) {
            return SwipeClaim.Pending
        }
        return if (isHorizontalDominant(dx = dx, dy = dy)) SwipeClaim.Claimed else SwipeClaim.Rejected
    }

    /** Whether releasing a claimed preview drag dismisses its Notification, in either direction. */
    fun onRelease(end: HorizontalSwipeEnd): Boolean = isPastSwipeThreshold(
        distancePx = abs(end.totalDx),
        velocityPx = abs(end.velocityX),
        thresholdPx = end.thresholdPx,
        velocityThresholdPx = end.velocityThresholdPx
    )
}
