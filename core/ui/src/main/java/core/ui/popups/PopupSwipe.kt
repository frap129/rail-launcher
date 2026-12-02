package core.ui.popups

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import core.data.prefs.RailSide
import core.ui.gestures.HorizontalSwipeBehavior
import core.ui.gestures.SwipeClaim
import core.ui.gestures.SwipeToOpen
import core.ui.gestures.horizontalSwipe
import core.ui.gestures.railDirectionOffset
import core.ui.gestures.towardRailDx

/**
 * Lets a row be swiped toward the Rail to open its Pop-up. The row content
 * follows the finger, a tick plays at the open threshold and the content
 * returns to rest when the gesture ends. A swipe that reaches the Rail's
 * [railBounds] opens nothing.
 */
@Composable
fun Modifier.popupSwipe(
    enabled: Boolean,
    railSide: RailSide,
    railBounds: () -> Rect?,
    isSwipeBlocked: () -> Boolean = { false },
    onSwipeOpen: () -> Unit
): Modifier {
    val isRtl: Boolean = LocalLayoutDirection.current == LayoutDirection.Rtl
    var rowPositionInRoot: Offset by remember { mutableStateOf(Offset.Zero) }
    val currentOnSwipeOpen: () -> Unit by rememberUpdatedState(onSwipeOpen)
    val currentRailBounds: () -> Rect? by rememberUpdatedState(railBounds)
    val behavior: HorizontalSwipeBehavior<RailReach> = remember(isRtl, railSide) {
        HorizontalSwipeBehavior(
            classify = { totalDx, totalDy, slopPx ->
                SwipeToOpen.onDrag(dx = totalDx, dy = totalDy, isRtl = isRtl, railSide = railSide, slopPx = slopPx)
            },
            offsetPx = { dx, density -> swipeOffset(dx = dx, isRtl = isRtl, railSide = railSide, density = density) },
            thresholdDistancePx = { dx -> towardRailDx(dx = dx, isRtl = isRtl, railSide = railSide) },
            beginGesture = { down ->
                RailReach(
                    hasReachedRail = SwipeToOpen.hasReachedRail(
                        wasReached = false,
                        fingerInRoot = rowPositionInRoot + down.position,
                        railBounds = currentRailBounds()
                    )
                )
            },
            onDrag = { gesture, change, _ ->
                gesture.hasReachedRail = SwipeToOpen.hasReachedRail(
                    wasReached = gesture.hasReachedRail,
                    fingerInRoot = rowPositionInRoot + change.position,
                    railBounds = currentRailBounds()
                )
            },
            onEnd = { gesture, end ->
                if (SwipeToOpen.shouldConsumeRejectedRelease(end = end)) {
                    end.change.consume()
                }
                if (end.claim == SwipeClaim.Claimed &&
                    SwipeToOpen.onRelease(end = end, isRtl = isRtl, railSide = railSide) &&
                    !gesture.hasReachedRail
                ) {
                    currentOnSwipeOpen()
                }
            }
        )
    }
    return this
        .onGloballyPositioned { coordinates -> rowPositionInRoot = coordinates.localToRoot(Offset.Zero) }
        .horizontalSwipe(
            enabled = enabled,
            isBlocked = isSwipeBlocked,
            behavior = behavior
        )
}

/** Whether one Pop-up swipe has entered the Rail's bounds, kept per gesture so it costs no recomposition. */
private class RailReach(var hasReachedRail: Boolean)

private fun swipeOffset(dx: Float, isRtl: Boolean, railSide: RailSide, density: Float): Float {
    val directionalOffset: Float = SwipeToOpen.offsetFor(
        dxPx = towardRailDx(dx = dx, isRtl = isRtl, railSide = railSide),
        density = density
    )
    return railDirectionOffset(distance = directionalOffset, isRtl = isRtl, railSide = railSide)
}
