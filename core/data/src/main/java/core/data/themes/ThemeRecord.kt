package core.data.themes

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** A saved Theme's name and versioned JSON [snapshot], with its stored [wallpaperFileName], in Room. */
@Entity(tableName = ThemeRecord.TABLE_NAME)
data class ThemeRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val snapshot: String,
    @ColumnInfo(name = COLUMN_WALLPAPER) val wallpaperFileName: String? = null
) {
    companion object {
        const val TABLE_NAME: String = "themes"
        const val COLUMN_WALLPAPER: String = "wallpaper"
    }
}
