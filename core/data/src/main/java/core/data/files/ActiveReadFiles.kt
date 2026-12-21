package core.data.files

import core.data.files.PRIVATE_FILE_TEMP_SUFFIX
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * The private files in [directory] that provider reads in this process are using. Stale-file
 * cleanup skips them, so it removes only the files a killed process left behind.
 */
internal class ActiveReadFiles(private val directory: File, private val namePrefix: String, private val onDeleteFailed: () -> Unit) {
    private val files: MutableSet<File> = ConcurrentHashMap.newKeySet()

    /** A uniquely named file that is active from before it exists until [delete]. */
    fun reserve(): File = File(directory, namePrefix + UUID.randomUUID() + PRIVATE_FILE_TEMP_SUFFIX).also { file: File -> files += file }

    operator fun contains(file: File): Boolean = file in files

    fun delete(file: File) {
        CacheFiles.deleteEntry(entry = file, onDeleteFailed = onDeleteFailed)
        files -= file
    }
}
