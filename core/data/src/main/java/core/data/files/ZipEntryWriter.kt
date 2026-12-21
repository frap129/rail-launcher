package core.data.files

import java.io.File
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.CheckedInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private val DISCARD_OUTPUT_STREAM: OutputStream = object : OutputStream() {
    override fun write(byte: Int) {}

    override fun write(bytes: ByteArray, offset: Int, length: Int) {}
}

/** Writes [content] as a deflated entry named [name]. */
internal fun ZipOutputStream.writeEntry(name: String, content: ByteArray) {
    putNextEntry(ZipEntry(name))
    write(content)
    closeEntry()
}

/** Writes [content] as an uncompressed entry named [name], stamped with [time]. */
internal fun ZipOutputStream.writeStoredEntry(name: String, content: ByteArray, time: Long) {
    putNextEntry(storedEntry(name = name, size = content.size.toLong(), crc = crc32(bytes = content), time = time))
    write(content)
    closeEntry()
}

/** Writes [file] as an uncompressed entry named [name], checking it still matches [size] and [crc]. */
internal fun ZipOutputStream.writeStoredFileEntry(name: String, file: File, size: Long, crc: Long, time: Long) {
    writeFile(entry = storedEntry(name = name, size = size, crc = crc, time = time), file = file)
}

/** Writes an empty directory entry named [name]. */
internal fun ZipOutputStream.writeDirectoryEntry(name: String) {
    putNextEntry(ZipEntry(name))
    closeEntry()
}

/** Writes an empty uncompressed directory entry named [name], stamped with [time]. */
internal fun ZipOutputStream.writeStoredDirectoryEntry(name: String, time: Long) {
    writeStoredEntry(name = name, content = ByteArray(0), time = time)
}

/** Writes the [entryPrefix] entry and every file in [directory] under it, except names ending in [excludedSuffix]. */
internal fun ZipOutputStream.writeDirectory(directory: File, entryPrefix: String, excludedSuffix: String? = null) {
    writeDirectoryEntry(entryPrefix)
    directory.listFiles().orEmpty()
        .filter { file -> file.isFile && (excludedSuffix == null || !file.name.endsWith(excludedSuffix)) }
        .sortedBy { file -> file.name }
        .forEach { file -> writeFileEntry(name = entryPrefix + file.name, file = file) }
}

private fun ZipOutputStream.writeFileEntry(name: String, file: File) {
    writeFile(entry = ZipEntry(name), file = file)
}

private fun ZipOutputStream.writeFile(entry: ZipEntry, file: File) {
    putNextEntry(entry)
    file.inputStream().use { input -> input.copyTo(this) }
    closeEntry()
}

private fun storedEntry(name: String, size: Long, crc: Long, time: Long): ZipEntry = ZipEntry(name).apply {
    method = ZipEntry.STORED
    this.size = size
    compressedSize = size
    this.crc = crc
    setTime(time)
}

private fun crc32(bytes: ByteArray): Long = CRC32().apply { update(bytes) }.value

/** The CRC32 checksum of [file]'s bytes. */
internal fun fileCrc32(file: File): Long = CRC32().also { checksum ->
    CheckedInputStream(file.inputStream(), checksum).use { input -> input.copyTo(DISCARD_OUTPUT_STREAM) }
}.value
