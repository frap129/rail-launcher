package core.data.backup

import android.content.Context
import core.data.room.AppDatabase
import org.junit.Assert.assertFalse

/** Removes every file a Restore stages, swaps or journals, and the asset directories it moves. */
internal fun cleanRestoreFiles(context: Context) {
    context.deleteDatabase(AppDatabase.DATABASE_NAME)
    context.deleteDatabase(STAGING_DATABASE_NAME)
    BackupRestoreFiles.journalFile(context).delete()
    BackupRestoreFiles.asideDatabaseFile(context).delete()
    BackupRestoreFiles.stagingRoot(context).deleteRecursively()
    deleteAsideDirectories(context = context)
    BackupAssetDirectory.entries.forEach { asset -> asset.liveDirectory(context).deleteRecursively() }
}

/** Asserts a rolled-back or recovered Restore left no Custom icons or Imported fonts directory behind. */
internal fun assertNoLiveAssetDirectories(context: Context) {
    BackupAssetDirectory.entries.forEach { asset -> assertFalse(asset.liveDirectory(context).exists()) }
}
