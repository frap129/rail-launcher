package core.ui.layout

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import core.data.prefs.FloatingButtonCorner
import core.data.prefs.RailSide
import core.data.prefs.ScrubEdges
import kotlin.math.roundToInt

/** The 48dp touch target size, used as an exact size or as a minimum height. */
val minTouchTargetSize: Dp = 48.dp

/** The shared horizontal, top and bottom inset for Home content. */
val homeEdgePadding: Dp = 32.dp

/** The inset that keeps Home content clear of the Rail's touch column (64dp Rail plus the 16dp offset). */
val homeRailTouchInset: Dp = 80.dp

/** The Floating button's circular size. */
val floatingButtonSize: Dp = 56.dp

/** The gap between the Floating button and Home's safe edges. */
val floatingButtonInset: Dp = 16.dp

/** The bottom padding Home's lists use while the Floating button shows at its default position, so their last content scrolls clear of it. */
private val floatingButtonContentBottomPadding: Dp = floatingButtonSize + floatingButtonInset + homeEdgePadding

/** The physical bottom corner the Floating button sits in: [chosenCorner], or the one opposite the Rail while none is chosen. */
fun floatingButtonCorner(chosenCorner: FloatingButtonCorner?, railSide: RailSide, isRtl: Boolean): FloatingButtonCorner =
    chosenCorner ?: if (railSide.isOnLeft(isRtl = isRtl)) {
        FloatingButtonCorner.BOTTOM_RIGHT
    } else {
        FloatingButtonCorner.BOTTOM_LEFT
    }

/** The bottom [corner] alignment, which stays on the same physical side in right-to-left layouts. */
fun floatingButtonAlignment(corner: FloatingButtonCorner): Alignment =
    if (corner.isOnLeft) AbsoluteAlignment.BottomLeft else AbsoluteAlignment.BottomRight

/**
 * The inset between the Floating button and the screen edge on [corner]'s side: the Rail's touch
 * column while the Rail shows there, the Rail's hidden scrub strip while it is hidden, a Rail
 * scrub strip on the button's side, or the plain Floating button inset elsewhere.
 */
fun floatingButtonEdgeInset(
    corner: FloatingButtonCorner,
    railSide: RailSide,
    showRail: Boolean,
    scrubEdges: ScrubEdges,
    isRtl: Boolean
): Dp {
    val buttonSide: RailSide = RailSide.forLeft(isOnLeft = corner.isOnLeft, isRtl = isRtl)
    val isOnRailSide: Boolean = buttonSide == railSide
    return when {
        isOnRailSide && showRail -> homeRailTouchInset
        isOnRailSide || scrubEdges.includes(buttonSide) -> homeEdgePadding
        else -> floatingButtonInset
    }
}

/**
 * The largest vertical offset in dp whose bottom padding stays within half of [contentHeightDp],
 * or 0 when even the default position exceeds half of the area.
 */
fun floatingButtonMaxOffsetDp(contentHeightDp: Int): Int =
    (contentHeightDp / 2 - floatingButtonContentBottomPadding.value.roundToInt()).coerceAtLeast(0)

/** [offsetDp] clamped between 0 and [floatingButtonMaxOffsetDp] for [contentHeightDp]. */
fun clampFloatingButtonOffsetDp(offsetDp: Int, contentHeightDp: Int): Int =
    offsetDp.coerceIn(0, floatingButtonMaxOffsetDp(contentHeightDp = contentHeightDp))

/**
 * The bottom padding Home's lists use: [homeEdgePadding] while the Floating button is off or its
 * settings are not loaded, else the default padding plus [verticalOffsetDp], capped to leave
 * [minTouchTargetSize] of [contentHeightDp] visible. Home keeps the button's padding while it is
 * on, including while its action resolves or another surface covers Home.
 */
fun homeBottomPadding(isFloatingButtonOn: Boolean, verticalOffsetDp: Int, contentHeightDp: Int): Dp {
    if (!isFloatingButtonOn) {
        return homeEdgePadding
    }
    val requestedPadding: Dp = floatingButtonContentBottomPadding + verticalOffsetDp.dp
    val maximumPadding: Dp = (contentHeightDp.dp - minTouchTargetSize).coerceAtLeast(0.dp)
    return requestedPadding.coerceAtMost(maximumPadding)
}

/**
 * The Home content height in dp for Floating button bounds: [reportedHeight] when measured in
 * [orientation], that content height scaled to [displayHeightDp] when measured in another
 * orientation, or [displayHeightDp] when Home has not reported one.
 */
fun floatingButtonContentHeightDp(reportedHeight: FloatingButtonContentHeight?, displayHeightDp: Int, orientation: Int): Int {
    val reportedContentHeightDp: Int? = reportedHeight?.let { report ->
        if (report.orientation == orientation) {
            report.contentHeightDp
        } else {
            (report.contentHeightDp.toDouble() * displayHeightDp / report.homeHeightDp).roundToInt()
        }
    }
    return reportedContentHeightDp ?: displayHeightDp
}

/** The start inset that keeps Home content clear of the Rail's touch column on [railSide]. */
fun homeRailStartInset(railSide: RailSide): Dp = if (railSide.isStart) homeRailTouchInset else homeEdgePadding

/** The end inset that keeps Home content clear of the Rail's touch column on [railSide]. */
fun homeRailEndInset(railSide: RailSide): Dp = if (railSide.isStart) homeEdgePadding else homeRailTouchInset

/** The start inset inside [homeEdgePadding] that keeps inset Widgets clear of the Rail's touch column. */
fun homeContentStartInset(railSide: RailSide): Dp = homeRailStartInset(railSide = railSide) - homeEdgePadding

/** The end inset inside [homeEdgePadding] that keeps inset Widgets clear of the Rail's touch column. */
fun homeContentEndInset(railSide: RailSide): Dp = homeRailEndInset(railSide = railSide) - homeEdgePadding

/** The padding that keeps full-width Home content clear of the Rail's touch column on [railSide]. */
fun homeRailContentPaddingValues(railSide: RailSide, bottom: Dp = 0.dp): PaddingValues = PaddingValues(
    start = homeRailStartInset(railSide = railSide),
    end = homeEdgePadding,
    bottom = bottom
)

/** The App List's start inset: the Rail's touch column while [showRail], the plain edge otherwise. */
fun appListStartInset(railSide: RailSide, showRail: Boolean): Dp =
    if (showRail) homeRailStartInset(railSide = railSide) else homeEdgePadding

/** The padding that keeps Home content clear of the Rail's touch column on [railSide]. */
fun homeContentPaddingValues(railSide: RailSide): PaddingValues = PaddingValues(
    start = homeContentStartInset(railSide = railSide),
    end = homeContentEndInset(railSide = railSide)
)

/** The padding that keeps Favorites content clear of a Start Rail, leaving an End Rail at [homeEdgePadding]. */
fun favoritesContentPaddingValues(railSide: RailSide): PaddingValues = PaddingValues(start = homeContentStartInset(railSide = railSide))

/** Pads Favorites content clear of a Start Rail, leaving an End Rail at [homeEdgePadding]. */
fun Modifier.favoritesContentPadding(railSide: RailSide): Modifier = padding(favoritesContentPaddingValues(railSide = railSide))

/** The content width an inset Widget occupies on a screen [screenWidth] wide. */
fun insetWidgetContentWidth(screenWidth: Dp, railSide: RailSide): Dp =
    screenWidth - homeRailStartInset(railSide = railSide) - homeRailEndInset(railSide = railSide)

/**
 * The safe drawing padding for Home, leaving out the status bar while [hideStatusBar] so a
 * transient status bar or an open Pop-up never moves Home.
 */
@Composable
fun Modifier.homeSafeDrawingPadding(hideStatusBar: Boolean): Modifier = windowInsetsPadding(
    if (hideStatusBar) WindowInsets.safeDrawing.exclude(WindowInsets.statusBars) else WindowInsets.safeDrawing
)
