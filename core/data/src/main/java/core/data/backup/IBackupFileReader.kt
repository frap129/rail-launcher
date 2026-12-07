package core.data.backup

import java.io.InputStream
import java.io.OutputStream

/** Reads a Backup file and validates it against this Rail. */
interface IBackupFileReader {
    /**
     * Reads and validates every entry of the Backup file in [input], optionally writing
     * non-Manifest entries through [extractor].
     *
     * An unreadable or invalid [input] is reported as [BackupFileRead.Rejected]. A failure writing
     * through [extractor] is thrown as an [java.io.IOException] instead, so a Restore that sees it
     * reports Failed and keeps the current setup.
     */
    fun read(input: InputStream, extractor: BackupEntryExtractor?): BackupFileRead
}

/** What reading a Backup file found, before the Backup preview or a Restore uses it. */
sealed interface BackupFileRead {
    /** The Backup file's database copy is at [databaseSchemaVersion] and previews as [preview]. */
    data class Ready(val databaseSchemaVersion: Int, val preview: BackupPreview) : BackupFileRead

    /** Rail refused the Backup file because of [rejection]. */
    data class Rejected(val rejection: BackupRejection) : BackupFileRead
}

/** Opens a staged entry's output stream, or null for a directory marker or a file a Restore skips. */
fun interface BackupEntryExtractor {
    fun open(entryName: String): OutputStream?
}
