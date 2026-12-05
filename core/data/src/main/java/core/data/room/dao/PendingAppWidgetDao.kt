package core.data.room.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import core.data.widgets.PendingAppWidgetRecord

@Dao
abstract class PendingAppWidgetDao {
    @Query("SELECT " + PendingAppWidgetRecord.COLUMN_APP_WIDGET_ID + " FROM " + PendingAppWidgetRecord.TABLE_NAME)
    abstract suspend fun getIds(): List<Int>

    @Query(
        "SELECT " + PendingAppWidgetRecord.COLUMN_APP_WIDGET_ID + " FROM " + PendingAppWidgetRecord.TABLE_NAME +
            " WHERE " + PendingAppWidgetRecord.COLUMN_IS_REBIND + " = 1"
    )
    abstract suspend fun getRebindIds(): List<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertAll(records: List<PendingAppWidgetRecord>)

    @Query("DELETE FROM " + PendingAppWidgetRecord.TABLE_NAME + " WHERE " + PendingAppWidgetRecord.COLUMN_IS_REBIND + " = 0")
    abstract suspend fun deleteAddFlowIds()

    @Query("DELETE FROM " + PendingAppWidgetRecord.TABLE_NAME)
    abstract suspend fun deleteAll()

    @Query("DELETE FROM " + PendingAppWidgetRecord.TABLE_NAME + " WHERE " + PendingAppWidgetRecord.COLUMN_APP_WIDGET_ID + " = :appWidgetId")
    abstract suspend fun delete(appWidgetId: Int)

    @Transaction
    open suspend fun replace(ids: List<Int>) {
        deleteAddFlowIds()
        insertAll(ids.map(::PendingAppWidgetRecord))
    }
}
