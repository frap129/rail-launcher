package core.data.backup

import android.content.Context
import core.data.files.PRIVATE_FILE_TEMP_SUFFIX
import core.data.files.PrivateAssetDirectory
import java.io.File

/**
 * A private asset directory a Backup file carries and every place a Restore moves it:
 * [liveDirectory] while Rail runs, [asideDirectory] while a swap is in progress and
 * [stagingDirectory] before the swap.
 */
internal enum class BackupAssetDirectory(
    val directory: PrivateAssetDirectory,
    val excludedSuffix: String? = null,
    val restoreFailureMessage: String,
    val introducedInFormatVersion: Int = BackupManifest.INITIAL_FORMAT_VERSION,
    entryPrefixOverride: String? = null
) {
    ICONS(
        directory = PrivateAssetDirectory.ICONS,
        restoreFailureMessage = "Could not restore the Custom icons after a failed Restore"
    ),
    FONTS(
        directory = PrivateAssetDirectory.FONTS,
        excludedSuffix = PRIVATE_FILE_TEMP_SUFFIX,
        restoreFailureMessage = "Could not restore the Imported fonts after a failed Restore"
    ),
    WALLPAPERS(
        directory = PrivateAssetDirectory.WALLPAPERS,
        excludedSuffix = PRIVATE_FILE_TEMP_SUFFIX,
        restoreFailureMessage = "Could not restore the Theme wallpapers after a failed Restore",
        introducedInFormatVersion = BackupManifest.THEMES_FORMAT_VERSION,
        entryPrefixOverride = "icons/theme-wallpapers/"
    );

    /**
     * The Backup file entry that holds this directory. Theme wallpapers sit under `icons/` so a
     * format 1 Rail, which accepts only `icons/` and `fonts/` entries, reaches the format check
     * and refuses a version 2 file as made by a newer Rail instead of as not a Backup file.
     */
    val entryPrefix: String = entryPrefixOverride ?: "${directory.directoryName}/"

    fun liveDirectory(context: Context): File = directory.liveDirectory(context)

    fun asideDirectory(context: Context): File = BackupRestoreFiles.asidePath(context = context, name = directory.directoryName)

    fun stagingDirectory(context: Context): File = File(BackupRestoreFiles.stagingRoot(context), directory.directoryName)

    companion object {
        /** The asset directory [entryName] belongs to, choosing the most specific prefix. */
        fun forEntryName(entryName: String): BackupAssetDirectory? = entries
            .filter { asset: BackupAssetDirectory -> entryName.startsWith(asset.entryPrefix) }
            .maxByOrNull { asset: BackupAssetDirectory -> asset.entryPrefix.length }
    }
}
