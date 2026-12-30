package core.ui.gestures

import androidx.compose.foundation.ScrollState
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import core.data.testing.TEST_SDK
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class SwipeUpActionTest {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    @Test
    fun `an upward drag with a swipe-up action does not scroll its parent`() {
        var actualSwipeUps: Int = 0
        val inputScrollState = setSwipeUpContent(onSwipeUp = { actualSwipeUps++ })

        dragUp(distancePx = SWIPE_UP_PAST_THRESHOLD_PX)

        assertEquals(1, actualSwipeUps)
        assertEquals(0, inputScrollState.value)
    }

    @Test
    fun `an upward drag without a swipe-up action does not scroll its parent`() {
        val inputScrollState = setSwipeUpContent(onSwipeUp = null)

        dragUp(distancePx = SWIPE_UP_PAST_THRESHOLD_PX)

        assertEquals(0, inputScrollState.value)
    }

    @Test
    fun `a drag that starts sideways and turns up never runs the swipe-up action`() {
        var actualSwipeUps: Int = 0
        setSwipeUpContent(onSwipeUp = { actualSwipeUps++ })

        drag {
            down(center)
            moveBy(delta = Offset(x = SWIPE_UP_PAST_THRESHOLD_PX, y = 0f), delayMillis = SWIPE_STEP_DELAY_MILLIS)
            moveBy(delta = Offset(x = 0f, y = -SWIPE_UP_PAST_THRESHOLD_PX), delayMillis = SWIPE_STEP_DELAY_MILLIS)
            up()
        }

        assertEquals(0, actualSwipeUps)
    }

    @Test
    fun `a finger held past the long-press timeout and then moved up never runs the swipe-up action`() {
        var actualSwipeUps: Int = 0
        setSwipeUpContent(onSwipeUp = { actualSwipeUps++ })

        drag {
            down(center)
            advanceEventTime(LONG_PRESS_MILLIS)
            moveBy(delta = Offset(x = 0f, y = -SWIPE_UP_PAST_THRESHOLD_PX), delayMillis = SWIPE_STEP_DELAY_MILLIS)
            up()
        }

        assertEquals(0, actualSwipeUps)
    }

    @Test
    fun `releasing below the threshold never runs the swipe-up action`() {
        var actualSwipeUps: Int = 0
        val inputScrollState = setSwipeUpContent(onSwipeUp = { actualSwipeUps++ })

        dragUp(distancePx = SWIPE_UP_BELOW_THRESHOLD_PX, stepDelayMillis = 200L)

        assertEquals(0, actualSwipeUps)
        assertEquals(0, inputScrollState.value)
    }

    private fun setSwipeUpContent(onSwipeUp: (() -> Unit)?): ScrollState {
        lateinit var scrollState: ScrollState
        composeRule.setContent {
            scrollState = rememberScrollState()
            CompositionLocalProvider(LocalDensity provides Density(density = DENSITY)) {
                Box(modifier = Modifier.fillMaxSize().verticalScroll(scrollState)) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                                .testTag(SWIPE_UP_TARGET_TAG)
                                .swipeUpAction(onSwipeUp = onSwipeUp)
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
        drag {
            down(center)
            repeat(SWIPE_STEPS) {
                moveBy(delta = Offset(x = 0f, y = -distancePx / SWIPE_STEPS), delayMillis = stepDelayMillis)
            }
            up()
        }
    }

    private fun drag(gesture: TouchInjectionScope.() -> Unit) {
        composeRule.onNodeWithTag(SWIPE_UP_TARGET_TAG).performTouchInput(gesture)
        composeRule.waitForIdle()
    }
}
