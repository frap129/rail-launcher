package core.data.backup

import core.data.room.AppDatabase
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import timber.log.Timber

private const val ENTRY_BUFFER_SIZE: Int = 8 * 1024
private const val MAX_MANIFEST_SIZE_BYTES: Long = 1024L * 1024L
private val WINDOWS_DRIVE_PREFIX: Regex = Regex("^[A-Za-z]:")

/** Reads a Backup file's entries, checking their names, sizes and Manifest against this Rail. */
class IBackupFileReaderImpl(
    private val database: AppDatabase,
    private val maxEntrySizeBytes: Long = BackupFileFormat.MAX_ENTRY_SIZE_BYTES,
    private val maxEntryCount: Int = BackupFileFormat.MAX_ENTRY_COUNT,
    private val maxTotalSizeBytes: Long = BackupFileFormat.MAX_TOTAL_SIZE_BYTES
) : IBackupFileReader {
    override fun read(input: InputStream, extractor: BackupEntryExtractor?): BackupFileRead {
        val state: BackupFileReadState = BackupFileReadState()
        val sizeBudget: BackupEntrySizeBudget = BackupEntrySizeBudget(
            maxEntrySizeBytes = maxEntrySizeBytes,
            maxTotalSizeBytes = maxTotalSizeBytes
        )
        try {
            ZipInputStream(BufferedInputStream(input)).use { zip ->
                var entryCount: Int = 0
                while (true) {
                    val entry: ZipEntry = zip.nextEntry ?: break
                    state.hasReadEntry = true
                    entryCount++
                    if (entryCount > maxEntryCount) return BackupFileRead.Rejected(rejection = BackupRejection.TOO_LARGE)
                    val rejection: BackupRejection? = zip.readEntry(
                        entry = entry,
                        extractor = extractor,
                        sizeBudget = sizeBudget,
                        state = state
                    )
                    if (rejection != null) return BackupFileRead.Rejected(rejection = rejection)
                }
            }
        } catch (exception: IOException) {
            Timber.w(exception, "Could not read the Backup file")
            return BackupFileRead.Rejected(
                rejection = if (state.hasReadEntry) BackupRejection.TRUNCATED else BackupRejection.NOT_A_BACKUP
            )
        }
        return validate(manifest = state.manifest, hasRequiredEntries = state.hasRequiredEntries)
    }

    /** Validates the Backup file's Manifest against this Rail and reports what it holds. */
    private fun validate(manifest: BackupManifest?, hasRequiredEntries: Boolean): BackupFileRead {
        val backupManifest: BackupManifest = manifest
            ?: return BackupFileRead.Rejected(rejection = BackupRejection.NOT_A_BACKUP)
        if (!hasRequiredEntries) return BackupFileRead.Rejected(rejection = BackupRejection.TRUNCATED)
        val currentSchemaVersion: Int = database.openHelper.readableDatabase.version
        if (backupManifest.databaseSchemaVersion > currentSchemaVersion) {
            return BackupFileRead.Rejected(rejection = BackupRejection.MADE_BY_NEWER_RAIL)
        }
        if (backupManifest.databaseSchemaVersion < oldestRestorableSchemaVersion(currentSchemaVersion)) {
            return BackupFileRead.Rejected(rejection = BackupRejection.TOO_OLD_TO_RESTORE)
        }
        if (backupManifest.formatVersion != BackupManifest.CURRENT_FORMAT_VERSION) {
            return BackupFileRead.Rejected(rejection = BackupRejection.MALFORMED_MANIFEST)
        }
        return BackupFileRead.Ready(
            databaseSchemaVersion = backupManifest.databaseSchemaVersion,
            preview = backupManifest.toPreview()
        )
    }
}

/** What reading a Backup file's entries has found so far. */
private class BackupFileReadState {
    var manifest: BackupManifest? = null
    var hasReadEntry: Boolean = false
    private var hasDatabaseEntry: Boolean = false
    private var hasIconsEntry: Boolean = false
    private var hasFontsEntry: Boolean = false

    /** Whether the Backup file holds every part a Restore needs. */
    val hasRequiredEntries: Boolean
        get() = hasDatabaseEntry && hasIconsEntry && hasFontsEntry

    fun recordEntry(name: String) {
        when (name) {
            BackupFileFormat.DATABASE_ENTRY -> hasDatabaseEntry = true
            BackupAssetDirectory.ICONS.entryPrefix -> hasIconsEntry = true
            BackupAssetDirectory.FONTS.entryPrefix -> hasFontsEntry = true
        }
    }
}

/** The bytes read from a Backup file so far, checked against its per-entry and total limits. */
private class BackupEntrySizeBudget(private val maxEntrySizeBytes: Long, private val maxTotalSizeBytes: Long) {
    private var totalEntryBytes: Long = 0L

    /** The most [entryName] may hold, with why Rail rejects an entry that holds more. */
    fun limitFor(entryName: String): BackupEntrySizeLimit {
        val entrySizeLimit: Long = if (entryName == BackupFileFormat.MANIFEST_ENTRY) {
            MAX_MANIFEST_SIZE_BYTES
        } else {
            maxEntrySizeBytes
        }
        val remainingTotalSize: Long = maxTotalSizeBytes - totalEntryBytes
        return BackupEntrySizeLimit(
            bytes = minOf(entrySizeLimit, remainingTotalSize),
            rejection = if (entrySizeLimit <= remainingTotalSize) BackupRejection.ENTRY_TOO_LARGE else BackupRejection.TOO_LARGE
        )
    }

    fun record(bytesRead: Long) {
        totalEntryBytes += bytesRead
    }
}

/** The most bytes one Backup file entry may hold, and why Rail rejects an entry that holds more. */
private data class BackupEntrySizeLimit(val bytes: Long, val rejection: BackupRejection)

/**
 * Reads one entry of a Backup file through [extractor] into [state] within [sizeBudget],
 * or returns why Rail rejects it.
 */
private fun ZipInputStream.readEntry(
    entry: ZipEntry,
    extractor: BackupEntryExtractor?,
    sizeBudget: BackupEntrySizeBudget,
    state: BackupFileReadState
): BackupRejection? {
    val name: String = entry.name
    if (!name.isSafeEntryName()) return BackupRejection.UNSAFE_PATH
    if (!name.isBackupEntry()) return BackupRejection.NOT_A_BACKUP
    val sizeLimit: BackupEntrySizeLimit = sizeBudget.limitFor(entryName = name)
    if (entry.size > sizeLimit.bytes) return sizeLimit.rejection
    val manifestContent: ByteArrayOutputStream? = if (name == BackupFileFormat.MANIFEST_ENTRY) ByteArrayOutputStream() else null
    val entryOutput: OutputStream? = manifestContent ?: extractor?.open(entryName = name)
    val bytesRead: Long = try {
        copyEntry(output = entryOutput, limit = sizeLimit.bytes)
    } finally {
        if (manifestContent == null) entryOutput?.close()
    } ?: return sizeLimit.rejection
    sizeBudget.record(bytesRead = bytesRead)
    closeEntry()
    if (manifestContent != null) {
        val manifest: BackupManifest = manifestContent.toByteArray().toString(Charsets.UTF_8).let(BackupManifest::fromJson)
            ?: return BackupRejection.MALFORMED_MANIFEST
        if (manifest.formatVersion > BackupManifest.CURRENT_FORMAT_VERSION) return BackupRejection.MADE_BY_NEWER_RAIL
        state.manifest = manifest
    }
    state.recordEntry(name = name)
    return null
}

/** Whether this entry name stays inside the Backup file instead of escaping it. */
private fun String.isSafeEntryName(): Boolean {
    if (isEmpty() || startsWith('/') || contains('\\')) return false
    val withoutTrailingSlash: String = removeSuffix("/")
    if (withoutTrailingSlash.isEmpty()) return false
    val segments: List<String> = withoutTrailingSlash.split('/')
    if (segments.any { segment -> segment.isEmpty() || segment == ".." }) return false
    return !WINDOWS_DRIVE_PREFIX.matches(segments.first())
}

/** Whether this entry name is a part a Backup file may hold. */
private fun String.isBackupEntry(): Boolean = this == BackupFileFormat.MANIFEST_ENTRY ||
    this == BackupFileFormat.DATABASE_ENTRY ||
    startsWith(BackupAssetDirectory.ICONS.entryPrefix) ||
    startsWith(BackupAssetDirectory.FONTS.entryPrefix)

/** Reads this entry to its end, writing at most [limit] bytes to [output]; null once the entry grows past [limit]. */
private fun ZipInputStream.copyEntry(output: OutputStream?, limit: Long): Long? {
    val buffer: ByteArray = ByteArray(ENTRY_BUFFER_SIZE)
    var total: Long = 0L
    while (true) {
        val count: Int = read(buffer)
        if (count < 0) return total
        total += count
        if (total > limit) return null
        output?.write(buffer, 0, count)
    }
}
