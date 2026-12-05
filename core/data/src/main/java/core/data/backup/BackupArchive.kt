package core.data.backup

import core.data.fonts.FONT_DIRECTORY
import core.data.icons.ICON_IMAGES_DIRECTORY
import core.data.room.AppDatabase

/** Where a Backup file stores its parts and how the system identifies it. */
object BackupArchive {
    /** The file extension Rail writes a Backup file with. */
    const val FILE_EXTENSION: String = ".rlb"

    /** The MIME type Rail writes a Backup file with. */
    const val MIME_TYPE: String = "application/zip"

    /**
     * The MIME types the document picker offers. Android registers no `.rlb` MIME type, so a provider
     * may report one as [MIME_TYPE] or as the generic octet-stream.
     */
    val MIME_TYPES: List<String> = listOf(MIME_TYPE, "application/octet-stream")

    /** The largest entry Rail reads from a Backup file, in bytes. */
    const val MAX_ENTRY_SIZE_BYTES: Long = 512L * 1024L * 1024L

    /** The most entries Rail reads from a Backup file. */
    const val MAX_ENTRY_COUNT: Int = 10_000

    /** The most uncompressed bytes Rail reads from a Backup file. */
    const val MAX_TOTAL_SIZE_BYTES: Long = 2L * 1024L * 1024L * 1024L

    internal const val MANIFEST_ENTRY: String = "manifest.json"
    internal const val DATABASE_ENTRY: String = "database/${AppDatabase.DATABASE_NAME}"
    internal const val ICONS_ENTRY_PREFIX: String = "$ICON_IMAGES_DIRECTORY/"
    internal const val FONTS_ENTRY_PREFIX: String = "$FONT_DIRECTORY/"
}
