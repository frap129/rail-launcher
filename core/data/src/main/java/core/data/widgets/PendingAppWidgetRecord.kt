package core.data.widgets

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import core.data.room.BooleanColumnDefault

/** A system App Widget id reserved by an add flow or a restored Widget rebind that has not finished yet. */
@Entity(tableName = PendingAppWidgetRecord.TABLE_NAME)
data class PendingAppWidgetRecord(
    @PrimaryKey @ColumnInfo(name = COLUMN_APP_WIDGET_ID) val appWidgetId: Int,
    /** True for an id allocated by a restored Widget rebind rather than by an App Widget add flow. */
    @ColumnInfo(name = COLUMN_IS_REBIND, defaultValue = BooleanColumnDefault.FALSE) val isRebind: Boolean = false
) {
    companion object {
        const val TABLE_NAME: String = "pending_app_widgets"
        const val COLUMN_APP_WIDGET_ID: String = "app_widget_id"
        const val COLUMN_IS_REBIND: String = "is_rebind"
    }
}
