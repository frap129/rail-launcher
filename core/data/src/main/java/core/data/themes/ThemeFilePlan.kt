package core.data.themes

import core.data.appearance.FontId
import java.io.File

/** A prepared `.rlt` Theme file, ready to stream to Downloads. */
class ThemeFilePlan internal constructor(
    internal val manifestBytes: ByteArray,
    internal val fonts: List<ThemeFileFont>,
    internal val wallpaper: ThemeFileAsset?,
    internal val leftOutFontNames: List<String>,
    internal val isWallpaperLeftOut: Boolean
)

/** A stored file chosen for a Theme file, with the size and checksum it was planned with. */
internal data class ThemeFileAsset(val file: File, val size: Long, val crc: Long)

/** An Imported font chosen for a Theme file. */
internal data class ThemeFileFont(val fontId: FontId, val asset: ThemeFileAsset)

/** A Theme's wallpaper offered to a Theme file: [file] is null when its stored file is missing or unreadable. */
data class ThemeFileWallpaperInput(val file: File?)
