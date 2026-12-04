package core.data.backup

import android.content.Context
import core.data.fonts.FONT_DIRECTORY
import core.data.icons.ICON_IMAGES_DIRECTORY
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

    fun stagingIconsDirectory(context: Context): File = File(stagingRoot(context), ICON_IMAGES_DIRECTORY)

    fun stagingFontsDirectory(context: Context): File = File(stagingRoot(context), FONT_DIRECTORY)

    fun liveDatabaseFile(context: Context): File = context.getDatabasePath(AppDatabase.DATABASE_NAME)

    fun liveIconsDirectory(context: Context): File = File(context.filesDir, ICON_IMAGES_DIRECTORY)

    fun liveFontsDirectory(context: Context): File = File(context.filesDir, FONT_DIRECTORY)

    fun asideIconsDirectory(context: Context): File = File(context.noBackupFilesDir, ICON_IMAGES_DIRECTORY + RESTORE_ASIDE_SUFFIX)

    fun asideFontsDirectory(context: Context): File = File(context.noBackupFilesDir, FONT_DIRECTORY + RESTORE_ASIDE_SUFFIX)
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
 * The staged database's presence is the commit point: while it exists the live database has not
 * been replaced, so the old icons and fonts are put back. Once it is gone the new database is
 * live, so the new icons and fonts stay and only the old aside copies are removed.
 */
fun recoverInterruptedBackupRestore(context: Context) {
    val journal: File = BackupRestoreFiles.journalFile(context)
    if (!journal.exists()) return
    try {
        if (BackupRestoreFiles.stagingDatabaseFile(context).exists()) {
            rollBackInterruptedRestore(context = context)
        } else {
            finishInterruptedRestore(context = context)
        }
        deleteRestoreJournal(context = context)
    } catch (exception: Exception) {
        Timber.e(exception, "Could not recover an interrupted Restore; keeping its journal")
    }
}

/** Puts the old icons and fonts back and drops the staged setup, because the live database is still the old one. */
private fun rollBackInterruptedRestore(context: Context) {
    restoreAsideDirectory(
        live = BackupRestoreFiles.liveIconsDirectory(context),
        aside = BackupRestoreFiles.asideIconsDirectory(context)
    )
    restoreAsideDirectory(
        live = BackupRestoreFiles.liveFontsDirectory(context),
        aside = BackupRestoreFiles.asideFontsDirectory(context)
    )
    val stagingDatabase: File = BackupRestoreFiles.stagingDatabaseFile(context)
    deleteDatabaseSidecars(databaseFile = stagingDatabase)
    if (stagingDatabase.exists() && !stagingDatabase.delete()) throw IOException("Could not remove the staged database")
    BackupRestoreFiles.stagingRoot(context).deleteRecursively()
}

/** Keeps the new icons and fonts the commit already made live and removes the old aside copies. */
private fun finishInterruptedRestore(context: Context) {
    BackupRestoreFiles.asideIconsDirectory(context).deleteRecursively()
    BackupRestoreFiles.asideFontsDirectory(context).deleteRecursively()
    BackupRestoreFiles.stagingRoot(context).deleteRecursively()
    if (BackupRestoreFiles.asideIconsDirectory(context).exists() || BackupRestoreFiles.asideFontsDirectory(context).exists()) {
        throw IOException("Could not remove the Restore's aside directories")
    }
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
private fun databaseSidecarFiles(databaseFile: File): List<File> =
    DATABASE_SIDECAR_SUFFIXES.map { suffix -> File(databaseFile.path + suffix) }

/** Moves this file or directory to [target], failing rather than continuing a half-done swap. */
internal fun moveFile(source: File, target: File) {
    if (!source.renameTo(target)) throw IOException("Could not move ${source.name} to ${target.name}")
}

private val DATABASE_SIDECAR_SUFFIXES: List<String> = listOf("-wal", "-shm", "-journal")
