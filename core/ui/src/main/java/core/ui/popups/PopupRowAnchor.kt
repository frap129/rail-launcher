package core.ui.popups

import androidx.compose.ui.geometry.Offset

/** The [row]'s position and icon centre, in root pixels. */
data class PopupRowAnchor(val row: PopupRow, val rowTop: Int, val rowBottom: Int, val iconCenter: Offset) : PopupPlacementAnchor {
    override val anchorPoint: Offset get() = iconCenter
}
