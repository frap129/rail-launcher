package core.data.prefs

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import core.data.apps.model.App
import core.data.folders.Folder
import core.data.launchables.model.Launchable
import core.data.room.BooleanColumnDefault
import core.data.shortcuts.ShortcutLaunchable

/** The stored Floating button settings: whether Home shows the button, its Tap and Swipe-up actions and its corner and vertical offset. */
@Entity(tableName = FloatingButtonSettings.TABLE_NAME)
data class FloatingButtonSettings(
    @PrimaryKey val id: Int = 0,
    @ColumnInfo(name = COLUMN_ENABLED, defaultValue = BooleanColumnDefault.FALSE) val enabled: Boolean = false,
    /** The stored Tap action, or null when none is stored; the database reads an unset value as [TapAction.SystemDefault]. */
    @ColumnInfo(name = COLUMN_TAP_ACTION) val tapAction: TapAction? = null,
    /** The stored Swipe-up action, or null when none is stored; the database reads an unset value as [TapAction.SystemDefault]. */
    @ColumnInfo(name = COLUMN_SWIPE_UP_ACTION) val swipeUpAction: TapAction? = null,
    /** The chosen physical corner, or null while the button follows the side opposite the Rail. */
    @ColumnInfo(name = COLUMN_CORNER) val corner: FloatingButtonCorner? = null,
    /** The stored vertical offset above the default bottom corner position, in dp; Home clamps it to the current bounds when laying out. */
    @ColumnInfo(name = COLUMN_VERTICAL_OFFSET_DP, defaultValue = "0") val verticalOffsetDp: Int = 0
) {
    companion object {
        const val TABLE_NAME: String = "floating_button_settings"
        const val COLUMN_ENABLED: String = "enabled"
        const val COLUMN_TAP_ACTION: String = "tap_action"
        const val COLUMN_SWIPE_UP_ACTION: String = "swipe_up_action"
        const val COLUMN_CORNER: String = "corner"
        const val COLUMN_VERTICAL_OFFSET_DP: String = "vertical_offset_dp"
    }
}

/** The stored action [slot] names, or null when none is stored. */
fun FloatingButtonSettings.actionFor(slot: FloatingButtonActionSlot): TapAction? = slot.select(tap = tapAction, swipeUp = swipeUpAction)

/** Returns a copy with [slot]'s action replaced by [action]. */
fun FloatingButtonSettings.withAction(slot: FloatingButtonActionSlot, action: TapAction?): FloatingButtonSettings = when (slot) {
    FloatingButtonActionSlot.Tap -> copy(tapAction = action)
    FloatingButtonActionSlot.SwipeUp -> copy(swipeUpAction = action)
}

/**
 * Whether the Floating button can offer this Launchable in either action picker or use it as a
 * resolved target: an App, a Folder, or a Shortcut represented by a [ShortcutLaunchable] — a
 * Standalone shortcut, an App's Shortcut or a Shortcut placeholder.
 */
fun Launchable.isFloatingButtonActionTarget(): Boolean = this is App || this is Folder || this is ShortcutLaunchable

/** Returns a copy with each action cleared when it names a Launchable whose key is in [keys]. */
fun FloatingButtonSettings.withoutActionTargets(keys: Set<String>): FloatingButtonSettings = copy(
    tapAction = tapAction.withoutTapTargets(keys = keys),
    swipeUpAction = swipeUpAction.withoutTapTargets(keys = keys)
)

/** Both stored Floating button actions. */
internal fun FloatingButtonSettings.storedActions(): List<TapAction?> = listOf(tapAction, swipeUpAction)

/** The Shortcut keys stored as either action of this Floating button. */
internal fun FloatingButtonSettings.storedShortcutKeys(): Set<String> = storedActions().mapNotNullTo(mutableSetOf()) { action ->
    action.shortcutKey?.format()
}
