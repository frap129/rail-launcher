package core.ui.composables.scrollrail

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import core.data.prefs.RailSide
import core.ui.GroupMark
import core.ui.theme.decorativeTypography
import core.ui.util.performRailTickHaptic
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private const val NO_SELECTED_MARK: Int = -1
private const val BEND_STRENGTH_RESTING: Float = 0f
private const val BEND_STRENGTH_ACTIVE: Float = 1f
private const val MIN_PEAK_DP: Float = 150f
private const val MARK_HEIGHT_TO_FONT_SIZE: Float = 1.25f
private const val HIGHLIGHT_SIZE_TO_FONT_SIZE: Float = 1.5f
private val bendSpring: SpringSpec<Offset> = spring(stiffness = Spring.StiffnessMediumLow)
private val bendStrengthSpring: SpringSpec<Float> = spring(stiffness = Spring.StiffnessMediumLow)
private val bubbleSpring: SpringSpec<Offset> = spring()

internal class RailMetrics(rawMarkTextStyle: TextStyle, rawBubbleTextStyle: TextStyle, density: Density, maxMarkHeight: Dp = Dp.Infinity) {
    val markHeight: Dp = with(density) { rawMarkTextStyle.fontSize.toDp() * MARK_HEIGHT_TO_FONT_SIZE }
        .coerceAtMost(maxMarkHeight)
    val markTextStyle: TextStyle = rawMarkTextStyle.withTightLineHeight(
        fontSize = with(density) { (markHeight / MARK_HEIGHT_TO_FONT_SIZE).toSp() }
    )
    val bubbleTextStyle: TextStyle = rawBubbleTextStyle.copy(lineHeight = rawBubbleTextStyle.fontSize * HIGHLIGHT_SIZE_TO_FONT_SIZE)
    val highlightSize: Dp = with(density) { bubbleTextStyle.fontSize.toDp() * HIGHLIGHT_SIZE_TO_FONT_SIZE }
    val markHeightPx: Float = with(density) { markHeight.toPx() }
    val minPeakPx: Float = MIN_PEAK_DP * density.density
    val highlightSizePx: Float = with(density) { highlightSize.toPx() }
    val railWidthPx: Float = with(density) { railWidth.toPx() }
}

/** This text style at [fontSize], or at its own size, with its line height following its font size. */
private fun TextStyle.withTightLineHeight(fontSize: TextUnit = this.fontSize): TextStyle = copy(fontSize = fontSize, lineHeight = fontSize)

private class RailPointerAnimation {
    private val bendAnimation: Animatable<Offset, *> = Animatable(Offset.Zero, Offset.VectorConverter)
    private val bendStrengthAnimation: Animatable<Float, *> = Animatable(BEND_STRENGTH_RESTING, Float.VectorConverter)
    private val bubbleAnimation: Animatable<Offset, *> = Animatable(Offset.Zero, Offset.VectorConverter)
    val bendPosition: Offset get() = bendAnimation.value
    val bendStrength: Float get() = bendStrengthAnimation.value
    val bubblePosition: Offset get() = bubbleAnimation.value

    suspend fun start(at: Offset) {
        bendAnimation.snapTo(at)
        bubbleAnimation.snapTo(at)
        bendStrengthAnimation.animateTo(BEND_STRENGTH_ACTIVE, bendStrengthSpring)
    }

    suspend fun follow(at: Offset) {
        coroutineScope {
            launch { bendAnimation.animateTo(at, bendSpring) }
            launch { bubbleAnimation.animateTo(at, bubbleSpring) }
        }
    }

    suspend fun stop() {
        bendStrengthAnimation.animateTo(BEND_STRENGTH_RESTING, bendStrengthSpring)
    }
}

/**
 * Holds the Rail's scrub selection and the pointer animations that bend it.
 * The Rail's touch and wheel input feeds pointer positions and wheel
 * deltas into this state; ScrollRail only reads it to draw the marks.
 */
@Stable
class RailScrubState internal constructor(
    private val markCount: Int,
    enabled: Boolean,
    private val railHaptics: State<Boolean>,
    internal val metrics: RailMetrics,
    private val hapticFeedback: HapticFeedback,
    private val scope: CoroutineScope,
    private val onScroll: (Int) -> Unit,
    private val onScrollEnded: (Int) -> Unit,
    internal val onWheelScroll: (deltaY: Float) -> Unit,
    internal val onPointerExit: () -> Unit
) {
    internal val isEnabled: Boolean = enabled

    /** The height of the drawn Rail's marks and touch column. */
    val railHeight: Dp = (metrics.markHeight.value * markCount).dp
    private val railHeightPx: Float = metrics.markHeightPx * markCount
    private val pointerAnimation: RailPointerAnimation = RailPointerAnimation()

    /** The mark under the pointer during a scrub, or -1 when no scrub is active. */
    var selectedMarkIndex: Int by mutableIntStateOf(NO_SELECTED_MARK)
        private set

    /** The vertical offset that keeps the Rail under the pointer. */
    var railOffset: Float by mutableFloatStateOf(0f)
        private set

    internal val bendPosition: Offset get() = pointerAnimation.bendPosition
    internal val bendStrength: Float get() = pointerAnimation.bendStrength
    internal val bubblePosition: Offset get() = pointerAnimation.bubblePosition

    internal fun handlePointerEvent(eventType: PointerEventType, pointer: Offset, isPressed: Boolean) {
        // A mouse hovering the Rail sends moves with no button pressed; only a press scrubs.
        if (eventType == PointerEventType.Move && !isPressed) {
            return
        }
        if (eventType == PointerEventType.Press) {
            railOffset = 0f
        }
        railOffset = clampRailOffset(pointerY = pointer.y, railOffset = railOffset, railHeight = railHeightPx)
        val markIndex: Int = findRailMarkIndex(
            verticalOffset = pointer.y - railOffset,
            markHeightPx = metrics.markHeightPx,
            markCount = markCount
        )
        when (eventType) {
            PointerEventType.Press -> startScrub(pointer = pointer, markIndex = markIndex)
            PointerEventType.Move -> moveScrub(pointer = pointer, markIndex = markIndex)
            PointerEventType.Unknown, PointerEventType.Release -> endScrub(markIndex = markIndex)
            else -> Unit
        }
    }

    private fun startScrub(pointer: Offset, markIndex: Int) {
        playTickHaptic()
        onScroll(markIndex)
        selectedMarkIndex = markIndex
        scope.launch { pointerAnimation.start(at = pointer) }
    }

    private fun moveScrub(pointer: Offset, markIndex: Int) {
        scope.launch { pointerAnimation.follow(at = pointer) }
        if (markIndex != selectedMarkIndex) {
            playTickHaptic()
            onScroll(markIndex)
            selectedMarkIndex = markIndex
        }
    }

    private fun playTickHaptic() {
        if (railHaptics.value) {
            hapticFeedback.performRailTickHaptic()
        }
    }

    private fun endScrub(markIndex: Int) {
        onScrollEnded(markIndex)
        selectedMarkIndex = NO_SELECTED_MARK
        scope.launch { pointerAnimation.stop() }
    }
}

/**
 * Creates the Rail's scrub state, keeping the latest callbacks without restarting a scrub.
 * [maxRailHeight] is the height the marks may use: when the Text size would draw them taller,
 * their height and text size shrink so all of them still fit.
 */
@Composable
fun rememberRailScrubState(
    items: List<GroupMark>,
    onScroll: (Int) -> Unit,
    onScrollEnded: (Int) -> Unit,
    onWheelScroll: (deltaY: Float) -> Unit,
    onPointerExit: () -> Unit,
    railHaptics: Boolean,
    maxRailHeight: Dp = Dp.Infinity,
    enabled: Boolean = true
): RailScrubState {
    val hapticFeedback: HapticFeedback = LocalHapticFeedback.current
    val scope: CoroutineScope = rememberCoroutineScope()
    val density: Density = LocalDensity.current
    val typography: Typography = decorativeTypography()
    val maxMarkHeight: Dp = if (items.isEmpty()) Dp.Infinity else maxRailHeight / items.size
    val metrics: RailMetrics = remember(density, typography, maxMarkHeight) {
        RailMetrics(
            rawMarkTextStyle = typography.titleMedium,
            rawBubbleTextStyle = typography.headlineMedium,
            density = density,
            maxMarkHeight = maxMarkHeight
        )
    }
    val currentOnScroll: State<(Int) -> Unit> = rememberUpdatedState(onScroll)
    val currentOnScrollEnded: State<(Int) -> Unit> = rememberUpdatedState(onScrollEnded)
    val currentOnWheelScroll: State<(Float) -> Unit> = rememberUpdatedState(onWheelScroll)
    val currentOnPointerExit: State<() -> Unit> = rememberUpdatedState(onPointerExit)
    val currentRailHaptics: State<Boolean> = rememberUpdatedState(railHaptics)
    return remember(items.size, enabled, metrics) {
        RailScrubState(
            markCount = items.size,
            enabled = enabled,
            railHaptics = currentRailHaptics,
            metrics = metrics,
            hapticFeedback = hapticFeedback,
            scope = scope,
            onScroll = { index -> currentOnScroll.value(index) },
            onScrollEnded = { index -> currentOnScrollEnded.value(index) },
            onWheelScroll = { deltaY -> currentOnWheelScroll.value(deltaY) },
            onPointerExit = { currentOnPointerExit.value() }
        )
    }
}

/**
 * Feeds the drawn Rail's pointer positions and wheel notches into [state].
 */
fun Modifier.railScrubInput(state: RailScrubState): Modifier = pointerInput(state) {
    collectRailPointers(state = state) { position, _ -> position }
}

/**
 * Feeds pointer positions and wheel notches from the Rail scrub strip on the edge opposite
 * [railSide], or on [railSide] itself while Show Rail is off, into [state], mapping positions into
 * the drawn Rail's touch column. A strip touch keeps its height and its distance in from the
 * strip's screen edge; only the height picks a mark, so a strip on either edge scrubs the same marks.
 */
@Composable
fun Modifier.railScrubStripInput(state: RailScrubState, railSide: RailSide): Modifier {
    val isRtl: Boolean = LocalLayoutDirection.current == LayoutDirection.Rtl
    val isRailOnLeft: Boolean = railSide.isOnLeft(isRtl = isRtl)
    return pointerInput(state, isRailOnLeft) {
        collectRailPointers(state = state) { position, nodeWidthPx ->
            Offset(
                x = if (isRailOnLeft) nodeWidthPx - position.x else railWidth.toPx() - position.x,
                y = position.y
            )
        }
    }
}

private suspend fun PointerInputScope.collectRailPointers(
    state: RailScrubState,
    mapPointer: (position: Offset, nodeWidthPx: Float) -> Offset
) {
    if (!state.isEnabled) {
        return
    }
    val nodeWidthPx: Float = size.width.toFloat()
    awaitPointerEventScope {
        while (true) {
            val event: PointerEvent = awaitPointerEvent()
            val change: PointerInputChange = event.changes.first()
            when (event.type) {
                PointerEventType.Scroll -> state.onWheelScroll(change.scrollDelta.y)

                PointerEventType.Exit -> state.onPointerExit()

                else -> state.handlePointerEvent(
                    eventType = event.type,
                    pointer = mapPointer(change.position, nodeWidthPx),
                    isPressed = change.pressed
                )
            }
        }
    }
}

private fun clampRailOffset(pointerY: Float, railOffset: Float, railHeight: Float): Float = when {
    pointerY < railOffset -> pointerY
    pointerY > railOffset + railHeight -> pointerY - railHeight
    else -> railOffset
}

private fun findRailMarkIndex(verticalOffset: Float, markHeightPx: Float, markCount: Int): Int = if (markCount == 0) {
    0
} else {
    (verticalOffset / markHeightPx).toInt().coerceIn(0, markCount - 1)
}
