package core.ui.layout

import android.content.res.Configuration
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import core.data.prefs.FloatingButtonCorner
import core.data.prefs.RailSide
import core.data.prefs.ScrubEdges
import org.junit.Assert.assertEquals
import org.junit.Test

private val WIDGET_SCREEN_WIDTH: Dp = 1080.dp
private val EXPECTED_WIDGET_CONTENT_WIDTH: Dp = 968.dp

private data class ExpectedHomeInsets(
    val railSide: RailSide,
    val startInset: Dp,
    val endInset: Dp,
    val contentStartInset: Dp,
    val contentEndInset: Dp,
    val favoritesPadding: HorizontalPadding
)

private data class ExpectedFloatingButtonEdgeInset(
    val corner: FloatingButtonCorner,
    val railSide: RailSide,
    val showRail: Boolean,
    val scrubEdges: ScrubEdges,
    val isRtl: Boolean,
    val expectedInset: Dp
)

class HomeInsetsTest {
    @Test
    fun `reserves the Rail touch column at the layout end`() {
        assertInsets(
            ExpectedHomeInsets(
                railSide = RailSide.END,
                startInset = 32.dp,
                endInset = 80.dp,
                contentStartInset = 0.dp,
                contentEndInset = 48.dp,
                favoritesPadding = HorizontalPadding(start = 0.dp, end = 0.dp)
            )
        )
    }

    @Test
    fun `reserves the Rail touch column at the layout start`() {
        assertInsets(
            ExpectedHomeInsets(
                railSide = RailSide.START,
                startInset = 80.dp,
                endInset = 32.dp,
                contentStartInset = 48.dp,
                contentEndInset = 0.dp,
                favoritesPadding = HorizontalPadding(start = 48.dp, end = 0.dp)
            )
        )
    }

    @Test
    fun `pads full-width Home content by the Rail insets and the given bottom`() {
        val actualPadding: PaddingValues = homeRailContentPaddingValues(railSide = RailSide.START, bottom = 16.dp)

        assertHorizontalPadding(
            actualPadding = actualPadding,
            expected = HorizontalPadding(start = 80.dp, end = 32.dp)
        )
        assertEquals(16.dp, actualPadding.calculateBottomPadding())
    }

    @Test
    fun `adds the Floating button's vertical offset to Home's bottom padding while it shows`() {
        assertEquals(32.dp, homeBottomPadding(floatingButtonShown = false, verticalOffsetDp = 40, contentHeightDp = 800))
        assertEquals(104.dp, homeBottomPadding(floatingButtonShown = true, verticalOffsetDp = 0, contentHeightDp = 800))
        assertEquals(144.dp, homeBottomPadding(floatingButtonShown = true, verticalOffsetDp = 40, contentHeightDp = 800))
    }

    @Test
    fun `leaves a touch target of Home content visible when the Floating button's padding is too tall`() {
        assertEquals(42.dp, homeBottomPadding(floatingButtonShown = true, verticalOffsetDp = 0, contentHeightDp = 90))
        assertEquals(72.dp, homeBottomPadding(floatingButtonShown = true, verticalOffsetDp = 0, contentHeightDp = 120))
        assertEquals(42.dp, homeBottomPadding(floatingButtonShown = true, verticalOffsetDp = 40, contentHeightDp = 90))
    }

    @Test
    fun `puts the Floating button in the physical bottom corner opposite the Rail until a corner is chosen`() {
        assertEquals(
            FloatingButtonCorner.BOTTOM_LEFT,
            floatingButtonCorner(chosenCorner = null, railSide = RailSide.END, isRtl = false)
        )
        assertEquals(
            FloatingButtonCorner.BOTTOM_RIGHT,
            floatingButtonCorner(chosenCorner = null, railSide = RailSide.START, isRtl = false)
        )
        assertEquals(
            FloatingButtonCorner.BOTTOM_RIGHT,
            floatingButtonCorner(chosenCorner = null, railSide = RailSide.END, isRtl = true)
        )
        assertEquals(
            FloatingButtonCorner.BOTTOM_LEFT,
            floatingButtonCorner(chosenCorner = null, railSide = RailSide.START, isRtl = true)
        )
        assertEquals(
            FloatingButtonCorner.BOTTOM_LEFT,
            floatingButtonCorner(chosenCorner = FloatingButtonCorner.BOTTOM_LEFT, railSide = RailSide.END, isRtl = false)
        )
        assertEquals(
            FloatingButtonCorner.BOTTOM_RIGHT,
            floatingButtonCorner(chosenCorner = FloatingButtonCorner.BOTTOM_RIGHT, railSide = RailSide.START, isRtl = false)
        )
        assertEquals(
            FloatingButtonCorner.BOTTOM_LEFT,
            floatingButtonCorner(chosenCorner = FloatingButtonCorner.BOTTOM_LEFT, railSide = RailSide.END, isRtl = true)
        )
        assertEquals(
            FloatingButtonCorner.BOTTOM_RIGHT,
            floatingButtonCorner(chosenCorner = FloatingButtonCorner.BOTTOM_RIGHT, railSide = RailSide.START, isRtl = true)
        )
    }

    @Test
    fun `aligns the Floating button to a physical bottom corner`() {
        assertEquals(AbsoluteAlignment.BottomLeft, floatingButtonAlignment(corner = FloatingButtonCorner.BOTTOM_LEFT))
        assertEquals(AbsoluteAlignment.BottomRight, floatingButtonAlignment(corner = FloatingButtonCorner.BOTTOM_RIGHT))
    }

    @Test
    fun `keeps the Floating button clear of the Rail's touch column on the Rail's side`() {
        assertFloatingButtonEdgeInsets(
            cases = listOf(
                ExpectedFloatingButtonEdgeInset(FloatingButtonCorner.BOTTOM_LEFT, RailSide.START, true, ScrubEdges.BOTH, false, 80.dp),
                ExpectedFloatingButtonEdgeInset(FloatingButtonCorner.BOTTOM_RIGHT, RailSide.END, true, ScrubEdges.BOTH, false, 80.dp),
                ExpectedFloatingButtonEdgeInset(FloatingButtonCorner.BOTTOM_LEFT, RailSide.START, false, ScrubEdges.BOTH, false, 32.dp)
            )
        )
    }

    @Test
    fun `keeps the Floating button clear of a Rail scrub strip on its side`() {
        assertFloatingButtonEdgeInsets(
            cases = listOf(
                ExpectedFloatingButtonEdgeInset(FloatingButtonCorner.BOTTOM_LEFT, RailSide.END, true, ScrubEdges.BOTH, false, 32.dp),
                ExpectedFloatingButtonEdgeInset(FloatingButtonCorner.BOTTOM_RIGHT, RailSide.START, true, ScrubEdges.BOTH, false, 32.dp),
                ExpectedFloatingButtonEdgeInset(FloatingButtonCorner.BOTTOM_LEFT, RailSide.END, true, ScrubEdges.START, false, 32.dp),
                ExpectedFloatingButtonEdgeInset(FloatingButtonCorner.BOTTOM_LEFT, RailSide.END, false, ScrubEdges.BOTH, false, 32.dp),
                ExpectedFloatingButtonEdgeInset(FloatingButtonCorner.BOTTOM_LEFT, RailSide.START, true, ScrubEdges.BOTH, true, 32.dp),
                ExpectedFloatingButtonEdgeInset(FloatingButtonCorner.BOTTOM_RIGHT, RailSide.END, true, ScrubEdges.BOTH, true, 32.dp)
            )
        )
    }

    @Test
    fun `keeps the Floating button's plain inset when no scrub strip is on its side`() {
        assertFloatingButtonEdgeInsets(
            cases = listOf(
                ExpectedFloatingButtonEdgeInset(FloatingButtonCorner.BOTTOM_LEFT, RailSide.END, true, ScrubEdges.END, false, 16.dp),
                ExpectedFloatingButtonEdgeInset(FloatingButtonCorner.BOTTOM_RIGHT, RailSide.START, true, ScrubEdges.START, false, 16.dp),
                ExpectedFloatingButtonEdgeInset(FloatingButtonCorner.BOTTOM_RIGHT, RailSide.START, false, ScrubEdges.START, false, 16.dp),
                ExpectedFloatingButtonEdgeInset(FloatingButtonCorner.BOTTOM_RIGHT, RailSide.END, true, ScrubEdges.END, true, 16.dp),
                ExpectedFloatingButtonEdgeInset(FloatingButtonCorner.BOTTOM_LEFT, RailSide.START, true, ScrubEdges.START, true, 16.dp),
                ExpectedFloatingButtonEdgeInset(FloatingButtonCorner.BOTTOM_LEFT, RailSide.END, false, ScrubEdges.END, false, 16.dp)
            )
        )
    }

    @Test
    fun `keeps the Floating button's edge inset on its physical side in right-to-left layouts`() {
        assertFloatingButtonEdgeInsets(
            cases = listOf(
                ExpectedFloatingButtonEdgeInset(FloatingButtonCorner.BOTTOM_RIGHT, RailSide.START, true, ScrubEdges.BOTH, true, 80.dp),
                ExpectedFloatingButtonEdgeInset(FloatingButtonCorner.BOTTOM_LEFT, RailSide.END, true, ScrubEdges.BOTH, true, 80.dp),
                ExpectedFloatingButtonEdgeInset(FloatingButtonCorner.BOTTOM_RIGHT, RailSide.START, false, ScrubEdges.BOTH, true, 32.dp)
            )
        )
    }

    @Test
    fun `bounds the Floating button's vertical offset to keep it on screen and leave half of Home for content`() {
        assertEquals(296, floatingButtonMaxOffsetDp(contentHeightDp = 800))
        assertEquals(76, floatingButtonMaxOffsetDp(contentHeightDp = 360))
        assertEquals(0, floatingButtonMaxOffsetDp(contentHeightDp = 208))
        assertEquals(0, floatingButtonMaxOffsetDp(contentHeightDp = 200))
    }

    @Test
    fun `uses the reported Floating button content height in its orientation, scales it for another and falls back to the display height`() {
        val inputCappedReport: FloatingButtonContentHeight = FloatingButtonContentHeight(
            contentHeightDp = 267,
            homeHeightDp = 800,
            orientation = Configuration.ORIENTATION_PORTRAIT
        )
        val inputUncappedReport: FloatingButtonContentHeight = FloatingButtonContentHeight(
            contentHeightDp = 800,
            homeHeightDp = 800,
            orientation = Configuration.ORIENTATION_PORTRAIT
        )

        assertEquals(
            267,
            floatingButtonContentHeightDp(
                reportedHeight = inputCappedReport,
                displayHeightDp = 800,
                orientation = Configuration.ORIENTATION_PORTRAIT
            )
        )
        assertEquals(
            120,
            floatingButtonContentHeightDp(
                reportedHeight = inputCappedReport,
                displayHeightDp = 360,
                orientation = Configuration.ORIENTATION_LANDSCAPE
            )
        )
        assertEquals(
            360,
            floatingButtonContentHeightDp(
                reportedHeight = inputUncappedReport,
                displayHeightDp = 360,
                orientation = Configuration.ORIENTATION_LANDSCAPE
            )
        )
        assertEquals(
            360,
            floatingButtonContentHeightDp(
                reportedHeight = null,
                displayHeightDp = 360,
                orientation = Configuration.ORIENTATION_LANDSCAPE
            )
        )
    }

    @Test
    fun `clamps a Floating button vertical offset to the content height bounds`() {
        assertEquals(0, clampFloatingButtonOffsetDp(offsetDp = -16, contentHeightDp = 800))
        assertEquals(40, clampFloatingButtonOffsetDp(offsetDp = 40, contentHeightDp = 800))
        assertEquals(296, clampFloatingButtonOffsetDp(offsetDp = 500, contentHeightDp = 800))
        assertEquals(76, clampFloatingButtonOffsetDp(offsetDp = 296, contentHeightDp = 360))
        assertEquals(0, clampFloatingButtonOffsetDp(offsetDp = 40, contentHeightDp = 200))
    }

    private fun assertFloatingButtonEdgeInsets(cases: List<ExpectedFloatingButtonEdgeInset>) {
        cases.forEach { expected ->
            val actualInset: Dp = floatingButtonEdgeInset(
                corner = expected.corner,
                railSide = expected.railSide,
                showRail = expected.showRail,
                scrubEdges = expected.scrubEdges,
                isRtl = expected.isRtl
            )
            assertEquals(
                "Expected ${expected.expectedInset} for $expected",
                expected.expectedInset,
                actualInset
            )
        }
    }

    private fun assertInsets(expected: ExpectedHomeInsets) {
        assertEquals(expected.startInset, homeRailStartInset(railSide = expected.railSide))
        assertEquals(expected.endInset, homeRailEndInset(railSide = expected.railSide))
        assertEquals(expected.contentStartInset, homeContentStartInset(railSide = expected.railSide))
        assertEquals(expected.contentEndInset, homeContentEndInset(railSide = expected.railSide))
        assertHorizontalPadding(
            actualPadding = favoritesContentPaddingValues(railSide = expected.railSide),
            expected = expected.favoritesPadding
        )
        assertEquals(
            EXPECTED_WIDGET_CONTENT_WIDTH,
            insetWidgetContentWidth(screenWidth = WIDGET_SCREEN_WIDTH, railSide = expected.railSide)
        )
    }
}
