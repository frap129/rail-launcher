package dev.maples.rail

import android.app.WallpaperColors
import core.data.appearance.TextColor
import core.ui.theme.isWallpaperDarkTextSupported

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
 * lets an explicit Text colour decide.
 *
 * @param isWallpaperBacked whether the destination shows the wallpaper behind
 * the bars
 * @param isSurfaceDark whether the opaque surface drawn behind the bars is dark
 * @param textColor the chosen Text colour, or Automatic to follow the wallpaper
 * @param wallpaperColorHints the hints from [WallpaperColors.getColorHints], or
 * null when the wallpaper colors are unknown
 * @param isNightMode whether the system is currently in night mode
 */
internal fun shouldUseDarkSystemBarIcons(
    isWallpaperBacked: Boolean,
    isSurfaceDark: Boolean,
    textColor: TextColor,
    wallpaperColorHints: Int?,
    isNightMode: Boolean
): Boolean {
    val isDarkTextSupported: Boolean? = isWallpaperDarkTextSupported(wallpaperColorHints)
    return when {
        !isWallpaperBacked -> !isSurfaceDark
        isDarkTextSupported != null -> isDarkTextSupported
        textColor == TextColor.WHITE -> false
        textColor == TextColor.BLACK -> true
        else -> !isNightMode
    }
}
