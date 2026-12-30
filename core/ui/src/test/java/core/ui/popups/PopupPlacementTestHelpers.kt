package core.ui.popups

import androidx.compose.ui.unit.IntRect
import core.data.prefs.RailSide

private const val DENSITY: Float = 1f
private val PORTRAIT_WINDOW: IntRect = IntRect(left = 0, top = 0, right = 1080, bottom = 1920)
private val PORTRAIT_SAFE_INSETS: PopupInsets = PopupInsets(top = 100, bottom = 100)

internal fun placePopupFrame(
    anchor: PopupPlacementAnchor? = TEST_INPUT_ANCHOR,
    window: IntRect = PORTRAIT_WINDOW,
    safeInsets: PopupInsets = PORTRAIT_SAFE_INSETS,
    contentHeightPx: Int = 200,
    density: Float = DENSITY,
    railSide: RailSide = RailSide.END,
    isRtl: Boolean = false
): PopupFrame = PopupPlacement.place(
    anchor = anchor,
    window = window,
    safeInsets = safeInsets,
    contentHeightPx = contentHeightPx,
    density = density,
    railSide = railSide,
    isRtl = isRtl
)
