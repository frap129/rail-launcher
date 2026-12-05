package core.ui.backup

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.SavedStateHandle
import core.data.runContained
import core.ui.model.data.BACKUP_OPEN_REQUEST_KEY
import core.ui.model.data.OneShotValueRequest

/** Requests the Backup preview for the Backup file another app opened, once. */
@Composable
fun BackupOpenRequestEffect(savedStateHandle: SavedStateHandle, onPreviewBackup: (Uri) -> Unit) {
    val backupOpenRequest: OneShotValueRequest<Uri> = remember(savedStateHandle) {
        OneShotValueRequest<Uri>(savedStateHandle = savedStateHandle, key = BACKUP_OPEN_REQUEST_KEY)
    }
    LaunchedEffect(backupOpenRequest) {
        backupOpenRequest.collectRequests { backupUri: Uri ->
            runContained(message = "Could not open the Backup preview") { onPreviewBackup(backupUri) }
        }
    }
}
