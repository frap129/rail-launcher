package core.data.files

import java.io.File
import java.io.IOException
import java.io.InputStream
import timber.log.Timber

private const val CONTENT_COMPARE_BUFFER_SIZE: Int = 8 * 1024

/** Whether [first] and [second] hold the same bytes, read in bounded chunks. */
internal fun filesHaveSameContent(first: File, second: File): Boolean {
    if (first.length() != second.length()) return false
    return try {
        first.inputStream().use { firstInput ->
            second.inputStream().use { secondInput ->
                streamsHaveSameContent(first = firstInput, second = secondInput)
            }
        }
    } catch (_: IOException) {
        Timber.w("Could not compare files")
        false
    }
}

private fun streamsHaveSameContent(first: InputStream, second: InputStream): Boolean {
    val firstBuffer: ByteArray = ByteArray(CONTENT_COMPARE_BUFFER_SIZE)
    val secondBuffer: ByteArray = ByteArray(CONTENT_COMPARE_BUFFER_SIZE)
    while (true) {
        val firstCount: Int = first.readUpTo(buffer = firstBuffer)
        val secondCount: Int = second.readUpTo(buffer = secondBuffer)
        if (firstCount != secondCount) return false
        if (firstCount == 0) return true
        for (index: Int in 0 until firstCount) {
            if (firstBuffer[index] != secondBuffer[index]) return false
        }
    }
}
