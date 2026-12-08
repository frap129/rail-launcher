package core.ui.composables

import android.content.ComponentName
import android.content.Context
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import core.ui.R
import core.util.openAccessibilitySettings

/**
 * Explains what Rail's screen-lock accessibility service does before the user enables it.
 * [onConfirm] runs before Rail's accessibility entry opens, so the caller can save first.
 */
@Composable
fun DoubleTapToSleepDialog(serviceComponent: ComponentName, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val context: Context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.allow_screen_lock_title)) },
        text = { Text(text = stringResource(R.string.screen_lock_service_description)) },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm()
                    context.openAccessibilitySettings(serviceComponent = serviceComponent)
                }
            ) {
                Text(text = stringResource(R.string.open_settings))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.not_now))
            }
        }
    )
}
