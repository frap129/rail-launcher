package core.data.room.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import core.data.prefs.FloatingButtonSettings
import kotlinx.coroutines.flow.Flow

@Dao
abstract class FloatingButtonSettingsDao :
    ISingleRowDao<FloatingButtonSettings>,
    TransactionalDao {
    @Query("SELECT * FROM ${FloatingButtonSettings.TABLE_NAME} WHERE id = 0")
    abstract fun observeRow(): Flow<FloatingButtonSettings?>

    open fun observe(): Flow<FloatingButtonSettings> = observeRow().orDefault(defaultRow = FloatingButtonSettings())

    @Query("SELECT * FROM ${FloatingButtonSettings.TABLE_NAME} WHERE id = 0")
    abstract override suspend fun getRow(): FloatingButtonSettings?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract override suspend fun upsert(row: FloatingButtonSettings)

    @Transaction
    open suspend fun updateIfChanged(transform: (FloatingButtonSettings) -> FloatingButtonSettings) {
        updateRowIfChanged(defaultRow = FloatingButtonSettings(), transform = transform)
    }
}
