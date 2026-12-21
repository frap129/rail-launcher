package core.data.testing

import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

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
