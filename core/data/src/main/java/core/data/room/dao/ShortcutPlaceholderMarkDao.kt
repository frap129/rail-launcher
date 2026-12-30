package core.data.room.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import core.data.popups.PopupItemRecord
import core.data.prefs.FloatingButtonSettings
import core.data.prefs.TAP_ACTION_LAUNCHABLE_PREFIX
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
     * shortcut, a Pop-up item nor a Floating button Tap or Swipe-up action.
     */
    @Query(
        "DELETE FROM ${ShortcutPlaceholderMark.TABLE_NAME} " +
            "WHERE ${ShortcutPlaceholderMark.COLUMN_KEY} IN (:keys) " +
            "AND ${ShortcutPlaceholderMark.COLUMN_KEY} NOT IN " +
            "(SELECT ${StandaloneShortcutRecord.COLUMN_KEY} FROM ${StandaloneShortcutRecord.TABLE_NAME}) " +
            "AND ${ShortcutPlaceholderMark.COLUMN_KEY} NOT IN " +
            "(SELECT ${PopupItemRecord.COLUMN_ITEM_KEY} FROM ${PopupItemRecord.TABLE_NAME}) " +
            "AND NOT EXISTS (SELECT 1 FROM ${FloatingButtonSettings.TABLE_NAME} " +
            "WHERE (${FloatingButtonSettings.COLUMN_TAP_ACTION} = '$TAP_ACTION_LAUNCHABLE_PREFIX' || " +
            "${ShortcutPlaceholderMark.COLUMN_KEY} OR ${FloatingButtonSettings.COLUMN_SWIPE_UP_ACTION} = " +
            "'$TAP_ACTION_LAUNCHABLE_PREFIX' || ${ShortcutPlaceholderMark.COLUMN_KEY}))"
    )
    suspend fun clearMarksWithoutStoredShortcuts(keys: List<String>)
}
