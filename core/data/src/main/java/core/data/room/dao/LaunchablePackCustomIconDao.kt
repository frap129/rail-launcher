package core.data.room.dao

import androidx.room.Dao
import androidx.room.Query
import core.data.icons.model.CustomIcon
import core.data.prefs.LaunchablePackCustomIconRecord

@Dao
abstract class LaunchablePackCustomIconDao {
    /** Every pack Custom icon, for reads that must join a caller's transaction. */
    @Query("SELECT * FROM launchable_pack_custom_icons")
    abstract suspend fun getAll(): List<LaunchablePackCustomIconRecord>

    @Query(
        "INSERT INTO launchable_pack_custom_icons (key, icon_pack, icon) VALUES (:key, :iconPack, :icon) " +
            "ON CONFLICT(key, icon_pack) DO UPDATE SET icon = :icon"
    )
    abstract suspend fun set(key: String, iconPack: String, icon: CustomIcon)

    @Query("DELETE FROM launchable_pack_custom_icons WHERE key = :key AND icon_pack = :iconPack")
    abstract suspend fun delete(key: String, iconPack: String)

    @Query("DELETE FROM launchable_pack_custom_icons WHERE key IN (:keys)")
    abstract suspend fun delete(keys: List<String>)

    @Query("DELETE FROM launchable_pack_custom_icons")
    abstract suspend fun deleteAll()
}
