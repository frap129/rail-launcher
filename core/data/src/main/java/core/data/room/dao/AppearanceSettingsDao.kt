package core.data.room.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import core.data.appearance.AppearanceSettings
import kotlinx.coroutines.flow.Flow

@Dao
abstract class AppearanceSettingsDao : ISingleRowDao<AppearanceSettings> {
    @Query("SELECT * FROM appearance_settings WHERE id = 0")
    abstract fun observeRow(): Flow<AppearanceSettings?>

    open fun observe(): Flow<AppearanceSettings> = observeRow().orDefault(defaultRow = AppearanceSettings())

    @Query("SELECT * FROM appearance_settings WHERE id = 0")
    abstract override suspend fun getRow(): AppearanceSettings?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract override suspend fun upsert(row: AppearanceSettings)

    @Transaction
    open suspend fun update(transform: (AppearanceSettings) -> AppearanceSettings) {
        updateRow(defaultRow = AppearanceSettings(), transform = transform)
    }
}
