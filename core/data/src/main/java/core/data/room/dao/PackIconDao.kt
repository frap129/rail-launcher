package core.data.room.dao

import android.content.ComponentName
import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import core.data.icons.model.Icon

@Dao
interface PackIconDao {
    @Query("SELECT * FROM icons")
    suspend fun getAll(): List<Icon.PackIcon>

    @Query(
        "SELECT * FROM icons WHERE " + Icon.PackIcon.COLUMN_PACK_PACKAGE_NAME + " = :packPackageName AND " +
            Icon.PackIcon.COLUMN_COMPONENT_NAME + " IN (:componentNames)"
    )
    suspend fun getAllFromPack(componentNames: List<ComponentName>, packPackageName: String): List<Icon.PackIcon>

    /** The icons [packPackageNames] map to a component of one of [componentPackageNames], filtered in SQL. */
    @Query(
        "SELECT * FROM icons WHERE " + Icon.PackIcon.COLUMN_PACK_PACKAGE_NAME + " IN (:packPackageNames) AND " +
            "substr(" + Icon.PackIcon.COLUMN_COMPONENT_NAME + ", 1, instr(" + Icon.PackIcon.COLUMN_COMPONENT_NAME + ", '/') - 1) " +
            "IN (:componentPackageNames)"
    )
    suspend fun getAllForPackages(packPackageNames: List<String>, componentPackageNames: List<String>): List<Icon.PackIcon>

    @Query(
        "SELECT * FROM icons WHERE " + Icon.PackIcon.COLUMN_PACK_PACKAGE_NAME + " = :packPackageName AND " +
            Icon.PackIcon.COLUMN_COMPONENT_NAME + " = :componentName"
    )
    suspend fun getIcon(componentName: ComponentName, packPackageName: String): Icon.PackIcon?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(icons: List<Icon.PackIcon>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(icon: Icon.PackIcon)

    @Delete
    suspend fun deleteAll(icons: List<Icon.PackIcon>)

    @Delete
    suspend fun delete(icon: Icon.PackIcon)
}
