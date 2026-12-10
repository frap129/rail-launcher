package core.data.appearance

import android.content.Context
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import core.data.room.BooleanColumnDefault

/** Rail's Appearance settings: the stored look every Compose surface reads through AppTheme. */
@Entity(tableName = AppearanceSettings.TABLE_NAME)
data class AppearanceSettings(
    @PrimaryKey val id: Int = 0,
    @ColumnInfo(name = AppearanceSettings.COLUMN_THEME_MODE, defaultValue = ThemeMode.DEFAULT_NAME)
    val themeMode: ThemeMode = ThemeMode.DEFAULT,
    @ColumnInfo(name = AppearanceSettings.COLUMN_TEXT_COLOR, defaultValue = TextColor.DEFAULT_NAME)
    val textColor: TextColor = TextColor.DEFAULT,
    @ColumnInfo(name = AppearanceSettings.COLUMN_TEXT_SIZE, defaultValue = TextSize.DEFAULT_PERCENT_NAME)
    val textSize: TextSize = TextSize.DEFAULT,
    @ColumnInfo(name = AppearanceSettings.COLUMN_ICON_SIZE, defaultValue = IconSize.DEFAULT_NAME)
    val iconSize: IconSize = IconSize.DEFAULT,
    @ColumnInfo(name = AppearanceSettings.COLUMN_HIDE_STATUS_BAR, defaultValue = BooleanColumnDefault.FALSE)
    val hideStatusBar: Boolean = false,
    @ColumnInfo(name = AppearanceSettings.COLUMN_DIM_LEVEL, defaultValue = DimLevel.DEFAULT_PERCENT_NAME)
    val dimLevel: DimLevel = DimLevel.DEFAULT,
    @ColumnInfo(name = AppearanceSettings.COLUMN_FONT_ID, defaultValue = FontId.DEFAULT_NAME)
    val fontId: FontId = FontId.SYSTEM,
    @ColumnInfo(name = AppearanceSettings.COLUMN_TWO_FONT_MODE, defaultValue = BooleanColumnDefault.FALSE)
    val twoFontMode: Boolean = false,
    @ColumnInfo(name = AppearanceSettings.COLUMN_DECORATIVE_FONT_ID)
    val decorativeFontId: FontId? = null,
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
        const val COLUMN_TEXT_SIZE: String = "text_size"
        const val COLUMN_ICON_SIZE: String = "icon_size"
        const val COLUMN_HIDE_STATUS_BAR: String = "hide_status_bar"
        const val COLUMN_DIM_LEVEL: String = "dim_level"
        const val COLUMN_FONT_ID: String = "font_id"
        const val COLUMN_TWO_FONT_MODE: String = "two_font_mode"
        const val COLUMN_DECORATIVE_FONT_ID: String = "decorative_font_id"
        const val COLUMN_ACCENT_COLOR: String = "accent_color"
    }
}

/** The ARGB of this Appearance setting's custom Accent colour, or null for Material You. */
val AppearanceSettings.customAccentColorArgb: Int?
    get() = (accentColor as? AccentColor.Custom)?.argb

/**
 * This Accent colour as an opaque ARGB in [context]: a custom Accent colour itself, or
 * Material You as the wallpaper scheme's primary for the scheme [themeMode] and
 * [isSystemDark] select, as Material3's dynamic colour schemes draw it: the system primary
 * dark and light colours on Android 14 and later, and before that tone 80 in the dark
 * scheme and tone 40 in the light scheme from the accent1 tones.
 */
fun AppearanceSettings.resolveAccentColorArgb(context: Context, isSystemDark: Boolean): Int = customAccentColorArgb ?: run {
    val isDarkScheme: Boolean = themeMode.isDark(isSystemDark = isSystemDark)
    val colorResId: Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        if (isDarkScheme) android.R.color.system_primary_dark else android.R.color.system_primary_light
    } else {
        if (isDarkScheme) android.R.color.system_accent1_200 else android.R.color.system_accent1_600
    }
    ContextCompat.getColor(context, colorResId)
}

/** How Rail chooses its light or dark colour scheme. */
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK;

    /** Whether this Theme mode draws a dark scheme, following the system when [isSystemDark]. */
    fun isDark(isSystemDark: Boolean): Boolean = when (this) {
        SYSTEM -> isSystemDark
        LIGHT -> false
        DARK -> true
    }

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

/**
 * A whole-number percentage setting, bounded to [minPercent]..[maxPercent], shared by the
 * percentage settings such as Text size and Dim level.
 */
abstract class BoundedPercent(percent: Int, val minPercent: Int, val maxPercent: Int) {
    init {
        require(percent in minPercent..maxPercent) { "percent must be between $minPercent and $maxPercent" }
    }

    /** The bounded percentage this setting stores. */
    abstract val percent: Int

    /** The percent divided by 100: the scale a Text size applies and the Wallpaper scrim alpha a Dim level draws. */
    val fraction: Float
        get() = percent / PERCENT_UNIT

    companion object {
        /** The whole-percent step every bounded percentage setting moves in; each range divides into whole steps. */
        const val STEP_PERCENT: Int = 5

        private const val PERCENT_UNIT: Float = 100f
    }
}

/** The launcher Text size: a percentage of the system font size from [MIN_PERCENT] to [MAX_PERCENT]. */
data class TextSize(override val percent: Int) :
    BoundedPercent(
        percent = percent,
        minPercent = MIN_PERCENT,
        maxPercent = MAX_PERCENT
    ) {
    companion object {
        const val MIN_PERCENT: Int = 85
        const val MAX_PERCENT: Int = 130

        /** The percentage stored in the database and its exported schema for [DEFAULT]. */
        const val DEFAULT_PERCENT_NAME: String = "100"

        /** The default percentage, derived from [DEFAULT_PERCENT_NAME] so the stored default cannot drift. */
        val DEFAULT_PERCENT: Int = DEFAULT_PERCENT_NAME.toInt()

        /** The Text size that leaves the system font size unchanged. */
        val DEFAULT: TextSize = TextSize(DEFAULT_PERCENT)

        /** The Text size for a stored [percent], clamped into range so a corrupt stored value still loads. */
        fun coerced(percent: Int): TextSize = TextSize(percent.coerceIn(MIN_PERCENT, MAX_PERCENT))
    }
}

/**
 * How strongly Dim wallpaper draws its Wallpaper scrim over the App List and Search, as a
 * percentage from [MIN_PERCENT] (none) to [MAX_PERCENT] (strong).
 */
data class DimLevel(override val percent: Int) :
    BoundedPercent(
        percent = percent,
        minPercent = MIN_PERCENT,
        maxPercent = MAX_PERCENT
    ) {
    companion object {
        const val MIN_PERCENT: Int = 0

        /** The strongest Dim level, which still keeps the wallpaper visible behind the scrim. */
        const val MAX_PERCENT: Int = 60

        /** The percentage stored in the database and its exported schema for [DEFAULT]. */
        const val DEFAULT_PERCENT_NAME: String = "0"

        /** The default percentage, derived from [DEFAULT_PERCENT_NAME] so the stored default cannot drift. */
        val DEFAULT_PERCENT: Int = DEFAULT_PERCENT_NAME.toInt()

        /** The Dim level that draws no scrim. */
        val DEFAULT: DimLevel = DimLevel(DEFAULT_PERCENT)

        /** The Dim level for a stored [percent], clamped into range so a corrupt stored value still loads. */
        fun coerced(percent: Int): DimLevel = DimLevel(percent.coerceIn(MIN_PERCENT, MAX_PERCENT))
    }
}

/** How large a Launchable's icon draws on Home, in the App List and in Search. */
enum class IconSize {
    SMALL,
    DEFAULT,
    LARGE,
    EXTRA_LARGE;

    companion object {
        /** The name stored in the database and its exported schema for the default Icon size. */
        const val DEFAULT_NAME: String = "DEFAULT"
    }
}
