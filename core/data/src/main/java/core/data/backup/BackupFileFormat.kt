package core.data.backup

import core.data.room.AppDatabase

/** Where a Backup file stores its parts and how the system identifies it. */
object BackupFileFormat {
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

    /** The most uncompressed bytes Rail reads from a Backup file's entries. */
    const val MAX_TOTAL_SIZE_BYTES: Long = 2L * 1024L * 1024L * 1024L

    /** The most a zip's headers and entry names add to a Backup file beyond its entries' content, per entry. */
    const val MAX_ENTRY_OVERHEAD_BYTES: Long = 4L * 1024L

    /** The most compressed bytes Rail reads from a Backup file. */
    const val MAX_FILE_SIZE_BYTES: Long = MAX_TOTAL_SIZE_BYTES + MAX_ENTRY_COUNT * MAX_ENTRY_OVERHEAD_BYTES

    /** The most uncompressed bytes Rail reads for each compressed byte of an entry other than the database copy. */
    const val MAX_COMPRESSION_RATIO: Long = 200L

    internal const val MANIFEST_ENTRY: String = "manifest.json"
    internal const val DATABASE_ENTRY: String = "database/${AppDatabase.DATABASE_NAME}"
}
