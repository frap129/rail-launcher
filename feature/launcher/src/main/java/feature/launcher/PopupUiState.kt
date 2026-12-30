package feature.launcher

import core.data.launchables.model.Launchable
import core.data.popups.PopupContent
import core.ui.popups.PopupPlacementAnchor
import core.ui.popups.PopupWidgetState

/** Whether a Pop-up is showing and, when it is, its owner and content. */
sealed interface PopupUiState {
    data object Closed : PopupUiState

    data class Open(
        val owner: Launchable,
        /** The row or Floating button the card is anchored to; null while a reopened card waits for its anchor to be reported. */
        val anchor: PopupPlacementAnchor?,
        val content: PopupContent,
        val widget: PopupWidgetState? = null,
        /** The clock reading notification ages are measured against. */
        val nowMillis: Long
    ) : PopupUiState
}
