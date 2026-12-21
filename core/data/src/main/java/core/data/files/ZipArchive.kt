package core.data.files

import android.content.Context
import java.io.Closeable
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
private const val MAX_ZIP_COMMENT_SIZE: Int = 0xFFFF
private const val ZIP64_SIZE: Long = 0xFFFFFFFFL
private val WINDOWS_DRIVE_PREFIX: Regex = Regex("^[A-Za-z]:")
private val LOCAL_FILE_HEADER_SIGNATURE: ByteArray = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
private val END_OF_CENTRAL_DIRECTORY_SIGNATURE: ByteArray = byteArrayOf(0x50, 0x4B, 0x05, 0x06)

/** Logs a zip reader's warnings with its format's wording, attaching causes only when safe for it. */
internal class ZipReadLog(private val formatName: String, private val includesCause: Boolean) {
    fun staleFileDeleteFailed() = log(message = "Could not remove a stale $formatName read file")

    fun createFailed(cause: Throwable) = log(message = "Could not create a $formatName read file", cause = cause)

    fun spoolFailed(cause: Throwable) = log(message = "Could not spool the $formatName file", cause = cause)

    fun openFailed(cause: Throwable) = log(message = "Could not open the $formatName file", cause = cause)

    fun fileDeleteFailed() = log(message = "Could not remove the $formatName read file")

    private fun log(message: String, cause: Throwable? = null) {
        if (includesCause && cause != null) {
            Timber.w(cause, message)
        } else {
            Timber.w(message)
        }
    }
}

/** The zip record sizes and the limits Backup files and Theme files share. */
internal object ZipFormat {
    const val SIGNATURE_SIZE: Int = 4
    const val LOCAL_FILE_HEADER_SIZE: Int = 30
    const val END_OF_CENTRAL_DIRECTORY_SIZE: Int = 22
    const val CENTRAL_DIRECTORY_ENTRY_HEADER_SIZE: Int = 46

    /** The entry that holds the Manifest of a Backup file or Theme file. */
    const val MANIFEST_ENTRY: String = "manifest.json"

    /** The most uncompressed bytes a Manifest may hold. */
    const val MAX_MANIFEST_SIZE_BYTES: Long = 1024L * 1024L

    /** The most uncompressed bytes Rail reads for each compressed byte of an entry without a tighter bound. */
    const val MAX_COMPRESSION_RATIO: Long = 200L
}

/** Why Rail refused a zip while reading or validating it. */
internal enum class ZipRejection {
    NOT_A_ZIP,
    UNSAFE_PATH,
    ENTRY_TOO_LARGE,
    TOO_LARGE,
    TRUNCATED
}

/** The result of spooling, checking and opening a zip, leaving no read file behind when refused. */
internal sealed interface ZipOpenResult {
    class Ready(val archive: ZipArchive) : ZipOpenResult

    data class Rejected(val rejection: ZipRejection) : ZipOpenResult
}

/**
 * Spools a stream into a cache file so a zip's central directory can be read, validates its end
 * record before [ZipFile] parses anything, and opens it within [maxFileSizeBytes] and
 * [maxEntryCount]. A read file a killed process left behind is removed before each read, never one
 * another read is still using.
 */
internal class ZipArchiveReader(
    private val context: Context,
    private val readFilePrefix: String,
    private val maxFileSizeBytes: Long,
    private val maxEntryCount: Int,
    private val log: ZipReadLog
) {
    private val activeFiles: ActiveReadFiles = ActiveReadFiles(
        directory = context.cacheDir,
        namePrefix = readFilePrefix,
        onDeleteFailed = { log.fileDeleteFailed() }
    )

    fun open(input: InputStream): ZipOpenResult {
        deleteStaleReadFiles()
        val spooledFile: File = createSpoolFile() ?: return ZipOpenResult.Rejected(rejection = ZipRejection.NOT_A_ZIP)
        var archive: ZipArchive? = null
        try {
            spool(input = input, spooledFile = spooledFile)?.let { rejection ->
                return ZipOpenResult.Rejected(rejection = rejection)
            }
            validateEndOfCentralDirectory(spooledFile = spooledFile)?.let { rejection ->
                return ZipOpenResult.Rejected(rejection = rejection)
            }
            val zip: ZipFile = try {
                ZipFile(spooledFile)
            } catch (exception: IOException) {
                log.openFailed(cause = exception)
                return ZipOpenResult.Rejected(
                    rejection = if (spooledFile.hasLocalFileHeader()) ZipRejection.TRUNCATED else ZipRejection.NOT_A_ZIP
                )
            }
            val entries: List<ZipEntry>? = zip.readEntries()
            if (entries == null) {
                zip.close()
                return ZipOpenResult.Rejected(rejection = ZipRejection.TOO_LARGE)
            }
            archive = ZipArchive(zip = zip, entries = entries, onClosed = { activeFiles.delete(file = spooledFile) })
            return ZipOpenResult.Ready(archive = archive)
        } finally {
            if (archive == null) activeFiles.delete(file = spooledFile)
        }
    }

    private fun deleteStaleReadFiles() {
        CacheFiles.deleteStaleEntries(
            directory = context.cacheDir,
            namePrefix = readFilePrefix,
            isActive = { file: File -> file in activeFiles },
            onDeleteFailed = { log.staleFileDeleteFailed() }
        )
    }

    private fun createSpoolFile(): File? {
        val spooledFile: File = activeFiles.reserve()
        return try {
            spooledFile.apply { createNewFile() }
        } catch (exception: IOException) {
            log.createFailed(cause = exception)
            activeFiles.delete(file = spooledFile)
            null
        }
    }

    /**
     * Copies [input] into [spooledFile], or returns why Rail rejects it. A foreign file is
     * refused from its first bytes, before the rest is copied.
     */
    private fun spool(input: InputStream, spooledFile: File): ZipRejection? {
        try {
            FileOutputStream(spooledFile).use { output ->
                val header: ByteArray = ByteArray(ZipFormat.SIGNATURE_SIZE)
                val headerCount: Int = input.readUpTo(buffer = header)
                if (!header.isZipSignature(count = headerCount)) return ZipRejection.NOT_A_ZIP
                output.write(header, 0, headerCount)
                val contentLimit: Long = maxFileSizeBytes - headerCount
                if (input.copyToLimited(output = output, limit = contentLimit) == null) return ZipRejection.TOO_LARGE
            }
        } catch (exception: IOException) {
            log.spoolFailed(cause = exception)
            return if (spooledFile.length() == 0L) ZipRejection.NOT_A_ZIP else ZipRejection.TRUNCATED
        }
        return null
    }

    private fun validateEndOfCentralDirectory(spooledFile: File): ZipRejection? {
        val tail: ByteArray = spooledFile.readTail()
        val recordOffset: Int = tail.lastEndOfCentralDirectoryOffset()
            ?: return if (spooledFile.hasLocalFileHeader()) ZipRejection.TRUNCATED else ZipRejection.NOT_A_ZIP
        val record: EndOfCentralDirectory = tail.readEndOfCentralDirectory(offset = recordOffset)
        if (record.entriesOnDisk > maxEntryCount || record.totalEntries > maxEntryCount) return ZipRejection.TOO_LARGE
        if (record.isZip64()) return ZipRejection.NOT_A_ZIP
        if (record.diskNumber != 0 || record.centralDirectoryDiskNumber != 0) return ZipRejection.NOT_A_ZIP
        if (record.entriesOnDisk != record.totalEntries) return ZipRejection.TRUNCATED
        if (record.centralDirectorySize < record.totalEntries.toLong() * ZipFormat.CENTRAL_DIRECTORY_ENTRY_HEADER_SIZE) {
            return ZipRejection.TRUNCATED
        }
        val recordEnd: Long = record.centralDirectoryOffset + record.centralDirectorySize +
            ZipFormat.END_OF_CENTRAL_DIRECTORY_SIZE + record.commentLength
        if (recordEnd != spooledFile.length()) return ZipRejection.TRUNCATED
        return null
    }

    private fun ZipFile.readEntries(): List<ZipEntry>? {
        val listedEntries: List<ZipEntry> = entries().asSequence().take(n = maxEntryCount + 1).toList()
        return listedEntries.takeIf { entries -> entries.size <= maxEntryCount }
    }
}

/** A validated, open zip whose spooled read file is removed when it closes. */
internal class ZipArchive internal constructor(private val zip: ZipFile, val entries: List<ZipEntry>, private val onClosed: () -> Unit) :
    Closeable {
    /** Copies [entry] into [output] up to its declared size, reporting a short or overlong entry. */
    fun extractEntry(entry: ZipEntry, output: OutputStream): ZipRejection? {
        val bytesRead: Long? = copyEntry(entry = entry, output = output, limit = entry.size)
        return zipRejectionFor(bytesRead = bytesRead, declaredSize = entry.size)
    }

    /** Opens [entry]'s stream, reporting a read failure before any byte as a truncated zip. */
    fun openEntry(entry: ZipEntry): InputStream = readOrTruncated { zip.getInputStream(entry) }

    /** Copies [entry] into [output] at most [limit] bytes, returning the bytes copied or null once it holds more. */
    fun copyEntry(entry: ZipEntry, output: OutputStream, limit: Long): Long? =
        openEntry(entry = entry).use { input -> input.copyToLimited(output = output, limit = limit) }

    override fun close() {
        try {
            zip.close()
        } finally {
            onClosed()
        }
    }
}

/** Why a copy holding [bytesRead] of an entry that declares [declaredSize] is rejected, or null when it read it all. */
internal fun zipRejectionFor(bytesRead: Long?, declaredSize: Long): ZipRejection? = when {
    bytesRead == null -> ZipRejection.ENTRY_TOO_LARGE
    bytesRead < declaredSize -> ZipRejection.TRUNCATED
    else -> null
}

/** The per-entry and total size limits and compression bounds entries are validated against. */
internal class ZipEntryLimits(
    private val maxEntrySizeBytes: Long,
    private val maxTotalSizeBytes: Long,
    private val maxManifestSizeBytes: Long,
    private val manifestEntryName: String,
    private val compressionRatioLimitFor: (String) -> Long
) {
    /** Checks entries against the archive's names, per-entry and total limits before any entry is read. */
    fun validate(entries: List<ZipEntry>, isAllowedEntryName: (String) -> Boolean): ZipRejection? {
        if (entries.isEmpty()) return ZipRejection.NOT_A_ZIP
        if (entries.map { entry -> entry.name }.toSet().size != entries.size) return ZipRejection.NOT_A_ZIP
        val sizeBudget: ZipEntrySizeBudget = ZipEntrySizeBudget(
            maxEntrySizeBytes = maxEntrySizeBytes,
            maxTotalSizeBytes = maxTotalSizeBytes,
            maxManifestSizeBytes = maxManifestSizeBytes,
            manifestEntryName = manifestEntryName
        )
        for (entry: ZipEntry in entries) {
            val name: String = entry.name
            if (!name.isSafeEntryName()) return ZipRejection.UNSAFE_PATH
            if (!isAllowedEntryName(name)) return ZipRejection.NOT_A_ZIP
            val sizeLimit: ZipEntrySizeLimit = sizeBudget.limitFor(entryName = name)
            if (entry.size < 0 || entry.size > sizeLimit.bytes) return sizeLimit.rejection
            val ratioLimit: Long = compressionRatioLimitFor(name)
            if (entry.isCompressionBomb(ratioLimit = ratioLimit)) return ZipRejection.TOO_LARGE
            sizeBudget.recordDeclaredSize(size = entry.size)
        }
        return null
    }
}

/** The bytes entries declare so far, checked against the per-entry, Manifest and total limits. */
private class ZipEntrySizeBudget(
    private val maxEntrySizeBytes: Long,
    private val maxTotalSizeBytes: Long,
    private val maxManifestSizeBytes: Long,
    private val manifestEntryName: String
) {
    private var totalEntryBytes: Long = 0L

    fun limitFor(entryName: String): ZipEntrySizeLimit {
        val entrySizeLimit: Long = if (entryName == manifestEntryName) maxManifestSizeBytes else maxEntrySizeBytes
        val remainingTotalSize: Long = maxTotalSizeBytes - totalEntryBytes
        return ZipEntrySizeLimit(
            bytes = minOf(entrySizeLimit, remainingTotalSize),
            rejection = if (entrySizeLimit <= remainingTotalSize) ZipRejection.ENTRY_TOO_LARGE else ZipRejection.TOO_LARGE
        )
    }

    fun recordDeclaredSize(size: Long) {
        totalEntryBytes += size
    }
}

private data class ZipEntrySizeLimit(val bytes: Long, val rejection: ZipRejection)

private fun ZipEntry.isCompressionBomb(ratioLimit: Long): Boolean = size > 0 &&
    (compressedSize <= 0 || size > compressedSize * ratioLimit)

/** Whether this entry name stays inside the zip instead of escaping it. */
internal fun String.isSafeEntryName(): Boolean {
    if (isEmpty() || startsWith('/') || contains('\\')) return false
    val withoutTrailingSlash: String = removeSuffix("/")
    if (withoutTrailingSlash.isEmpty()) return false
    val segments: List<String> = withoutTrailingSlash.split('/')
    if (segments.any { segment -> segment.isEmpty() || segment == ".." || segment.any { character -> character.isISOControl() } }) {
        return false
    }
    return !WINDOWS_DRIVE_PREFIX.matches(segments.first())
}

/** A zip that ended or failed before its central directory said it would. */
internal class TruncatedZipException(cause: IOException) : IOException(cause)

/** Runs a zip read, reporting its failure as a truncated zip. */
internal inline fun <T> readOrTruncated(block: () -> T): T = try {
    block()
} catch (exception: IOException) {
    throw TruncatedZipException(cause = exception)
}

/**
 * Copies this stream into [output], writing at most [limit] bytes. Returns the bytes copied, or
 * null once the stream holds more than [limit]. A source read failure is a [TruncatedZipException];
 * a failure writing [output] stays an [IOException].
 */
internal fun InputStream.copyToLimited(output: OutputStream, limit: Long): Long? {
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

/** Reads into [buffer] until it is full or this stream ends, returning how many bytes it read. */
internal fun InputStream.readUpTo(buffer: ByteArray): Int {
    var total: Int = 0
    while (total < buffer.size) {
        val count: Int = read(buffer, total, buffer.size - total)
        if (count < 0) break
        total += count
    }
    return total
}

private data class EndOfCentralDirectory(
    val diskNumber: Int,
    val centralDirectoryDiskNumber: Int,
    val entriesOnDisk: Int,
    val totalEntries: Int,
    val centralDirectorySize: Long,
    val centralDirectoryOffset: Long,
    val commentLength: Int
)

private fun EndOfCentralDirectory.isZip64(): Boolean = centralDirectorySize == ZIP64_SIZE || centralDirectoryOffset == ZIP64_SIZE

private fun File.readTail(): ByteArray {
    val tailSize: Long = minOf(length(), (ZipFormat.END_OF_CENTRAL_DIRECTORY_SIZE + MAX_ZIP_COMMENT_SIZE).toLong())
    val tail: ByteArray = ByteArray(tailSize.toInt())
    RandomAccessFile(this, "r").use { file ->
        file.seek(length() - tailSize)
        file.readFully(tail)
    }
    return tail
}

private fun ByteArray.lastEndOfCentralDirectoryOffset(): Int? {
    for (offset: Int in size - ZipFormat.END_OF_CENTRAL_DIRECTORY_SIZE downTo 0) {
        if (!hasSignature(offset = offset, signature = END_OF_CENTRAL_DIRECTORY_SIGNATURE)) continue
        if (readEndOfCentralDirectory(offset = offset).commentLength == size - offset - ZipFormat.END_OF_CENTRAL_DIRECTORY_SIZE) {
            return offset
        }
    }
    return null
}

private fun ByteArray.readEndOfCentralDirectory(offset: Int): EndOfCentralDirectory {
    val fields: ByteBuffer = ByteBuffer.wrap(this).order(ByteOrder.LITTLE_ENDIAN)
    fields.position(offset + ZipFormat.SIGNATURE_SIZE)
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

internal fun ByteArray.hasSignature(offset: Int, signature: ByteArray): Boolean = offset >= 0 &&
    offset + signature.size <= size &&
    signature.indices.all { index -> this[offset + index] == signature[index] }

private fun ByteArray.isZipSignature(count: Int): Boolean = count == ZipFormat.SIGNATURE_SIZE &&
    (
        hasSignature(offset = 0, signature = LOCAL_FILE_HEADER_SIGNATURE) ||
            hasSignature(offset = 0, signature = END_OF_CENTRAL_DIRECTORY_SIGNATURE)
        )

private fun File.hasLocalFileHeader(): Boolean = inputStream().use { input ->
    val header: ByteArray = ByteArray(LOCAL_FILE_HEADER_SIGNATURE.size)
    val count: Int = input.read(header)
    count == header.size && header.hasSignature(offset = 0, signature = LOCAL_FILE_HEADER_SIGNATURE)
}
