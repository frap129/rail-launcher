package core.ui.backup

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.SavedStateHandle
import core.data.runContained
import core.ui.model.data.OneShotValueRequest
import core.ui.model.data.createBackupOpenRequest

/** Requests the Backup preview for the Backup file another app opened, once. */
@Composable
fun ReceiveBackupOpenRequestEffect(savedStateHandle: SavedStateHandle, onPreviewBackup: (Uri) -> Unit) {
    val backupOpenRequest: OneShotValueRequest<Uri> = remember(savedStateHandle) {
        createBackupOpenRequest(savedStateHandle = savedStateHandle)
    }
    LaunchedEffect(backupOpenRequest) {
        backupOpenRequest.collectRequests { backupUri: Uri ->
            runContained(message = "Could not open the Backup preview") { onPreviewBackup(backupUri) }
        }
    }
}
