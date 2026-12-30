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
private val LANDSCAPE_WINDOW: IntRect = IntRect(left = 0, top = 0, right = 2400, bottom = 1080)
private val LANDSCAPE_SAFE_INSETS: PopupInsets = PopupInsets(top = 40, bottom = 40)
private val TABLET_WINDOW: IntRect = IntRect(left = 0, top = 0, right = 800, bottom = 1280)
private val PORTRAIT_RAIL_LEFT_BOUNDS: IntRect = IntRect(left = 80, top = 1748, right = 136, bottom = 1804)
private val PORTRAIT_RAIL_RIGHT_BOUNDS: IntRect = IntRect(left = 944, top = 1748, right = 1000, bottom = 1804)
private val HIDDEN_RAIL_BUTTON_BOUNDS: IntRect = IntRect(left = 992, top = 1748, right = 1048, bottom = 1804)
private val LANDSCAPE_BOTTOM_LEFT_BOUNDS: IntRect = IntRect(left = 16, top = 968, right = 72, bottom = 1024)
private val LANDSCAPE_BOTTOM_RIGHT_BOUNDS: IntRect = IntRect(left = 2328, top = 968, right = 2384, bottom = 1024)
private val TABLET_BOTTOM_LEFT_BOUNDS: IntRect = IntRect(left = 16, top = 1108, right = 72, bottom = 1164)
private val TABLET_BOTTOM_RIGHT_BOUNDS: IntRect = IntRect(left = 728, top = 1108, right = 784, bottom = 1164)

private data class ExpectedButtonOffsetX(
    val inputBounds: IntRect,
    val inputWindow: IntRect,
    val inputRailSide: RailSide,
    val inputIsRtl: Boolean,
    val expectedOffsetX: Int
)

private data class ExpectedButtonTransformOrigin(
    val inputBounds: IntRect,
    val inputWindow: IntRect,
    val inputSafeInsets: PopupInsets,
    val inputRailSide: RailSide,
    val inputIsRtl: Boolean,
    val expectedX: Float,
    val expectedY: Float
)

private val BUTTON_OFFSET_X_CASES: List<ExpectedButtonOffsetX> = listOf(
    ExpectedButtonOffsetX(PORTRAIT_RAIL_LEFT_BOUNDS, PORTRAIT_WINDOW, RailSide.START, false, 80),
    ExpectedButtonOffsetX(PORTRAIT_RAIL_RIGHT_BOUNDS, PORTRAIT_WINDOW, RailSide.END, false, 600),
    ExpectedButtonOffsetX(PORTRAIT_RAIL_LEFT_BOUNDS, PORTRAIT_WINDOW, RailSide.END, true, 80),
    ExpectedButtonOffsetX(PORTRAIT_RAIL_RIGHT_BOUNDS, PORTRAIT_WINDOW, RailSide.START, true, 600),
    ExpectedButtonOffsetX(LANDSCAPE_BOTTOM_RIGHT_BOUNDS, LANDSCAPE_WINDOW, RailSide.START, false, 1984),
    ExpectedButtonOffsetX(LANDSCAPE_BOTTOM_RIGHT_BOUNDS, LANDSCAPE_WINDOW, RailSide.END, true, 1984),
    ExpectedButtonOffsetX(LANDSCAPE_BOTTOM_LEFT_BOUNDS, LANDSCAPE_WINDOW, RailSide.START, true, 16),
    ExpectedButtonOffsetX(TABLET_BOTTOM_RIGHT_BOUNDS, TABLET_WINDOW, RailSide.START, false, 384),
    ExpectedButtonOffsetX(TABLET_BOTTOM_RIGHT_BOUNDS, TABLET_WINDOW, RailSide.END, true, 384),
    ExpectedButtonOffsetX(TABLET_BOTTOM_LEFT_BOUNDS, TABLET_WINDOW, RailSide.END, false, 16),
    ExpectedButtonOffsetX(TABLET_BOTTOM_LEFT_BOUNDS, TABLET_WINDOW, RailSide.START, true, 16)
)

private val BUTTON_ORIGIN_CASES: List<ExpectedButtonTransformOrigin> = listOf(
    ExpectedButtonTransformOrigin(
        BOTTOM_RIGHT_BUTTON.bounds,
        PORTRAIT_WINDOW,
        PORTRAIT_SAFE_INSETS,
        RailSide.START,
        false,
        expectedX = 0.93f,
        expectedY = 1.11f
    ),
    ExpectedButtonTransformOrigin(
        TEST_INPUT_BUTTON_ANCHOR.bounds,
        PORTRAIT_WINDOW,
        PORTRAIT_SAFE_INSETS,
        RailSide.END,
        false,
        expectedX = 0.07f,
        expectedY = 1.11f
    ),
    ExpectedButtonTransformOrigin(
        BOTTOM_RIGHT_BUTTON.bounds,
        PORTRAIT_WINDOW,
        PORTRAIT_SAFE_INSETS,
        RailSide.END,
        true,
        expectedX = 0.93f,
        expectedY = 1.11f
    ),
    ExpectedButtonTransformOrigin(
        TEST_INPUT_BUTTON_ANCHOR.bounds,
        PORTRAIT_WINDOW,
        PORTRAIT_SAFE_INSETS,
        RailSide.START,
        true,
        expectedX = 0.07f,
        expectedY = 1.11f
    ),
    ExpectedButtonTransformOrigin(
        LANDSCAPE_BOTTOM_RIGHT_BOUNDS,
        LANDSCAPE_WINDOW,
        LANDSCAPE_SAFE_INSETS,
        RailSide.START,
        false,
        expectedX = 0.93f,
        expectedY = 1.11f
    )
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

        assertEquals(664, actualFrame.offsetX)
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

        assertEquals(16, actualFrame.offsetX)
        assertEquals(1332, actualFrame.offsetY)
        assertEquals(400, actualFrame.width)
    }

    @Test
    fun `aligns the card horizontally to the button in both corners, layouts and Rail sides`() {
        BUTTON_OFFSET_X_CASES.forEach { expectedCase ->
            val actualFrame: PopupFrame = placePopupFrame(
                anchor = PopupButtonAnchor(bounds = expectedCase.inputBounds),
                window = expectedCase.inputWindow,
                contentHeightPx = 200,
                railSide = expectedCase.inputRailSide,
                isRtl = expectedCase.inputIsRtl
            )

            assertEquals("Expected offsetX for $expectedCase", expectedCase.expectedOffsetX, actualFrame.offsetX)
            assertEquals("Expected capped width for $expectedCase", 400, actualFrame.width)
        }
    }

    @Test
    fun `keeps the card clear of side safe insets in both corners`() {
        val inputSafeInsets: PopupInsets = LANDSCAPE_SAFE_INSETS.copy(left = 50, right = 48)

        for ((inputBounds: IntRect, expectedOffsetX: Int) in listOf(
            LANDSCAPE_BOTTOM_LEFT_BOUNDS to 66,
            LANDSCAPE_BOTTOM_RIGHT_BOUNDS to 1936
        )) {
            for (inputIsRtl in listOf(false, true)) {
                val actualFrame: PopupFrame = placePopupFrame(
                    anchor = PopupButtonAnchor(bounds = inputBounds),
                    window = LANDSCAPE_WINDOW,
                    safeInsets = inputSafeInsets,
                    railSide = if ((inputBounds == LANDSCAPE_BOTTOM_LEFT_BOUNDS) == inputIsRtl) RailSide.START else RailSide.END,
                    isRtl = inputIsRtl
                )

                assertEquals("Expected offsetX for $inputBounds, RTL $inputIsRtl", expectedOffsetX, actualFrame.offsetX)
                assertEquals(400, actualFrame.width)
            }
        }
    }

    @Test
    fun `narrows the card between side safe insets on a small window`() {
        val actualFrame: PopupFrame = placePopupFrame(
            anchor = PopupButtonAnchor(bounds = IntRect(left = 66, top = 1000, right = 122, bottom = 1056)),
            window = IntRect(left = 0, top = 0, right = 400, bottom = 1200),
            safeInsets = PopupInsets(top = 0, bottom = 0, left = 50, right = 100)
        )

        assertEquals(66, actualFrame.offsetX)
        assertEquals(218, actualFrame.width)
    }

    @Test
    fun `places a row's card without the side safe insets`() {
        val inputSafeInsets: PopupInsets = PORTRAIT_SAFE_INSETS.copy(left = 50, right = 100)

        assertEquals(placePopupFrame(), placePopupFrame(safeInsets = inputSafeInsets))
    }

    @Test
    fun `keeps the card clear of the Rail's column when the Rail is hidden beside the button`() {
        val actualFrame: PopupFrame = placePopupFrame(
            anchor = PopupButtonAnchor(bounds = HIDDEN_RAIL_BUTTON_BOUNDS),
            contentHeightPx = 200,
            railSide = RailSide.END
        )

        assertEquals(600, actualFrame.offsetX)
    }

    @Test
    fun `caps the card width above a button in landscape`() {
        val actualFrame: PopupFrame = placePopupFrame(
            anchor = PopupButtonAnchor(bounds = LANDSCAPE_BOTTOM_LEFT_BOUNDS),
            window = LANDSCAPE_WINDOW,
            safeInsets = LANDSCAPE_SAFE_INSETS,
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
    fun `follows the button's bounds across a rotation`() {
        val inputPortraitButton: PopupButtonAnchor = PopupButtonAnchor(bounds = TABLET_BOTTOM_RIGHT_BOUNDS)
        val inputLandscapeButton: PopupButtonAnchor = PopupButtonAnchor(bounds = LANDSCAPE_BOTTOM_RIGHT_BOUNDS)

        val actualPortraitFrame: PopupFrame = placePopupFrame(
            anchor = inputPortraitButton,
            window = TABLET_WINDOW,
            contentHeightPx = 400,
            railSide = RailSide.START
        )
        val actualLandscapeFrame: PopupFrame = placePopupFrame(
            anchor = inputLandscapeButton,
            window = LANDSCAPE_WINDOW,
            safeInsets = LANDSCAPE_SAFE_INSETS,
            contentHeightPx = 400,
            railSide = RailSide.START
        )

        assertEquals(384, actualPortraitFrame.offsetX)
        assertEquals(692, actualPortraitFrame.offsetY)
        assertEquals(1984, actualLandscapeFrame.offsetX)
        assertEquals(552, actualLandscapeFrame.offsetY)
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
    fun `lands the transform origin at the button for every corner and layout`() {
        BUTTON_ORIGIN_CASES.forEach { expectedCase ->
            val inputAnchor: PopupButtonAnchor = PopupButtonAnchor(bounds = expectedCase.inputBounds)
            val actualFrame: PopupFrame = placePopupFrame(
                anchor = inputAnchor,
                window = expectedCase.inputWindow,
                safeInsets = expectedCase.inputSafeInsets,
                contentHeightPx = 400,
                railSide = expectedCase.inputRailSide,
                isRtl = expectedCase.inputIsRtl
            )

            val actualOrigin: Offset = PopupPlacement.resolveTransformOrigin(
                anchor = inputAnchor,
                frame = actualFrame,
                width = actualFrame.width,
                height = 400
            )

            assertEquals("Expected origin x for $expectedCase", expectedCase.expectedX, actualOrigin.x, 0.0001f)
            assertEquals("Expected origin y for $expectedCase", expectedCase.expectedY, actualOrigin.y, 0.0001f)
        }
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
