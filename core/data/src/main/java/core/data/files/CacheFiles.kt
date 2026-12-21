package core.data.files

import java.io.File

/** Removes cache entries, logging a failure through the caller's message. */
internal object CacheFiles {
    /** Deletes [entry], recursively when it is a directory, calling [onDeleteFailed] when it remains. */
    fun deleteEntry(entry: File, onDeleteFailed: () -> Unit) {
        if (!entry.deleteRecursively() && entry.exists()) onDeleteFailed()
    }

    /** Deletes every entry in [directory] whose name starts with [namePrefix] and that is not [isActive], recursively. */
    fun deleteStaleEntries(directory: File, namePrefix: String, isActive: (File) -> Boolean = { false }, onDeleteFailed: () -> Unit) {
        directory.listFiles().orEmpty()
            .filter { entry: File -> entry.name.startsWith(namePrefix) && !isActive(entry) }
            .forEach { entry: File -> deleteEntry(entry = entry, onDeleteFailed = onDeleteFailed) }
    }
}
