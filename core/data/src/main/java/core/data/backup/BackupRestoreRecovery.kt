package core.data.backup

import android.content.Context
import core.data.room.AppDatabase
import core.data.wallpapers.deleteThemeWallpaperDrafts
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import timber.log.Timber

internal const val RESTORE_DIRECTORY: String = "rail-restore"
internal const val RESTORE_ASIDE_SUFFIX: String = ".restore-old"
internal const val RESTORE_ABSENT_MARKER_SUFFIX: String = ".absent"
internal const val STAGING_DATABASE_NAME: String = "${AppDatabase.DATABASE_NAME}-restore"
internal const val RESTORE_JOURNAL_FILE_NAME: String = "rail-restore.journal"
private const val RESTORE_JOURNAL_FORMAT_VERSION: Int = 1
private const val RESTORE_JOURNAL_PHASE_PREPARED: String = "prepared"
private const val RESTORE_JOURNAL_PHASE_ROLLING_BACK: String = "rolling-back"
private const val RESTORE_JOURNAL_PHASE_LINE: Int = 1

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
internal fun writeRestoreJournal(context: Context) = writeRestoreJournalPhase(context = context, phase = RESTORE_JOURNAL_PHASE_PREPARED)

private fun writeRestoreJournalPhase(context: Context, phase: String) {
    val journal: File = BackupRestoreFiles.journalFile(context)
    journal.parentFile?.mkdirs()
    val content: String = "$RESTORE_JOURNAL_FORMAT_VERSION\n$phase\n"
    FileOutputStream(journal).use { output ->
        output.write(content.toByteArray(Charsets.UTF_8))
        output.fd.sync()
    }
}

/** Whether the Restore [journal] records a rollback; a journal without a phase never does. */
private fun isRollingBack(journal: File): Boolean =
    journal.readLines().getOrNull(RESTORE_JOURNAL_PHASE_LINE) == RESTORE_JOURNAL_PHASE_ROLLING_BACK

/** Removes the Restore journal once nothing is left to recover. */
internal fun deleteRestoreJournal(context: Context) {
    val journal: File = BackupRestoreFiles.journalFile(context)
    if (journal.exists() && !journal.delete()) Timber.w("Could not remove the Restore journal")
}

/**
 * Recovers a Restore that process death interrupted. Called before the live AppDatabase opens.
 *
 * The aside database's presence is the commit point: while it exists the swap never committed, so
 * the old database, icons, fonts and wallpapers are put back. Once it is gone, a journal in its
 * rolling-back phase means a rollback finished and a staged database still there means nothing was
 * swapped, so only the staged setup is removed. Otherwise the swap committed, so the new database,
 * icons, fonts and wallpapers stay and only the old aside copies and Theme editor drafts are removed.
 */
fun recoverInterruptedBackupRestore(context: Context) {
    val journal: File = BackupRestoreFiles.journalFile(context)
    if (!journal.exists()) return
    try {
        when {
            BackupRestoreFiles.asideDatabaseFile(context).exists() -> rollBackInterruptedRestore(context = context)

            isRollingBack(journal = journal) || BackupRestoreFiles.stagingDatabaseFile(context).exists() ->
                deleteStagedSetup(context = context)

            else -> finishInterruptedRestore(context = context)
        }
        deleteRestoreJournal(context = context)
    } catch (exception: Exception) {
        Timber.e(exception, "Could not recover an interrupted Restore; keeping its journal")
    }
}

/** Puts the old icons, fonts, wallpapers and database back and drops the staged setup, because the swap never committed. */
private fun rollBackInterruptedRestore(context: Context) {
    BackupAssetDirectory.entries.forEach { asset ->
        restoreAsideDirectory(live = asset.liveDirectory(context), aside = asset.asideDirectory(context))
    }
    restoreAsideDatabase(context = context)
    deleteStagedSetup(context = context)
}

/** Keeps the new database, icons, fonts and wallpapers the commit already made live, and removes the old aside copies and drafts. */
private fun finishInterruptedRestore(context: Context) {
    deleteAsideDirectories(context = context)
    BackupRestoreFiles.stagingRoot(context).deleteRecursively()
    deleteThemeWallpaperDrafts(context = context)
}

/** Removes every asset directory's aside copy, failing if one remains. */
internal fun deleteAsideDirectories(context: Context) {
    BackupAssetDirectory.entries.forEach { asset ->
        val asideDirectory: File = asset.asideDirectory(context)
        val marker: File = absentMarker(aside = asideDirectory)
        asideDirectory.deleteRecursively()
        marker.delete()
        if (asideDirectory.exists() || marker.exists()) throw IOException("Could not remove a Restore aside directory")
    }
}

/** Removes the staged database and everything staged with it. */
private fun deleteStagedSetup(context: Context) {
    deleteStaging(
        databaseFile = BackupRestoreFiles.stagingDatabaseFile(context),
        stagingRoot = BackupRestoreFiles.stagingRoot(context)
    )
}

/**
 * Removes the staged database, its sidecars and the staging root, attempting every step and
 * throwing the first database or sidecar failure once the staging root is removed.
 */
internal fun deleteStaging(databaseFile: File, stagingRoot: File) {
    val sidecarFailure: Throwable? = runCatching { deleteDatabaseSidecars(databaseFile = databaseFile) }.exceptionOrNull()
    val databaseFailure: Throwable? = if (databaseFile.exists() && !databaseFile.delete()) {
        IOException("Could not remove the staged database")
    } else {
        null
    }
    stagingRoot.deleteRecursively()
    (sidecarFailure ?: databaseFailure)?.let { failure -> throw failure }
}

/**
 * Puts the old database back from its aside copy, if the swap moved it aside. The journal records
 * the rollback first, because once the aside is gone recovery would otherwise read it as committed.
 */
internal fun restoreAsideDatabase(context: Context) {
    val liveDatabase: File = BackupRestoreFiles.liveDatabaseFile(context)
    val asideDatabase: File = BackupRestoreFiles.asideDatabaseFile(context)
    if (!asideDatabase.exists()) return
    runCatching { writeRestoreJournalPhase(context = context, phase = RESTORE_JOURNAL_PHASE_ROLLING_BACK) }
        .onFailure { exception: Throwable -> Timber.w(exception, "Could not record the Restore rollback") }
    deleteDatabaseSidecars(databaseFile = liveDatabase)
    if (liveDatabase.exists() && !liveDatabase.delete()) throw IOException("Could not remove the restored database")
    moveFile(source = asideDatabase, target = liveDatabase)
}

/**
 * Replaces the partial or new [live] directory with the old [aside] one, if the swap moved it aside.
 * An aside marked by [markAsideAbsent] leaves [live] absent, because the old setup had no directory.
 */
internal fun restoreAsideDirectory(live: File, aside: File) {
    val marker: File = absentMarker(aside = aside)
    val isAbsent: Boolean = marker.exists()
    if (!isAbsent && !aside.exists()) return
    live.deleteRecursively()
    if (live.exists()) throw IOException("Could not remove the live directory")
    if (!isAbsent) {
        moveFile(source = aside, target = live)
    } else if (!marker.delete()) {
        throw IOException("Could not remove the absent directory marker")
    }
}

/** The file beside [aside] recording that the old setup had no directory, so it is never mistaken for an aside copy. */
internal fun absentMarker(aside: File): File = File(aside.path + RESTORE_ABSENT_MARKER_SUFFIX)

/** Marks [aside] as holding no old directory, so rolling back removes the live directory instead of restoring one. */
internal fun markAsideAbsent(aside: File) {
    val marker: File = absentMarker(aside = aside)
    marker.parentFile?.mkdirs()
    marker.createNewFile()
    if (!marker.isFile) throw IOException("Could not mark the absent directory")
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

/** [databaseFile]'s WAL sidecar, which an open database keeps and a closed one removes. */
internal fun databaseWalFile(databaseFile: File): File = File(databaseFile.path + DATABASE_WAL_SUFFIX)

/** Moves this file or directory to [target], failing rather than continuing a half-done swap. */
internal fun moveFile(source: File, target: File) {
    if (!source.renameTo(target)) throw IOException("Could not move ${source.name} to ${target.name}")
}

private const val DATABASE_WAL_SUFFIX: String = "-wal"
private val DATABASE_SIDECAR_SUFFIXES: List<String> = listOf(DATABASE_WAL_SUFFIX, "-shm", "-journal")
