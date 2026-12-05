package core.ui.backup

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import core.data.backup.BackupShareRequest
import core.data.runContained
import kotlinx.coroutines.flow.Flow
import timber.log.Timber

/**
 * Shares each Backup file in [requests] while the host is resumed. A request that arrives while
 * the host is not resumed is dropped before it reaches this collector, so it never opens later.
 */
@Composable
fun ShareBackupRequests(requests: Flow<BackupShareRequest>, onShare: (BackupShareRequest) -> Boolean, onShareFailed: () -> Unit) {
    val lifecycleOwner: LifecycleOwner = LocalLifecycleOwner.current
    val currentOnShare: (BackupShareRequest) -> Boolean by rememberUpdatedState(onShare)
    val currentOnShareFailed: () -> Unit by rememberUpdatedState(onShareFailed)
    LaunchedEffect(requests, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            requests.collect { request: BackupShareRequest ->
                var isShared: Boolean = false
                runContained(message = "Could not open the system share sheet for the Backup file") {
                    isShared = currentOnShare(request)
                }
                if (!isShared) {
                    Timber.w("The system share sheet did not open for the Backup file")
                    currentOnShareFailed()
                }
            }
        }
    }
}
