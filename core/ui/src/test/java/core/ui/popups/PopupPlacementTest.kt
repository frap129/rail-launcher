package core.ui.popups

import androidx.compose.ui.unit.IntRect
import core.data.prefs.RailSide
import org.junit.Assert.assertEquals
import org.junit.Test

class PopupPlacementTest {
    @Test
    fun `anchors the card at the row top with the start and Rail insets`() {
        val actualFrame: PopupFrame = placePopupFrame()

        assertEquals(16, actualFrame.offsetX)
        assertEquals(400, actualFrame.offsetY)
        assertEquals(400, actualFrame.width)
        assertEquals(1688, actualFrame.maxHeight)
    }

    @Test
    fun `caps the width at 400dp on wide screens`() {
        val actualFrame: PopupFrame = placePopupFrame(window = IntRect(left = 0, top = 0, right = 1200, bottom = 1920))

        assertEquals(400, actualFrame.width)
    }

    @Test
    fun `uses the available width on narrow screens`() {
        val actualFrame: PopupFrame = placePopupFrame(window = IntRect(left = 0, top = 0, right = 300, bottom = 1920))

        assertEquals(204, actualFrame.width)
    }

    @Test
    fun `anchors from the RTL start edge and keeps the layout end Rail inset free`() {
        val actualFrame: PopupFrame = placePopupFrame(isRtl = true)

        assertEquals(664, actualFrame.offsetX)
        assertEquals(400, actualFrame.width)
    }

    @Test
    fun `shifts the card past a Rail on the layout start in LTR`() {
        val actualFrame: PopupFrame = placePopupFrame(railSide = RailSide.START)

        assertEquals(80, actualFrame.offsetX)
        assertEquals(400, actualFrame.width)
    }

    @Test
    fun `shifts the card past a Rail on the layout start in RTL`() {
        val actualFrame: PopupFrame = placePopupFrame(railSide = RailSide.START, isRtl = true)

        assertEquals(600, actualFrame.offsetX)
        assertEquals(400, actualFrame.width)
    }

    @Test
    fun `shifts the card up when it does not fit below the row`() {
        val actualFrame: PopupFrame = placePopupFrame(
            anchor = TEST_INPUT_ANCHOR.copy(rowTop = 1800, rowBottom = 1864),
            contentHeightPx = 400
        )

        assertEquals(1404, actualFrame.offsetY)
    }

    @Test
    fun `clamps the card at the window height and reports the max height`() {
        val actualFrame: PopupFrame = placePopupFrame(
            anchor = TEST_INPUT_ANCHOR.copy(rowTop = 1800, rowBottom = 1864),
            contentHeightPx = 2000
        )

        assertEquals(1688, actualFrame.maxHeight)
        assertEquals(116, actualFrame.offsetY)
    }

    @Test
    fun `centres the card vertically when it has no row anchor`() {
        val actualFrame: PopupFrame = placePopupFrame(anchor = null, contentHeightPx = 400)

        assertEquals(760, actualFrame.offsetY)
    }

    @Test
    fun `scales the insets by density`() {
        val actualFrame: PopupFrame = placePopupFrame(density = 2f)

        assertEquals(32, actualFrame.offsetX)
        assertEquals(800, actualFrame.width)
        assertEquals(1656, actualFrame.maxHeight)
    }

    @Test
    fun `scales a layout-start Rail inset by density`() {
        val actualFrame: PopupFrame = placePopupFrame(density = 2f, railSide = RailSide.START)

        assertEquals(160, actualFrame.offsetX)
        assertEquals(800, actualFrame.width)
    }
}
