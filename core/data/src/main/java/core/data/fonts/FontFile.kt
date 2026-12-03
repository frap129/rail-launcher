package core.data.fonts

import java.io.DataInputStream
import java.io.File
import java.io.IOException

private const val SFNT_HEADER_SIZE: Int = 12
private const val SFNT_SEARCH_FIELDS_SIZE: Int = 6
private const val SFNT_TABLE_RECORD_SIZE: Int = 16
private const val MAX_FONT_TABLES: Int = 4096
private const val UNSIGNED_INT_MASK: Long = 0xFFFFFFFFL
private const val TRUETYPE_SFNT_VERSION: Int = 0x00010000
private const val OPENTYPE_SFNT_VERSION: Int = 0x4F54544F
private const val APPLE_TRUETYPE_SFNT_VERSION: Int = 0x74727565
private val SFNT_VERSIONS: Set<Int> = setOf(TRUETYPE_SFNT_VERSION, OPENTYPE_SFNT_VERSION, APPLE_TRUETYPE_SFNT_VERSION)

/**
 * Whether [file] is a TrueType or OpenType font: an SFNT header whose table records all fit inside
 * it. This cheap structural check rejects a file Rail must not draw with; the platform falls back
 * to the system font for anything that passes here but fails its deeper parsing.
 */
fun isFontFile(file: File): Boolean = try {
    DataInputStream(file.inputStream().buffered()).use { input -> input.isSfntFont(fileLength = file.length()) }
} catch (exception: IOException) {
    false
}

private fun DataInputStream.isSfntFont(fileLength: Long): Boolean {
    if (fileLength < SFNT_HEADER_SIZE) return false
    if (readInt() !in SFNT_VERSIONS) return false
    val tableCount: Int = readUnsignedShort()
    if (tableCount !in 1..MAX_FONT_TABLES) return false
    skipBytes(SFNT_SEARCH_FIELDS_SIZE)
    if (fileLength < SFNT_HEADER_SIZE + tableCount.toLong() * SFNT_TABLE_RECORD_SIZE) return false
    repeat(tableCount) {
        readInt() // tag
        readInt() // checksum
        val tableOffset: Long = readInt().toLong() and UNSIGNED_INT_MASK
        val tableLength: Long = readInt().toLong() and UNSIGNED_INT_MASK
        if (tableOffset < SFNT_HEADER_SIZE || tableOffset + tableLength > fileLength) return false
    }
    return true
}
