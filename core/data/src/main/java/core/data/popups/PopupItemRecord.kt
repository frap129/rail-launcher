package core.data.popups

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index

/** A Launchable the user added to one App's Pop-up, at [position] in the user's order. */
@Entity(
    tableName = "popup_items",
    primaryKeys = [PopupItemRecord.COLUMN_OWNER_KEY, PopupItemRecord.COLUMN_ITEM_KEY],
    indices = [Index(value = [PopupItemRecord.COLUMN_OWNER_KEY])]
)
data class PopupItemRecord(
    @ColumnInfo(name = COLUMN_OWNER_KEY) val ownerKey: String,
    @ColumnInfo(name = COLUMN_ITEM_KEY) val itemKey: String,
    val position: Int
) {
    companion object {
        const val TABLE_NAME: String = "popup_items"
        const val COLUMN_OWNER_KEY: String = "owner_key"
        const val COLUMN_ITEM_KEY: String = "item_key"
    }
}
