package core.data.shortcuts

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A stored Shortcut key a Restore marked, whether it is a Standalone shortcut, a Shortcut item or a Floating button action.
 *
 * The mark is cleared once this device resolves the Shortcut, the user removes it, or its
 * Profile is gone, so a Shortcut the Restore could not resolve shows as a Shortcut placeholder
 * until then.
 */
@Entity(tableName = ShortcutPlaceholderMark.TABLE_NAME)
data class ShortcutPlaceholderMark(@PrimaryKey @ColumnInfo(name = COLUMN_KEY) val key: String) {
    companion object {
        const val TABLE_NAME: String = "shortcut_placeholder_marks"
        const val COLUMN_KEY: String = "key"
    }
}
