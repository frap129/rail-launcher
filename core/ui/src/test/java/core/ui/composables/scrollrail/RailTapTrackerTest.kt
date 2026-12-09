package core.ui.composables.scrollrail

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RailTapTrackerTest {
    @Test
    fun `pairs a second touch that starts within the double-tap window`() {
        val inputTracker: RailTapTracker = railTapTracker()
        val inputFirstTapReleasedMillis: Long = 100L
        inputTracker.tap(downMillis = 0L, upMillis = inputFirstTapReleasedMillis)
        val inputSecondTouchMillis: Long = inputFirstTapReleasedMillis + TEST_DOUBLE_TAP_WINDOW_MILLIS
        val actualIsCandidate: Boolean = inputTracker.press(nowMillis = inputSecondTouchMillis)
        val actualIsDoubleTap: Boolean = inputTracker.release(nowMillis = inputSecondTouchMillis)
        assertTrue(actualIsCandidate)
        assertTrue(actualIsDoubleTap)
    }

    @Test
    fun `does not pair a second touch that starts after the double-tap window`() {
        val inputTracker: RailTapTracker = railTapTracker()
        val inputFirstTapReleasedMillis: Long = 100L
        inputTracker.tap(downMillis = 0L, upMillis = inputFirstTapReleasedMillis)
        val inputSecondTouchMillis: Long = inputFirstTapReleasedMillis + TEST_DOUBLE_TAP_WINDOW_MILLIS + 1L
        val actualIsCandidate: Boolean = inputTracker.press(nowMillis = inputSecondTouchMillis)
        val actualIsDoubleTap: Boolean = inputTracker.release(nowMillis = inputSecondTouchMillis)
        assertFalse(actualIsCandidate)
        assertFalse(actualIsDoubleTap)
    }

    @Test
    fun `does not pair taps on different marks`() {
        val inputTracker: RailTapTracker = railTapTracker()
        inputTracker.tap(markIndex = 0, downMillis = 0L, upMillis = 100L)
        val actualIsCandidate: Boolean = inputTracker.press(markIndex = 1, nowMillis = 200L)
        val actualIsDoubleTap: Boolean = inputTracker.release(markIndex = 1, nowMillis = 250L)
        assertFalse(actualIsCandidate)
        assertFalse(actualIsDoubleTap)
    }

    @Test
    fun `does not pair taps while Double-tap to sleep is not armed`() {
        val inputTracker: RailTapTracker = railTapTracker(isArmed = { false })
        inputTracker.tap(downMillis = 0L, upMillis = 100L)
        val actualIsCandidate: Boolean = inputTracker.press(nowMillis = 200L)
        val actualIsDoubleTap: Boolean = inputTracker.release(nowMillis = 250L)
        assertFalse(actualIsCandidate)
        assertFalse(actualIsDoubleTap)
    }

    @Test
    fun `does not pair a tap with the tap before it once it disarms`() {
        var inputIsArmed: Boolean = true
        val inputTracker: RailTapTracker = railTapTracker(isArmed = { inputIsArmed })
        inputTracker.tap(downMillis = 0L, upMillis = 100L)
        inputIsArmed = false
        val actualIsCandidate: Boolean = inputTracker.press(nowMillis = 200L)
        assertFalse(actualIsCandidate)
    }

    @Test
    fun `a held double tap does not lock once it disarms`() {
        var inputIsArmed: Boolean = true
        val inputTracker: RailTapTracker = railTapTracker(isArmed = { inputIsArmed })
        inputTracker.tap(downMillis = 0L, upMillis = 100L)
        inputTracker.press(nowMillis = 200L)
        inputIsArmed = false
        val actualIsDoubleTap: Boolean = inputTracker.release(nowMillis = 250L)
        assertFalse(actualIsDoubleTap)
    }

    @Test
    fun `a touch that moves within the touch slop still completes a double tap`() {
        val inputTracker: RailTapTracker = railTapTracker()
        inputTracker.tap(downMillis = 0L, upMillis = 100L)
        inputTracker.press(nowMillis = 200L)
        val actualMoveCancels: Boolean = inputTracker.move(position = Offset(x = TEST_TOUCH_SLOP, y = 0f))
        val actualIsDoubleTap: Boolean = inputTracker.release(nowMillis = 250L)
        assertFalse(actualMoveCancels)
        assertTrue(actualIsDoubleTap)
    }

    @Test
    fun `a touch that moves past the touch slop never completes a double tap`() {
        val inputTracker: RailTapTracker = railTapTracker()
        inputTracker.tap(downMillis = 0L, upMillis = 100L)
        inputTracker.press(nowMillis = 200L)
        val actualMoveCancels: Boolean = inputTracker.move(position = Offset(x = TEST_TOUCH_SLOP + 1f, y = 0f))
        val actualIsDoubleTap: Boolean = inputTracker.release(nowMillis = 250L)
        assertTrue(actualMoveCancels)
        assertFalse(actualIsDoubleTap)
    }

    @Test
    fun `a move past the touch slop cancels a held double tap once`() {
        val inputTracker: RailTapTracker = railTapTracker()
        inputTracker.tap(downMillis = 0L, upMillis = 100L)
        inputTracker.press(nowMillis = 200L)
        val actualFirstMoveCancels: Boolean = inputTracker.move(position = Offset(x = TEST_TOUCH_SLOP + 1f, y = 0f))
        val actualSecondMoveCancels: Boolean = inputTracker.move(position = Offset(x = TEST_TOUCH_SLOP * 2f, y = 0f))
        assertTrue(actualFirstMoveCancels)
        assertFalse(actualSecondMoveCancels)
    }

    @Test
    fun `does not pair a tap with the tap after a scrub`() {
        val inputTracker: RailTapTracker = railTapTracker()
        inputTracker.tap(downMillis = 0L, upMillis = 100L)
        inputTracker.press(nowMillis = 150L)
        inputTracker.move(position = Offset(x = 0f, y = TEST_TOUCH_SLOP + 1f))
        inputTracker.release(markIndex = 1, nowMillis = 200L)
        val actualIsCandidate: Boolean = inputTracker.press(markIndex = 1, nowMillis = 250L)
        assertFalse(actualIsCandidate)
    }

    @Test
    fun `pairs a tap with the tap before it when the earlier pair was too far apart`() {
        val inputTracker: RailTapTracker = railTapTracker()
        inputTracker.tap(downMillis = 0L, upMillis = 100L)
        inputTracker.tap(downMillis = 500L, upMillis = 600L)
        val actualIsCandidate: Boolean = inputTracker.press(nowMillis = 700L)
        assertTrue(actualIsCandidate)
    }

    @Test
    fun `starts over after a double tap`() {
        val inputTracker: RailTapTracker = railTapTracker()
        inputTracker.tap(downMillis = 0L, upMillis = 100L)
        inputTracker.tap(downMillis = 200L, upMillis = 250L)
        val actualIsCandidate: Boolean = inputTracker.press(nowMillis = 300L)
        assertFalse(actualIsCandidate)
    }

    @Test
    fun `a move onto another mark within the touch slop cancels a held double tap`() {
        val inputTracker: RailTapTracker = railTapTracker()
        inputTracker.tap(downMillis = 0L, upMillis = 100L)
        inputTracker.press(nowMillis = 200L)
        val actualMoveCancels: Boolean = inputTracker.move(markIndex = 1, position = Offset(x = 0f, y = TEST_TOUCH_SLOP))
        val actualIsDoubleTap: Boolean = inputTracker.release(markIndex = 1, nowMillis = 250L)
        assertTrue(actualMoveCancels)
        assertFalse(actualIsDoubleTap)
    }

    @Test
    fun `a second touch that releases on another mark does not complete a double tap`() {
        val inputTracker: RailTapTracker = railTapTracker()
        inputTracker.tap(downMillis = 0L, upMillis = 100L)
        inputTracker.press(nowMillis = 200L)
        val actualIsDoubleTap: Boolean = inputTracker.release(markIndex = 1, nowMillis = 250L)
        assertFalse(actualIsDoubleTap)
    }

    @Test
    fun `a second touch held for the long-press timeout does not complete a double tap`() {
        val inputTracker: RailTapTracker = railTapTracker()
        inputTracker.tap(downMillis = 0L, upMillis = 100L)
        inputTracker.press(nowMillis = 200L)
        val actualIsDoubleTap: Boolean = inputTracker.release(nowMillis = 200L + TEST_LONG_PRESS_TIMEOUT_MILLIS)
        assertFalse(actualIsDoubleTap)
    }

    @Test
    fun `a touch held for the long-press timeout is not a tap to pair with`() {
        val inputTracker: RailTapTracker = railTapTracker()
        inputTracker.tap(downMillis = 0L, upMillis = TEST_LONG_PRESS_TIMEOUT_MILLIS)
        val actualIsCandidate: Boolean = inputTracker.press(nowMillis = TEST_LONG_PRESS_TIMEOUT_MILLIS + 100L)
        assertFalse(actualIsCandidate)
    }

    @Test
    fun `a second touch released just before the long-press timeout completes a double tap`() {
        val inputTracker: RailTapTracker = railTapTracker()
        inputTracker.tap(downMillis = 0L, upMillis = 100L)
        inputTracker.press(nowMillis = 200L)
        val actualIsDoubleTap: Boolean = inputTracker.release(nowMillis = 200L + TEST_LONG_PRESS_TIMEOUT_MILLIS - 1L)
        assertTrue(actualIsDoubleTap)
    }

    /** Moves to [position] over [markIndex] and returns whether it cancelled a held double tap. */
    private fun RailTapTracker.move(markIndex: Int = 0, position: Offset): Boolean =
        moveCancelsDoubleTap(markIndex = markIndex, position = position)

    /** Presses on [markIndex] at [nowMillis] and returns whether it can complete a double tap. */
    private fun RailTapTracker.press(markIndex: Int = 0, nowMillis: Long): Boolean =
        pressCanCompleteDoubleTap(markIndex = markIndex, position = Offset.Zero, nowMillis = nowMillis)

    /** Releases on [markIndex] at [nowMillis] and returns whether it completed a double tap. */
    private fun RailTapTracker.release(markIndex: Int = 0, nowMillis: Long): Boolean =
        releaseCompletesDoubleTap(markIndex = markIndex, nowMillis = nowMillis)

    /** Taps [markIndex] from [downMillis] to [upMillis] and returns whether it completed a double tap. */
    private fun RailTapTracker.tap(markIndex: Int = 0, downMillis: Long, upMillis: Long): Boolean {
        press(markIndex = markIndex, nowMillis = downMillis)
        return release(markIndex = markIndex, nowMillis = upMillis)
    }

    private fun railTapTracker(
        doubleTapWindowMillis: Long = TEST_DOUBLE_TAP_WINDOW_MILLIS,
        longPressTimeoutMillis: Long = TEST_LONG_PRESS_TIMEOUT_MILLIS,
        touchSlop: Float = TEST_TOUCH_SLOP,
        isArmed: () -> Boolean = { true }
    ): RailTapTracker = RailTapTracker(
        doubleTapWindowMillis = doubleTapWindowMillis,
        longPressTimeoutMillis = longPressTimeoutMillis,
        touchSlop = touchSlop,
        isArmed = isArmed
    )

    private companion object {
        const val TEST_DOUBLE_TAP_WINDOW_MILLIS: Long = 300L
        const val TEST_LONG_PRESS_TIMEOUT_MILLIS: Long = 400L
        const val TEST_TOUCH_SLOP: Float = 8f
    }
}
