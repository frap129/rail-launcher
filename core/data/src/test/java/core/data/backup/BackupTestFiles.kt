package core.data.backup

import android.content.Context
import core.data.room.AppDatabase
import core.data.testing.privateWallpaperDraftDirectory
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import org.junit.Assert.assertFalse

/** Removes every file a Restore stages, swaps or journals, the asset directories it moves and the Theme wallpaper drafts. */
internal fun cleanRestoreFiles(context: Context) {
    context.deleteDatabase(AppDatabase.DATABASE_NAME)
    context.deleteDatabase(STAGING_DATABASE_NAME)
    BackupRestoreFiles.journalFile(context).delete()
    BackupRestoreFiles.asideDatabaseFile(context).delete()
    BackupRestoreFiles.stagingRoot(context).deleteRecursively()
    deleteAsideDirectories(context = context)
    BackupAssetDirectory.entries.forEach { asset -> asset.liveDirectory(context).deleteRecursively() }
    privateWallpaperDraftDirectory(context = context).deleteRecursively()
}

/** Asserts a rolled-back or recovered Restore left no Custom icons, Imported fonts or Theme wallpapers directory behind. */
internal fun assertNoLiveAssetDirectories(context: Context) {
    BackupAssetDirectory.entries.forEach { asset -> assertFalse(asset.liveDirectory(context).exists()) }
}

/** Runs [block] with the Restore journal surviving it, as when Rail dies before removing the journal or cannot remove it. */
internal inline fun keepingRestoreJournal(block: () -> Unit) {
    mockkStatic(RECOVERY_FILE_CLASS)
    try {
        every { deleteRestoreJournal(any()) } just Runs
        block()
    } finally {
        unmockkStatic(RECOVERY_FILE_CLASS)
    }
}

internal const val RECOVERY_FILE_CLASS: String = "core.data.backup.BackupRestoreRecoveryKt"
