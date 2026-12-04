package core.data.room.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import core.data.shortcuts.RestoredShortcutRecord
import kotlinx.coroutines.flow.Flow

/** The Shortcut keys a Restore marked, across every stored place a Shortcut can live. */
@Dao
interface RestoredShortcutDao {
    @Query(
        "SELECT ${RestoredShortcutRecord.COLUMN_KEY} FROM ${RestoredShortcutRecord.TABLE_NAME} " +
            "ORDER BY ${RestoredShortcutRecord.COLUMN_KEY}"
    )
    fun observeKeys(): Flow<List<String>>

    @Query("SELECT EXISTS(SELECT 1 FROM ${RestoredShortcutRecord.TABLE_NAME})")
    suspend fun hasMarks(): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(records: List<RestoredShortcutRecord>)

    @Query(
        "DELETE FROM ${RestoredShortcutRecord.TABLE_NAME} " +
            "WHERE ${RestoredShortcutRecord.COLUMN_KEY} IN (:keys)"
    )
    suspend fun clearRestoredMarks(keys: List<String>)
}
