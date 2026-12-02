package core.ui.gestures

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import core.data.testing.TEST_SDK
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val SWIPE_TARGET_TAG: String = "PreviewDismissSwipeTarget"
private val SWIPE_TARGET_SIZE: Dp = 360.dp
private val SWIPE_PAST_THRESHOLD: Dp = 96.dp
private val SWIPE_BELOW_THRESHOLD: Dp = 24.dp

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [TEST_SDK])
class PreviewDismissSwipeTest {
    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    @Test
    fun `dismisses a swipe past the threshold toward the layout end`() {
        var actualDismissCount: Int = 0
        setSwipeContent(onDismiss = { actualDismissCount++ })

        swipeBy(dx = SWIPE_PAST_THRESHOLD)

        assertEquals(1, actualDismissCount)
    }

    @Test
    fun `dismisses a swipe past the threshold toward the layout start`() {
        var actualDismissCount: Int = 0
        setSwipeContent(onDismiss = { actualDismissCount++ })

        swipeBy(dx = -SWIPE_PAST_THRESHOLD)

        assertEquals(1, actualDismissCount)
    }

    @Test
    fun `does not dismiss a swipe below the threshold`() {
        var actualDismissCount: Int = 0
        setSwipeContent(onDismiss = { actualDismissCount++ })

        swipeBy(dx = SWIPE_BELOW_THRESHOLD)

        assertEquals(0, actualDismissCount)
    }

    private fun setSwipeContent(onDismiss: () -> Unit) {
        composeRule.setContent {
            Box(
                modifier = Modifier
                    .testTag(SWIPE_TARGET_TAG)
                    .size(SWIPE_TARGET_SIZE)
                    .previewDismissSwipe(onDismiss = onDismiss, isBlocked = { false })
            )
        }
    }

    private fun swipeBy(dx: Dp) {
        composeRule.onNodeWithTag(SWIPE_TARGET_TAG).performTouchInput {
            val dxPx: Float = with(composeRule.density) { dx.toPx() }
            swipe(start = center, end = center + Offset(x = dxPx, y = 0f))
        }
        composeRule.waitForIdle()
    }
}
