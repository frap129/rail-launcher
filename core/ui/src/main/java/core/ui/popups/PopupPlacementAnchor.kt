package core.ui.popups

import androidx.compose.ui.geometry.Offset

/** Where an open Pop-up is anchored, in root pixels: a Pop-up row or the Floating button. */
sealed interface PopupPlacementAnchor {
    /** The point the card is anchored at and grows from. */
    val anchorPoint: Offset
}
