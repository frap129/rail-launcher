package core.ui.gestures

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.withTimeoutOrNull

/** How long a scroll stays still before it reveals the status bar. */
internal const val STATUS_BAR_REVEAL_HOLD_MILLIS: Long = 400L

/**
 * Runs [onReveal] once a scroll pauses for [STATUS_BAR_REVEAL_HOLD_MILLIS] while [enabled], up
 * to once per gesture. The pointer must first move past touch slop, so a still press never
 * reveals the status bar; after that, every move restarts the wait. The gesture is only
 * observed, never consumed, so Home's swipes, the Rail and row long presses keep working.
 */
@Composable
fun Modifier.revealStatusBarOnHold(enabled: Boolean, onReveal: () -> Unit): Modifier {
    val currentOnReveal: () -> Unit by rememberUpdatedState(onReveal)
    return pointerInput(enabled) {
        if (!enabled) return@pointerInput
        val touchSlop: Float = viewConfiguration.touchSlop
        awaitEachGesture {
            val down: PointerInputChange = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var pointer: PointerInputChange = down
            var hasScrolled: Boolean = false
            while (pointer.pressed && !hasScrolled) {
                pointer = awaitPointerChange(pointerId = down.id) ?: break
                hasScrolled = (pointer.position - down.position).getDistance() > touchSlop
            }
            if (!hasScrolled) return@awaitEachGesture
            var event: PointerEvent? = awaitPauseOrRelease()
            while (event != null) {
                pointer = event.changes.firstOrNull { change -> change.id == down.id } ?: return@awaitEachGesture
                if (!pointer.pressed) return@awaitEachGesture
                event = awaitPauseOrRelease()
            }
            currentOnReveal()
        }
    }
}

/** Waits at the initial pass for the next event from the pointer that went down. */
private suspend fun AwaitPointerEventScope.awaitPointerChange(pointerId: PointerId): PointerInputChange? =
    awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { change -> change.id == pointerId }

/** Waits at the initial pass for the next event, or null once the pointer stays still for the hold. */
private suspend fun AwaitPointerEventScope.awaitPauseOrRelease(): PointerEvent? = withTimeoutOrNull(STATUS_BAR_REVEAL_HOLD_MILLIS) {
    awaitPointerEvent(PointerEventPass.Initial)
}
