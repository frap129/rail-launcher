package core.data.shortcuts

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A stored Shortcut key a Restore marked, whether it is a Standalone shortcut or a Pop-up item.
 *
 * The mark is cleared once this device resolves the Shortcut, so a Shortcut the Restore could
 * not resolve shows as a Shortcut placeholder until it resolves.
 */
@Entity(tableName = RestoredShortcutRecord.TABLE_NAME)
data class RestoredShortcutRecord(@PrimaryKey @ColumnInfo(name = COLUMN_KEY) val key: String) {
    companion object {
        const val TABLE_NAME: String = "restored_shortcuts"
        const val COLUMN_KEY: String = "key"
    }
}
