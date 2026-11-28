package core.ui.composables

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import core.ui.R

/** The runtime permissions Rail requests together with their shared denial dialog copy. */
enum class RuntimePermission(val manifestPermission: String, @StringRes val deniedTitle: Int, @StringRes val deniedMessage: Int) {
    Calendar(
        manifestPermission = Manifest.permission.READ_CALENDAR,
        deniedTitle = R.string.calendar_permission_denied_title,
        deniedMessage = R.string.calendar_permission_denied_message
    ),
    Contacts(
        manifestPermission = Manifest.permission.READ_CONTACTS,
        deniedTitle = R.string.search_contacts_permission_title,
        deniedMessage = R.string.search_contacts_permission_summary
    )
}

/** Shows and dismisses a runtime permission's denial dialog. */
@Stable
open class PermissionDenial internal constructor(private val deniedDialogVisible: MutableState<Boolean>) {
    val isDeniedDialogVisible: Boolean
        get() = deniedDialogVisible.value

    fun showDenied() {
        deniedDialogVisible.value = true
    }

    fun dismissDenied() {
        deniedDialogVisible.value = false
    }
}

/** One runtime permission request and its optional denial dialog. */
@Stable
class PermissionRequestState internal constructor(
    val permission: RuntimePermission,
    private val launcher: ManagedActivityResultLauncher<String, Boolean>,
    deniedDialogVisible: MutableState<Boolean>
) : PermissionDenial(deniedDialogVisible) {
    fun launch() {
        launcher.launch(permission.manifestPermission)
    }
}

/**
 * Launches [permission] and passes each result to [onResult], which also receives whether the system
 * will still let Rail ask again and may show the denial dialog.
 */
@Composable
fun rememberPermissionRequestState(
    permission: RuntimePermission,
    onResult: PermissionDenial.(granted: Boolean, canAskAgain: Boolean) -> Unit
): PermissionRequestState {
    val deniedDialogVisible: MutableState<Boolean> = remember(permission) { mutableStateOf(false) }
    val denial: PermissionDenial = remember(deniedDialogVisible) { PermissionDenial(deniedDialogVisible) }
    val currentOnResult: PermissionDenial.(Boolean, Boolean) -> Unit by rememberUpdatedState(onResult)
    val launcher: ManagedActivityResultLauncher<String, Boolean> =
        rememberPermissionResultLauncher(permission = permission.manifestPermission) { granted: Boolean, canAskAgain: Boolean ->
            denial.currentOnResult(granted, canAskAgain)
        }
    return remember(permission, launcher, deniedDialogVisible) {
        PermissionRequestState(
            permission = permission,
            launcher = launcher,
            deniedDialogVisible = deniedDialogVisible
        )
    }
}

@Composable
private fun rememberPermissionResultLauncher(
    permission: String,
    onResult: (granted: Boolean, canAskAgain: Boolean) -> Unit
): ManagedActivityResultLauncher<String, Boolean> {
    val context: Context = LocalContext.current
    val activity: Activity? = remember(context) { context.findActivity() }
    val currentOnResult: (Boolean, Boolean) -> Unit by rememberUpdatedState(onResult)
    return rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted: Boolean ->
        currentOnResult(granted, activity?.shouldShowRequestPermissionRationale(permission) == true)
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) {
            return current
        }
        current = current.baseContext
    }
    return current as? Activity
}
