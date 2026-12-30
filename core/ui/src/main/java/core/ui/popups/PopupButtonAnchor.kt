package core.ui.popups

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntRect

/** The Floating button's measured bounds and centre, in root pixels. */
data class PopupButtonAnchor(val bounds: IntRect) : PopupPlacementAnchor {
    override val anchorPoint: Offset
        get() = Offset(
            x = (bounds.left + bounds.right) / 2f,
            y = (bounds.top + bounds.bottom) / 2f
        )
}
