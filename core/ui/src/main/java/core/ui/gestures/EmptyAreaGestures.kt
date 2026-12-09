package core.ui.gestures

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import core.ui.util.performLongPressHaptic

/** The actions of an empty area: a double tap, run only while [isDoubleTapArmed], and, where the area has a menu, a long press. */
@Immutable
data class EmptyAreaActions(val onDoubleTap: () -> Unit, val onLongPress: (() -> Unit)? = null, val isDoubleTapArmed: Boolean = true)

/**
 * Detects the gestures of an empty area: a double tap runs [EmptyAreaActions.onDoubleTap] while
 * [EmptyAreaActions.isDoubleTapArmed] and, when it is set, a long press plays the long-press haptic
 * and runs [EmptyAreaActions.onLongPress] while [enabled]. Content that takes a touch, such as a row,
 * never reaches this detector; content that does not take it, such as a Widget's non-interactive area,
 * keeps it out with [claimsEmptyAreaTouches]. A drag cancels both gestures.
 */
@Composable
fun Modifier.emptyAreaGestures(actions: EmptyAreaActions, enabled: Boolean = true): Modifier {
    val currentActions: EmptyAreaActions by rememberUpdatedState(actions)
    val hapticFeedback: HapticFeedback = LocalHapticFeedback.current
    val hasLongPress: Boolean = actions.onLongPress != null
    val isDoubleTapArmed: Boolean = actions.isDoubleTapArmed
    return pointerInput(enabled, isDoubleTapArmed, hasLongPress) {
        val handlesLongPress: Boolean = enabled && hasLongPress
        if (!isDoubleTapArmed && !handlesLongPress) return@pointerInput
        detectTapGestures(
            onDoubleTap = if (isDoubleTapArmed) {
                { currentActions.onDoubleTap() }
            } else {
                null
            },
            onLongPress = if (handlesLongPress) {
                {
                    hapticFeedback.performLongPressHaptic()
                    currentActions.onLongPress?.invoke()
                }
            } else {
                null
            }
        )
    }
}

/**
 * Keeps an enclosing [emptyAreaGestures] from reading this content's taps as empty-area taps: a
 * tap's release is consumed after the content had its chance, so the detector never completes one.
 * The content receives every event itself, and a drag is left to the content and to scrolling.
 */
fun Modifier.claimsEmptyAreaTouches(): Modifier = pointerInput(Unit) {
    val touchSlop: Float = viewConfiguration.touchSlop
    awaitEachGesture {
        val down: PointerInputChange = awaitFirstDown(requireUnconsumed = false)
        if (down.isConsumed) return@awaitEachGesture
        var change: PointerInputChange = down
        while (change.pressed) {
            val event: PointerEvent = awaitPointerEvent()
            change = event.changes.firstOrNull { pointer -> pointer.id == down.id } ?: return@awaitEachGesture
            if ((change.position - down.position).getDistance() > touchSlop) return@awaitEachGesture
        }
        change.consume()
    }
}
