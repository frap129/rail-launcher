package core.ui.gestures

import core.data.prefs.RailSide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewSwipeTest {
    @Test
    fun `keeps a preview drag below slop pending`() {
        val actualClaim: SwipeClaim = onPreviewDrag(dx = 20f, dy = 0f)

        assertEquals(SwipeClaim.Pending, actualClaim)
    }

    @Test
    fun `claims a horizontal-dominant preview drag to the layout end`() {
        val actualClaim: SwipeClaim = onPreviewDrag(dx = 30f, dy = 10f)

        assertEquals(SwipeClaim.Claimed, actualClaim)
    }

    @Test
    fun `claims a horizontal-dominant preview drag to the layout start`() {
        val actualClaim: SwipeClaim = onPreviewDrag(dx = -30f, dy = 10f)

        assertEquals(SwipeClaim.Claimed, actualClaim)
    }

    @Test
    fun `rejects a vertical-dominant preview drag so scrolling is unaffected`() {
        val actualClaim: SwipeClaim = onPreviewDrag(dx = 30f, dy = 40f)

        assertEquals(SwipeClaim.Rejected, actualClaim)
    }

    @Test
    fun `dismisses a preview dragged toward the layout start`() {
        val actualDismiss: Boolean = onPreviewRelease(dx = -THRESHOLD_PX, velocityX = 0f)

        assertTrue(actualDismiss)
    }

    @Test
    fun `dismisses a preview on a leftward fling`() {
        val actualDismiss: Boolean = onPreviewRelease(dx = -22f, velocityX = -VELOCITY_THRESHOLD_PX)

        assertTrue(actualDismiss)
    }

    @Test
    fun `does not dismiss a preview that did not move`() {
        val actualDismiss: Boolean = onPreviewRelease(dx = 0f, velocityX = VELOCITY_THRESHOLD_PX)

        assertFalse(actualDismiss)
    }

    @Test
    fun `follows a preview drag toward the layout end`() {
        val actualOffset: Float = onPreviewOffset(dxPx = 24f * DENSITY)

        assertEquals(24f * DENSITY, actualOffset, 0.001f)
    }

    @Test
    fun `follows a preview drag toward the layout start`() {
        val actualOffset: Float = onPreviewOffset(dxPx = -24f * DENSITY)

        assertEquals(-24f * DENSITY, actualOffset, 0.001f)
    }

    @Test
    fun `caps the preview offset in either direction`() {
        val actualEndOffset: Float = onPreviewOffset(dxPx = 100f * DENSITY)
        val actualStartOffset: Float = onPreviewOffset(dxPx = -100f * DENSITY)

        assertEquals(SwipeToOpen.MAX_OFFSET_DP * DENSITY, actualEndOffset, 0.001f)
        assertEquals(-SwipeToOpen.MAX_OFFSET_DP * DENSITY, actualStartOffset, 0.001f)
    }

    @Test
    fun `takes a layout-end drag on the preview from the row's Pop-up swipe`() {
        val inputDx: Float = THRESHOLD_PX
        val inputDy: Float = 10f
        val actualPreviewClaim: SwipeClaim = onPreviewDrag(dx = inputDx, dy = inputDy)
        val actualRowClaim: SwipeClaim = SwipeToOpen.onDrag(
            dx = inputDx,
            dy = inputDy,
            isRtl = false,
            railSide = RailSide.END,
            slopPx = SLOP_PX
        )
        val actualRowWouldOpen: Boolean =
            SwipeToOpen.onRelease(end = swipeEnd(dx = inputDx, velocityX = 0f), isRtl = false, railSide = RailSide.END)
        val actualPreviewDismisses: Boolean = onPreviewRelease(dx = inputDx, velocityX = 0f)

        assertEquals(SwipeClaim.Claimed, actualPreviewClaim)
        assertEquals(SwipeClaim.Claimed, actualRowClaim)
        assertTrue(actualRowWouldOpen)
        assertTrue(actualPreviewDismisses)
    }

    private fun onPreviewDrag(dx: Float, dy: Float): SwipeClaim = PreviewSwipe.onDrag(dx = dx, dy = dy, slopPx = SLOP_PX)

    private fun onPreviewRelease(dx: Float, velocityX: Float): Boolean =
        PreviewSwipe.onRelease(end = swipeEnd(dx = dx, velocityX = velocityX))

    private fun onPreviewOffset(dxPx: Float): Float = PreviewSwipe.offsetFor(dxPx = dxPx, density = DENSITY)
}
