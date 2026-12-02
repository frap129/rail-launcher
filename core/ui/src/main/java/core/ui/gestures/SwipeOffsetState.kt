package core.ui.gestures

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The horizontal offset a swipe gesture moves its content by, and the animation that returns it to
 * rest. A drag moves the offset with [dragTo]; [animateToRest] eases it back and [reset] snaps it
 * back at once when the gesture is disabled.
 */
@Stable
internal class SwipeOffsetState(private val coroutineScope: CoroutineScope) {
    /** The content's current horizontal offset in pixels. */
    var offsetPx: Float by mutableFloatStateOf(0f)
        private set

    private var releaseJob: Job? = null

    /** Starts a drag, stopping any return to rest still running. */
    fun beginDrag() {
        releaseJob?.cancel()
    }

    /** Moves the content with the finger to [px]. */
    fun dragTo(px: Float) {
        offsetPx = px
    }

    /** Eases the content back to rest, replacing any return still running. */
    fun animateToRest() {
        releaseJob?.cancel()
        releaseJob = coroutineScope.launch {
            animate(initialValue = offsetPx, targetValue = 0f, animationSpec = tween(SwipeToOpen.RELEASE_ANIMATION_MILLIS)) { value, _ ->
                offsetPx = value
            }
        }
    }

    /** Puts the content at rest at once, cancelling any return still running. */
    fun reset() {
        releaseJob?.cancel()
        offsetPx = 0f
    }
}

/** Remembers a [SwipeOffsetState] whose animation runs while the gesture stays composed. */
@Composable
internal fun rememberSwipeOffsetState(): SwipeOffsetState {
    val coroutineScope: CoroutineScope = rememberCoroutineScope()
    return remember(coroutineScope) { SwipeOffsetState(coroutineScope = coroutineScope) }
}
