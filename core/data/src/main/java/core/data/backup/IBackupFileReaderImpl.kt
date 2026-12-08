package core.data.backup

import android.content.Context
import core.data.room.APP_DATABASE_SCHEMA_VERSION
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import timber.log.Timber

private const val ENTRY_BUFFER_SIZE: Int = 8 * 1024
private const val MAX_MANIFEST_SIZE_BYTES: Long = 1024L * 1024L
private const val ZIP_SIGNATURE_SIZE: Int = 4
private const val END_OF_CENTRAL_DIRECTORY_SIZE: Int = 22
private const val MAX_ZIP_COMMENT_SIZE: Int = 0xFFFF
private const val MIN_CENTRAL_DIRECTORY_ENTRY_SIZE: Int = 46
private const val ZIP64_SIZE: Long = 0xFFFFFFFFL
private const val UNSIGNED_SHORT_MASK: Int = 0xFFFF
private const val UNSIGNED_INT_MASK: Long = 0xFFFFFFFFL
private const val SQLITE_HEADER_SIZE: Int = 100
internal const val SQLITE_PAGE_SIZE_OFFSET: Int = 16
internal const val SQLITE_CHANGE_COUNTER_OFFSET: Int = 24
internal const val SQLITE_PAGE_COUNT_OFFSET: Int = 28
internal const val SQLITE_VERSION_VALID_FOR_OFFSET: Int = 92
private const val SQLITE_MIN_PAGE_SIZE: Int = 512
private const val SQLITE_MAX_PAGE_SIZE: Int = 65536
private const val SQLITE_ONE_BYTE_PAGE_SIZE_MARKER: Int = 1
internal val SQLITE_HEADER_SIGNATURE: ByteArray = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)

/** The prefix of a Backup file Rail is reading, which also marks one a killed process left behind. */
internal const val BACKUP_READ_FILE_PREFIX: String = "rail-backup-read-"

private const val BACKUP_READ_FILE_SUFFIX: String = ".tmp"
private val WINDOWS_DRIVE_PREFIX: Regex = Regex("^[A-Za-z]:")
private val LOCAL_FILE_HEADER_SIGNATURE: ByteArray = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
private val END_OF_CENTRAL_DIRECTORY_SIGNATURE: ByteArray = byteArrayOf(0x50, 0x4B, 0x05, 0x06)

/** Reads a Backup file's entries, checking their names, sizes and Manifest against this Rail. */
class IBackupFileReaderImpl(
    private val context: Context,
    private val maxEntrySizeBytes: Long = BackupFileFormat.MAX_ENTRY_SIZE_BYTES,
    private val maxEntryCount: Int = BackupFileFormat.MAX_ENTRY_COUNT,
    private val maxTotalSizeBytes: Long = BackupFileFormat.MAX_TOTAL_SIZE_BYTES
) : IBackupFileReader {
    override fun read(input: InputStream, extractor: BackupEntryExtractor?): BackupFileRead {
        deleteStaleReadFiles()
        val spooledFile: File = createSpoolFile() ?: return BackupFileRead.Rejected(rejection = BackupRejection.NOT_A_BACKUP)
        try {
            val spoolRejection: BackupRejection? = spool(input = input, spooledFile = spooledFile)
            if (spoolRejection != null) return BackupFileRead.Rejected(rejection = spoolRejection)
            return readSpooled(spooledFile = spooledFile, extractor = extractor)
        } catch (exception: TruncatedBackupException) {
            Timber.w(exception, "Could not read the Backup file")
            return BackupFileRead.Rejected(rejection = BackupRejection.TRUNCATED)
        } finally {
            if (!spooledFile.delete() && spooledFile.exists()) Timber.w("Could not remove the Backup read file")
        }
    }

    /** Removes Backup read files a killed process left in the cache, so they cannot accumulate. */
    private fun deleteStaleReadFiles() {
        context.cacheDir.listFiles()
            .orEmpty()
            .filter { file -> file.name.startsWith(BACKUP_READ_FILE_PREFIX) }
            .forEach { file ->
                if (!file.delete()) Timber.w("Could not remove a stale Backup read file")
            }
    }

    /** A cache file for this read, or null when the cache cannot hold one. */
    private fun createSpoolFile(): File? = try {
        File.createTempFile(BACKUP_READ_FILE_PREFIX, BACKUP_READ_FILE_SUFFIX, context.cacheDir)
    } catch (exception: IOException) {
        Timber.w(exception, "Could not create a Backup read file")
        null
    }

    /**
     * Copies [input] into [spooledFile], because a zip's central directory can only be read from a
     * file, or returns why Rail rejects it. A foreign file is refused from its first bytes, before
     * the rest is copied.
     */
    private fun spool(input: InputStream, spooledFile: File): BackupRejection? {
        try {
            FileOutputStream(spooledFile).use { output ->
                val header: ByteArray = ByteArray(ZIP_SIGNATURE_SIZE)
                val headerCount: Int = input.readUpTo(buffer = header)
                if (!header.isZipSignature(count = headerCount)) return BackupRejection.NOT_A_BACKUP
                output.write(header, 0, headerCount)
                val contentLimit: Long = BackupFileFormat.MAX_FILE_SIZE_BYTES - headerCount
                if (input.copyToLimited(output = output, limit = contentLimit) == null) return BackupRejection.TOO_LARGE
            }
        } catch (exception: IOException) {
            Timber.w(exception, "Could not spool the Backup file")
            return if (spooledFile.length() == 0L) BackupRejection.NOT_A_BACKUP else BackupRejection.TRUNCATED
        }
        return null
    }

    /** Checks the spooled Backup file's end record, central directory, Manifest and entries, then extracts it. */
    private fun readSpooled(spooledFile: File, extractor: BackupEntryExtractor?): BackupFileRead {
        validateEndOfCentralDirectory(spooledFile = spooledFile)?.let { rejection ->
            return BackupFileRead.Rejected(rejection = rejection)
        }
        val zip: ZipFile = try {
            ZipFile(spooledFile)
        } catch (exception: IOException) {
            Timber.w(exception, "Could not open the Backup file")
            return BackupFileRead.Rejected(
                rejection = if (spooledFile.hasLocalFileHeader()) BackupRejection.TRUNCATED else BackupRejection.NOT_A_BACKUP
            )
        }
        return zip.use {
            val entries: List<ZipEntry> = zip.readEntries()
                ?: return@use BackupFileRead.Rejected(rejection = BackupRejection.TOO_LARGE)
            when (val validation: BackupValidation = validateBackup(zip = zip, entries = entries)) {
                is BackupValidation.Rejected -> BackupFileRead.Rejected(rejection = validation.rejection)

                is BackupValidation.Valid -> readValidatedBackup(
                    zip = zip,
                    entries = entries,
                    manifest = validation.manifest,
                    extractor = extractor
                )
            }
        }
    }

    /**
     * Checks the zip's end-of-central-directory record in [spooledFile] against the file itself, so
     * [ZipFile] never parses a central directory larger than Rail reads.
     */
    private fun validateEndOfCentralDirectory(spooledFile: File): BackupRejection? {
        val tail: ByteArray = spooledFile.readTail()
        val recordOffset: Int = tail.lastEndOfCentralDirectoryOffset()
            ?: return if (spooledFile.hasLocalFileHeader()) BackupRejection.TRUNCATED else BackupRejection.NOT_A_BACKUP
        val record: EndOfCentralDirectory = tail.readEndOfCentralDirectory(offset = recordOffset)
        if (record.entriesOnDisk > maxEntryCount || record.totalEntries > maxEntryCount) return BackupRejection.TOO_LARGE
        if (record.isZip64()) return BackupRejection.NOT_A_BACKUP
        if (record.diskNumber != 0 || record.centralDirectoryDiskNumber != 0) return BackupRejection.NOT_A_BACKUP
        if (record.entriesOnDisk != record.totalEntries) return BackupRejection.TRUNCATED
        if (record.centralDirectorySize < record.totalEntries.toLong() * MIN_CENTRAL_DIRECTORY_ENTRY_SIZE) {
            return BackupRejection.TRUNCATED
        }
        val recordEnd: Long = record.centralDirectoryOffset + record.centralDirectorySize +
            END_OF_CENTRAL_DIRECTORY_SIZE + record.commentLength
        if (recordEnd != spooledFile.length()) return BackupRejection.TRUNCATED
        return null
    }

    /** This zip's entries, or null when it holds more than the [maxEntryCount] Rail reads. */
    private fun ZipFile.readEntries(): List<ZipEntry>? {
        val listedEntries: List<ZipEntry> = entries().asSequence().take(n = maxEntryCount + 1).toList()
        return listedEntries.takeIf { entries -> entries.size <= maxEntryCount }
    }

    /** Checks the central directory and Manifest before Rail extracts anything, or says why it refuses the file. */
    private fun validateBackup(zip: ZipFile, entries: List<ZipEntry>): BackupValidation {
        validateEntries(entries = entries)?.let { rejection -> return BackupValidation.Rejected(rejection = rejection) }
        val manifestEntry: ZipEntry = entries.firstOrNull { entry -> entry.name == BackupFileFormat.MANIFEST_ENTRY }
            ?: return BackupValidation.Rejected(rejection = BackupRejection.NOT_A_BACKUP)
        val manifest: BackupManifest = readManifest(zip = zip, manifestEntry = manifestEntry)
            ?: return BackupValidation.Rejected(rejection = BackupRejection.MALFORMED_MANIFEST)
        if (manifest.formatVersion > BackupManifest.CURRENT_FORMAT_VERSION) {
            return BackupValidation.Rejected(rejection = BackupRejection.MADE_BY_NEWER_RAIL)
        }
        validateManifest(manifest = manifest, entries = entries)?.let { rejection ->
            return BackupValidation.Rejected(rejection = rejection)
        }
        return BackupValidation.Valid(manifest = manifest)
    }

    /** Checks every central-directory entry against the format and the size limits before Rail reads any entry. */
    private fun validateEntries(entries: List<ZipEntry>): BackupRejection? {
        if (entries.isEmpty()) return BackupRejection.NOT_A_BACKUP
        if (entries.map { entry -> entry.name }.toSet().size != entries.size) return BackupRejection.NOT_A_BACKUP
        val sizeBudget: BackupEntrySizeBudget = BackupEntrySizeBudget(
            maxEntrySizeBytes = maxEntrySizeBytes,
            maxTotalSizeBytes = maxTotalSizeBytes
        )
        for (entry: ZipEntry in entries) {
            val name: String = entry.name
            if (!name.isSafeEntryName()) return BackupRejection.UNSAFE_PATH
            if (!name.isBackupEntry()) return BackupRejection.NOT_A_BACKUP
            val sizeLimit: BackupEntrySizeLimit = sizeBudget.limitFor(entryName = name)
            if (entry.size < 0 || entry.size > sizeLimit.bytes) return sizeLimit.rejection
            if (entry.isCompressionBomb()) return BackupRejection.TOO_LARGE
            sizeBudget.recordDeclaredSize(size = entry.size)
        }
        return null
    }

    /**
     * Checks the Manifest against this Rail and that the Backup file holds every part a Restore
     * needs. The schema version comes from the build, never from the live database, so a preview
     * cannot reopen the database a Restore closed.
     */
    private fun validateManifest(manifest: BackupManifest, entries: List<ZipEntry>): BackupRejection? {
        if (!entries.hasRequiredEntries()) return BackupRejection.TRUNCATED
        if (manifest.databaseSchemaVersion > APP_DATABASE_SCHEMA_VERSION) return BackupRejection.MADE_BY_NEWER_RAIL
        if (manifest.databaseSchemaVersion < oldestRestorableSchemaVersion(APP_DATABASE_SCHEMA_VERSION)) {
            return BackupRejection.TOO_OLD_TO_RESTORE
        }
        if (manifest.formatVersion != BackupManifest.CURRENT_FORMAT_VERSION) return BackupRejection.MALFORMED_MANIFEST
        return null
    }

    /** Reads the Manifest entry [manifestEntry], or null when Rail cannot use its content. */
    private fun readManifest(zip: ZipFile, manifestEntry: ZipEntry): BackupManifest? {
        val manifestContent: ByteArrayOutputStream = ByteArrayOutputStream()
        val bytesRead: Long? = zip.readEntry(entry = manifestEntry, output = manifestContent, limit = manifestEntry.size)
        if (bytesRead == null) return null
        if (bytesRead < manifestEntry.size) throw TruncatedBackupException(cause = EOFException("The Manifest ended early"))
        return manifestContent.toByteArray().toString(Charsets.UTF_8).let(BackupManifest::fromJson)
    }

    /** Extracts a validated Backup file's entries, then reports what it holds. */
    private fun readValidatedBackup(
        zip: ZipFile,
        entries: List<ZipEntry>,
        manifest: BackupManifest,
        extractor: BackupEntryExtractor?
    ): BackupFileRead {
        val extractionRejection: BackupRejection? = extract(zip = zip, entries = entries, extractor = extractor)
        if (extractionRejection != null) return BackupFileRead.Rejected(rejection = extractionRejection)
        return BackupFileRead.Ready(databaseSchemaVersion = manifest.databaseSchemaVersion, preview = manifest.toPreview())
    }

    /** Writes every entry but the Manifest through [extractor], or returns why Rail rejects the Backup file. */
    private fun extract(zip: ZipFile, entries: List<ZipEntry>, extractor: BackupEntryExtractor?): BackupRejection? {
        if (extractor == null) return null
        for (entry: ZipEntry in entries) {
            if (entry.name == BackupFileFormat.MANIFEST_ENTRY) continue
            val entryOutput: OutputStream = extractor.open(entryName = entry.name) ?: continue
            entryOutput.use { output ->
                val rejection: BackupRejection? = if (entry.name == BackupFileFormat.DATABASE_ENTRY) {
                    zip.extractDatabaseEntry(entry = entry, output = output)
                } else {
                    zip.extractAssetEntry(entry = entry, output = output)
                }
                if (rejection != null) return rejection
            }
        }
        return null
    }

    /** Copies an asset [entry] into [output], or returns why Rail rejects it. */
    private fun ZipFile.extractAssetEntry(entry: ZipEntry, output: OutputStream): BackupRejection? =
        rejectionFor(bytesRead = readEntry(entry = entry, output = output, limit = entry.size), declaredSize = entry.size)

    /**
     * Copies the database [entry] into [output], stopping at the size its own SQLite header
     * declares, or returns why Rail rejects it. A valid header is checked before any page is
     * staged, so a small, highly compressed entry cannot fill staging with data its header does
     * not describe; an entry without one is bounded by its declared size as before.
     */
    private fun ZipFile.extractDatabaseEntry(entry: ZipEntry, output: OutputStream): BackupRejection? {
        val input: InputStream = readOrTruncated { getInputStream(entry) }
        return input.use { entryInput ->
            val header: ByteArray = ByteArray(SQLITE_HEADER_SIZE)
            val headerCount: Int = entryInput.readUpTo(header)
            val declaredSize: Long? = if (headerCount == SQLITE_HEADER_SIZE) header.sqliteDeclaredSize() else null
            val limit: Long = minOf(entry.size, declaredSize ?: entry.size)
            if (limit < headerCount) {
                output.write(header, 0, limit.toInt())
                return BackupRejection.ENTRY_TOO_LARGE
            }
            output.write(header, 0, headerCount)
            val bytesRead: Long? = entryInput.copyToLimited(output = output, limit = limit - headerCount)
            rejectionFor(bytesRead = bytesRead?.plus(headerCount), declaredSize = entry.size)
        }
    }

    /** Why a copy holding [bytesRead] of an entry that declares [declaredSize] is rejected, or null when it read it all. */
    private fun rejectionFor(bytesRead: Long?, declaredSize: Long): BackupRejection? = when {
        bytesRead == null -> BackupRejection.ENTRY_TOO_LARGE
        bytesRead < declaredSize -> BackupRejection.TRUNCATED
        else -> null
    }

    /**
     * Copies [entry] into [output] up to [limit] bytes, or returns null once it holds more. A zip
     * that ends or fails before its central directory says it would is a [TruncatedBackupException].
     */
    private fun ZipFile.readEntry(entry: ZipEntry, output: OutputStream, limit: Long): Long? {
        val input: InputStream = readOrTruncated { getInputStream(entry) }
        return input.use { entryInput -> entryInput.copyToLimited(output = output, limit = limit) }
    }
}

/** Whether a Backup file's central directory and Manifest are ones Rail can restore. */
private sealed interface BackupValidation {
    data class Valid(val manifest: BackupManifest) : BackupValidation

    data class Rejected(val rejection: BackupRejection) : BackupValidation
}

/** The values of a zip's end-of-central-directory record. */
private data class EndOfCentralDirectory(
    val diskNumber: Int,
    val centralDirectoryDiskNumber: Int,
    val entriesOnDisk: Int,
    val totalEntries: Int,
    val centralDirectorySize: Long,
    val centralDirectoryOffset: Long,
    val commentLength: Int
)

/** Whether this record marks a ZIP64 archive, which Rail's writer never produces. */
private fun EndOfCentralDirectory.isZip64(): Boolean = centralDirectorySize == ZIP64_SIZE || centralDirectoryOffset == ZIP64_SIZE

/** Runs a zip read, reporting its failure as a truncated Backup file. */
private inline fun <T> readOrTruncated(block: () -> T): T = try {
    block()
} catch (exception: IOException) {
    throw TruncatedBackupException(cause = exception)
}

/** A Backup file that ended or failed before its central directory said it would. */
private class TruncatedBackupException(cause: IOException) : IOException(cause)

/** Reads into [buffer] until it is full or this stream ends, returning how many bytes it read. */
private fun InputStream.readUpTo(buffer: ByteArray): Int {
    var total: Int = 0
    while (total < buffer.size) {
        val count: Int = read(buffer, total, buffer.size - total)
        if (count < 0) break
        total += count
    }
    return total
}

/**
 * Copies this stream into [output], writing at most [limit] bytes. Returns the bytes copied, or
 * null once the stream holds more than [limit]. A source read failure is a [TruncatedBackupException];
 * a failure writing [output] stays an [IOException].
 */
private fun InputStream.copyToLimited(output: OutputStream, limit: Long): Long? {
    val buffer: ByteArray = ByteArray(ENTRY_BUFFER_SIZE)
    var total: Long = 0
    while (true) {
        val count: Int = readOrTruncated { read(buffer) }
        if (count < 0) return total
        total += count
        if (total > limit) return null
        output.write(buffer, 0, count)
    }
}

/** The last bytes of this file, as much as an end-of-central-directory record and its comment can hold. */
private fun File.readTail(): ByteArray {
    val tailSize: Long = minOf(length(), (END_OF_CENTRAL_DIRECTORY_SIZE + MAX_ZIP_COMMENT_SIZE).toLong())
    val tail: ByteArray = ByteArray(tailSize.toInt())
    RandomAccessFile(this, "r").use { file ->
        file.seek(length() - tailSize)
        file.readFully(tail)
    }
    return tail
}

/** The offset of the last end-of-central-directory record whose comment reaches the end of this buffer. */
private fun ByteArray.lastEndOfCentralDirectoryOffset(): Int? {
    for (offset: Int in size - END_OF_CENTRAL_DIRECTORY_SIZE downTo 0) {
        if (!hasSignature(offset = offset, signature = END_OF_CENTRAL_DIRECTORY_SIGNATURE)) continue
        if (readEndOfCentralDirectory(offset = offset).commentLength == size - offset - END_OF_CENTRAL_DIRECTORY_SIZE) {
            return offset
        }
    }
    return null
}

/** Reads the end-of-central-directory record at [offset]. */
private fun ByteArray.readEndOfCentralDirectory(offset: Int): EndOfCentralDirectory {
    val fields: ByteBuffer = ByteBuffer.wrap(this).order(ByteOrder.LITTLE_ENDIAN)
    fields.position(offset + ZIP_SIGNATURE_SIZE)
    return EndOfCentralDirectory(
        diskNumber = fields.short.toInt() and UNSIGNED_SHORT_MASK,
        centralDirectoryDiskNumber = fields.short.toInt() and UNSIGNED_SHORT_MASK,
        entriesOnDisk = fields.short.toInt() and UNSIGNED_SHORT_MASK,
        totalEntries = fields.short.toInt() and UNSIGNED_SHORT_MASK,
        centralDirectorySize = fields.int.toLong() and UNSIGNED_INT_MASK,
        centralDirectoryOffset = fields.int.toLong() and UNSIGNED_INT_MASK,
        commentLength = fields.short.toInt() and UNSIGNED_SHORT_MASK
    )
}

/** Whether this buffer holds [signature] at [offset]. */
private fun ByteArray.hasSignature(offset: Int, signature: ByteArray): Boolean = offset >= 0 &&
    offset + signature.size <= size &&
    signature.indices.all { index -> this[offset + index] == signature[index] }

/** Whether this buffer starts with SQLite's database header. */
private fun ByteArray.hasSqliteHeader(): Boolean = hasSignature(offset = 0, signature = SQLITE_HEADER_SIGNATURE)

/**
 * The database size this SQLite header declares, or null when its page size, page count or change
 * counter is unusable, so the caller falls back to the entry's declared size.
 */
private fun ByteArray.sqliteDeclaredSize(): Long? {
    if (!hasSqliteHeader()) return null
    val fields: ByteBuffer = ByteBuffer.wrap(this).order(ByteOrder.BIG_ENDIAN)
    val rawPageSize: Int = fields.getShort(SQLITE_PAGE_SIZE_OFFSET).toInt() and UNSIGNED_SHORT_MASK
    val pageSize: Int = if (rawPageSize == SQLITE_ONE_BYTE_PAGE_SIZE_MARKER) SQLITE_MAX_PAGE_SIZE else rawPageSize
    if (pageSize < SQLITE_MIN_PAGE_SIZE || pageSize > SQLITE_MAX_PAGE_SIZE || pageSize and (pageSize - 1) != 0) return null
    if (fields.getInt(SQLITE_CHANGE_COUNTER_OFFSET) != fields.getInt(SQLITE_VERSION_VALID_FOR_OFFSET)) return null
    val pageCount: Long = fields.getInt(SQLITE_PAGE_COUNT_OFFSET).toLong() and UNSIGNED_INT_MASK
    if (pageCount == 0L) return null
    return pageSize.toLong() * pageCount
}

/** Whether these first bytes start a zip: a local file header or an empty zip's end record. */
private fun ByteArray.isZipSignature(count: Int): Boolean = count == ZIP_SIGNATURE_SIZE &&
    (
        hasSignature(offset = 0, signature = LOCAL_FILE_HEADER_SIGNATURE) ||
            hasSignature(offset = 0, signature = END_OF_CENTRAL_DIRECTORY_SIGNATURE)
        )

/** Whether this file starts like a zip, so a read failure means it was truncated rather than foreign. */
private fun File.hasLocalFileHeader(): Boolean = inputStream().use { input ->
    val header: ByteArray = ByteArray(LOCAL_FILE_HEADER_SIGNATURE.size)
    val count: Int = input.read(header)
    count == header.size && header.hasSignature(offset = 0, signature = LOCAL_FILE_HEADER_SIGNATURE)
}

/** Whether this entry declares far more content than its compressed bytes could hold. */
private fun ZipEntry.isCompressionBomb(): Boolean = size > 0 &&
    (compressedSize <= 0 || size > compressedSize * compressionRatioLimit())

/** The most uncompressed bytes this entry may hold for each compressed byte, by entry kind. */
private fun ZipEntry.compressionRatioLimit(): Long = if (name == BackupFileFormat.DATABASE_ENTRY) {
    BackupFileFormat.MAX_DATABASE_COMPRESSION_RATIO
} else {
    BackupFileFormat.MAX_COMPRESSION_RATIO
}

/** Whether every part a Restore needs is among these entries. */
private fun List<ZipEntry>.hasRequiredEntries(): Boolean {
    val names: List<String> = map { entry -> entry.name }
    return BackupFileFormat.DATABASE_ENTRY in names &&
        names.any { name -> name.startsWith(BackupAssetDirectory.ICONS.entryPrefix) } &&
        names.any { name -> name.startsWith(BackupAssetDirectory.FONTS.entryPrefix) }
}

/** The bytes a Backup file's entries declare so far, checked against its per-entry and total limits. */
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

    fun recordDeclaredSize(size: Long) {
        totalEntryBytes += size
    }
}

/** The most bytes one Backup file entry may hold, and why Rail rejects an entry that holds more. */
private data class BackupEntrySizeLimit(val bytes: Long, val rejection: BackupRejection)

/** Whether this entry name stays inside the Backup file instead of escaping it. */
private fun String.isSafeEntryName(): Boolean {
    if (isEmpty() || startsWith('/') || contains('\\')) return false
    val withoutTrailingSlash: String = removeSuffix("/")
    if (withoutTrailingSlash.isEmpty()) return false
    val segments: List<String> = withoutTrailingSlash.split('/')
    if (segments.any { segment -> segment.isEmpty() || segment == ".." || segment.any { character -> character.isISOControl() } }) {
        return false
    }
    return !WINDOWS_DRIVE_PREFIX.matches(segments.first())
}

/** Whether this entry name is a part a Backup file may hold. */
private fun String.isBackupEntry(): Boolean = this == BackupFileFormat.MANIFEST_ENTRY ||
    this == BackupFileFormat.DATABASE_ENTRY ||
    startsWith(BackupAssetDirectory.ICONS.entryPrefix) ||
    startsWith(BackupAssetDirectory.FONTS.entryPrefix)
