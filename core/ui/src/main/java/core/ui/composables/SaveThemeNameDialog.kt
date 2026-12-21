package core.ui.composables

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import core.ui.R

/** Asks for the name to save a new Theme under. */
@Composable
fun SaveThemeNameDialog(onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    NameDialog(
        title = stringResource(R.string.save_theme_title),
        confirmLabel = stringResource(R.string.save),
        isNameRequired = true,
        onConfirm = onConfirm,
        onDismiss = onDismiss
    )
}
