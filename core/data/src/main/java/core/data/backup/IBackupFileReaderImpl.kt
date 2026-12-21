package core.data.backup

import android.content.Context
import core.data.files.CacheFiles
import core.data.files.PRIVATE_FILE_TEMP_SUFFIX
import core.data.files.TruncatedZipException
import core.data.files.UNSIGNED_INT_MASK
import core.data.files.UNSIGNED_SHORT_MASK
import core.data.files.ZipArchive
import core.data.files.ZipArchiveReader
import core.data.files.ZipEntryLimits
import core.data.files.ZipFormat
import core.data.files.ZipOpenResult
import core.data.files.ZipReadLog
import core.data.files.ZipRejection
import core.data.files.copyToLimited
import core.data.files.hasSignature
import core.data.files.readUpTo
import core.data.files.zipRejectionFor
import core.data.room.APP_DATABASE_SCHEMA_VERSION
import core.data.wallpapers.WALLPAPER_STORED_MAX_BYTES
import core.data.wallpapers.isSafeThemeWallpaperFileName
import core.data.wallpapers.isUsableWallpaperFile
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.locks.Lock
import java.util.concurrent.locks.ReentrantLock
import java.util.zip.ZipEntry
import kotlin.concurrent.withLock
import timber.log.Timber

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

internal const val BACKUP_WALLPAPER_VALIDATION_FILE_PREFIX: String = "rail-backup-wallpaper-"

/** Reads a Backup file's entries, checking their names, sizes and Manifest against this Rail. */
class IBackupFileReaderImpl internal constructor(
    private val context: Context,
    private val maxEntrySizeBytes: Long,
    maxEntryCount: Int,
    private val maxTotalSizeBytes: Long,
    private val wallpaperValidationLock: Lock
) : IBackupFileReader {
    constructor(
        context: Context,
        maxEntrySizeBytes: Long = BackupFileFormat.MAX_ENTRY_SIZE_BYTES,
        maxEntryCount: Int = BackupFileFormat.MAX_ENTRY_COUNT,
        maxTotalSizeBytes: Long = BackupFileFormat.MAX_TOTAL_SIZE_BYTES
    ) : this(
        context = context,
        maxEntrySizeBytes = maxEntrySizeBytes,
        maxEntryCount = maxEntryCount,
        maxTotalSizeBytes = maxTotalSizeBytes,
        wallpaperValidationLock = ReentrantLock()
    )

    private val archiveReader: ZipArchiveReader = ZipArchiveReader(
        context = context,
        readFilePrefix = BACKUP_READ_FILE_PREFIX,
        maxFileSizeBytes = BackupFileFormat.MAX_FILE_SIZE_BYTES,
        maxEntryCount = maxEntryCount,
        log = ZipReadLog(formatName = "Backup", includesCause = true)
    )

    override fun read(input: InputStream, extractor: BackupEntryExtractor?): BackupFileRead = try {
        when (val open: ZipOpenResult = archiveReader.open(input = input)) {
            is ZipOpenResult.Rejected -> BackupFileRead.Rejected(rejection = open.rejection.toBackupRejection())
            is ZipOpenResult.Ready -> open.archive.use { archive -> readArchive(archive = archive, extractor = extractor) }
        }
    } catch (exception: TruncatedZipException) {
        Timber.w(exception, "Could not read the Backup file")
        BackupFileRead.Rejected(rejection = BackupRejection.TRUNCATED)
    }

    /** Checks the central directory, Manifest and entries, then extracts the archive. */
    private fun readArchive(archive: ZipArchive, extractor: BackupEntryExtractor?): BackupFileRead {
        val entries: List<ZipEntry> = archive.entries
        when (val validation: BackupValidation = validateBackup(archive = archive, entries = entries)) {
            is BackupValidation.Rejected -> return BackupFileRead.Rejected(rejection = validation.rejection)

            is BackupValidation.Valid -> return readValidatedBackup(
                archive = archive,
                entries = entries,
                manifest = validation.manifest,
                extractor = extractor
            )
        }
    }

    /** Checks the central directory and Manifest before Rail extracts anything, or says why it refuses the file. */
    private fun validateBackup(archive: ZipArchive, entries: List<ZipEntry>): BackupValidation {
        validateEntries(entries = entries)?.let { rejection -> return BackupValidation.Rejected(rejection = rejection) }
        val manifestEntry: ZipEntry = entries.firstOrNull { entry -> entry.name == ZipFormat.MANIFEST_ENTRY }
            ?: return BackupValidation.Rejected(rejection = BackupRejection.NOT_A_BACKUP)
        val manifest: BackupManifest = readManifest(archive = archive, manifestEntry = manifestEntry)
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
        val limits: ZipEntryLimits = ZipEntryLimits(
            maxEntrySizeBytes = maxEntrySizeBytes,
            maxTotalSizeBytes = maxTotalSizeBytes,
            maxManifestSizeBytes = ZipFormat.MAX_MANIFEST_SIZE_BYTES,
            manifestEntryName = ZipFormat.MANIFEST_ENTRY,
            compressionRatioLimitFor = { entryName ->
                if (entryName == BackupFileFormat.DATABASE_ENTRY) {
                    BackupFileFormat.MAX_DATABASE_COMPRESSION_RATIO
                } else {
                    ZipFormat.MAX_COMPRESSION_RATIO
                }
            }
        )
        return limits.validate(entries = entries) { name: String ->
            name.isBackupEntry(formatVersion = BackupManifest.CURRENT_FORMAT_VERSION)
        }?.toBackupRejection()
    }

    /** Checks wallpaper entry names stay direct safe file names and declared sizes stay within Rail's stored limit. */
    private fun validateWallpaperEntries(entries: List<ZipEntry>): BackupRejection? {
        val prefix: String = BackupAssetDirectory.WALLPAPERS.entryPrefix
        for (entry: ZipEntry in entries) {
            val entryName: String = entry.name
            if (!entryName.startsWith(prefix)) continue
            val relativeName: String = entryName.removePrefix(prefix)
            if (relativeName.isEmpty()) continue
            if (!isSafeThemeWallpaperFileName(name = relativeName)) return BackupRejection.UNSAFE_PATH
            if (entry.size > WALLPAPER_STORED_MAX_BYTES) return BackupRejection.ENTRY_TOO_LARGE
        }
        return null
    }

    /**
     * Checks the Manifest against this Rail and that the Backup file holds every part a Restore
     * needs. The schema version comes from the build, never from the live database, so a preview
     * cannot reopen the database a Restore closed.
     */
    private fun validateManifest(manifest: BackupManifest, entries: List<ZipEntry>): BackupRejection? {
        if (entries.any { entry: ZipEntry -> !entry.name.isBackupEntry(formatVersion = manifest.formatVersion) }) {
            return BackupRejection.NOT_A_BACKUP
        }
        validateWallpaperEntries(entries = entries)?.let { rejection: BackupRejection -> return rejection }
        if (!entries.hasRequiredEntries(formatVersion = manifest.formatVersion)) return BackupRejection.TRUNCATED
        if (manifest.databaseSchemaVersion > APP_DATABASE_SCHEMA_VERSION) return BackupRejection.MADE_BY_NEWER_RAIL
        if (manifest.databaseSchemaVersion < oldestRestorableSchemaVersion(APP_DATABASE_SCHEMA_VERSION)) {
            return BackupRejection.TOO_OLD_TO_RESTORE
        }
        return null
    }

    /** Reads the Manifest entry [manifestEntry], or null when Rail cannot use its content. */
    private fun readManifest(archive: ZipArchive, manifestEntry: ZipEntry): BackupManifest? {
        val manifestContent: ByteArrayOutputStream = ByteArrayOutputStream()
        val bytesRead: Long? = archive.copyEntry(entry = manifestEntry, output = manifestContent, limit = manifestEntry.size)
        if (bytesRead == null) return null
        if (bytesRead < manifestEntry.size) throw TruncatedZipException(cause = EOFException("The Manifest ended early"))
        return manifestContent.toByteArray().toString(Charsets.UTF_8).let(BackupManifest::fromJson)
    }

    /** Extracts a validated Backup file's entries, then reports what it holds. */
    private fun readValidatedBackup(
        archive: ZipArchive,
        entries: List<ZipEntry>,
        manifest: BackupManifest,
        extractor: BackupEntryExtractor?
    ): BackupFileRead {
        validateWallpaperContents(archive = archive, entries = entries)?.let { rejection: BackupRejection ->
            return BackupFileRead.Rejected(rejection = rejection)
        }
        val extractionRejection: BackupRejection? = extract(archive = archive, entries = entries, extractor = extractor)
        if (extractionRejection != null) return BackupFileRead.Rejected(rejection = extractionRejection)
        return BackupFileRead.Ready(databaseSchemaVersion = manifest.databaseSchemaVersion, preview = manifest.toPreview())
    }

    /** Streams each wallpaper entry to a private cache file and checks it is a complete JPEG within the stored limits. */
    private fun validateWallpaperContents(archive: ZipArchive, entries: List<ZipEntry>): BackupRejection? {
        val prefix: String = BackupAssetDirectory.WALLPAPERS.entryPrefix
        val wallpaperEntries: List<ZipEntry> = entries.filter { entry: ZipEntry ->
            entry.name.startsWith(prefix) && !entry.isDirectory
        }
        return wallpaperValidationLock.withLock {
            CacheFiles.deleteStaleEntries(
                directory = context.cacheDir,
                namePrefix = BACKUP_WALLPAPER_VALIDATION_FILE_PREFIX,
                onDeleteFailed = { Timber.w("Could not remove a stale Backup wallpaper validation file") }
            )
            validateWallpaperContentEntries(archive = archive, wallpaperEntries = wallpaperEntries)
        }
    }

    private fun validateWallpaperContentEntries(archive: ZipArchive, wallpaperEntries: List<ZipEntry>): BackupRejection? {
        for (entry: ZipEntry in wallpaperEntries) {
            val validationFile: File = File.createTempFile(
                BACKUP_WALLPAPER_VALIDATION_FILE_PREFIX,
                PRIVATE_FILE_TEMP_SUFFIX,
                context.cacheDir
            )
            try {
                val bytesRead: Long? = FileOutputStream(validationFile).use { output: FileOutputStream ->
                    archive.copyEntry(entry = entry, output = output, limit = entry.size)
                }
                zipRejectionFor(bytesRead = bytesRead, declaredSize = entry.size)?.let { rejection: ZipRejection ->
                    return rejection.toBackupRejection()
                }
                if (!isUsableWallpaperFile(file = validationFile)) return BackupRejection.UNLOADABLE_WALLPAPER
            } finally {
                CacheFiles.deleteEntry(
                    entry = validationFile,
                    onDeleteFailed = { Timber.w("Could not remove a Backup wallpaper validation file") }
                )
            }
        }
        return null
    }

    /** Writes every entry but the Manifest through [extractor], or returns why Rail rejects the Backup file. */
    private fun extract(archive: ZipArchive, entries: List<ZipEntry>, extractor: BackupEntryExtractor?): BackupRejection? {
        if (extractor == null) return null
        for (entry: ZipEntry in entries) {
            if (entry.name == ZipFormat.MANIFEST_ENTRY) continue
            val entryOutput: OutputStream = extractor.open(entryName = entry.name) ?: continue
            entryOutput.use { output ->
                val rejection: BackupRejection? = if (entry.name == BackupFileFormat.DATABASE_ENTRY) {
                    archive.extractDatabaseEntry(entry = entry, output = output)
                } else {
                    archive.extractEntry(entry = entry, output = output)?.toBackupRejection()
                }
                if (rejection != null) return rejection
            }
        }
        return null
    }

    /**
     * Copies the database [entry] into [output], stopping at the size its own SQLite header
     * declares, or returns why Rail rejects it. A valid header is checked before any page is
     * staged, so a small, highly compressed entry cannot fill staging with data its header does
     * not describe; an entry without one is bounded by its declared size as before.
     */
    private fun ZipArchive.extractDatabaseEntry(entry: ZipEntry, output: OutputStream): BackupRejection? {
        val input: InputStream = openEntry(entry = entry)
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
            zipRejectionFor(bytesRead = bytesRead?.plus(headerCount), declaredSize = entry.size)?.toBackupRejection()
        }
    }
}

/** Whether a Backup file's central directory and Manifest are ones Rail can restore. */
private sealed interface BackupValidation {
    data class Valid(val manifest: BackupManifest) : BackupValidation

    data class Rejected(val rejection: BackupRejection) : BackupValidation
}

/** Converts a shared zip rejection into why Rail refused a Backup file. */
private fun ZipRejection.toBackupRejection(): BackupRejection = when (this) {
    ZipRejection.NOT_A_ZIP -> BackupRejection.NOT_A_BACKUP
    ZipRejection.UNSAFE_PATH -> BackupRejection.UNSAFE_PATH
    ZipRejection.ENTRY_TOO_LARGE -> BackupRejection.ENTRY_TOO_LARGE
    ZipRejection.TOO_LARGE -> BackupRejection.TOO_LARGE
    ZipRejection.TRUNCATED -> BackupRejection.TRUNCATED
}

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

/** Whether every part a Restore of [formatVersion] needs is among these entries. */
private fun List<ZipEntry>.hasRequiredEntries(formatVersion: Int): Boolean {
    val names: List<String> = map { entry: ZipEntry -> entry.name }
    val presentAssets: Set<BackupAssetDirectory> = names
        .mapNotNull { name: String -> BackupAssetDirectory.forEntryName(entryName = name) }
        .toSet()
    return BackupFileFormat.DATABASE_ENTRY in names &&
        BackupAssetDirectory.entries
            .filter { asset: BackupAssetDirectory -> asset.introducedInFormatVersion <= formatVersion }
            .all { asset: BackupAssetDirectory -> asset in presentAssets }
}

/** Whether this entry name is a part a Backup file of [formatVersion] may hold. */
private fun String.isBackupEntry(formatVersion: Int): Boolean = this == ZipFormat.MANIFEST_ENTRY ||
    this == BackupFileFormat.DATABASE_ENTRY ||
    BackupAssetDirectory.forEntryName(entryName = this)?.let { asset: BackupAssetDirectory ->
        asset.introducedInFormatVersion <= formatVersion
    } == true
