package core.data.room.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import core.data.popups.PopupItemRecord
import core.data.shortcuts.ShortcutPlaceholderMark
import core.data.shortcuts.StandaloneShortcutRecord
import kotlinx.coroutines.flow.Flow

/** The Shortcut placeholder marks a Restore left, across every stored place a Shortcut can live. */
@Dao
interface ShortcutPlaceholderMarkDao {
    @Query(
        "SELECT ${ShortcutPlaceholderMark.COLUMN_KEY} FROM ${ShortcutPlaceholderMark.TABLE_NAME} " +
            "ORDER BY ${ShortcutPlaceholderMark.COLUMN_KEY}"
    )
    fun observeKeys(): Flow<List<String>>

    @Query("SELECT EXISTS(SELECT 1 FROM ${ShortcutPlaceholderMark.TABLE_NAME})")
    suspend fun hasMarks(): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(records: List<ShortcutPlaceholderMark>)

    @Query(
        "DELETE FROM ${ShortcutPlaceholderMark.TABLE_NAME} " +
            "WHERE ${ShortcutPlaceholderMark.COLUMN_KEY} IN (:keys)"
    )
    suspend fun clearMarks(keys: List<String>)

    /**
     * Deletes the marks of [keys] that no stored Shortcut place still holds: neither a Standalone
     * shortcut nor a Pop-up item in any Pop-up.
     */
    @Query(
        "DELETE FROM ${ShortcutPlaceholderMark.TABLE_NAME} " +
            "WHERE ${ShortcutPlaceholderMark.COLUMN_KEY} IN (:keys) " +
            "AND ${ShortcutPlaceholderMark.COLUMN_KEY} NOT IN " +
            "(SELECT ${StandaloneShortcutRecord.COLUMN_KEY} FROM ${StandaloneShortcutRecord.TABLE_NAME}) " +
            "AND ${ShortcutPlaceholderMark.COLUMN_KEY} NOT IN " +
            "(SELECT ${PopupItemRecord.COLUMN_ITEM_KEY} FROM ${PopupItemRecord.TABLE_NAME})"
    )
    suspend fun clearMarksWithoutStoredShortcuts(keys: List<String>)
}
