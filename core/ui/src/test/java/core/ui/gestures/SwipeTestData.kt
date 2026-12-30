package core.ui.gestures

import androidx.compose.ui.input.pointer.PointerInputChange
import io.mockk.mockk

internal const val SLOP_PX: Float = 21f
internal const val DENSITY: Float = 2f
internal const val THRESHOLD_PX: Float = 48f
internal const val VELOCITY_THRESHOLD_PX: Float = 1000f
internal const val LONG_PRESS_MILLIS: Long = 1_000L

/** A released horizontal swipe measured against the test thresholds. */
internal fun swipeEnd(dx: Float, velocityX: Float, totalDy: Float = 0f, claim: SwipeClaim = SwipeClaim.Claimed): HorizontalSwipeEnd =
    HorizontalSwipeEnd(
        change = mockk<PointerInputChange>(),
        totalDx = dx,
        totalDy = totalDy,
        velocityX = velocityX,
        claim = claim,
        thresholdPx = THRESHOLD_PX,
        velocityThresholdPx = VELOCITY_THRESHOLD_PX
    )
