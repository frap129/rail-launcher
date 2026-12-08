package core.data.backup

import android.content.Context
import core.data.room.AppDatabase

/** Removes every file a Restore stages, swaps or journals, and the asset directories it moves. */
internal fun cleanRestoreFiles(context: Context) {
    context.deleteDatabase(AppDatabase.DATABASE_NAME)
    context.deleteDatabase(STAGING_DATABASE_NAME)
    BackupRestoreFiles.journalFile(context).delete()
    BackupRestoreFiles.asideDatabaseFile(context).delete()
    BackupRestoreFiles.stagingRoot(context).deleteRecursively()
    BackupAssetDirectory.entries.forEach { asset ->
        asset.asideDirectory(context).deleteRecursively()
        asset.liveDirectory(context).deleteRecursively()
    }
}
