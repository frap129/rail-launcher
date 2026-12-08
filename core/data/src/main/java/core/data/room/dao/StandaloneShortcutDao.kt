package core.data.room.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import core.data.shortcuts.StandaloneShortcutRecord
import kotlinx.coroutines.flow.Flow

@Dao
interface StandaloneShortcutDao : TransactionalDao {
    @Query(
        "SELECT * FROM ${StandaloneShortcutRecord.TABLE_NAME} " +
            "ORDER BY ${StandaloneShortcutRecord.COLUMN_ADDED_AT}, ${StandaloneShortcutRecord.COLUMN_KEY}"
    )
    fun observeAll(): Flow<List<StandaloneShortcutRecord>>

    @Query(
        "SELECT * FROM ${StandaloneShortcutRecord.TABLE_NAME} " +
            "ORDER BY ${StandaloneShortcutRecord.COLUMN_ADDED_AT}, ${StandaloneShortcutRecord.COLUMN_KEY}"
    )
    suspend fun getAll(): List<StandaloneShortcutRecord>

    @Query("SELECT EXISTS(SELECT 1 FROM ${StandaloneShortcutRecord.TABLE_NAME} WHERE ${StandaloneShortcutRecord.COLUMN_KEY} = :key)")
    suspend fun exists(key: String): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(record: StandaloneShortcutRecord)

    @Query("DELETE FROM ${StandaloneShortcutRecord.TABLE_NAME} WHERE ${StandaloneShortcutRecord.COLUMN_KEY} IN (:keys)")
    suspend fun delete(keys: List<String>)
}
