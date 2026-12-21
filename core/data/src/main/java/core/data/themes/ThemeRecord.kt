package core.data.themes

import androidx.room.Entity
import androidx.room.PrimaryKey

/** A saved Theme's name and versioned JSON [snapshot], stored in Room. */
@Entity(tableName = ThemeRecord.TABLE_NAME)
data class ThemeRecord(@PrimaryKey(autoGenerate = true) val id: Long = 0L, val name: String, val snapshot: String) {
    companion object {
        const val TABLE_NAME: String = "themes"
    }
}
