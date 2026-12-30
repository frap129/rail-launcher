package core.data.prefs

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import core.data.apps.model.App
import core.data.folders.Folder
import core.data.launchables.model.Launchable
import core.data.room.BooleanColumnDefault
import core.data.shortcuts.ShortcutLaunchable

/** The stored Floating button settings: whether Home shows the button and its Tap action. */
@Entity(tableName = FloatingButtonSettings.TABLE_NAME)
data class FloatingButtonSettings(
    @PrimaryKey val id: Int = 0,
    @ColumnInfo(name = COLUMN_ENABLED, defaultValue = BooleanColumnDefault.FALSE) val enabled: Boolean = false,
    /** The stored Tap action, or null when none is stored; the database reads an unset value as [TapAction.SystemDefault]. */
    @ColumnInfo(name = COLUMN_TAP_ACTION) val tapAction: TapAction? = null
) {
    companion object {
        const val TABLE_NAME: String = "floating_button_settings"
        const val COLUMN_ENABLED: String = "enabled"
        const val COLUMN_TAP_ACTION: String = "tap_action"
    }
}

/**
 * Whether the Floating button can offer this Launchable in its Tap action picker or use it as a
 * resolved target: an App, a Folder, or a Shortcut represented by a [ShortcutLaunchable] — a
 * Standalone shortcut, an App's Shortcut or a Shortcut placeholder.
 */
fun Launchable.isFloatingButtonTapActionTarget(): Boolean = this is App || this is Folder || this is ShortcutLaunchable

/** Returns a copy with the Tap action cleared when it names a Launchable whose key is in [keys]. */
fun FloatingButtonSettings.withoutTapTargets(keys: Set<String>): FloatingButtonSettings =
    copy(tapAction = tapAction.withoutTapTargets(keys = keys))
