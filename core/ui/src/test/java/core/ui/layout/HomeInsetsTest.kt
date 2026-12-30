package core.ui.layout

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import core.data.prefs.RailSide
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
    fun `grows Home's bottom padding while the Floating button shows`() {
        assertEquals(32.dp, homeBottomPadding(floatingButtonShown = false))
        assertEquals(104.dp, homeBottomPadding(floatingButtonShown = true))
    }

    @Test
    fun `puts the Floating button in the bottom corner opposite the Rail`() {
        assertEquals(Alignment.BottomEnd, floatingButtonAlignment(railSide = RailSide.START))
        assertEquals(Alignment.BottomStart, floatingButtonAlignment(railSide = RailSide.END))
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
