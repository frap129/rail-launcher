package core.data.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.RoomDatabase
import core.data.room.AppDatabase
import core.data.room.buildAppDatabase
import core.data.shortcuts.markAllStoredShortcuts
import core.data.themes.ThemeRecord
import core.data.wallpapers.IThemeWallpaperStore
import core.data.wallpapers.isStoredWallpaperFileName
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import timber.log.Timber

/** Stages a Restored database, Custom icons, Imported fonts and Theme wallpapers, then swaps them into the live setup or rolls back. */
class IRestoreSetupSwapperImpl internal constructor(
    private val context: Context,
    private val database: AppDatabase,
    private val dispatcher: CoroutineDispatcher,
    private val fileMover: RestoreFileMover,
    private val themeWallpaperStore: IThemeWallpaperStore
) : IRestoreSetupSwapper {
    constructor(
        context: Context,
        database: AppDatabase,
        themeWallpaperStore: IThemeWallpaperStore,
        dispatcher: CoroutineDispatcher = Dispatchers.IO
    ) : this(
        context = context,
        database = database,
        dispatcher = dispatcher,
        fileMover = RestoreFileMover { source: File, target: File -> moveFile(source = source, target = target) },
        themeWallpaperStore = themeWallpaperStore
    )

    override fun createStaging(): RestoreStaging {
        val stagingRoot: File = BackupRestoreFiles.stagingRoot(context)
        val stagingDatabaseFile: File = BackupRestoreFiles.stagingDatabaseFile(context)
        deleteStaging(databaseFile = stagingDatabaseFile, stagingRoot = stagingRoot)
        val staging: RestoreStaging = RestoreStaging(
            databaseFile = stagingDatabaseFile,
            assetDirectories = BackupAssetDirectory.entries.associateWith { asset -> asset.stagingDirectory(context) },
            stagingRoot = stagingRoot
        )
        staging.databaseFile.parentFile?.mkdirs()
        staging.assetDirectories.values.forEach { directory -> directory.mkdirs() }
        return staging
    }

    override suspend fun swapIn(staging: RestoreStaging, expectedSchemaVersion: Int) {
        prepareStagedDatabase(staging = staging, expectedSchemaVersion = expectedSchemaVersion)
        deleteStaleAsides()
        writeRestoreJournal(context = context)
        installStagedSetup(staging = staging)
    }

    /** Opens the staged database without a destructive fallback, migrates it, then makes it safe to restore. */
    private suspend fun prepareStagedDatabase(staging: RestoreStaging, expectedSchemaVersion: Int) {
        val stagedFile: File = BackupRestoreFiles.stagingDatabaseFile(context)
        assertStagedDatabase(stagedFile = stagedFile, expectedSchemaVersion = expectedSchemaVersion)
        val stagedDatabase: AppDatabase = buildAppDatabase(context = context, name = STAGING_DATABASE_NAME) {
            setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
            setQueryCoroutineContext(dispatcher)
        }
        try {
            stagedDatabase.openHelper.writableDatabase
            // Onboarding never returns after a Restore, even when the Backup file stores it unfinished.
            stagedDatabase.getSettingsDao().update { settings -> settings.copy(onboardingCompleted = true) }
            // App Widget ids are the backup host's and never valid here; rebinding hands out new ones.
            stagedDatabase.getWidgetAreaDao().clearAppWidgetIds()
            stagedDatabase.getPendingAppWidgetDao().deleteAll()
            // A restored Shortcut this device cannot resolve shows as a Shortcut placeholder.
            stagedDatabase.getShortcutPlaceholderMarkDao().markAllStoredShortcuts(
                standaloneShortcutDao = stagedDatabase.getStandaloneShortcutDao(),
                popupDao = stagedDatabase.getPopupDao(),
                floatingButtonSettingsDao = stagedDatabase.getFloatingButtonSettingsDao()
            )
            clearMissingThemeWallpaperReferences(
                stagedDatabase = stagedDatabase,
                stagedWallpapersDirectory = staging.assetDirectories.getValue(BackupAssetDirectory.WALLPAPERS)
            )
        } finally {
            stagedDatabase.close()
        }
        deleteDatabaseSidecars(databaseFile = stagedFile)
    }

    /** Clears every restored Theme wallpaper a missing, unsafe or temporary file name could not restore. */
    private suspend fun clearMissingThemeWallpaperReferences(stagedDatabase: AppDatabase, stagedWallpapersDirectory: File) {
        val invalidIds: List<Long> = stagedDatabase.getThemeDao().getAll()
            .filter { record: ThemeRecord ->
                val wallpaperFileName: String? = record.wallpaperFileName
                wallpaperFileName != null &&
                    !isStagedWallpaperReference(fileName = wallpaperFileName, stagedWallpapersDirectory = stagedWallpapersDirectory)
            }
            .map { record: ThemeRecord -> record.id }
        if (invalidIds.isNotEmpty()) stagedDatabase.getThemeDao().clearWallpapers(ids = invalidIds)
    }

    private fun isStagedWallpaperReference(fileName: String, stagedWallpapersDirectory: File): Boolean {
        if (!isStoredWallpaperFileName(name = fileName)) return false
        return File(stagedWallpapersDirectory, fileName).isFile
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

    /** Removes aside copies a previous Restore left, so recovery can never mistake one for this swap's. */
    private fun deleteStaleAsides() {
        deleteAsideDirectories(context = context)
        deleteAsideDatabase(asideDatabaseFile = BackupRestoreFiles.asideDatabaseFile(context))
    }

    /** Closes the live database, replaces it, then replaces the assets, and commits by removing the old database. */
    private suspend fun installStagedSetup(staging: RestoreStaging) {
        val directories: List<RestoreDirectory> = BackupAssetDirectory.entries.map { asset: BackupAssetDirectory ->
            RestoreDirectory(
                live = asset.liveDirectory(context),
                aside = asset.asideDirectory(context),
                staged = staging.assetDirectories.getValue(asset),
                failureMessage = asset.restoreFailureMessage,
                fileMover = fileMover
            )
        }
        val liveDatabaseFile: File = BackupRestoreFiles.liveDatabaseFile(context)
        val asideDatabaseFile: File = BackupRestoreFiles.asideDatabaseFile(context)
        themeWallpaperStore.acquireRestoreLock()
        var isCommitted: Boolean = false
        try {
            // Closing first keeps a database user from reading the old database against the new assets,
            // and Room refuses DAO work once closed instead of reopening the file.
            swapOrRollBack(directories = directories) { database.close() }
            swapOrRollBack(directories = directories) {
                deleteDatabaseSidecars(databaseFile = liveDatabaseFile)
                fileMover.move(source = liveDatabaseFile, target = asideDatabaseFile)
                fileMover.move(source = staging.databaseFile, target = liveDatabaseFile)
            }
            swapOrRollBack(directories = directories) {
                directories.forEach { directory: RestoreDirectory -> directory.replaceWith() }
            }
            swapOrRollBack(directories = directories) { deleteAsideDatabase(asideDatabaseFile = asideDatabaseFile) }
            isCommitted = true
        } finally {
            themeWallpaperStore.releaseRestoreLock(committed = isCommitted)
        }
        runCatching { deleteAsideDirectories(context = context) }
            .onFailure { exception -> Timber.w(exception, "Could not remove the Restore aside directories") }
        deleteRestoreJournal(context = context)
    }

    /** Runs one swap step and rolls the whole swap back if it fails. */
    private fun swapOrRollBack(directories: List<RestoreDirectory>, step: () -> Unit) {
        try {
            step()
        } catch (exception: Exception) {
            failSwap(exception = exception, directories = directories)
        }
    }

    /**
     * Rolls the asset directories back first and the database after them, so an interrupted rollback
     * still keeps the aside database that recovery needs. Keeps the journal when the rollback fails.
     */
    private fun failSwap(exception: Exception, directories: List<RestoreDirectory>): Nothing {
        val rollBacks: List<Boolean> = directories.map { directory: RestoreDirectory -> directory.rollBack() }
        val isRolledBack: Boolean = rollBacks.all { wasRolledBack -> wasRolledBack } && rollBackDatabase()
        if (isRolledBack) deleteRestoreJournal(context = context)
        throw RestoreSwapException(cause = exception)
    }

    /** Puts the old database back from its aside copy, if the swap already moved it. */
    private fun rollBackDatabase(): Boolean = runCatching {
        restoreAsideDatabase(context = context)
    }.onFailure { exception ->
        Timber.e(exception, "Could not restore the App Database after a failed Restore")
    }.isSuccess

    /** Removes the old database copy; once it is gone the swap is committed. */
    private fun deleteAsideDatabase(asideDatabaseFile: File) {
        if (asideDatabaseFile.exists() && !asideDatabaseFile.delete()) throw IOException("Could not remove the old database copy")
    }
}

/** The staged parts a Restore replaces the live setup with. */
class RestoreStaging internal constructor(
    internal val databaseFile: File,
    internal val assetDirectories: Map<BackupAssetDirectory, File>,
    private val stagingRoot: File
) {
    internal fun extractor(): BackupEntryExtractor = BackupEntryExtractor { entryName: String ->
        val asset: BackupAssetDirectory? = BackupAssetDirectory.forEntryName(entryName = entryName)
            ?.takeUnless { candidate: BackupAssetDirectory -> entryName.isExcluded(asset = candidate) }
        when {
            entryName == BackupFileFormat.DATABASE_ENTRY -> FileOutputStream(databaseFile)
            asset != null -> openAsset(directory = assetDirectories.getValue(asset), entryName = entryName, prefix = asset.entryPrefix)
            else -> null
        }
    }

    private fun String.isExcluded(asset: BackupAssetDirectory): Boolean = asset.excludedSuffix?.let { suffix -> endsWith(suffix) } == true

    private fun openAsset(directory: File, entryName: String, prefix: String): OutputStream? {
        val relativeName: String = entryName.removePrefix(prefix)
        if (relativeName.isEmpty() || relativeName.endsWith('/')) return null
        val file: File = File(directory, relativeName)
        file.parentFile?.mkdirs()
        return FileOutputStream(file)
    }

    internal fun delete() {
        runCatching { deleteStaging(databaseFile = databaseFile, stagingRoot = stagingRoot) }
            .onFailure { exception -> Timber.w(exception, "Could not remove the Restore staging") }
    }
}

/** A live directory and the aside copy a swap keeps until it succeeds. */
private class RestoreDirectory(
    private val live: File,
    private val aside: File,
    private val staged: File,
    private val failureMessage: String,
    private val fileMover: RestoreFileMover
) {
    /** Moves [live] aside and [staged] in, so [rollBack] can put the old directory back or leave none. */
    fun replaceWith() {
        if (live.exists()) fileMover.move(source = live, target = aside) else markAsideAbsent(aside = aside)
        fileMover.move(source = staged, target = live)
    }

    /** Puts [live] back after a failed swap, logging rather than masking its cause. */
    fun rollBack(): Boolean = runCatching {
        restoreAsideDirectory(live = live, aside = aside)
    }.onFailure { exception -> Timber.e(exception, failureMessage) }.isSuccess
}

/** Moves a Restore file or directory to its next place. */
internal fun interface RestoreFileMover {
    fun move(source: File, target: File)
}

/** A swap failure, wrapping the exception of the step that failed. */
internal class RestoreSwapException(cause: Throwable) : Exception(cause)
