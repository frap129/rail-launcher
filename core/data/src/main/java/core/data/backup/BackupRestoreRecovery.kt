package core.data.backup

import android.content.Context
import core.data.room.AppDatabase
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import timber.log.Timber

internal const val RESTORE_DIRECTORY: String = "rail-restore"
internal const val RESTORE_ASIDE_SUFFIX: String = ".restore-old"
internal const val STAGING_DATABASE_NAME: String = "${AppDatabase.DATABASE_NAME}-restore"
internal const val RESTORE_JOURNAL_FILE_NAME: String = "rail-restore.journal"
private const val RESTORE_JOURNAL_FORMAT_VERSION: Int = 1
private const val RESTORE_JOURNAL_PHASE_PREPARED: String = "prepared"

/** The fixed files a Restore stages and swaps, shared by the swapper and startup recovery. */
internal object BackupRestoreFiles {
    fun journalFile(context: Context): File = File(context.noBackupFilesDir, RESTORE_JOURNAL_FILE_NAME)

    fun stagingRoot(context: Context): File = File(context.cacheDir, RESTORE_DIRECTORY)

    fun stagingDatabaseFile(context: Context): File = context.getDatabasePath(STAGING_DATABASE_NAME)

    fun liveDatabaseFile(context: Context): File = context.getDatabasePath(AppDatabase.DATABASE_NAME)

    fun asideDatabaseFile(context: Context): File = asidePath(context = context, name = AppDatabase.DATABASE_NAME)

    /** Where a swap keeps [name]'s old copy until it commits, outside Android backup. */
    fun asidePath(context: Context, name: String): File = File(context.noBackupFilesDir, name + RESTORE_ASIDE_SUFFIX)
}

/** Records that all Restore staging is complete, before the swap moves anything live. */
internal fun writeRestoreJournal(context: Context) {
    val journal: File = BackupRestoreFiles.journalFile(context)
    journal.parentFile?.mkdirs()
    val content: String = "$RESTORE_JOURNAL_FORMAT_VERSION\n$RESTORE_JOURNAL_PHASE_PREPARED\n"
    FileOutputStream(journal).use { output ->
        output.write(content.toByteArray(Charsets.UTF_8))
        output.fd.sync()
    }
}

/** Removes the Restore journal once nothing is left to recover. */
internal fun deleteRestoreJournal(context: Context) {
    val journal: File = BackupRestoreFiles.journalFile(context)
    if (journal.exists() && !journal.delete()) Timber.w("Could not remove the Restore journal")
}

/**
 * Recovers a Restore that process death interrupted. Called before the live AppDatabase opens.
 *
 * The aside database's presence is the commit point: while it exists the swap never committed, so
 * the old database, icons and fonts are put back. Once it is gone the database is committed, so a
 * staged database still there means nothing was swapped, and otherwise the new icons and fonts
 * stay and only the old aside copies are removed.
 */
fun recoverInterruptedBackupRestore(context: Context) {
    val journal: File = BackupRestoreFiles.journalFile(context)
    if (!journal.exists()) return
    try {
        when {
            BackupRestoreFiles.asideDatabaseFile(context).exists() -> rollBackInterruptedRestore(context = context)
            BackupRestoreFiles.stagingDatabaseFile(context).exists() -> deleteStagedSetup(context = context)
            else -> finishInterruptedRestore(context = context)
        }
        deleteRestoreJournal(context = context)
    } catch (exception: Exception) {
        Timber.e(exception, "Could not recover an interrupted Restore; keeping its journal")
    }
}

/** Puts the old icons, fonts and database back and drops the staged setup, because the swap never committed. */
private fun rollBackInterruptedRestore(context: Context) {
    BackupAssetDirectory.entries.forEach { asset ->
        restoreAsideDirectory(live = asset.liveDirectory(context), aside = asset.asideDirectory(context))
    }
    restoreAsideDatabase(context = context)
    deleteStagedSetup(context = context)
}

/** Keeps the new database and icons and fonts the commit already made live, and removes the old aside copies. */
private fun finishInterruptedRestore(context: Context) {
    BackupAssetDirectory.entries.forEach { asset -> asset.asideDirectory(context).deleteRecursively() }
    BackupRestoreFiles.stagingRoot(context).deleteRecursively()
    if (BackupAssetDirectory.entries.any { asset -> asset.asideDirectory(context).exists() }) {
        throw IOException("Could not remove the Restore's aside directories")
    }
}

/** Removes the staged database and everything staged with it. */
private fun deleteStagedSetup(context: Context) {
    val stagingDatabase: File = BackupRestoreFiles.stagingDatabaseFile(context)
    deleteDatabaseSidecars(databaseFile = stagingDatabase)
    if (stagingDatabase.exists() && !stagingDatabase.delete()) throw IOException("Could not remove the staged database")
    BackupRestoreFiles.stagingRoot(context).deleteRecursively()
}

/** Puts the old database back from its aside copy, if the swap moved it aside. */
internal fun restoreAsideDatabase(context: Context) {
    val liveDatabase: File = BackupRestoreFiles.liveDatabaseFile(context)
    val asideDatabase: File = BackupRestoreFiles.asideDatabaseFile(context)
    if (!asideDatabase.exists()) return
    deleteDatabaseSidecars(databaseFile = liveDatabase)
    if (liveDatabase.exists() && !liveDatabase.delete()) throw IOException("Could not remove the restored database")
    moveFile(source = asideDatabase, target = liveDatabase)
}

/** Replaces the partial or new [live] directory with the old [aside] one, if the swap moved it aside. */
internal fun restoreAsideDirectory(live: File, aside: File) {
    if (!aside.exists()) return
    live.deleteRecursively()
    if (live.exists()) throw IOException("Could not remove the live directory")
    moveFile(source = aside, target = live)
}

/** Deletes every SQLite sidecar of [databaseFile], failing rather than leaving one behind. */
internal fun deleteDatabaseSidecars(databaseFile: File) {
    databaseSidecarFiles(databaseFile = databaseFile).forEach { sidecar ->
        if (sidecar.exists() && !sidecar.delete()) throw IOException("Could not remove a database sidecar")
    }
}

/** This file's SQLite sidecars, which must never outlive a database file swap. */
internal fun databaseSidecarFiles(databaseFile: File): List<File> =
    DATABASE_SIDECAR_SUFFIXES.map { suffix -> File(databaseFile.path + suffix) }

/** Moves this file or directory to [target], failing rather than continuing a half-done swap. */
internal fun moveFile(source: File, target: File) {
    if (!source.renameTo(target)) throw IOException("Could not move ${source.name} to ${target.name}")
}

private val DATABASE_SIDECAR_SUFFIXES: List<String> = listOf("-wal", "-shm", "-journal")
