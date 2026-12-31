package core.ui.gestures

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.Velocity
import kotlin.math.abs

/** How one observed drag ended. */
internal sealed interface DragEnd {
    /** The tracked pointer lifted, after travelling the cumulative deltas at the release velocity. */
    data class Released(
        val change: PointerInputChange,
        val totalDx: Float,
        val totalDy: Float,
        val velocityX: Float,
        val velocityY: Float
    ) : DragEnd

    /** The drag was blocked or another gesture consumed it. */
    data object Canceled : DragEnd

    /** The tracked pointer disappeared from the events before it lifted. */
    data object Lost : DragEnd
}

/**
 * Observes the drag that began with [down], reporting cumulative deltas to [onEvent] for every
 * event including the release, then the outcome to [onEnd]. The observer never consumes a change,
 * so a scrolling list underneath keeps moving.
 */
internal suspend fun AwaitPointerEventScope.trackDrag(
    down: PointerInputChange,
    pass: PointerEventPass = PointerEventPass.Main,
    isBlocked: () -> Boolean = { false },
    onEvent: (change: PointerInputChange, totalDx: Float, totalDy: Float) -> Unit = { _, _, _ -> },
    onEnd: (DragEnd) -> Unit
) {
    val velocityTracker: VelocityTracker = VelocityTracker()
    velocityTracker.addPosition(down.uptimeMillis, down.position)
    var totalDx: Float = 0f
    var totalDy: Float = 0f
    while (true) {
        val event: PointerEvent = awaitPointerEvent(pass = pass)
        val change: PointerInputChange =
            event.changes.firstOrNull { pointerChange -> pointerChange.id == down.id } ?: break
        if (isBlocked() || change.isConsumed) {
            onEnd(DragEnd.Canceled)
            return
        }
        velocityTracker.addPosition(change.uptimeMillis, change.position)
        if (change.pressed) {
            val delta: Offset = change.position - change.previousPosition
            totalDx += delta.x
            totalDy += delta.y
        }
        onEvent(change, totalDx, totalDy)
        if (!change.pressed) {
            val velocity: Velocity = velocityTracker.calculateVelocity()
            onEnd(
                DragEnd.Released(
                    change = change,
                    totalDx = totalDx,
                    totalDy = totalDy,
                    velocityX = velocity.x,
                    velocityY = velocity.y
                )
            )
            return
        }
    }
    onEnd(DragEnd.Lost)
}

/**
 * Tracks the drag that began with [down] on [pass], claiming it once [classify] returns
 * [SwipeClaim.Claimed]. [onEvent] sees every event before classification is decided, including
 * the release. [classify] sees the event being classified, so a caller can reject a claim by its
 * timing. A claimed drag consumes every pressed change and reports the cumulative deltas to
 * [onDrag] with whether it is claimed now; a drag that is not claimed leaves its changes
 * unconsumed, so a scrolling list underneath keeps moving. [onEnd] receives the outcome and the
 * final claim.
 */
internal suspend fun AwaitPointerEventScope.trackClaimingDrag(
    down: PointerInputChange,
    pass: PointerEventPass = PointerEventPass.Main,
    classify: (change: PointerInputChange, totalDx: Float, totalDy: Float) -> SwipeClaim,
    isBlocked: () -> Boolean,
    onDrag: (change: PointerInputChange, totalDx: Float, totalDy: Float, isClaimed: Boolean) -> Unit,
    onEnd: (end: DragEnd, claim: SwipeClaim) -> Unit,
    onEvent: (change: PointerInputChange) -> Unit = {}
) {
    var claim: SwipeClaim = SwipeClaim.Pending
    trackDrag(
        down = down,
        pass = pass,
        isBlocked = isBlocked,
        onEvent = { change, totalDx, totalDy ->
            onEvent(change)
            if (change.pressed) {
                if (claim == SwipeClaim.Pending) {
                    claim = classify(change, totalDx, totalDy)
                }
                if (claim == SwipeClaim.Claimed) {
                    change.consume()
                }
            }
            onDrag(change, totalDx, totalDy, claim == SwipeClaim.Claimed)
        },
        onEnd = { end -> onEnd(end, claim) }
    )
}

/** Whether [dx] dominates [dy], so the drag is a sideways gesture. */
internal fun isHorizontalDominant(dx: Float, dy: Float): Boolean = abs(dx) > abs(dy)

/** Whether a cumulative drag has passed touch slop. */
internal fun isPastSlop(distance: Float, slopPx: Float): Boolean = abs(distance) > slopPx

/** Whether a released swipe travelled far enough, or fast enough, past its threshold. */
internal fun isPastSwipeThreshold(distancePx: Float, velocityPx: Float, thresholdPx: Float, velocityThresholdPx: Float): Boolean =
    distancePx >= thresholdPx || (distancePx > 0f && velocityPx >= velocityThresholdPx)
