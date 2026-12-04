package core.lifecycle

import core.data.appearance.DimLevel
import kotlinx.coroutines.flow.StateFlow

/** The Dim wallpaper inputs the system bar icon tone follows: the stored Dim level and whether the App List or Search draws the Wallpaper scrim. */
data class DimWallpaper(val dimLevel: DimLevel = DimLevel.DEFAULT, val isDimmedSurfaceShown: Boolean = false)

/**
 * Owns the Dim wallpaper state the system bar icon tone follows. It is separate from the status
 * bar visibility.
 */
interface IDimWallpaperState {
    /** The current Dim wallpaper inputs, emitting only when one of them changes. */
    val dimWallpaper: StateFlow<DimWallpaper>
}
