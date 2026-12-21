package core.data.themes

/** A Theme's wallpaper file: [Stored] in Rail's private wallpapers directory or a [Draft] in its cache until saved. */
sealed interface ThemeWallpaper {
    val fileName: String

    data class Stored(override val fileName: String) : ThemeWallpaper

    data class Draft(override val fileName: String) : ThemeWallpaper
}
