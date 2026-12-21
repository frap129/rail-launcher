package core.data.themes

import java.io.IOException

/** A saved Theme wallpaper could not be read or stored. */
class ThemeWallpaperException(message: String = "Could not store the Theme wallpaper") : IOException(message)
