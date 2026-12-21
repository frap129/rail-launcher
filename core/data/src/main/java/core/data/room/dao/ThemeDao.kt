package core.data.room.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import core.data.appearance.AppearanceSettings
import core.data.prefs.HeaderSettings
import core.data.prefs.Settings
import core.data.room.AppDatabase
import core.data.themes.ThemeRecord
import core.data.themes.ThemeSnapshot
import core.data.themes.themeSnapshotFrom
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal const val CLEAR_WALLPAPER_ID_CHUNK_SIZE: Int = 500

/** The statement that clears the wallpaper references of the Theme ids listed in parentheses after it. */
internal const val CLEAR_WALLPAPER_SQL_PREFIX: String =
    "UPDATE ${ThemeRecord.TABLE_NAME} SET ${ThemeRecord.COLUMN_WALLPAPER} = NULL WHERE id IN "

@Dao
abstract class ThemeDao(private val database: AppDatabase) : TransactionalDao {
    @Query("SELECT * FROM ${ThemeRecord.TABLE_NAME} ORDER BY id ASC")
    abstract suspend fun getAll(): List<ThemeRecord>

    @Query("SELECT * FROM ${ThemeRecord.TABLE_NAME} WHERE id = :id")
    abstract suspend fun getById(id: Long): ThemeRecord?

    @Insert
    abstract suspend fun insert(record: ThemeRecord): Long

    @Query("UPDATE ${ThemeRecord.TABLE_NAME} SET name = :name WHERE id = :id")
    abstract suspend fun rename(id: Long, name: String)

    @Query("UPDATE ${ThemeRecord.TABLE_NAME} SET snapshot = :snapshot, ${ThemeRecord.COLUMN_WALLPAPER} = :wallpaperFileName WHERE id = :id")
    abstract suspend fun update(id: Long, snapshot: String, wallpaperFileName: String?)

    @Query("$CLEAR_WALLPAPER_SQL_PREFIX(:ids)")
    abstract suspend fun clearWallpaperChunk(ids: List<Long>)

    /** Clears the wallpaper references of [ids], splitting them so no SQLite bind limit is exceeded. */
    @Transaction
    open suspend fun clearWallpapers(ids: List<Long>) {
        ids.chunked(CLEAR_WALLPAPER_ID_CHUNK_SIZE).forEach { chunk: List<Long> ->
            clearWallpaperChunk(ids = chunk)
        }
    }

    @Query("DELETE FROM ${ThemeRecord.TABLE_NAME} WHERE id = :id")
    abstract suspend fun delete(id: Long)

    /** The snapshot of the live look, read in one transaction from every row a Theme owns. */
    @Transaction
    open suspend fun readLiveSnapshot(): ThemeSnapshot {
        val appearanceSettings: AppearanceSettings = database.getAppearanceSettingsDao().getRow() ?: AppearanceSettings()
        val settings: Settings = database.getSettingsDao().getRow() ?: Settings()
        val headerSettings: HeaderSettings = database.getHeaderSettingsDao().getRow() ?: HeaderSettings()
        return themeSnapshotFrom(
            appearanceSettings = appearanceSettings,
            settings = settings,
            headerSettings = headerSettings
        )
    }

    /** Emits once after any change to the stored Themes or to a table the live look reads. */
    fun observeThemeAndLookChanges(): Flow<Unit> = database.invalidationTracker
        .createFlow(
            ThemeRecord.TABLE_NAME,
            AppearanceSettings.TABLE_NAME,
            Settings.TABLE_NAME,
            HeaderSettings.TABLE_NAME
        )
        .map { }
}
