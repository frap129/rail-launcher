package core.data.appearance

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** Rail's Appearance settings: the stored look every Compose surface reads through AppTheme. */
@Entity(tableName = AppearanceSettings.TABLE_NAME)
data class AppearanceSettings(
    @PrimaryKey val id: Int = 0,
    @ColumnInfo(name = AppearanceSettings.COLUMN_THEME_MODE, defaultValue = ThemeMode.DEFAULT_NAME)
    val themeMode: ThemeMode = ThemeMode.DEFAULT,
    @ColumnInfo(name = AppearanceSettings.COLUMN_TEXT_COLOR, defaultValue = TextColor.DEFAULT_NAME)
    val textColor: TextColor = TextColor.DEFAULT,
    @ColumnInfo(name = AppearanceSettings.COLUMN_ACCENT_COLOR)
    internal val storedAccentColor: AccentColor? = null
) {
    /** The chosen Accent colour, with Material You when none is stored. */
    val accentColor: AccentColor
        get() = storedAccentColor ?: AccentColor.MaterialYou

    /** A copy of these settings with [accentColor] stored as its ARGB, or Material You when it is Material You. */
    fun withAccentColor(accentColor: AccentColor): AppearanceSettings = copy(
        storedAccentColor = when (accentColor) {
            AccentColor.MaterialYou -> null
            is AccentColor.Custom -> accentColor
        }
    )

    companion object {
        const val TABLE_NAME: String = "appearance_settings"
        const val COLUMN_THEME_MODE: String = "theme_mode"
        const val COLUMN_TEXT_COLOR: String = "text_color"
        const val COLUMN_ACCENT_COLOR: String = "accent_color"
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

/** How Rail chooses the launcher text colour. */
enum class TextColor {
    AUTOMATIC,
    WHITE,
    BLACK;

    companion object {
        /** The name stored in the database and its exported schema for [DEFAULT]. */
        const val DEFAULT_NAME: String = "AUTOMATIC"

        /** The Text colour that picks the legible option for the current wallpaper. */
        val DEFAULT: TextColor = TextColor.valueOf(DEFAULT_NAME)
    }
}
