package core.data.backup

import android.net.Uri
import kotlinx.coroutines.flow.StateFlow

/** Creates a Backup file of Rail's setup in Downloads and reads one the user picked. */
interface IBackupRepository {
    /** Whether a Backup file is being written, and the last Backup file or failure. */
    val state: StateFlow<BackupState>

    /** Starts writing a timestamped Backup file to Downloads, unless one is already being written. */
    fun createBackup()

    /** Reads the Backup file [uri] and reports what it holds, changing nothing. */
    suspend fun previewBackup(uri: Uri): BackupPreviewResult
}

/** What the Backup repository last did. */
sealed interface BackupState {
    data object Idle : BackupState

    data object Running : BackupState

    /** The Backup file named [displayName] is in Downloads. */
    data class Written(val displayName: String) : BackupState

    data object Failed : BackupState
}
