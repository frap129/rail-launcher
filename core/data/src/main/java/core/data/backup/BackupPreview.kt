package core.data.backup

import java.time.Instant

/** What a Backup file holds, as the Backup preview shows it. */
data class BackupPreview(val createdAt: Instant, val railVersionCode: Long, val counts: BackupCounts)

/** The Backup file's preview, or why Rail rejected it. */
sealed interface BackupPreviewResult {
    data class Ready(val preview: BackupPreview) : BackupPreviewResult

    data class Rejected(val rejection: BackupRejection) : BackupPreviewResult
}

/** Why Rail rejected a picked file as a Backup file. */
enum class BackupRejection {
    /** The file is not a zip, holds no Manifest or holds parts Rail does not know. */
    NOT_A_BACKUP,

    /** The Manifest lacks a value or is not valid JSON. */
    MALFORMED_MANIFEST,

    /** The Backup file's format or database schema is newer than this Rail's. */
    MADE_BY_NEWER_RAIL,

    /** The Backup file's database schema is older than any migration Rail ships. */
    TOO_OLD_TO_RESTORE,

    /** An entry's name would escape the Backup file. */
    UNSAFE_PATH,

    /** An entry is larger than Rail reads. */
    ENTRY_TOO_LARGE,

    /** The Backup file holds more entries or bytes than Rail reads. */
    TOO_LARGE,

    /** The Backup file ends before its entries do. */
    TRUNCATED,

    /** A Theme wallpaper the Backup file carries is not a complete JPEG within Rail's stored limits. */
    UNLOADABLE_WALLPAPER
}
