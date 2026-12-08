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

    /** The most uncompressed bytes Rail reads for each compressed byte of an asset entry. */
    const val MAX_COMPRESSION_RATIO: Long = 200L

    /**
     * The most uncompressed bytes Rail reads for each compressed byte of the database copy. A
     * `VACUUM INTO` snapshot of an empty schema compresses at about 53:1 because most of every page
     * is empty, so the database needs a bound tighter than an asset's, with room for the schema to
     * grow. A Backup file under 1 MB therefore stages at most 64 MB of database copy before Rail
     * refuses it, and staging also stops at the size the copy's SQLite header declares.
     */
    const val MAX_DATABASE_COMPRESSION_RATIO: Long = 64L

    internal const val MANIFEST_ENTRY: String = "manifest.json"
    internal const val DATABASE_ENTRY: String = "database/${AppDatabase.DATABASE_NAME}"
}
