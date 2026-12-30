package core.ui.popups

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntRect
import core.data.prefs.RailSide
import core.ui.layout.homeRailTouchInset
import kotlin.math.roundToInt

private const val NON_RAIL_INSET_DP: Float = 16f
private const val MAX_WIDTH_DP: Float = 400f
private const val VERTICAL_INSET_DP: Float = 16f
private val CENTER_ORIGIN: Offset = Offset(x = 0.5f, y = 0.5f)

/**
 * The list a row sits in. With its Owner it names one row, so the two rows a recently installed App
 * has stay distinct, and the name is stable while a row leaves and re-enters a lazy list.
 */
enum class PopupRow { Home, Group, RecentlyInstalled, Search }

/** The window's safe insets, in pixels, with [left] and [right] as physical sides. */
data class PopupInsets(val top: Int, val bottom: Int, val left: Int = 0, val right: Int = 0)

/** Where the Pop-up card is placed, in root pixels. */
data class PopupFrame(val offsetX: Int, val offsetY: Int, val width: Int, val maxHeight: Int)

private data class PlacementGeometry(
    val rowOffsetX: Int,
    val minOffsetX: Int,
    val maxOffsetX: Int,
    val width: Int,
    val verticalInset: Int,
    val topBound: Int,
    val bottomBound: Int,
    val maxHeight: Int
)

/**
 * Places the Pop-up card beside its row or above the Floating button without covering the Rail.
 * Only a button's card clears the left and right safe insets, as Home insets the button by them.
 */
object PopupPlacement {
    fun place(
        /** The row to anchor to, the Floating button to anchor above, or null to centre the card vertically. */
        anchor: PopupPlacementAnchor?,
        window: IntRect,
        safeInsets: PopupInsets,
        contentHeightPx: Int,
        density: Float,
        railSide: RailSide,
        isRtl: Boolean
    ): PopupFrame {
        val geometry: PlacementGeometry = resolvePlacementGeometry(
            window = window,
            safeInsets = if (anchor is PopupButtonAnchor) safeInsets else safeInsets.copy(left = 0, right = 0),
            density = density,
            railSide = railSide,
            isRtl = isRtl
        )
        return when (anchor) {
            is PopupButtonAnchor -> placeAboveButton(button = anchor, geometry = geometry, contentHeightPx = contentHeightPx)

            is PopupRowAnchor, null -> placeAtRow(
                anchor = anchor,
                window = window,
                geometry = geometry,
                contentHeightPx = contentHeightPx
            )
        }
    }

    /**
     * The fractional transform origin of [anchor] inside a card of [width] and [height] placed at
     * [frame]. A button anchor keeps the button's centre, which sits outside the card; a row anchor
     * is clamped inside it. Returns the card's centre when there is no anchor or no card size.
     */
    fun resolveTransformOrigin(anchor: PopupPlacementAnchor?, frame: PopupFrame, width: Int, height: Int): Offset {
        if (anchor == null || width == 0 || height == 0) {
            return CENTER_ORIGIN
        }
        val origin: Offset = Offset(
            x = (anchor.anchorPoint.x - frame.offsetX) / width,
            y = (anchor.anchorPoint.y - frame.offsetY) / height
        )
        return when (anchor) {
            is PopupButtonAnchor -> origin
            is PopupRowAnchor -> Offset(x = origin.x.coerceIn(0f, 1f), y = origin.y.coerceIn(0f, 1f))
        }
    }

    private fun resolvePlacementGeometry(
        window: IntRect,
        safeInsets: PopupInsets,
        density: Float,
        railSide: RailSide,
        isRtl: Boolean
    ): PlacementGeometry {
        val startInsetDp: Float = if (railSide.isStart) homeRailTouchInset.value else NON_RAIL_INSET_DP
        val endInsetDp: Float = if (railSide.isStart) NON_RAIL_INSET_DP else homeRailTouchInset.value
        val startInsetPx: Int = (startInsetDp * density).roundToInt()
        val endInsetPx: Int = (endInsetDp * density).roundToInt()
        val marginPx: Int = (NON_RAIL_INSET_DP * density).roundToInt()
        val leftInsetPx: Int = maxOf(if (isRtl) endInsetPx else startInsetPx, safeInsets.left + marginPx)
        val rightInsetPx: Int = maxOf(if (isRtl) startInsetPx else endInsetPx, safeInsets.right + marginPx)
        val width: Int = (window.width - leftInsetPx - rightInsetPx)
            .coerceAtLeast(0)
            .coerceAtMost((MAX_WIDTH_DP * density).roundToInt())
        val minOffsetX: Int = window.left + leftInsetPx
        val maxOffsetX: Int = window.right - rightInsetPx - width
        val rowOffsetX: Int = if (isRtl) maxOffsetX else minOffsetX
        val verticalInsetPx: Int = (VERTICAL_INSET_DP * density).roundToInt()
        val maxHeight: Int = (window.height - safeInsets.top - safeInsets.bottom - verticalInsetPx * 2).coerceAtLeast(0)
        return PlacementGeometry(
            rowOffsetX = rowOffsetX,
            minOffsetX = minOffsetX,
            maxOffsetX = maxOffsetX,
            width = width,
            verticalInset = verticalInsetPx,
            topBound = window.top + safeInsets.top + verticalInsetPx,
            bottomBound = window.bottom - safeInsets.bottom - verticalInsetPx,
            maxHeight = maxHeight
        )
    }

    private fun placeAtRow(anchor: PopupRowAnchor?, window: IntRect, geometry: PlacementGeometry, contentHeightPx: Int): PopupFrame {
        val cardHeight: Int = contentHeightPx.coerceAtMost(geometry.maxHeight)
        val anchorTop: Int = if (anchor == null) window.top + (window.height - cardHeight) / 2 else anchor.rowTop
        val offsetY: Int = anchorTop.clampBetween(
            lowerBound = geometry.topBound,
            upperBound = geometry.bottomBound - cardHeight
        )
        return geometry.toFrame(offsetX = geometry.rowOffsetX, offsetY = offsetY)
    }

    private fun placeAboveButton(button: PopupButtonAnchor, geometry: PlacementGeometry, contentHeightPx: Int): PopupFrame {
        val cardBottom: Int = (button.bounds.top - geometry.verticalInset).clampBetween(
            lowerBound = geometry.topBound,
            upperBound = geometry.bottomBound
        )
        val maxHeight: Int = cardBottom - geometry.topBound
        val cardHeight: Int = contentHeightPx.coerceAtMost(maxHeight)
        val offsetX: Int = (button.anchorPoint.x - geometry.width / 2f).roundToInt()
            .clampBetween(lowerBound = geometry.minOffsetX, upperBound = geometry.maxOffsetX)
        return geometry.toFrame(offsetX = offsetX, offsetY = cardBottom - cardHeight, maxHeight = maxHeight)
    }
}

private fun Int.clampBetween(lowerBound: Int, upperBound: Int): Int = coerceAtMost(upperBound).coerceAtLeast(lowerBound)

private fun PlacementGeometry.toFrame(offsetX: Int, offsetY: Int, maxHeight: Int = this.maxHeight): PopupFrame = PopupFrame(
    offsetX = offsetX,
    offsetY = offsetY,
    width = width,
    maxHeight = maxHeight
)
