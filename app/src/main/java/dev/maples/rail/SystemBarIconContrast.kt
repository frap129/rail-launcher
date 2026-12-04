package dev.maples.rail

import android.app.WallpaperColors
import core.data.appearance.DimLevel
import core.data.appearance.TextColor
import core.lifecycle.DimWallpaper
import core.ui.theme.isDarkContentLegibleOnWallpaper

/**
 * Whether the system bar icons should be dark so they stay legible against the
 * content behind the transparent bars.
 *
 * A wallpaper-backed destination follows the wallpaper's color hints:
 * [WallpaperColors.HINT_SUPPORTS_DARK_TEXT] means the wallpaper is light enough
 * for dark icons, and any other hint means light icons. Dark text support wins
 * when both hints are set, because the wallpaper is then explicitly legible
 * with dark text. Without any color information, an explicit Text colour
 * decides, and Automatic follows the system night mode. Destinations that draw
 * an opaque surface ignore the wallpaper and follow that surface's tone
 * instead.
 *
 * The wallpaper's hints decide the icon tone whenever it gives one, so the
 * icons stay visible whatever Text colour is chosen. Only an unknown wallpaper
 * lets an explicit Text colour decide. While the App List or Search draws the
 * Wallpaper scrim, a light wallpaper follows the dimmed wallpaper's contrast
 * instead, so the icons turn light once the Dim level makes them the more
 * visible tone.
 *
 * @param isWallpaperBacked whether the destination shows the wallpaper behind
 * the bars
 * @param isSurfaceDark whether the opaque surface drawn behind the bars is dark
 * @param textColor the chosen Text colour, or Automatic to follow the wallpaper
 * @param wallpaperColorHints the hints from [WallpaperColors.getColorHints], or
 * null when the wallpaper colors are unknown
 * @param isNightMode whether the system is currently in night mode
 * @param dimWallpaper the Dim level and whether the App List or Search draws the
 * Wallpaper scrim
 */
internal fun shouldUseDarkSystemBarIcons(
    isWallpaperBacked: Boolean,
    isSurfaceDark: Boolean,
    textColor: TextColor,
    wallpaperColorHints: Int?,
    isNightMode: Boolean,
    dimWallpaper: DimWallpaper
): Boolean {
    if (!isWallpaperBacked) return !isSurfaceDark
    val dimLevel: DimLevel = if (dimWallpaper.isDimmedSurfaceShown) dimWallpaper.dimLevel else DimLevel.DEFAULT
    return isDarkContentLegibleOnWallpaper(wallpaperColorHints = wallpaperColorHints, dimLevel = dimLevel)
        ?: when (textColor) {
            TextColor.WHITE -> false
            TextColor.BLACK -> true
            TextColor.AUTOMATIC -> !isNightMode
        }
}
