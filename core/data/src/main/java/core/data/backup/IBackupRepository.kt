package core.data.backup

import android.net.Uri
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** Creates a Backup file of Rail's setup in Downloads, previews one the user picked and restores it. */
interface IBackupRepository {
    /** Whether a Backup file is being written, and the last Backup file, write failure or share failure. */
    val state: StateFlow<BackupState>

    /** Requests to show a written Backup file in the system share sheet, delivered only while the UI collects. */
    val shareRequests: Flow<BackupShareRequest>

    /** Whether a Backup file is being restored, and the last rejection or failure. */
    val restoreState: StateFlow<BackupRestoreState>

    /** Starts writing a timestamped Backup file to Downloads, unless one is already being written. */
    fun createBackup()

    /** Starts writing a timestamped Backup file to Downloads and asks the UI to share it, unless one is already being written. */
    fun shareBackup()

    /** Records that the written Backup file could not be shown in the system share sheet. */
    fun reportShareFailure()

    /** Reads the Backup file [uri] and reports what it holds, changing nothing. */
    suspend fun previewBackup(uri: Uri): BackupPreviewResult

    /** Replaces Rail's setup with the Backup file [uri] and restarts Rail, or leaves it untouched and reports why. */
    fun restoreBackup(uri: Uri)
}

/** A Backup file Rail wrote for the user to send to another app. */
data class BackupShareRequest(val contentUri: Uri)

/** What the Backup repository last did. */
sealed interface BackupState {
    data object Idle : BackupState

    data object Running : BackupState

    /** The Backup file named [displayName] is in Downloads. */
    data class Written(val displayName: String) : BackupState

    data object Failed : BackupState

    /** The Backup file is in Downloads, but the system share sheet could not open for it. */
    data object ShareFailed : BackupState
}

/** What the Backup repository's last Restore did. */
sealed interface BackupRestoreState {
    data object Idle : BackupRestoreState

    data object Running : BackupRestoreState

    /** The Backup file replaced Rail's setup; the caller restarts Rail to open it. */
    data object Restored : BackupRestoreState

    /** The Backup file was refused, so Rail's setup is unchanged. */
    data class Rejected(val rejection: BackupRejection) : BackupRestoreState

    /** Rail could not restore the Backup file before closing the live database, so its setup is unchanged. */
    data object Failed : BackupRestoreState

    /**
     * The swap failed after the live database may have closed, or after a failed rollback. Rail puts
     * the old setup back where it can, but must restart to reopen the database and run recovery.
     */
    data object SwapFailed : BackupRestoreState
}
