package core.data.themes

import java.io.File

/** What saving an edited Theme does with its wallpaper. */
sealed interface ThemeWallpaperChange {
    /** Keeps the Theme's stored wallpaper. */
    data object Keep : ThemeWallpaperChange

    /** Removes the Theme's stored wallpaper. */
    data object Remove : ThemeWallpaperChange

    /** Stores a copy of [source] as the Theme's new wallpaper. */
    data class New(val source: File) : ThemeWallpaperChange
}
