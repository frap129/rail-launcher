package core.data.testing

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

private const val END_OF_CENTRAL_DIRECTORY_SIZE: Int = 22
private const val CENTRAL_DIRECTORY_ENTRY_HEADER_SIZE: Int = 46
private const val CENTRAL_DIRECTORY_OFFSET_FIELD: Int = 16
private const val CENTRAL_DIRECTORY_UNCOMPRESSED_SIZE_FIELD: Int = 24
private const val END_OF_CENTRAL_DIRECTORY_TOTAL_ENTRIES_FIELD: Int = 10
private const val LOCAL_FILE_HEADER_SIZE: Int = 30
private const val LOCAL_FILE_HEADER_NAME_LENGTH_FIELD: Int = 26
private const val LOCAL_FILE_HEADER_EXTRA_LENGTH_FIELD: Int = 28
private val LOCAL_FILE_HEADER_SIGNATURE: ByteArray = byteArrayOf(0x50, 0x4B, 0x03, 0x04)

/** The MIME type tests expect a Downloads entry for an exported Backup or Theme file to use, as a literal. */
const val EXPECTED_DOWNLOADS_ENTRY_MIME_TYPE: String = "application/octet-stream"

/** The entries of [bytes], in zip order, with each entry's unwritten bytes. */
fun unzipEntries(bytes: ByteArray): Map<String, ByteArray> = ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
    val entries: MutableMap<String, ByteArray> = linkedMapOf()
    while (true) {
        val entry = zip.nextEntry ?: break
        entries[entry.name] = if (entry.isDirectory) ByteArray(0) else zip.readBytes()
        zip.closeEntry()
    }
    entries
}

/** A zip archive holding [entries] in order, deflated. */
fun createZip(entries: List<Pair<String, ByteArray>>): ByteArray {
    val zipOutput: ByteArrayOutputStream = ByteArrayOutputStream()
    ZipOutputStream(zipOutput).use { zip ->
        entries.forEach { (name, content) ->
            zip.putNextEntry(ZipEntry(name))
            zip.write(content)
            zip.closeEntry()
        }
    }
    return zipOutput.toByteArray()
}

/** The offset of this zip's central directory, as its end-of-central-directory record stores it. */
fun ByteArray.centralDirectoryOffset(): Int = ByteBuffer.wrap(this)
    .order(ByteOrder.LITTLE_ENDIAN)
    .getInt(size - END_OF_CENTRAL_DIRECTORY_SIZE + CENTRAL_DIRECTORY_OFFSET_FIELD)

/** The offset of [entryName]'s central-directory record in this zip. */
fun ByteArray.centralDirectoryRecordOffset(entryName: String): Int =
    toString(Charsets.ISO_8859_1).indexOf(entryName, startIndex = centralDirectoryOffset()) - CENTRAL_DIRECTORY_ENTRY_HEADER_SIZE

/** This zip with its end record's total entry count replaced by [entryCount]. */
fun ByteArray.withDeclaredEntryCount(entryCount: Int): ByteArray {
    val patched: ByteArray = copyOf()
    ByteBuffer.wrap(patched)
        .order(ByteOrder.LITTLE_ENDIAN)
        .putShort(patched.size - END_OF_CENTRAL_DIRECTORY_SIZE + END_OF_CENTRAL_DIRECTORY_TOTAL_ENTRIES_FIELD, entryCount.toShort())
    return patched
}

/** This zip with the first stored byte of [entryName]'s local data corrupted. */
fun ByteArray.withCorruptedEntryData(entryName: String): ByteArray {
    val nameBytes: ByteArray = entryName.toByteArray(Charsets.UTF_8)
    var offset: Int = 0
    while (offset + LOCAL_FILE_HEADER_SIZE + nameBytes.size <= size) {
        val isHeader: Boolean =
            LOCAL_FILE_HEADER_SIGNATURE.indices.all { index -> this[offset + index] == LOCAL_FILE_HEADER_SIGNATURE[index] } &&
                nameBytes.indices.all { index -> this[offset + LOCAL_FILE_HEADER_SIZE + index] == nameBytes[index] }
        if (isHeader) {
            val fields: ByteBuffer = ByteBuffer.wrap(this).order(ByteOrder.LITTLE_ENDIAN)
            val nameLength: Int = fields.getShort(offset + LOCAL_FILE_HEADER_NAME_LENGTH_FIELD).toInt() and 0xFFFF
            val extraLength: Int = fields.getShort(offset + LOCAL_FILE_HEADER_EXTRA_LENGTH_FIELD).toInt() and 0xFFFF
            val dataOffset: Int = offset + LOCAL_FILE_HEADER_SIZE + nameLength + extraLength
            val corrupted: ByteArray = copyOf()
            corrupted[dataOffset] = 0xFF.toByte()
            return corrupted
        }
        offset++
    }
    error("No local file header for $entryName")
}

/** This zip with [entryName]'s central-directory declared size replaced by [declaredSize]. */
fun ByteArray.withDeclaredEntrySize(entryName: String, declaredSize: Int): ByteArray {
    val patched: ByteArray = copyOf()
    ByteBuffer.wrap(patched)
        .order(ByteOrder.LITTLE_ENDIAN)
        .putInt(centralDirectoryRecordOffset(entryName) + CENTRAL_DIRECTORY_UNCOMPRESSED_SIZE_FIELD, declaredSize)
    return patched
}

/** This zip with [entryName]'s central-directory record renamed to [newName], which must be as long. */
fun ByteArray.withRenamedEntry(entryName: String, newName: String): ByteArray {
    require(entryName.length == newName.length)
    val renamed: ByteArray = copyOf()
    newName.toByteArray(Charsets.UTF_8).copyInto(
        renamed,
        destinationOffset = centralDirectoryRecordOffset(entryName) + CENTRAL_DIRECTORY_ENTRY_HEADER_SIZE
    )
    return renamed
}
