package feature.settings

import core.data.prefs.FloatingButtonActionSlot
import core.ui.popups.ShortcutPickerState

/** Whether the Floating button's Shortcut picker is showing and, when it is, the action slot it serves. */
sealed interface FloatingButtonShortcutPickerState {
    data object Closed : FloatingButtonShortcutPickerState

    data class Picking(val slot: FloatingButtonActionSlot, val picker: ShortcutPickerState.Picking) : FloatingButtonShortcutPickerState
}
