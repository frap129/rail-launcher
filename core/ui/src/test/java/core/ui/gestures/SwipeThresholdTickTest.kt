package core.ui.gestures

import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import org.junit.Assert.assertEquals
import org.junit.Test

class SwipeThresholdTickTest {
    private val actualHaptics: MutableList<HapticFeedbackType> = mutableListOf()
    private val mockHapticFeedback: HapticFeedback = object : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            actualHaptics += hapticFeedbackType
        }
    }

    @Test
    fun `does not tick below the threshold`() {
        val thresholdTick: SwipeThresholdTick = SwipeThresholdTick(hapticFeedback = mockHapticFeedback, thresholdPx = THRESHOLD_PX)

        thresholdTick.onDistance(distancePx = THRESHOLD_PX - 1f)

        assertEquals(emptyList<HapticFeedbackType>(), actualHaptics)
    }

    @Test
    fun `does not tick away from the gesture's direction`() {
        val thresholdTick: SwipeThresholdTick = SwipeThresholdTick(hapticFeedback = mockHapticFeedback, thresholdPx = THRESHOLD_PX)

        thresholdTick.onDistance(distancePx = -2f * THRESHOLD_PX)

        assertEquals(emptyList<HapticFeedbackType>(), actualHaptics)
    }

    @Test
    fun `ticks once when the drag crosses the threshold`() {
        val thresholdTick: SwipeThresholdTick = SwipeThresholdTick(hapticFeedback = mockHapticFeedback, thresholdPx = THRESHOLD_PX)

        thresholdTick.onDistance(distancePx = THRESHOLD_PX)
        thresholdTick.onDistance(distancePx = THRESHOLD_PX + 1f)

        assertEquals(listOf(HapticFeedbackType.SegmentTick), actualHaptics)
    }

    @Test
    fun `ticks again after the drag returns below the threshold`() {
        val thresholdTick: SwipeThresholdTick = SwipeThresholdTick(hapticFeedback = mockHapticFeedback, thresholdPx = THRESHOLD_PX)

        thresholdTick.onDistance(distancePx = THRESHOLD_PX)
        thresholdTick.onDistance(distancePx = THRESHOLD_PX / 2f)
        thresholdTick.onDistance(distancePx = THRESHOLD_PX)

        assertEquals(listOf(HapticFeedbackType.SegmentTick, HapticFeedbackType.SegmentTick), actualHaptics)
    }
}
