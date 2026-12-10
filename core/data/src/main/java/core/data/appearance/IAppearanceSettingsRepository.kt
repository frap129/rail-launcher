package core.data.appearance

import kotlinx.coroutines.flow.Flow

/** Rail's Appearance settings, stored in one Room row. */
interface IAppearanceSettingsRepository {
    val appearanceSettings: Flow<AppearanceSettings>

    /**
     * The Appearance settings [appearanceSettings] last emitted, or null before the first read, so
     * a recreated screen can draw its first frame without waiting for the database.
     */
    val latestAppearanceSettings: AppearanceSettings?

    /**
     * The Accent colour resolved to an opaque ARGB: a stored custom Accent colour itself, or
     * Material You resolved from the Theme mode, the system night mode and the wallpaper
     * colours, so a change to any of them recolours what reads this flow.
     */
    val accentColorArgb: Flow<Int>

    /** Stores the Theme mode that chooses the light or dark colour scheme. */
    suspend fun setThemeMode(themeMode: ThemeMode)

    /** Stores the Text colour, or Automatic to pick the legible option for the wallpaper. */
    suspend fun setTextColor(textColor: TextColor)

    /** Stores the Text size that scales Rail's text over the system font size. */
    suspend fun setTextSize(textSize: TextSize)

    /** Stores the Icon size that scales a Launchable's icon and its row. */
    suspend fun setIconSize(iconSize: IconSize)

    /** Stores whether Rail hides the status bar on Home and the App List. */
    suspend fun setHideStatusBar(hideStatusBar: Boolean)

    /** Stores the Dim level of the scrim behind the App List and Search. */
    suspend fun setDimLevel(dimLevel: DimLevel)

    /** Stores the Font Rail draws its text in, or the system font. */
    suspend fun setFont(fontId: FontId)

    /** Stores whether the Header and group marks draw in a Decorative font while the rest keeps the main Font. */
    suspend fun setTwoFontMode(enabled: Boolean)

    /** Stores the Decorative font Two-font mode draws the Header and group marks in, or null to follow the main Font. */
    suspend fun setDecorativeFont(fontId: FontId?)

    /** Stores the Accent colour, or Material You to follow the wallpaper. */
    suspend fun setAccentColor(accentColor: AccentColor)

    /**
     * Restores Rail's Appearance settings to their defaults, keeping the Icon pack, custom icons,
     * names, Imported fonts and every other setting.
     */
    suspend fun reset()
}
