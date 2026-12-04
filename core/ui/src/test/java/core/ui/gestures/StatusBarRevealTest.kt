package core.ui.gestures

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import core.data.testing.TEST_SDK
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val SCROLL_PX: Float = 100f
private const val PAUSE_MILLIS: Long = 401L
private const val MOVING_STEP_MILLIS: Long = 300L

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class StatusBarRevealTest {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    @Test
    fun `reveals the status bar once a scroll pauses`() {
        var actualReveals: Int = 0
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .revealStatusBarOnHold(enabled = true, onReveal = { actualReveals++ })
            )
        }
        composeRule.mainClock.advanceTimeByFrame()

        composeRule.onRoot().performTouchInput {
            down(center)
            moveBy(delta = Offset(x = 0f, y = SCROLL_PX))
        }
        composeRule.mainClock.advanceTimeBy(PAUSE_MILLIS)

        composeRule.runOnIdle { assertEquals(1, actualReveals) }
    }

    @Test
    fun `does not reveal the status bar on a still press`() {
        var actualReveals: Int = 0
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .revealStatusBarOnHold(enabled = true, onReveal = { actualReveals++ })
            )
        }
        composeRule.mainClock.advanceTimeByFrame()

        composeRule.onRoot().performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeBy(PAUSE_MILLIS)

        composeRule.runOnIdle { assertEquals(0, actualReveals) }
    }

    @Test
    fun `does not reveal the status bar while a scroll keeps moving`() {
        var actualReveals: Int = 0
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .revealStatusBarOnHold(enabled = true, onReveal = { actualReveals++ })
            )
        }
        composeRule.mainClock.advanceTimeByFrame()

        composeRule.onRoot().performTouchInput {
            down(center)
            moveBy(delta = Offset(x = 0f, y = SCROLL_PX))
        }
        composeRule.mainClock.advanceTimeBy(MOVING_STEP_MILLIS)
        composeRule.onRoot().performTouchInput { moveBy(delta = Offset(x = 0f, y = SCROLL_PX)) }
        composeRule.mainClock.advanceTimeBy(MOVING_STEP_MILLIS)
        composeRule.onRoot().performTouchInput { moveBy(delta = Offset(x = 0f, y = SCROLL_PX)) }
        composeRule.mainClock.advanceTimeBy(MOVING_STEP_MILLIS)

        composeRule.runOnIdle { assertEquals(0, actualReveals) }
    }

    @Test
    fun `does not reveal the status bar while the hold is disabled`() {
        var actualReveals: Int = 0
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .revealStatusBarOnHold(enabled = false, onReveal = { actualReveals++ })
            )
        }
        composeRule.mainClock.advanceTimeByFrame()

        composeRule.onRoot().performTouchInput {
            down(center)
            moveBy(delta = Offset(x = 0f, y = SCROLL_PX))
        }
        composeRule.mainClock.advanceTimeBy(PAUSE_MILLIS)

        composeRule.runOnIdle { assertEquals(0, actualReveals) }
    }

    @Test
    fun `does not reveal the status bar for a tap`() {
        var actualReveals: Int = 0
        composeRule.setContent {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .revealStatusBarOnHold(enabled = true, onReveal = { actualReveals++ })
            )
        }

        composeRule.onRoot().performTouchInput { click() }

        composeRule.runOnIdle { assertEquals(0, actualReveals) }
    }

    @Test
    fun `still reveals the status bar when the content recomposes during the pause`() {
        var actualReveals: Int = 0
        var inputLabel: String by mutableStateOf("alpha")
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .revealStatusBarOnHold(enabled = true, onReveal = { actualReveals++ })
            ) {
                Text(text = inputLabel)
            }
        }
        composeRule.mainClock.advanceTimeByFrame()

        composeRule.onRoot().performTouchInput {
            down(center)
            moveBy(delta = Offset(x = 0f, y = SCROLL_PX))
        }
        composeRule.runOnIdle { inputLabel = "beta" }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(PAUSE_MILLIS)

        composeRule.runOnIdle { assertEquals(1, actualReveals) }
    }
}
