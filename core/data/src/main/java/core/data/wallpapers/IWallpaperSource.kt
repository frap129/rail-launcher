package core.data.wallpapers

import java.io.File

/** Rail's only access to the system wallpaper: applies an image to Home or to both screens. */
interface IWallpaperSource {
    /** Sets [file]'s image on [target], returning false when the system refuses or does not accept it. */
    suspend fun setWallpaper(file: File, target: WallpaperTarget): Boolean
}
