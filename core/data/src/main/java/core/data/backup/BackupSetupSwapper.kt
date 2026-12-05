package core.data.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.RoomDatabase
import core.data.fonts.FONT_TEMP_FILE_SUFFIX
import core.data.room.APP_DATABASE_MIGRATIONS
import core.data.room.AppDatabase
import core.data.shortcuts.markAllRestored
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.CoroutineDispatcher
import timber.log.Timber

/** Stages a Restored database, Custom icons and Imported fonts, then swaps them into the live setup or rolls back. */
internal class BackupSetupSwapper(
    private val context: Context,
    private val database: AppDatabase,
    private val dispatcher: CoroutineDispatcher,
    private val fileMover: RestoreFileMover = RestoreFileMover { source, target -> moveFile(source = source, target = target) }
) {
    /** The directories a Restore writes into before it replaces anything live. */
    fun createStaging(): RestoreStaging {
        val stagingRoot: File = BackupRestoreFiles.stagingRoot(context)
        stagingRoot.deleteRecursively()
        context.deleteDatabase(STAGING_DATABASE_NAME)
        val staging: RestoreStaging = RestoreStaging(
            databaseFile = BackupRestoreFiles.stagingDatabaseFile(context),
            iconsDirectory = BackupRestoreFiles.stagingIconsDirectory(context),
            fontsDirectory = BackupRestoreFiles.stagingFontsDirectory(context)
        )
        staging.databaseFile.parentFile?.mkdirs()
        staging.iconsDirectory.mkdirs()
        staging.fontsDirectory.mkdirs()
        return staging
    }

    /** Migrates the staged database, journals the prepared swap, then replaces the live database and directories. */
    suspend fun swapIn(staging: RestoreStaging, expectedSchemaVersion: Int) {
        prepareStagedDatabase(expectedSchemaVersion = expectedSchemaVersion)
        writeRestoreJournal(context = context)
        installStagedSetup(staging = staging)
    }

    /** Opens the staged database without a destructive fallback, migrates it, then makes it safe to restore. */
    private suspend fun prepareStagedDatabase(expectedSchemaVersion: Int) {
        val stagedFile: File = BackupRestoreFiles.stagingDatabaseFile(context)
        assertStagedDatabase(stagedFile = stagedFile, expectedSchemaVersion = expectedSchemaVersion)
        val stagedDatabase: AppDatabase = Room.databaseBuilder(context, AppDatabase::class.java, STAGING_DATABASE_NAME)
            .addMigrations(*APP_DATABASE_MIGRATIONS)
            .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
            .setQueryCoroutineContext(dispatcher)
            .build()
        try {
            stagedDatabase.openHelper.writableDatabase
            // Onboarding never returns after a Restore, even when the Backup file stores it unfinished.
            stagedDatabase.getSettingsDao().update { settings -> settings.copy(onboardingCompleted = true) }
            // App Widget ids are the backup host's and never valid here; rebinding hands out new ones.
            stagedDatabase.getWidgetAreaDao().clearAppWidgetIds()
            stagedDatabase.getPendingAppWidgetDao().deleteAll()
            // A restored Shortcut this device cannot resolve shows as a Shortcut placeholder.
            stagedDatabase.getRestoredShortcutDao().markAllRestored(
                standaloneShortcutDao = stagedDatabase.getStandaloneShortcutDao(),
                popupDao = stagedDatabase.getPopupDao()
            )
        } finally {
            stagedDatabase.close()
        }
        deleteDatabaseSidecars(databaseFile = stagedFile)
    }

    /** Checks that the extracted database copy is a SQLite database at the Manifest's schema version before Room opens it. */
    private fun assertStagedDatabase(stagedFile: File, expectedSchemaVersion: Int) {
        if (!stagedFile.isFile) throw IOException("The Backup file holds no database copy")
        val stagedDatabase: SQLiteDatabase = SQLiteDatabase.openDatabase(stagedFile.path, null, SQLiteDatabase.OPEN_READONLY)
        try {
            if (stagedDatabase.version != expectedSchemaVersion) {
                throw IOException("The database copy is not at the Manifest's schema version")
            }
        } finally {
            stagedDatabase.close()
        }
    }

    /** Replaces the live icons and fonts, then closes the live database and renames the staged one over it. */
    private fun installStagedSetup(staging: RestoreStaging) {
        val icons: RestoreDirectory = RestoreDirectory(
            live = BackupRestoreFiles.liveIconsDirectory(context),
            aside = BackupRestoreFiles.asideIconsDirectory(context),
            failureMessage = "Could not restore the Custom icons after a failed Restore",
            fileMover = fileMover
        )
        val fonts: RestoreDirectory = RestoreDirectory(
            live = BackupRestoreFiles.liveFontsDirectory(context),
            aside = BackupRestoreFiles.asideFontsDirectory(context),
            failureMessage = "Could not restore the Imported fonts after a failed Restore",
            fileMover = fileMover
        )
        val liveDatabaseFile: File = BackupRestoreFiles.liveDatabaseFile(context)
        icons.deleteAside()
        fonts.deleteAside()
        try {
            icons.replaceWith(staged = staging.iconsDirectory)
            fonts.replaceWith(staged = staging.fontsDirectory)
        } catch (exception: Exception) {
            failSwap(exception = exception, isDatabaseClosed = false, icons = icons, fonts = fonts)
        }
        try {
            database.close()
        } catch (exception: Exception) {
            failSwap(exception = exception, isDatabaseClosed = true, icons = icons, fonts = fonts)
        }
        try {
            deleteDatabaseSidecars(databaseFile = liveDatabaseFile)
            fileMover.move(source = staging.databaseFile, target = liveDatabaseFile)
        } catch (exception: Exception) {
            failSwap(exception = exception, isDatabaseClosed = true, icons = icons, fonts = fonts)
        }
        icons.deleteAside()
        fonts.deleteAside()
        deleteRestoreJournal(context = context)
    }

    /** Rolls the directories back and reports whether Rail must restart to reopen the live database. */
    private fun failSwap(exception: Exception, isDatabaseClosed: Boolean, icons: RestoreDirectory, fonts: RestoreDirectory): Nothing {
        val iconsRolledBack: Boolean = icons.rollBack()
        val fontsRolledBack: Boolean = fonts.rollBack()
        val isRolledBack: Boolean = iconsRolledBack && fontsRolledBack
        if (isRolledBack) deleteRestoreJournal(context = context)
        throw RestoreSwapException(cause = exception, isDatabaseClosed = isDatabaseClosed, isRolledBack = isRolledBack)
    }
}

/** The staged parts a Restore replaces the live setup with. */
internal class RestoreStaging(val databaseFile: File, val iconsDirectory: File, val fontsDirectory: File) {
    fun extractor(): BackupEntryExtractor = BackupEntryExtractor { entryName: String ->
        when {
            entryName == BackupArchive.DATABASE_ENTRY -> FileOutputStream(databaseFile)

            entryName.isAssetEntry(prefix = BackupArchive.ICONS_ENTRY_PREFIX) ->
                openAsset(directory = iconsDirectory, entryName = entryName, prefix = BackupArchive.ICONS_ENTRY_PREFIX)

            entryName.isAssetEntry(prefix = BackupArchive.FONTS_ENTRY_PREFIX) &&
                !entryName.endsWith(FONT_TEMP_FILE_SUFFIX) ->
                openAsset(directory = fontsDirectory, entryName = entryName, prefix = BackupArchive.FONTS_ENTRY_PREFIX)

            else -> null
        }
    }

    private fun openAsset(directory: File, entryName: String, prefix: String): OutputStream? {
        val relativeName: String = entryName.removePrefix(prefix)
        if (relativeName.isEmpty() || relativeName.endsWith('/')) return null
        val file: File = File(directory, relativeName)
        file.parentFile?.mkdirs()
        return FileOutputStream(file)
    }

    private fun String.isAssetEntry(prefix: String): Boolean = startsWith(prefix) && this != prefix

    fun delete() {
        runCatching { deleteDatabaseSidecars(databaseFile = databaseFile) }
            .onFailure { exception -> Timber.w(exception, "Could not remove the staged database sidecars") }
        databaseFile.delete()
        iconsDirectory.parentFile?.deleteRecursively()
    }
}

/** A live directory and the aside copy a swap keeps until it succeeds. */
private class RestoreDirectory(
    val live: File,
    val aside: File,
    private val failureMessage: String,
    private val fileMover: RestoreFileMover
) {
    /** Moves [live] aside and [staged] in, so [rollBack] can put the old directory back. */
    fun replaceWith(staged: File) {
        if (live.exists()) fileMover.move(source = live, target = aside)
        fileMover.move(source = staged, target = live)
    }

    /** Puts [live] back after a failed swap, logging rather than masking its cause. */
    fun rollBack(): Boolean = runCatching {
        restoreAsideDirectory(live = live, aside = aside)
    }.onFailure { exception -> Timber.e(exception, failureMessage) }.isSuccess

    fun deleteAside() {
        aside.deleteRecursively()
    }
}

/** Moves a staged file or directory into its live place. */
internal fun interface RestoreFileMover {
    fun move(source: File, target: File)
}

/** A swap failure, saying whether the live database closed and whether the old setup was rolled back. */
internal class RestoreSwapException(cause: Throwable, val isDatabaseClosed: Boolean, val isRolledBack: Boolean) : Exception(cause)
