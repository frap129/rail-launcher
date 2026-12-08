package core.data.popups

import androidx.room.ColumnInfo
import androidx.room.Entity

/** A shortcut the user hid from one App's Pop-up. */
@Entity(
    tableName = PopupHiddenShortcut.TABLE_NAME,
    primaryKeys = [PopupHiddenShortcut.COLUMN_OWNER_KEY, PopupHiddenShortcut.COLUMN_SHORTCUT_ID]
)
data class PopupHiddenShortcut(
    @ColumnInfo(name = COLUMN_OWNER_KEY) val ownerKey: String,
    @ColumnInfo(name = COLUMN_SHORTCUT_ID) val shortcutId: String
) {
    companion object {
        const val TABLE_NAME: String = "popup_hidden_shortcuts"
        const val COLUMN_OWNER_KEY: String = "owner_key"
        const val COLUMN_SHORTCUT_ID: String = "shortcut_id"
    }
}
