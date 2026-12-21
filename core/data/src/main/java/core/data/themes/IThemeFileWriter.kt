package core.data.themes

import core.data.appearance.FontId
import java.io.File
import java.io.OutputStream
import java.time.Instant

/** Plans and streams a `.rlt` Theme file for a saved Theme's snapshot, its Imported fonts and its wallpaper. */
interface IThemeFileWriter {
    /**
     * Chooses the Imported fonts and then the [wallpaper] that fit the Theme file for [name],
     * [snapshot] and [createdAt], or returns null when even the file without assets exceeds the
     * size limit. A wallpaper whose file is missing or unreadable is left out and reported.
     */
    fun prepare(
        name: String,
        snapshot: ThemeSnapshot,
        createdAt: Instant,
        fontFiles: Map<FontId, File>,
        wallpaper: ThemeFileWallpaperInput?
    ): ThemeFilePlan?

    /**
     * Streams [plan] to [output], refusing any byte past the size limit and failing when a chosen
     * font or wallpaper file no longer matches the size and checksum it was planned with.
     */
    fun write(output: OutputStream, plan: ThemeFilePlan)
}
