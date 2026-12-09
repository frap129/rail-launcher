package core.data.room.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import core.data.icons.model.CustomIcon
import core.data.prefs.LaunchableCustomization
import core.data.prefs.LaunchableCustomizations
import core.data.prefs.LaunchablePackCustomIconRecord
import core.data.room.AppDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Dao
abstract class LaunchableCustomizationDao(private val database: AppDatabase) : TransactionalDao {
    /**
     * Every customization with every pack Custom icon, re-read in one transaction once per commit
     * that changes either table, so one change emits once and never half-applied.
     */
    fun observeAllWithPackCustomIcons(): Flow<LaunchableCustomizations> = database.invalidationTracker
        .createFlow(LaunchableCustomization.TABLE_NAME, LaunchablePackCustomIconRecord.TABLE_NAME)
        .map { _: Set<String> -> getAllWithPackCustomIcons() }

    @Transaction
    open suspend fun getAllWithPackCustomIcons(): LaunchableCustomizations = LaunchableCustomizations(
        customizations = getAll(),
        packCustomIcons = database.getLaunchablePackCustomIconDao().getAll()
    )

    /** Every customization, for reads that must join a caller's transaction. */
    @Query("SELECT * FROM launchable_customizations")
    abstract suspend fun getAll(): List<LaunchableCustomization>

    @Query("SELECT * FROM launchable_customizations WHERE key = :key")
    abstract suspend fun get(key: String): LaunchableCustomization?

    @Query("SELECT * FROM launchable_customizations WHERE key IN (:keys)")
    abstract suspend fun get(keys: List<String>): List<LaunchableCustomization>

    @Query(
        "INSERT INTO launchable_customizations (key, name) VALUES (:key, :name) " +
            "ON CONFLICT(key) DO UPDATE SET name = :name"
    )
    abstract suspend fun setName(key: String, name: String)

    @Query(
        "INSERT INTO launchable_customizations (key, icon) VALUES (:key, :icon) " +
            "ON CONFLICT(key) DO UPDATE SET icon = :icon"
    )
    abstract suspend fun setIcon(key: String, icon: CustomIcon.Image)

    @Query("UPDATE launchable_customizations SET name = NULL WHERE key = :key")
    protected abstract suspend fun clearName(key: String)

    @Query("UPDATE launchable_customizations SET icon = NULL WHERE key = :key")
    protected abstract suspend fun clearIcon(key: String)

    @Query(
        "INSERT INTO launchable_customizations (key, hidden) VALUES (:key, :hidden) " +
            "ON CONFLICT(key) DO UPDATE SET hidden = :hidden"
    )
    protected abstract suspend fun upsertHidden(key: String, hidden: Boolean)

    @Query("DELETE FROM launchable_customizations WHERE key = :key AND name IS NULL AND icon IS NULL AND hidden = 0")
    protected abstract suspend fun deleteIfEmpty(key: String)

    @Transaction
    open suspend fun resetName(key: String) {
        clearName(key = key)
        deleteIfEmpty(key = key)
    }

    @Transaction
    open suspend fun resetIcon(key: String) {
        clearIcon(key = key)
        deleteIfEmpty(key = key)
    }

    /** Stores [hidden] for [key], removing the row when nothing else is customized. */
    @Transaction
    open suspend fun setHidden(key: String, hidden: Boolean) {
        upsertHidden(key = key, hidden = hidden)
        if (!hidden) {
            deleteIfEmpty(key = key)
        }
    }

    @Query("UPDATE launchable_customizations SET icon = NULL")
    protected abstract suspend fun clearIcons()

    @Query("DELETE FROM launchable_customizations WHERE name IS NULL AND hidden = 0")
    protected abstract suspend fun deleteRowsWithoutName()

    @Transaction
    open suspend fun resetIcons() {
        clearIcons()
        deleteRowsWithoutName()
    }

    @Query("DELETE FROM launchable_customizations WHERE key = :key")
    abstract suspend fun delete(key: String)

    @Query("DELETE FROM launchable_customizations WHERE key IN (:keys)")
    abstract suspend fun delete(keys: List<String>)
}
