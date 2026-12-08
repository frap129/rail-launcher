package core.data.shortcuts

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** A Shortcut another app asked Rail to add, and when it was added. */
@Entity(tableName = StandaloneShortcutRecord.TABLE_NAME)
data class StandaloneShortcutRecord(
    @PrimaryKey @ColumnInfo(name = COLUMN_KEY) val key: String,
    @ColumnInfo(name = COLUMN_ADDED_AT) val addedAt: Long
) {
    companion object {
        const val TABLE_NAME: String = "standalone_shortcuts"
        const val COLUMN_KEY: String = "key"
        const val COLUMN_ADDED_AT: String = "added_at"
    }
}
