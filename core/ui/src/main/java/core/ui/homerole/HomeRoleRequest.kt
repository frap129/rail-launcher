package core.ui.homerole

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import core.data.homerole.IHomeRoleSource
import core.util.attemptLaunch
import timber.log.Timber

/** Remembers the shared action that starts the system Home role request for a result. */
@Composable
fun rememberHomeRoleRequest(homeRoleSource: IHomeRoleSource): () -> Unit {
    val homeRoleLauncher: ActivityResultLauncher<Intent> =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {}
    return remember(homeRoleLauncher, homeRoleSource) {
        { startHomeRoleRequest(launcher = homeRoleLauncher, homeRoleSource = homeRoleSource) }
    }
}

/** Starts the system Home role request, logging when the platform cannot offer it. */
internal fun startHomeRoleRequest(launcher: ActivityResultLauncher<Intent>, homeRoleSource: IHomeRoleSource) {
    val homeRoleRequest: Intent? = homeRoleSource.createHomeRoleRequestIntent()
    if (homeRoleRequest == null) {
        Timber.w("The system offers no Home role request Intent")
        return
    }
    attemptLaunch { launcher.launch(homeRoleRequest) }
}
