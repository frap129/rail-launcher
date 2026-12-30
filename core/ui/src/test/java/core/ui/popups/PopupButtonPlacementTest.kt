package core.ui.popups

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntRect
import core.data.prefs.RailSide
import org.junit.Assert.assertEquals
import org.junit.Test

private val BOTTOM_RIGHT_BUTTON: PopupButtonAnchor = TEST_INPUT_BUTTON_ANCHOR.copy(
    bounds = IntRect(left = 1008, top = 1748, right = 1064, bottom = 1804)
)
private val MID_SCREEN_BUTTON: PopupButtonAnchor = TEST_INPUT_BUTTON_ANCHOR.copy(
    bounds = IntRect(left = 16, top = 1000, right = 72, bottom = 1056)
)

class PopupButtonPlacementTest {
    @Test
    fun `places the card above the button with its bottom edge clear of it`() {
        val actualFrame: PopupFrame = placePopupFrame(anchor = TEST_INPUT_BUTTON_ANCHOR, contentHeightPx = 400)

        assertEquals(16, actualFrame.offsetX)
        assertEquals(1332, actualFrame.offsetY)
        assertEquals(400, actualFrame.width)
        assertEquals(1616, actualFrame.maxHeight)
    }

    @Test
    fun `places a card above a button with a layout-start Rail`() {
        val actualFrame: PopupFrame = placePopupFrame(
            anchor = BOTTOM_RIGHT_BUTTON,
            contentHeightPx = 400,
            railSide = RailSide.START
        )

        assertEquals(80, actualFrame.offsetX)
        assertEquals(1332, actualFrame.offsetY)
        assertEquals(400, actualFrame.width)
        assertEquals(1616, actualFrame.maxHeight)
    }

    @Test
    fun `keeps the card clear of a Rail at the layout end in right-to-left`() {
        val actualFrame: PopupFrame = placePopupFrame(
            anchor = BOTTOM_RIGHT_BUTTON,
            contentHeightPx = 400,
            isRtl = true
        )

        assertEquals(664, actualFrame.offsetX)
        assertEquals(1332, actualFrame.offsetY)
        assertEquals(400, actualFrame.width)
    }

    @Test
    fun `keeps the card clear of a layout-start Rail in right-to-left`() {
        val actualFrame: PopupFrame = placePopupFrame(
            anchor = TEST_INPUT_BUTTON_ANCHOR,
            contentHeightPx = 400,
            railSide = RailSide.START,
            isRtl = true
        )

        assertEquals(600, actualFrame.offsetX)
        assertEquals(1332, actualFrame.offsetY)
        assertEquals(400, actualFrame.width)
    }

    @Test
    fun `caps the card width above a button in landscape`() {
        val actualFrame: PopupFrame = placePopupFrame(
            anchor = PopupButtonAnchor(bounds = IntRect(left = 16, top = 968, right = 72, bottom = 1024)),
            window = IntRect(left = 0, top = 0, right = 2400, bottom = 1080),
            safeInsets = PopupInsets(top = 40, bottom = 40),
            contentHeightPx = 300
        )

        assertEquals(16, actualFrame.offsetX)
        assertEquals(652, actualFrame.offsetY)
        assertEquals(400, actualFrame.width)
        assertEquals(896, actualFrame.maxHeight)
    }

    @Test
    fun `keeps the card inside the safe area on a small height`() {
        val actualFrame: PopupFrame = placePopupFrame(
            anchor = PopupButtonAnchor(bounds = IntRect(left = 16, top = 224, right = 72, bottom = 280)),
            window = IntRect(left = 0, top = 0, right = 320, bottom = 360),
            safeInsets = PopupInsets(top = 80, bottom = 80),
            contentHeightPx = 400
        )

        assertEquals(16, actualFrame.offsetX)
        assertEquals(96, actualFrame.offsetY)
        assertEquals(224, actualFrame.width)
        assertEquals(112, actualFrame.maxHeight)
    }

    @Test
    fun `limits a tall card to the space above the button`() {
        val actualFrame: PopupFrame = placePopupFrame(anchor = TEST_INPUT_BUTTON_ANCHOR, contentHeightPx = 2000)

        assertEquals(116, actualFrame.offsetY)
        assertEquals(1616, actualFrame.maxHeight)
    }

    @Test
    fun `keeps the bottom edge above the button when the card height changes`() {
        val actualShortCard: PopupFrame = placePopupFrame(anchor = MID_SCREEN_BUTTON, contentHeightPx = 200)
        val actualTallCard: PopupFrame = placePopupFrame(anchor = MID_SCREEN_BUTTON, contentHeightPx = 500)

        assertEquals(784, actualShortCard.offsetY)
        assertEquals(484, actualTallCard.offsetY)
        assertEquals(984, actualShortCard.offsetY + 200)
        assertEquals(984, actualTallCard.offsetY + 500)
        assertEquals(868, actualTallCard.maxHeight)
    }

    @Test
    fun `places the card above a button at its highest reachable vertical offset`() {
        val actualFrame: PopupFrame = placePopupFrame(
            anchor = PopupButtonAnchor(bounds = IntRect(left = 16, top = 992, right = 72, bottom = 1048)),
            contentHeightPx = 400
        )

        assertEquals(16, actualFrame.offsetX)
        assertEquals(576, actualFrame.offsetY)
        assertEquals(400, actualFrame.width)
        assertEquals(860, actualFrame.maxHeight)
    }

    @Test
    fun `grows from the button's centre below the card`() {
        val inputFrame: PopupFrame = PopupFrame(offsetX = 16, offsetY = 1332, width = 400, maxHeight = 1616)

        val actualOrigin: Offset = PopupPlacement.resolveTransformOrigin(
            anchor = TEST_INPUT_BUTTON_ANCHOR,
            frame = inputFrame,
            width = 400,
            height = 300
        )

        assertEquals(0.07f, actualOrigin.x, 0.0001f)
        assertEquals(1.48f, actualOrigin.y, 0.0001f)
    }

    @Test
    fun `clamps a row's transform origin inside the card`() {
        val inputFrame: PopupFrame = PopupFrame(offsetX = 16, offsetY = 1332, width = 400, maxHeight = 1616)
        val inputAnchor: PopupRowAnchor = PopupRowAnchor(
            row = PopupRow.Home,
            rowTop = 1748,
            rowBottom = 1804,
            iconCenter = Offset(x = 1060f, y = 1776f)
        )

        val actualOrigin: Offset = PopupPlacement.resolveTransformOrigin(
            anchor = inputAnchor,
            frame = inputFrame,
            width = 400,
            height = 300
        )

        assertEquals(Offset(x = 1f, y = 1f), actualOrigin)
    }

    @Test
    fun `returns the card's centre as the transform origin without an anchor or size`() {
        val inputFrame: PopupFrame = PopupFrame(offsetX = 16, offsetY = 1332, width = 400, maxHeight = 1616)

        assertEquals(
            Offset(x = 0.5f, y = 0.5f),
            PopupPlacement.resolveTransformOrigin(anchor = null, frame = inputFrame, width = 400, height = 300)
        )
        assertEquals(
            Offset(x = 0.5f, y = 0.5f),
            PopupPlacement.resolveTransformOrigin(
                anchor = TEST_INPUT_BUTTON_ANCHOR,
                frame = inputFrame,
                width = 0,
                height = 300
            )
        )
    }
}
