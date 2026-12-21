package core.data.themes

import core.data.appearance.FontId
import java.io.File

/** A prepared `.rlt` Theme file, ready to stream to Downloads. */
class ThemeFilePlan internal constructor(
    internal val manifestBytes: ByteArray,
    internal val fonts: List<ThemeFileFont>,
    internal val leftOutFontNames: List<String>
)

/** An Imported font chosen for a Theme file, with the size and checksum it was planned with. */
internal data class ThemeFileFont(val fontId: FontId, val file: File, val size: Long, val crc: Long)
