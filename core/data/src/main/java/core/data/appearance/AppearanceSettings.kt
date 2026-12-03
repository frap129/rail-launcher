package core.data.appearance

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** Rail's Appearance settings: the stored look every Compose surface reads through AppTheme. */
@Entity(tableName = AppearanceSettings.TABLE_NAME)
data class AppearanceSettings(
    @PrimaryKey val id: Int = 0,
    @ColumnInfo(name = AppearanceSettings.COLUMN_THEME_MODE, defaultValue = ThemeMode.DEFAULT_NAME)
    val themeMode: ThemeMode = ThemeMode.DEFAULT
) {
    companion object {
        const val TABLE_NAME: String = "appearance_settings"
        const val COLUMN_THEME_MODE: String = "theme_mode"
    }
}

/** How Rail chooses its light or dark colour scheme. */
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK;

    companion object {
        /** The name stored in the database and its exported schema for [DEFAULT]. */
        const val DEFAULT_NAME: String = "DARK"

        /** The Theme mode that matches Rail's look before the setting existed. */
        val DEFAULT: ThemeMode = ThemeMode.valueOf(DEFAULT_NAME)
    }
}
