package core.ui.gestures

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import core.data.testing.TEST_SDK
import core.ui.testing.PAST_SLOP_MULTIPLE
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val SWIPE_UP_TARGET_TAG: String = "SwipeUpActionTarget"
private const val SWIPE_UP_PAST_THRESHOLD_PX: Float = THRESHOLD_PX * DENSITY * 2f
private const val SWIPE_UP_BELOW_THRESHOLD_PX: Float = THRESHOLD_PX
private const val SWIPE_STEPS: Int = 4
private const val SWIPE_STEP_DELAY_MILLIS: Long = 50L
private const val WITHIN_SLOP_MULTIPLE: Float = 0.5f
private const val SUB_SLOP_AXIS_MULTIPLE: Float = 0.9f
private const val LONG_PRESS_MARGIN_MILLIS: Long = 200L

private data class SwipeDragCase(val label: String, val dragPx: (slopPx: Float) -> Offset)

private val SIDEWAYS_WITHIN_SLOP_DRAG: (slopPx: Float) -> Offset = { slopPx -> Offset(x = slopPx * WITHIN_SLOP_MULTIPLE, y = 0f) }
private val DIAGONAL_WITHIN_SLOP_DRAG: (slopPx: Float) -> Offset = { slopPx ->
    Offset(x = slopPx * WITHIN_SLOP_MULTIPLE, y = slopPx * WITHIN_SLOP_MULTIPLE)
}
private val SIDEWAYS_PAST_SLOP_DRAG: (slopPx: Float) -> Offset = { slopPx -> Offset(x = slopPx * PAST_SLOP_MULTIPLE, y = 0f) }
private val DIAGONAL_PAST_SLOP_DRAG: (slopPx: Float) -> Offset = { slopPx ->
    Offset(x = slopPx * PAST_SLOP_MULTIPLE, y = slopPx * PAST_SLOP_MULTIPLE)
}

private val WITHIN_SLOP_DRAGS: List<SwipeDragCase> = listOf(
    SwipeDragCase(label = "sideways", dragPx = SIDEWAYS_WITHIN_SLOP_DRAG),
    SwipeDragCase(label = "diagonal", dragPx = DIAGONAL_WITHIN_SLOP_DRAG)
)

private val RELEASE_ONLY_PAST_SLOP_DRAGS: List<SwipeDragCase> = listOf(
    SwipeDragCase(label = "sideways", dragPx = SIDEWAYS_PAST_SLOP_DRAG),
    SwipeDragCase(label = "diagonal", dragPx = DIAGONAL_PAST_SLOP_DRAG)
)

private val PAST_SLOP_DRAGS: List<SwipeDragCase> = listOf(
    SwipeDragCase(label = "right", dragPx = SIDEWAYS_PAST_SLOP_DRAG),
    SwipeDragCase(label = "left", dragPx = { slopPx -> Offset(x = -slopPx * PAST_SLOP_MULTIPLE, y = 0f) }),
    SwipeDragCase(label = "down", dragPx = { slopPx -> Offset(x = 0f, y = slopPx * PAST_SLOP_MULTIPLE) }),
    SwipeDragCase(label = "up below the Swipe-up threshold", dragPx = { slopPx -> Offset(x = 0f, y = -slopPx * PAST_SLOP_MULTIPLE) }),
    SwipeDragCase(label = "diagonal right and down", dragPx = { slopPx -> Offset(x = slopPx * PAST_SLOP_MULTIPLE, y = slopPx) }),
    SwipeDragCase(label = "diagonal left and up", dragPx = { slopPx -> Offset(x = -slopPx * PAST_SLOP_MULTIPLE, y = -slopPx) }),
    SwipeDragCase(label = "diagonal down and right", dragPx = { slopPx -> Offset(x = slopPx, y = slopPx * PAST_SLOP_MULTIPLE) }),
    SwipeDragCase(
        label = "diagonal 0.9 slop on both axes",
        dragPx = { slopPx -> Offset(x = slopPx * SUB_SLOP_AXIS_MULTIPLE, y = slopPx * SUB_SLOP_AXIS_MULTIPLE) }
    )
)

private class SwipeUpRecorder {
    var tapCount: Int = 0
        private set
    var longPressCount: Int = 0
        private set
    var swipeUpCount: Int = 0
        private set

    fun recordTap() {
        tapCount++
    }

    fun recordLongPress() {
        longPressCount++
    }

    fun recordSwipeUp() {
        swipeUpCount++
    }

    fun reset() {
        tapCount = 0
        longPressCount = 0
        swipeUpCount = 0
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class SwipeUpActionTest {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    @Test
    fun `an upward drag with a swipe-up action does not scroll its parent`() {
        val inputRecorder: SwipeUpRecorder = SwipeUpRecorder()
        val mockHapticFeedback: HapticFeedback = mockk(relaxed = true)
        val inputScrollState: ScrollState = setSwipeUpContent(
            recorder = inputRecorder,
            hapticFeedback = mockHapticFeedback
        )

        dragUp(distancePx = SWIPE_UP_PAST_THRESHOLD_PX)

        assertGestureCounts(label = "upward drag", recorder = inputRecorder, expectedSwipeUps = 1)
        assertEquals(0, inputScrollState.value)
        verify(exactly = 1) { mockHapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentTick) }
    }

    @Test
    fun `an upward drag without a swipe-up action does not scroll its parent`() {
        val inputRecorder: SwipeUpRecorder = SwipeUpRecorder()
        val inputScrollState: ScrollState = setSwipeUpContent(
            recorder = inputRecorder,
            hasSwipeUpAction = false
        )

        dragUp(distancePx = SWIPE_UP_PAST_THRESHOLD_PX)

        assertGestureCounts(label = "upward drag without action", recorder = inputRecorder)
        assertEquals(0, inputScrollState.value)
    }

    @Test
    fun `a drag that starts sideways and turns up runs neither the Swipe-up action nor a tap`() {
        val inputRecorder: SwipeUpRecorder = SwipeUpRecorder()
        setSwipeUpContent(recorder = inputRecorder)

        drag {
            down(center)
            moveBy(delta = Offset(x = SWIPE_UP_PAST_THRESHOLD_PX, y = 0f), delayMillis = SWIPE_STEP_DELAY_MILLIS)
            moveBy(delta = Offset(x = 0f, y = -SWIPE_UP_PAST_THRESHOLD_PX), delayMillis = SWIPE_STEP_DELAY_MILLIS)
            up()
        }

        assertGestureCounts(label = "sideways then up", recorder = inputRecorder)
    }

    @Test
    fun `a finger held past the long-press timeout and then moved up never runs the swipe-up action`() {
        val inputRecorder: SwipeUpRecorder = SwipeUpRecorder()
        setSwipeUpContent(recorder = inputRecorder)

        drag {
            down(center)
            advanceEventTime(LONG_PRESS_MILLIS)
            moveBy(delta = Offset(x = 0f, y = -SWIPE_UP_PAST_THRESHOLD_PX), delayMillis = SWIPE_STEP_DELAY_MILLIS)
            up()
        }

        assertGestureCounts(label = "held then moved up", recorder = inputRecorder, expectedLongPresses = 1)
    }

    @Test
    fun `releasing below the threshold never runs the swipe-up action`() {
        val inputRecorder: SwipeUpRecorder = SwipeUpRecorder()
        val inputScrollState: ScrollState = setSwipeUpContent(recorder = inputRecorder)

        dragUp(distancePx = SWIPE_UP_BELOW_THRESHOLD_PX, stepDelayMillis = 200L)

        assertGestureCounts(label = "below threshold", recorder = inputRecorder)
        assertEquals(0, inputScrollState.value)
    }

    @Test
    fun `a drag past touch slop in any direction never runs the Tap action`() {
        assertPastSlopDragsNeverTap(hasSwipeUpAction = true)
    }

    @Test
    fun `a drag past touch slop without a Swipe-up action never runs the Tap action`() {
        assertPastSlopDragsNeverTap(hasSwipeUpAction = false)
    }

    @Test
    fun `a tap that moves less than touch slop still runs the Tap action`() {
        val inputRecorder: SwipeUpRecorder = SwipeUpRecorder()
        setSwipeUpContent(recorder = inputRecorder)

        for (inputCase in WITHIN_SLOP_DRAGS) {
            swipeTarget(dragPx = inputCase.dragPx, steps = 1)
            assertGestureCounts(label = inputCase.label, recorder = inputRecorder, expectedTaps = 1)
            composeRule.runOnIdle { inputRecorder.reset() }
        }
    }

    @Test
    fun `movement arriving with the release past touch slop never runs the Tap action`() {
        val inputRecorder: SwipeUpRecorder = SwipeUpRecorder()
        setSwipeUpContent(recorder = inputRecorder)

        for (inputCase in RELEASE_ONLY_PAST_SLOP_DRAGS) {
            releaseOnlyTarget(dragPx = inputCase.dragPx)
            assertGestureCounts(label = inputCase.label, recorder = inputRecorder)
        }
    }

    @Test
    fun `movement arriving with the release within touch slop still runs the Tap action`() {
        val inputRecorder: SwipeUpRecorder = SwipeUpRecorder()
        setSwipeUpContent(recorder = inputRecorder)

        for (inputCase in WITHIN_SLOP_DRAGS) {
            releaseOnlyTarget(dragPx = inputCase.dragPx)
            assertGestureCounts(label = inputCase.label, recorder = inputRecorder, expectedTaps = 1)
            composeRule.runOnIdle { inputRecorder.reset() }
        }
    }

    @Test
    fun `movement past touch slop after the long-press timeout without a long press handler never runs the Tap action`() {
        val inputRecorder: SwipeUpRecorder = SwipeUpRecorder()
        setSwipeUpContent(recorder = inputRecorder, hasLongPressHandler = false)

        drag {
            val inputSlopPx: Float = viewConfiguration.touchSlop
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + LONG_PRESS_MARGIN_MILLIS)
            moveBy(delta = SIDEWAYS_WITHIN_SLOP_DRAG(inputSlopPx), delayMillis = SWIPE_STEP_DELAY_MILLIS)
            moveBy(delta = SIDEWAYS_PAST_SLOP_DRAG(inputSlopPx), delayMillis = SWIPE_STEP_DELAY_MILLIS)
            up()
        }

        assertGestureCounts(label = "movement after timeout", recorder = inputRecorder)
    }

    @Test
    fun `a press short of the long-press timeout that moves less than touch slop still runs the Tap action`() {
        val inputRecorder: SwipeUpRecorder = SwipeUpRecorder()
        setSwipeUpContent(recorder = inputRecorder)

        swipeTarget(
            dragPx = SIDEWAYS_WITHIN_SLOP_DRAG,
            holdMillis = { timeout -> timeout - SWIPE_STEP_DELAY_MILLIS - LONG_PRESS_MARGIN_MILLIS },
            steps = 1
        )

        assertGestureCounts(label = "short press", recorder = inputRecorder, expectedTaps = 1)
    }

    @Test
    fun `a sideways drag past touch slop held past the long-press timeout runs no action`() {
        val inputRecorder: SwipeUpRecorder = SwipeUpRecorder()
        setSwipeUpContent(recorder = inputRecorder)

        swipeTarget(
            dragPx = SIDEWAYS_PAST_SLOP_DRAG,
            holdAfterDragMillis = { timeout -> timeout + LONG_PRESS_MARGIN_MILLIS },
            steps = 1
        )

        assertGestureCounts(label = "sideways drag then hold", recorder = inputRecorder)
    }

    @Test
    fun `movement after a long press in any direction runs only the long press`() {
        val inputRecorder: SwipeUpRecorder = SwipeUpRecorder()
        val mockHapticFeedback: HapticFeedback = mockk(relaxed = true)
        setSwipeUpContent(recorder = inputRecorder, hapticFeedback = mockHapticFeedback)

        for (inputCase in PAST_SLOP_DRAGS) {
            swipeTarget(
                dragPx = inputCase.dragPx,
                holdMillis = { timeout -> timeout + LONG_PRESS_MARGIN_MILLIS }
            )
            assertGestureCounts(label = inputCase.label, recorder = inputRecorder, expectedLongPresses = 1)
            composeRule.runOnIdle { inputRecorder.reset() }
        }
        verify(exactly = 0) { mockHapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentTick) }
    }

    @Test
    fun `a drag past touch slop that returns to its start point still runs no Tap action`() {
        val inputRecorder: SwipeUpRecorder = SwipeUpRecorder()
        setSwipeUpContent(recorder = inputRecorder)

        assertNoActionsForPastSlopDrags(recorder = inputRecorder, returnToStart = true)
    }

    @Test
    fun `a multi-touch drag never runs the Tap action and the next tap still runs it`() {
        val inputRecorder: SwipeUpRecorder = SwipeUpRecorder()
        setSwipeUpContent(recorder = inputRecorder)

        drag {
            val inputSlopPx: Float = viewConfiguration.touchSlop
            down(pointerId = 0, position = center)
            moveBy(pointerId = 0, delta = SIDEWAYS_PAST_SLOP_DRAG(inputSlopPx), delayMillis = SWIPE_STEP_DELAY_MILLIS)
            down(pointerId = 1, position = center)
            up(pointerId = 0)
            up(pointerId = 1)
        }
        assertGestureCounts(label = "multi-touch drag", recorder = inputRecorder)

        tapTarget()

        assertGestureCounts(label = "tap after multi-touch", recorder = inputRecorder, expectedTaps = 1)
    }

    @Test
    fun `a cancelled drag never runs an action and the next tap still runs the Tap action`() {
        val inputRecorder: SwipeUpRecorder = SwipeUpRecorder()
        setSwipeUpContent(recorder = inputRecorder)
        val inputCancelDrags: List<SwipeDragCase> = PAST_SLOP_DRAGS + SwipeDragCase(
            label = "up past the Swipe-up threshold",
            dragPx = { _ -> Offset(x = 0f, y = -SWIPE_UP_PAST_THRESHOLD_PX) }
        )

        for (inputCase in inputCancelDrags) {
            drag {
                val inputSlopPx: Float = viewConfiguration.touchSlop
                down(center)
                moveBy(delta = inputCase.dragPx(inputSlopPx), delayMillis = SWIPE_STEP_DELAY_MILLIS)
                cancel()
            }
            assertGestureCounts(label = inputCase.label, recorder = inputRecorder)

            tapTarget()

            assertGestureCounts(label = "${inputCase.label} next tap", recorder = inputRecorder, expectedTaps = 1)
            composeRule.runOnIdle { inputRecorder.reset() }
        }
    }

    private fun assertPastSlopDragsNeverTap(hasSwipeUpAction: Boolean) {
        val inputRecorder: SwipeUpRecorder = SwipeUpRecorder()
        setSwipeUpContent(recorder = inputRecorder, hasSwipeUpAction = hasSwipeUpAction)

        assertNoActionsForPastSlopDrags(recorder = inputRecorder)
    }

    private fun assertNoActionsForPastSlopDrags(recorder: SwipeUpRecorder, returnToStart: Boolean = false) {
        for (inputCase in PAST_SLOP_DRAGS) {
            swipeTarget(dragPx = inputCase.dragPx, returnToStart = returnToStart)
            assertGestureCounts(label = inputCase.label, recorder = recorder)
        }
    }

    private fun assertGestureCounts(
        label: String,
        recorder: SwipeUpRecorder,
        expectedTaps: Int = 0,
        expectedLongPresses: Int = 0,
        expectedSwipeUps: Int = 0
    ) {
        composeRule.runOnIdle {
            assertEquals("$label Tap action", expectedTaps, recorder.tapCount)
            assertEquals("$label long press", expectedLongPresses, recorder.longPressCount)
            assertEquals("$label Swipe-up action", expectedSwipeUps, recorder.swipeUpCount)
        }
    }

    private fun setSwipeUpContent(
        recorder: SwipeUpRecorder,
        hasSwipeUpAction: Boolean = true,
        hasLongPressHandler: Boolean = true,
        hapticFeedback: HapticFeedback? = null
    ): ScrollState {
        lateinit var scrollState: ScrollState
        composeRule.setContent {
            scrollState = rememberScrollState()
            val resolvedHapticFeedback: HapticFeedback = hapticFeedback ?: LocalHapticFeedback.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = DENSITY),
                LocalHapticFeedback provides resolvedHapticFeedback
            ) {
                Box(modifier = Modifier.fillMaxSize().verticalScroll(scrollState)) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                                .testTag(SWIPE_UP_TARGET_TAG)
                                .combinedClickable(
                                    onClick = recorder::recordTap,
                                    onLongClick = if (hasLongPressHandler) recorder::recordLongPress else null
                                )
                                .swipeUpAction(onSwipeUp = if (hasSwipeUpAction) recorder::recordSwipeUp else null)
                        )
                        Spacer(modifier = Modifier.height(2000.dp))
                    }
                }
            }
        }
        composeRule.waitForIdle()
        return scrollState
    }

    private fun dragUp(distancePx: Float, stepDelayMillis: Long = SWIPE_STEP_DELAY_MILLIS) {
        swipeTarget(dragPx = { _ -> Offset(x = 0f, y = -distancePx) }, stepDelayMillis = stepDelayMillis)
    }

    private fun swipeTarget(
        dragPx: (slopPx: Float) -> Offset,
        holdMillis: (longPressTimeoutMillis: Long) -> Long = { 0L },
        steps: Int = SWIPE_STEPS,
        returnToStart: Boolean = false,
        stepDelayMillis: Long = SWIPE_STEP_DELAY_MILLIS,
        holdAfterDragMillis: (longPressTimeoutMillis: Long) -> Long = { 0L }
    ) {
        drag {
            val inputSlopPx: Float = viewConfiguration.touchSlop
            val inputDragPx: Offset = dragPx(inputSlopPx)
            down(center)
            advanceEventTime(holdMillis(viewConfiguration.longPressTimeoutMillis))
            repeat(steps) {
                moveBy(delta = inputDragPx / steps.toFloat(), delayMillis = stepDelayMillis)
            }
            if (returnToStart) {
                moveBy(delta = -inputDragPx, delayMillis = stepDelayMillis)
            }
            advanceEventTime(holdAfterDragMillis(viewConfiguration.longPressTimeoutMillis))
            up()
        }
    }

    private fun releaseOnlyTarget(dragPx: (slopPx: Float) -> Offset) {
        drag {
            val inputSlopPx: Float = viewConfiguration.touchSlop
            down(center)
            updatePointerTo(pointerId = 0, position = center + dragPx(inputSlopPx))
            up()
        }
    }

    private fun tapTarget() {
        drag { click() }
    }

    private fun drag(gesture: TouchInjectionScope.() -> Unit) {
        composeRule.onNodeWithTag(SWIPE_UP_TARGET_TAG).performTouchInput(gesture)
        composeRule.waitForIdle()
    }
}
